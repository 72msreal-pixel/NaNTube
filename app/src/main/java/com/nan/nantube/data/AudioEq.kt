@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bộ chỉnh âm (logic theo MeeTube: AudioEffects + AudioPreferences + HeadphoneEq).
 * - Equalizer của thiết bị gắn vào audio session của từng player (bật/tắt = đường phẳng, không ngắt tiếng).
 * - Tinh chỉnh theo tai nghe: profile AutoEq (ParametricEQ.txt) chạy bằng biquad ngay trong audio sink.
 */
object AudioEq {
    const val CUSTOM = -1
    private const val PREFS = "nan_audio_eq"

    private var prefs: SharedPreferences? = null

    var enabled by mutableStateOf(false)
        private set
    var preset by mutableIntStateOf(CUSTOM)
        private set
    var presetName by mutableStateOf("")
        private set
    var vertical by mutableStateOf(false)
        private set
    var headphone by mutableStateOf("")
        private set

    private class Attached(val player: ExoPlayer, var sessionId: Int = 0, var equalizer: Equalizer? = null)

    private val attached = WeakHashMap<ExoPlayer, Attached>()

    @Synchronized
    fun ensure(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean("enabled", false)
        preset = p.getInt("preset", CUSTOM)
        presetName = p.getString("preset_name", "") ?: ""
        vertical = p.getBoolean("vertical", false)
        headphone = p.getString("autoeq_name", "") ?: ""
        HeadphoneEq.load(p)
    }

    // ---------- gắn vào player ----------

    fun attach(player: ExoPlayer, context: Context) {
        ensure(context)
        val entry = Attached(player)
        synchronized(attached) { attached[player] = entry }
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = bind(entry, audioSessionId)
        })
        bind(entry, player.audioSessionId)
    }

    fun detach(player: ExoPlayer) {
        val entry = synchronized(attached) { attached.remove(player) } ?: return
        releaseEqualizer(entry.equalizer)
        entry.equalizer = null
    }

    private fun bind(entry: Attached, sessionId: Int) {
        if (entry.sessionId == sessionId) return
        releaseEqualizer(entry.equalizer)
        entry.equalizer = null
        entry.sessionId = sessionId
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return // không gắn hiệu ứng vào session toàn cục (0)
        entry.equalizer = try { Equalizer(0, sessionId) } catch (_: Exception) { null }
        applyEqualizer(entry.equalizer, enabled)
    }

    private fun reapplyAll() {
        val list = synchronized(attached) { attached.values.toList() }
        list.forEach { applyEqualizer(it.equalizer, enabled) }
    }

    private fun applyEqualizer(eq: Equalizer?, on: Boolean) {
        if (eq == null) return
        try {
            val p = prefs ?: return
            // Giữ hiệu ứng luôn bật, "tắt" = đường phẳng: setEnabled() dựng lại chuỗi hiệu ứng làm mất tiếng ~1 giây
            if (!on) {
                for (band in 0 until eq.numberOfBands) eq.setBandLevel(band.toShort(), 0)
            } else if (preset >= 0 && preset < eq.numberOfPresets) {
                eq.usePreset(preset.toShort())
            } else {
                val range = eq.bandLevelRange
                val levels = customLevels(p, eq.numberOfBands.toInt())
                for (band in levels.indices) {
                    eq.setBandLevel(band.toShort(), levels[band].coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
            }
            if (!eq.enabled) eq.enabled = true
        } catch (_: Exception) {
        }
    }

    private fun releaseEqualizer(eq: Equalizer?) {
        try { eq?.release() } catch (_: Exception) { }
    }

    // ---------- cài đặt ----------

    fun updateEnabled(on: Boolean) {
        enabled = on
        prefs?.edit()?.putBoolean("enabled", on)?.apply()
        reapplyAll()
    }

    fun setPreset(index: Int, name: String) {
        preset = index
        presetName = name
        prefs?.edit()?.putInt("preset", index)?.putString("preset_name", name)?.apply()
        reapplyAll()
    }

    fun setCustomLevels(levels: ShortArray) {
        preset = CUSTOM
        presetName = ""
        prefs?.edit()?.putInt("preset", CUSTOM)?.putString("preset_name", "")
            ?.putString("levels", levels.joinToString(","))?.apply()
        reapplyAll()
    }

    fun toggleVertical() {
        vertical = !vertical
        prefs?.edit()?.putBoolean("vertical", vertical)?.apply()
    }

    private fun customLevels(p: SharedPreferences, bands: Int): IntArray {
        val levels = IntArray(bands)
        val stored = (p.getString("levels", "") ?: "").split(",")
        for (i in 0 until minOf(bands, stored.size)) levels[i] = stored[i].toIntOrNull() ?: 0
        return levels
    }

    // ---------- đọc dải tần / preset của thiết bị ----------

    class Bands(
        val minLevel: Int,
        val maxLevel: Int,
        val frequencies: IntArray,
        val levels: ShortArray,
        val presets: List<String>
    )

    fun bands(context: Context): Bands? {
        ensure(context)
        if (enabled) {
            val live = synchronized(attached) { attached.values.firstNotNullOfOrNull { it.equalizer } }
            if (live != null) readBands(live)?.let { return it }
        }
        // Mở cài đặt trước khi có video: hỏi một session riêng, im lặng rồi giải phóng
        var probe: Equalizer? = null
        return try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
            val session = manager.generateAudioSessionId()
            if (session <= 0) return null
            probe = Equalizer(0, session)
            applyEqualizer(probe, true)
            readBands(probe)
        } catch (_: Exception) {
            null
        } finally {
            releaseEqualizer(probe)
        }
    }

    private fun readBands(eq: Equalizer): Bands? = try {
        val range = eq.bandLevelRange
        val n = eq.numberOfBands.toInt()
        if (n == 0 || range.size < 2 || range[0] >= range[1]) null else {
            val freqs = IntArray(n) { eq.getCenterFreq(it.toShort()) }
            val levels = ShortArray(n) { eq.getBandLevel(it.toShort()) }
            val presets = List(eq.numberOfPresets.toInt()) { eq.getPresetName(it.toShort()) }
            Bands(range[0].toInt(), range[1].toInt(), freqs, levels, presets)
        }
    } catch (_: Exception) {
        null
    }

    // ---------- tai nghe (AutoEq) ----------

    fun setHeadphone(context: Context, name: String, parametricEq: String): Boolean {
        ensure(context)
        if (!HeadphoneEq.set(parametricEq)) return false
        prefs?.edit()?.putString("autoeq_name", name)?.putString("autoeq_profile", parametricEq)?.apply()
        headphone = name
        return true
    }

    fun clearHeadphone(context: Context) {
        ensure(context)
        HeadphoneEq.clear()
        prefs?.edit()?.remove("autoeq_name")?.remove("autoeq_profile")?.apply()
        headphone = ""
    }

    /** Factory cho ExoPlayer: thêm bộ lọc tai nghe vào audio sink. */
    class RenderersFactory(context: Context) : DefaultRenderersFactory(context) {
        init { ensure(context) }

        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParams: Boolean
        ): AudioSink? = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessors(arrayOf<AudioProcessor>(HeadphoneEq.Processor()))
            .build()
    }
}

