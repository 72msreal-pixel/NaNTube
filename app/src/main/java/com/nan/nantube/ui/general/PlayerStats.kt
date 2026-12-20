@file:OptIn(UnstableApi::class)

package com.nan.nantube.ui.general

import com.nan.nantube.data.Account
import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.general.GeneralPrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object PlayerStats {
    private const val FEATURE = "player_stats"

    var visible by mutableStateOf(true)
        private set

    val available get() = GeneralPrefs.stats
    val shown get() = available && visible

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account: Account? = null
    private var ownerId: String? = null

    suspend fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, account) as? JSONObject }
        this.account = account
        ownerId = id
        visible = json?.optBoolean("visible", true) ?: true
    }

    fun toggle() {
        visible = !visible
        val owner = account
        val json = JSONObject().put("visible", visible)
        scope.launch(Dispatchers.IO) { NanStorage.writeJson(FEATURE, owner, json) }
    }
}

@Composable
fun StatsOverlay(player: ExoPlayer, videoId: String, modifier: Modifier = Modifier) {
    val meter = DefaultBandwidthMeter.getSingletonInstance(LocalContext.current)
    var rows by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(player) {
        while (true) {
            rows = statRows(player, videoId, meter)
            delay(1000)
        }
    }
    Column(
        modifier.padding(8.dp)
            .background(Color(0xCC000000), RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        rows.forEach { (key, value) ->
            Text("$key: $value", fontSize = 11.sp, lineHeight = 15.sp, color = Color.White, fontFamily = FontFamily.Monospace)
        }
    }
}

private fun statRows(player: ExoPlayer, videoId: String, meter: DefaultBandwidthMeter): List<Pair<String, String>> {
    val video = player.videoFormat
    val audio = player.audioFormat
    val counters = player.videoDecoderCounters?.also { it.ensureUpdated() }
    return listOfNotNull(
        tr(TextKey.VideoId) to videoId,
        tr(TextKey.Resolution) to (video?.let { "${it.width}x${it.height}${fps(it)}" } ?: "-"),
        tr(TextKey.Codec) to listOfNotNull(video?.codecs, audio?.codecs).joinToString(" / ").ifEmpty { "-" },
        kbps(video)?.let { tr(TextKey.VideoBitrate) to it },
        kbps(audio)?.let { tr(TextKey.AudioBitrate) to it },
        tr(TextKey.TheFrameIsDropped) to "${counters?.droppedBufferCount ?: 0}/${counters?.renderedOutputBufferCount ?: 0}",
        tr(TextKey.Bandwidth) to "${meter.bitrateEstimate / 1000} kbps",
        tr(TextKey.Buffer) to tr(TextKey.SecondsValue, String.format(LanguagePrefs.locale, "%.1f", player.totalBufferedDuration / 1000.0)),
        tr(TextKey.PlaybackSpeed) to "${player.playbackParameters.speed}x"
    )
}

private fun fps(format: Format) = format.frameRate.takeIf { it > 0 }?.let { "@${it.roundToInt()}" }.orEmpty()

private fun kbps(format: Format?) = format?.bitrate?.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
