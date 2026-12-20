package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.os.SystemClock
import android.text.Html
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

class CaptionTrack(
    val languageCode: String,
    val name: String,
    val baseUrl: String,
    val auto: Boolean,
    val source: String? = null
) {
    val key: String get() = if (auto) "$languageCode|asr" else languageCode

    val label: String get() = if (auto && !name.contains("tự", ignoreCase = true) && !name.contains("auto", ignoreCase = true)) "$name (tự động tạo)" else name
}

class CaptionCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val marks: List<CaptionMark> = emptyList()
)

class CaptionMark(val offsetMs: Long, val charIndex: Int)

object ShortsCaptions {
    private val cache = ConcurrentHashMap<String, List<CaptionCue>>()
    private val FMT = Regex("&fmt=[^&]*")
    private val XML_TEXT = Regex("<text start=\"([\\d.]+)\"(?: dur=\"([\\d.]+)\")?[^>]*>(.*?)</text>", RegexOption.DOT_MATCHES_ALL)

    fun pick(tracks: List<CaptionTrack>, key: String?): CaptionTrack? {
        if (key == null) return null
        val lang = key.substringBefore('|')
        return tracks.firstOrNull { it.key == key }
            ?: tracks.firstOrNull { it.languageCode == lang && !it.auto }
            ?: tracks.firstOrNull { it.languageCode == lang }
    }

    fun defaultTrack(tracks: List<CaptionTrack>): CaptionTrack? = tracks.firstOrNull { !it.auto } ?: tracks.firstOrNull()

    suspend fun load(track: CaptionTrack): List<CaptionCue> = fetch(track)

    private const val CAPTION_UA =
        "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36"