/** AutoEq ParametricEQ.txt: "Preamp: -6.1 dB", "Filter 1: ON PK Fc 105 Hz Gain 6.4 dB Q 0.70" chạy bằng biquad. */
internal object HeadphoneEq {
    @Volatile
    private var profile: Profile? = null

    fun load(p: SharedPreferences) {
        profile = p.getString("autoeq_profile", null)?.let { Profile.parse(it) }
    }

    fun set(text: String): Boolean {
        val parsed = Profile.parse(text) ?: return false
        profile = parsed
        return true
    }

    fun clear() {
        profile = null
    }

    class Profile(val preampDb: Double, val types: List<String>, val fc: DoubleArray, val gainDb: DoubleArray, val q: DoubleArray) {
        companion object {
            private val PREAMP = Regex("Preamp:\\s*(-?[\\d.]+)\\s*dB")
            private val FILTER = Regex("Filter\\s*\\d+:\\s*ON\\s+(PK|LSC|HSC|LS|HS)\\s+Fc\\s+([\\d.]+)\\s*Hz\\s+Gain\\s+(-?[\\d.]+)\\s*dB\\s+Q\\s+([\\d.]+)")

            fun parse(text: String): Profile? {
                val preamp = PREAMP.find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                val types = ArrayList<String>()
                val values = ArrayList<DoubleArray>()
                for (m in FILTER.findAll(text)) {
                    val q = m.groupValues[4].toDoubleOrNull() ?: continue
                    val fc = m.groupValues[2].toDoubleOrNull() ?: continue
                    val gain = m.groupValues[3].toDoubleOrNull() ?: continue
                    if (q <= 0) continue
                    types += m.groupValues[1].uppercase(Locale.US)
                    values += doubleArrayOf(fc, gain, q)
                }
                if (values.isEmpty()) return null
                return Profile(preamp, types, DoubleArray(values.size) { values[it][0] }, DoubleArray(values.size) { values[it][1] }, DoubleArray(values.size) { values[it][2] })
            }
        }

