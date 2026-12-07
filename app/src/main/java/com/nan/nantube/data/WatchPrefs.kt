package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object WatchPrefs {
    private const val FEATURE = "watch_settings"
    val SEEK_STEPS = listOf(10, 15, 20, 25, 30)

    val HIDE_STEPS = listOf(0, 3, 5, 10)

    val AUTO_OFF_DAYS = listOf(0, 1, 3, 7, 30)

    var autoplay by mutableStateOf(true)
        private set
    var ambient by mutableStateOf(true)
        private set
    var stableVolume by mutableStateOf(true)
        private set

    var holdFast by mutableStateOf(true)
        private set

    var holdSpeed by mutableFloatStateOf(2f)
        private set
    // Đổi giọng (logic theo MeeTube: PlaybackParameters.pitch, 0.025..2.0, bước 0.025, lưu chung, mặc định 1.0)
    const val PITCH_MIN = 0.025f
    const val PITCH_MAX = 2f
    const val PITCH_STEP = 0.025f

    var pitch by mutableFloatStateOf(1f)
        private set
    var seekSeconds by mutableIntStateOf(SEEK_STEPS.first())
        private set
    var a11yPlayer by mutableStateOf(false)
        private set

    var hideControlsSeconds by mutableIntStateOf(0)
        private set

    var a11yAutoOffDays by mutableIntStateOf(0)
        private set

    private var a11yEnabledAt = 0L
    var captionKey by mutableStateOf<String?>(null)
        private set
    var captionLast by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account: Account? = null
    private var ownerId: String? = null
    private var hooked = false

    fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        ownerId = id
        this.account = account
        if (!hooked) {
            hooked = true
            NanStorage.addReloadListener { scope.launch { reload() } }
        }
        reload()
    }

    private fun reload() {
        val owner = account
        val id = ownerId
        scope.launch {
            val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, owner) as? JSONObject }
            if (ownerId != id) return@launch
            autoplay = json?.optBoolean("autoplay", true) ?: true
            ambient = json?.optBoolean("ambient", true) ?: true
            stableVolume = json?.optBoolean("stableVolume", true) ?: true
            holdFast = json?.optBoolean("holdFast", true) ?: true
            holdSpeed = json?.optDouble("holdSpeed", 2.0)?.toFloat()?.coerceIn(1f, 5f) ?: 2f
            pitch = json?.optDouble("pitch", 1.0)?.toFloat()?.coerceIn(PITCH_MIN, PITCH_MAX) ?: 1f
            seekSeconds = json?.optInt("seekSeconds", SEEK_STEPS.first())?.takeIf { it in SEEK_STEPS } ?: SEEK_STEPS.first()
            a11yPlayer = json?.optBoolean("a11yPlayer", false) ?: false
            hideControlsSeconds = json?.optInt("hideControlsSeconds", 0)?.takeIf { it in HIDE_STEPS } ?: 0
            a11yAutoOffDays = json?.optInt("a11yAutoOffDays", 0)?.takeIf { it in AUTO_OFF_DAYS } ?: 0
            a11yEnabledAt = json?.optLong("a11yEnabledAt", 0L) ?: 0L
            captionKey = json?.optString("captionKey")?.ifBlank { null }
            captionLast = json?.optString("captionLast")?.ifBlank { null } ?: captionKey
            checkA11yExpiry()
        }
    }

    fun updateAutoplay(on: Boolean) {
        autoplay = on
        save()
    }

    fun updateAmbient(on: Boolean) {
        ambient = on
        save()
    }

    fun updateStableVolume(on: Boolean) {
        stableVolume = on
        save()
    }

    fun updateHoldFast(on: Boolean) {
        holdFast = on
        save()
    }

    fun updateHoldSpeed(speed: Float) {
        holdSpeed = speed.coerceIn(1f, 5f)
        save()
    }

    fun updatePitch(value: Float) {
        pitch = (Math.round(value / PITCH_STEP) * PITCH_STEP).coerceIn(PITCH_MIN, PITCH_MAX)
        save()
    }

    fun updateSeekSeconds(seconds: Int) {
        seekSeconds = seconds
        save()
    }

    fun updateA11yPlayer(on: Boolean) {
        a11yPlayer = on
        a11yEnabledAt = if (on) System.currentTimeMillis() else 0L
        save()
    }

    fun updateA11yAutoOffDays(days: Int) {
        a11yAutoOffDays = days
        if (a11yPlayer) a11yEnabledAt = System.currentTimeMillis()
        save()
    }

    fun checkA11yExpiry() {
        if (!a11yPlayer || a11yAutoOffDays <= 0) return
        val now = System.currentTimeMillis()
        if (a11yEnabledAt <= 0L) {
            a11yEnabledAt = now
            save()
            return
        }
        if (now - a11yEnabledAt >= a11yAutoOffDays * 86_400_000L) {
            a11yPlayer = false
            a11yEnabledAt = 0L
            save()
        }
    }

    fun updateHideControlsSeconds(seconds: Int) {
        hideControlsSeconds = seconds
        save()
    }

    fun setCaption(key: String?) {
        captionKey = key
        if (key != null) captionLast = key
        save()
    }

    private fun save() {
        val owner = account
        val json = JSONObject()
            .put("autoplay", autoplay)
            .put("ambient", ambient)
            .put("stableVolume", stableVolume)
            .put("holdFast", holdFast)
            .put("holdSpeed", holdSpeed.toDouble())
            .put("pitch", pitch.toDouble())
            .put("seekSeconds", seekSeconds)
            .put("a11yPlayer", a11yPlayer)
            .put("hideControlsSeconds", hideControlsSeconds)
            .put("a11yAutoOffDays", a11yAutoOffDays)
            .put("a11yEnabledAt", a11yEnabledAt)
            .put("captionKey", captionKey ?: "")
            .put("captionLast", captionLast ?: "")
        scope.launch(Dispatchers.IO) { NanStorage.writeJson(FEATURE, owner, json) }
    }
}

object SleepTimer {
    const val OFF = 0
    const val END_OF_VIDEO = -1
    val PRESETS = listOf(OFF, 10, 15, 20, 30, 45, 60, 90, END_OF_VIDEO)

    var picked by mutableIntStateOf(OFF)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var pause: (() -> Unit)? = null

    val endOfVideo: Boolean get() = picked == END_OF_VIDEO

    fun attach(action: () -> Unit) {
        pause = action
    }

    fun detach(action: () -> Unit) {
        if (pause === action) pause = null
    }

    fun set(minutes: Int) {
        job?.cancel()
        picked = minutes
        if (minutes > 0) {
            job = scope.launch {
                delay(minutes * 60_000L)
                expire()
            }
        }
    }

    fun expire() {
        job?.cancel()
        picked = OFF
        pause?.invoke()
    }

    fun label(minutes: Int): String = when (minutes) {
        OFF -> tr(TextKey.TurningOff)
        END_OF_VIDEO -> tr(TextKey.EndOfVideo)
        else -> tr(TextKey.Text0Minutes, minutes)
    }
}