    private val ipv4First = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4First)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private class Reply(val code: Int, val body: String, val retryAfter: String?, val protocol: String)

    private suspend fun httpGet(url: String, timeoutMs: Int): Reply = suspendCancellableCoroutine { cont ->
        val call = try {
            client.newBuilder().readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS).build()
                .newCall(Request.Builder().url(url).header("User-Agent", CAPTION_UA).build())
        } catch (e: IllegalArgumentException) {
            cont.resumeWithException(IOException(tr(TextKey.InvalidSubtitleLink)))
            return@suspendCancellableCoroutine
        }
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use { Reply(it.code, it.body?.string().orEmpty(), it.header("Retry-After"), it.protocol.toString()) }
                    if (cont.isActive) cont.resume(result)
                } catch (e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }
            }
        })
    }

    private val gate = Mutex()

    @Volatile
    private var blockedUntil = 0L
    private const val COOLDOWN_MS = 20_000L
    private const val RETRY_DELAY_MS = 2_000L

    private suspend fun fetch(track: CaptionTrack): List<CaptionCue> {
        val url = if (track.baseUrl.startsWith("/")) "https://www.youtube.com${track.baseUrl}" else track.baseUrl
        cache[url]?.let { return it }
        return gate.withLock {
            cache[url]?.let { return@withLock it }
            val base = url.replace(FMT, "")
            val timeout = 10_000
            val tag = track.source?.let { tr(TextKey.Source0, it) } ?: tr(TextKey.SourceUnknown)
            var why = tr(TextKey.NoDataAvailable)
            for (fmt in listOf("json3", "vtt", null)) {
                var res: Reply? = null
                for (attempt in 0..1) {
                    val wait = blockedUntil - SystemClock.elapsedRealtime()
                    if (wait > 0) throw IOException(tr(TextKey.UnableToLoadSubtitlesHttp4290, tag, wait / 1000 + 1))
                    res = try {
                        httpGet(if (fmt == null) base else "$base&fmt=$fmt", timeout)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        why = e.javaClass.simpleName
                        null
                    }
                    if (res?.code != 429) break
                    if (attempt == 0) {
                        delay(RETRY_DELAY_MS)
                    } else {
                        blockedUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS
                        val extra = listOfNotNull(res.protocol, res.retryAfter?.let { "Retry-After $it" }).joinToString(" · ")
                        throw IOException(tr(TextKey.UnableToLoadSubtitlesHttp42902, tag, extra))
                    }
                }
                if (res == null) continue
                if (res.code !in 200..299) {
                    why = "HTTP ${res.code}"
                    continue
                }
                if (res.body.isBlank()) {
                    why = tr(TextKey.YoutubePaysEmpty)
                    continue
                }
                val cues = when (fmt) {
                    "json3" -> parseJson3(res.body)
                    "vtt" -> parseVtt(res.body)
                    else -> parseXml(res.body)
                }
                if (cues.isNotEmpty()) {
                    cache[url] = cues
                    return@withLock cues
                }
                why = tr(TextKey.CanTReadTheContent)
            }
            throw IOException(tr(TextKey.UnableToLoadSubtitles01, why, tag))
        }
    }

    fun textAt(cues: List<CaptionCue>, positionMs: Long): String? {
        var found: CaptionCue? = null
        for (cue in cues) {
            if (cue.startMs > positionMs) break
            if (positionMs < cue.endMs) found = cue
        }
        return found?.text
    }

    private fun parseJson3(body: String): List<CaptionCue> {
        val events = try {
            JSONObject(body).optJSONArray("events")
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        val out = ArrayList<CaptionCue>()
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val segs = event.optJSONArray("segs") ?: continue
            val marks = ArrayList<CaptionMark>()
            val raw = buildString {
                for (j in 0 until segs.length()) {
                    val seg = segs.optJSONObject(j) ?: continue
                    val offset = seg.optLong("tOffsetMs", -1L)
                    val words = seg.optString("utf8")
                    if (offset > 0 && words.isNotBlank()) marks.add(CaptionMark(offset, length))
                    append(words)
                }
            }.replace('\n', ' ')
            val text = raw.trim()
            if (text.isEmpty()) continue
            val trimmed = raw.indexOfFirst { !it.isWhitespace() }
            val start = event.optLong("tStartMs")
            val duration = event.optLong("dDurationMs")
            out.add(CaptionCue(start, start + duration.coerceAtLeast(1L), text,
                marks.map { CaptionMark(it.offsetMs, (it.charIndex - trimmed).coerceIn(0, text.length)) }))
        }
        return out.sortedBy { it.startMs }
    }

    private val VTT_TIME = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{3})")
    private val VTT_TAG = Regex("<[^>]*>")

    private fun parseVtt(body: String): List<CaptionCue> {
        val out = ArrayList<CaptionCue>()
        for (block in body.replace("\r\n", "\n").split("\n\n")) {
            val lines = block.lines()
            val at = lines.indexOfFirst { it.contains("-->") }
            if (at < 0) continue
            val times = VTT_TIME.findAll(lines[at]).toList()
            if (times.size < 2) continue
            fun ms(m: MatchResult) = ((m.groupValues[1].toLongOrNull() ?: 0L) * 3600 + m.groupValues[2].toLong() * 60 + m.groupValues[3].toLong()) * 1000 +
                m.groupValues[4].toLong()
            var text = lines.drop(at + 1).joinToString(" ") { VTT_TAG.replace(it, "") }
            repeat(2) { text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString() }
            text = text.replace('\n', ' ').trim()
            if (text.isNotEmpty()) out.add(CaptionCue(ms(times[0]), ms(times[1]).coerceAtLeast(ms(times[0]) + 1L), text))
        }
        return out.sortedBy { it.startMs }
    }

    private fun parseXml(body: String): List<CaptionCue> {
        val out = ArrayList<CaptionCue>()
        for (m in XML_TEXT.findAll(body)) {
            val start = ((m.groupValues[1].toDoubleOrNull() ?: continue) * 1000).toLong()
            val duration = ((m.groupValues[2].toDoubleOrNull() ?: 2.0) * 1000).toLong()
            var text = m.groupValues[3]
            repeat(2) { text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString() }
            text = text.replace('\n', ' ').trim()
            if (text.isNotEmpty()) out.add(CaptionCue(start, start + duration.coerceAtLeast(1L), text))
        }
        return out.sortedBy { it.startMs }
    }
}