        /** Hệ số biquad chuẩn hoá {b0,b1,b2,a1,a2} cho từng filter (RBJ Audio EQ Cookbook). */
        fun coefficients(sampleRate: Int): Array<DoubleArray> {
            val result = ArrayList<DoubleArray>()
            for (i in fc.indices) {
                if (fc[i] <= 0 || fc[i] >= sampleRate / 2.0) continue
                val a = 10.0.pow(gainDb[i] / 40)
                val w0 = 2 * PI * fc[i] / sampleRate
                val cs = cos(w0)
                val alpha = sin(w0) / (2 * q[i])
                val sq = 2 * sqrt(a) * alpha
                val b0: Double; val b1: Double; val b2: Double; val a0: Double; val a1: Double; val a2: Double
                when (types[i]) {
                    "LSC", "LS" -> {
                        b0 = a * ((a + 1) - (a - 1) * cs + sq)
                        b1 = 2 * a * ((a - 1) - (a + 1) * cs)
                        b2 = a * ((a + 1) - (a - 1) * cs - sq)
                        a0 = (a + 1) + (a - 1) * cs + sq
                        a1 = -2 * ((a - 1) + (a + 1) * cs)
                        a2 = (a + 1) + (a - 1) * cs - sq
                    }
                    "HSC", "HS" -> {
                        b0 = a * ((a + 1) + (a - 1) * cs + sq)
                        b1 = -2 * a * ((a - 1) + (a + 1) * cs)
                        b2 = a * ((a + 1) + (a - 1) * cs - sq)
                        a0 = (a + 1) - (a - 1) * cs + sq
                        a1 = 2 * ((a - 1) - (a + 1) * cs)
                        a2 = (a + 1) - (a - 1) * cs - sq
                    }
                    else -> {
                        b0 = 1 + alpha * a
                        b1 = -2 * cs
                        b2 = 1 - alpha * a
                        a0 = 1 + alpha / a
                        a1 = -2 * cs
                        a2 = 1 - alpha / a
                    }
                }
                result += doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }
            return result.toTypedArray()
        }
    }

    class Processor : BaseAudioProcessor() {
        private var applied: Profile? = null
        private var prepared = false
        private var coefficients: Array<DoubleArray> = emptyArray()
        private var state: Array<DoubleArray> = emptyArray()
        private var gain = 1.0

        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
                return AudioProcessor.AudioFormat.NOT_SET // không hoạt động: cho qua nguyên vẹn
            }
            return inputAudioFormat
        }

        override fun onFlush() { prepared = false }
        override fun onReset() { prepared = false }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val size = inputBuffer.remaining()
            if (size == 0) return
            val output = replaceOutputBuffer(size)
            val current = profile
            if (!prepared || current !== applied) prepare(current)
            if (current == null || (coefficients.isEmpty() && gain == 1.0)) {
                output.put(inputBuffer)
                output.flip()
                return
            }
            val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
            val channels = inputAudioFormat.channelCount
            var channel = 0
            while (inputBuffer.hasRemaining()) {
                var sample = if (isFloat) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
                sample = filter(state[channel], sample) * gain
                if (isFloat) output.putFloat(sample.toFloat()) else {
                    val pcm = Math.round(sample * 32768.0)
                    output.putShort(pcm.coerceIn(Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong()).toShort())
                }
                channel = if (channel + 1 == channels) 0 else channel + 1
            }
            output.flip()
        }

        private fun filter(st: DoubleArray, input: Double): Double {
            var x = input
            for (i in coefficients.indices) {
                val c = coefficients[i]
                val s = i * 4
                val y = c[0] * x + c[1] * st[s] + c[2] * st[s + 1] - c[3] * st[s + 2] - c[4] * st[s + 3]
                st[s + 1] = st[s]
                st[s] = x
                st[s + 3] = st[s + 2]
                st[s + 2] = y
                x = y
            }
            return x
        }

        private fun prepare(p: Profile?) {
            applied = p
            prepared = true
            coefficients = p?.coefficients(inputAudioFormat.sampleRate) ?: emptyArray()
            gain = if (p != null) 10.0.pow(p.preampDb / 20) else 1.0
            state = Array(maxOf(1, inputAudioFormat.channelCount)) { DoubleArray(coefficients.size * 4) }
        }
    }
}
