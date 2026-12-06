package com.nan.nantube.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.newtube.sabr.SabrStreamInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object SabrPrefs {
    private const val FEATURE = "sabr_settings"
    private const val LEGACY_FILE = "nantube_sabr"
    private const val LEGACY_KEY = "sabr_vod"

    var enabled by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var legacy = false
    private var account: Account? = null
    private var ownerId: String? = null

    fun init(context: Context) {
        NanStorage.init(context)
        legacy = runCatching {
            context.applicationContext.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE).getBoolean(LEGACY_KEY, false)
        }.getOrDefault(false)
    }

    suspend fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, account) as? JSONObject }
        this.account = account
        ownerId = id
        enabled = json?.optBoolean("enabled", legacy) ?: legacy
    }

    fun update(value: Boolean) {
        enabled = value
        val owner = account
        scope.launch { NanStorage.writeJson(FEATURE, owner, JSONObject().put("enabled", value)) }
    }
}

internal object SabrAdapter {
    private val CODECS = Regex("codecs=\"([^\"]+)\"")
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    private const val MAX_SECONDS = 7L * 24 * 60 * 60

    fun adapt(answer: PlaybackAnswer): SabrStreamInfo? = try {
        convert(answer)
    } catch (_: Exception) {
        null
    }

    private fun convert(answer: PlaybackAnswer): SabrStreamInfo? {
        if (answer.source != PlaybackSource.VISIONOS) return null
        val json = answer.json
        if (json.optJSONObject("playabilityStatus")?.optString("status") != "OK") return null
        val details = json.optJSONObject("videoDetails") ?: return null
        if (details.optBoolean("isLive") || details.optBoolean("isLiveContent")) return null
        val videoId = details.optString("videoId")
        if (!VIDEO_ID.matches(videoId)) return null
        val seconds = details.optString("lengthSeconds").toLongOrNull() ?: return null
        if (seconds <= 0 || seconds > MAX_SECONDS) return null
        val data = answer.streamingData
        val endpoint = data.optString("serverAbrStreamingUrl")
        if (endpoint.isBlank()) return null
        val config = json.optJSONObject("playerConfig")?.optJSONObject("mediaCommonConfig")
            ?.optJSONObject("mediaUstreamerRequestConfig")?.optString("videoPlaybackUstreamerConfig").orEmpty()
        if (config.isBlank()) return null
        val formats = data.optJSONArray("adaptiveFormats") ?: return null

        val tracks = ArrayList<SabrStreamInfo.Track>()
        var audio = false
        var video = false
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val parsed = (try { readTrack(f) } catch (_: Exception) { null }) ?: continue
            if (parsed.first) audio = true else video = true
            tracks.add(parsed.second)
        }
        if (!audio || !video) return null
        val client = PlaybackSource.VISIONOS.sabrClient
        return SabrStreamInfo(
            videoId, seconds * 1_000_000L, endpoint, config,
            client[0] ?: return null, client[1] ?: return null, client[2], client[3], tracks
        )
    }

    private fun readTrack(f: JSONObject): Pair<Boolean, SabrStreamInfo.Track>? {
        if (f.optString("type").contains("OTF")) return null
        val mime = f.optString("mimeType")
        val container = mime.substringBefore(';').trim()
        if (container != MimeTypes.AUDIO_MP4 && container != MimeTypes.VIDEO_MP4 &&
            container != MimeTypes.AUDIO_WEBM && container != MimeTypes.VIDEO_WEBM
        ) return null
        val codecs = CODECS.find(mime)?.groupValues?.get(1) ?: return null
        val isAudio = container.startsWith("audio/")
        val sampleMime = (if (isAudio) MimeTypes.getAudioMediaMimeType(codecs) else MimeTypes.getVideoMediaMimeType(codecs)) ?: return null
        val itag = f.optInt("itag")
        val modified = f.optString("lastModified").toLongOrNull() ?: return null
        if (itag <= 0 || modified <= 0) return null
        val audioTrackId = f.optJSONObject("audioTrack")?.optString("id")?.ifBlank { null }
        val language = audioTrackId?.substringBefore('.')
        val builder = Format.Builder()
            .setId(itag.toString())
            .setContainerMimeType(container)
            .setSampleMimeType(sampleMime)
            .setCodecs(codecs)
            .setAverageBitrate(f.optInt("bitrate", Format.NO_VALUE))
            .setLanguage(language)
            .setLabel(language)
        if (isAudio) {
            builder.setSampleRate(f.optString("audioSampleRate").toIntOrNull() ?: Format.NO_VALUE)
        } else {
            builder.setWidth(f.optInt("width", Format.NO_VALUE))
                .setHeight(f.optInt("height", Format.NO_VALUE))
                .setFrameRate(f.optInt("fps", Format.NO_VALUE).toFloat())
        }
        val built = SabrStreamInfo.Track(builder.build(), modified, f.optString("xtags").ifBlank { null }, audioTrackId, f.optBoolean("isDrc"))
        return isAudio to built
    }
}
