package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.json.JSONArray
import com.newtube.sabr.SabrStreamInfo
import org.json.JSONObject

data class ShortMeta(
    val author: String?,
    val channelId: String?,
    val views: String?,
    val title: String? = null,
    val description: String? = null,
    val viewCount: Long? = null,
    val publishDate: String? = null,
    val captionTracks: List<CaptionTrack> = emptyList(),
    val loudnessDb: Float? = null,
    val liveStart: String? = null
)

class UpcomingEvent(
    val startMs: Long?,
    val text: String?,
    val addParams: String? = null,
    val removeParams: String? = null,
    val reminderOn: Boolean = false
)

class ShortInfo(
    val channelId: String?,
    val author: String?,
    val avatar: String?,
    val subscribed: Boolean?,
    val subscribeParams: String?,
    val notifyStates: List<NotifyState>,
    val notifyCurrent: Int?,
    val title: String? = null,
    val likes: String? = null,
    val comments: String? = null,
    val liked: Boolean? = null,
    val upcoming: UpcomingEvent? = null
) {
    fun toChannel(): SearchResult.Channel? {
        val id = channelId ?: return null
        return SearchResult.Channel(
            id = id, title = author ?: id, handle = null, info = null, avatar = avatar,
            subscribed = subscribed, subscribeParams = subscribeParams,
            notifyStates = notifyStates, notifyCurrent = notifyCurrent
        )
    }
}

class ShortDescription(
    val description: String?,
    val factoids: List<Pair<String, String>>,
    val viewsText: String?,
    val publishText: String?,
    val isoDate: String?
) {
    val likesText: String?
        get() = (factoids.firstOrNull { it.second.contains("thích", ignoreCase = true) || it.second.contains("like", ignoreCase = true) }
            ?: factoids.takeIf { it.size >= 3 }?.first())?.first
}

class MediaStream(
    val url: String,
    val mime: String,
    val codecs: String,
    val bitrate: Int,
    val width: Int,
    val height: Int,
    val fps: Int,
    val size: Long,
    val initRange: String?,
    val indexRange: String?,
    val itag: Int,
    val sampleRate: String?,
    val lang: String? = null,
    val acont: String? = null,
    val trackName: String? = null,
    val defaultTrack: Boolean = false,
    val drc: Boolean = false
) {
    val isVideo get() = mime.startsWith("video/")

    val variantKey get() = "${lang.orEmpty()}|${acont.orEmpty()}"

    private val isOriginal get() = acont == "original" || (acont == null && defaultTrack)

    internal val originalRank get() = if (isOriginal) 0 else 1
    val shortSide get() = minOf(width, height)

    val dashable get() = initRange != null && indexRange != null && indexRange != "0-0"
}

class PlayPlan(
    val videoId: String,
    val source: String,
    val videos: List<MediaStream>,
    val audio: MediaStream?,
    val muxed: MediaStream?,
    val durationSec: Int,
    val audios: List<MediaStream> = emptyList(),
    val durationMs: Long = durationSec * 1000L,
    val createdAt: Long = System.currentTimeMillis(),
    val quality: PlayQuality = PlayQuality(),
    val hlsUrl: String? = null,
    val vodHls: Boolean = false,
    val sabr: SabrStreamInfo? = null
) {
    fun withSabr(info: SabrStreamInfo) = PlayPlan(
        videoId, source, videos, audio, muxed, durationSec, audios, durationMs, createdAt, quality, hlsUrl, vodHls, info
    )
}

class AudioChoice(val key: String, val label: String, val index: Int)

object ShortsPlayback {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflight = HashMap<String, Deferred<PlayPlan>>()
    private val resolved = ConcurrentHashMap<String, PlayPlan>()
    private val metas = ConcurrentHashMap<String, ShortMeta>()
    private val infoJobs = HashMap<String, Deferred<ShortInfo>>()
    private val infoStale = ConcurrentHashMap.newKeySet<String>()
    private val infoAt = ConcurrentHashMap<String, Long>()
    private const val INFO_TTL_MS = 60_000L
    private val descStale = ConcurrentHashMap.newKeySet<String>()
    private val commentJobs = HashMap<String, Deferred<String?>>()
    private val descJobs = HashMap<String, Deferred<ShortDescription?>>()
    private val descDone = ConcurrentHashMap<String, ShortDescription>()

    private const val PLAN_TTL_MS = 3L * 60 * 60 * 1000
    private const val MAX_SHORT_SIDE = 720
    private const val MAX_VIDEO_REPS = 4
    private const val MAX_HIGH_REPS = 6
    private const val MAX_SAVER_REPS = 2
    private const val NORMAL_AUDIO_MAX_BITRATE = 140_000
    private val CODEC_FAMILIES = listOf("avc1", "vp9", "av01")

    fun meta(videoId: String): ShortMeta? = metas[videoId]

    suspend fun transcriptTrack(context: Context, account: Account?, videoId: String, refresh: Boolean): CaptionTrack? {
        fun pick(tracks: List<CaptionTrack>): CaptionTrack? = Transcript.pick(tracks)
        if (!refresh) {
            val pending = synchronized(inflight) { inflight[videoId] }
            try { pending?.await() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            val plan = resolved[videoId]
            if (plan != null && System.currentTimeMillis() - plan.createdAt < PLAN_TTL_MS) {
                pick(metas[videoId]?.captionTracks.orEmpty())?.let { return it }
            }
        }
        var answered = false
        val refusals = PlaybackRefusals()
        val fallback = PlaybackSource.walk(context, account, videoId, refusals = refusals, probeOnly = true) { answer ->
            answered = true
            pick(captionTracks(answer.json, answer.source.name))
        }
        if (!answered) throw refusals.failure(tr(TextKey.GetTheTranscript))
        return fallback
    }

    fun qualities(videoId: String): List<Int> =
        resolved[videoId]?.videos?.map { it.shortSide }?.distinct()?.sortedDescending().orEmpty()

    fun audioChoices(videoId: String): List<AudioChoice> {
        val plan = resolved[videoId] ?: return emptyList()
        if (plan.videos.isEmpty()) return emptyList()
        return plan.audios.mapIndexed { i, a -> AudioChoice(a.variantKey, audioLabel(a), i) }
    }

    private val VI get() = LanguagePrefs.locale

    fun audioLabel(a: MediaStream): String {
        val tag = a.lang?.replace('_', '-')?.replace('\u2010', '-')?.replace('\u2011', '-')
        val named = tag?.let { Locale.forLanguageTag(it).getDisplayName(VI) }
            ?.takeIf { it.isNotBlank() && !it.equals(tag, ignoreCase = true) }
            ?.replaceFirstChar { it.uppercase(VI) }
        val name = named ?: tag ?: a.trackName ?: tr(TextKey.Default)
        val role = when (a.acont) {
            "original" -> tr(TextKey.Original)
            "dubbed" -> tr(TextKey.Voiceover)
            "dubbed-auto" -> tr(TextKey.AutomaticDubbing)
            "descriptive" -> tr(TextKey.AudioDescription)
            "secondary" -> tr(TextKey.Extra)
            else -> null
        } ?: return name
        return if (name.endsWith(")")) name.dropLast(1) + ", $role)" else "$name ($role)"
    }

    fun plan(
        context: Context,
        account: Account?,
        video: VideoItem,
        exclude: Set<String> = emptySet(),
        quality: PlayQuality = PlayQuality()
    ): Deferred<PlayPlan> {
        val app = context.applicationContext
        synchronized(inflight) {
            val have = resolved[video.id]
            if (have != null && System.currentTimeMillis() - have.createdAt < PLAN_TTL_MS && have.source !in exclude && have.quality == quality) {
                return scope.async { have }
            }
            if (have != null) resolved.remove(video.id)
            inflight[video.id]?.let { return it }
            val job = scope.async {
                try {
                    resolve(app, account, video, exclude, quality).also { resolved[video.id] = it }
                } finally {
                    synchronized(inflight) { inflight.remove(video.id) }
                }
            }
            inflight[video.id] = job
            return job
        }
    }

    fun forgetAll() {
        synchronized(inflight) { resolved.clear() }
    }

    fun forget(videoId: String) {
        synchronized(inflight) { resolved.remove(videoId) }
    }

    fun warm(context: Context, account: Account?, video: VideoItem, bytes: Boolean) {
        val app = context.applicationContext
        scope.async {
            try {
                val plan = plan(app, account, video).await()
                if (bytes) ShortsMedia.prefetch(app, plan)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        if (bytes) {
            info(app, account, video)
            description(video.id)
            commentCount(video.id)
        }
    }

    private suspend fun resolve(context: Context, account: Account?, video: VideoItem, exclude: Set<String>, quality: PlayQuality): PlayPlan {
        val refusals = PlaybackRefusals()
        var hlsFallback: PlayPlan? = null
        var hlsFallbackJson: Triple<JSONObject, JSONObject?, String>? = null
        return PlaybackSource.walk(context, account, video.id, exclude, refusals, allowLive = true) { answer ->
            val details = answer.json.optJSONObject("videoDetails")
            if (details?.optBoolean("isLive") == true) {
                val hls = answer.streamingData.optString("hlsManifestUrl").ifBlank { null }
                if (hls == null) {
                    refusals.add(answer.source, tr(TextKey.TheLiveStreamDoesNotHaveAn))
                    return@walk null
                }
                rememberMeta(video.id, answer.json, details, answer.source.name)
                return@walk PlayPlan(
                    video.id, answer.source.name, emptyList(), null, null, 0, emptyList(), 0L,
                    quality = quality, hlsUrl = hls
                )
            }
            val plan = buildPlan(video.id, answer.source.name, answer.streamingData, details, quality)
            val sabr = if (SabrPrefs.enabled) SabrAdapter.adapt(answer) else null
            if (sabr != null) {
                rememberMeta(video.id, answer.json, details, answer.source.name)
                return@walk (plan ?: PlayPlan(
                    video.id, answer.source.name, emptyList(), null, null, ((sabr.durationUs + 999_999L) / 1_000_000L).toInt(), emptyList(),
                    sabr.durationUs / 1000L, quality = quality
                )).withSabr(sabr)
            }
            if (plan == null) {
                refusals.add(answer.source, answer.missingReason(tr(TextKey.ThereIsNoLiveStream)))
                val hls = answer.streamingData.optString("hlsManifestUrl").ifBlank { null }
                if (hls != null && hlsFallback == null) {
                    val seconds = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L
                    hlsFallback = PlayPlan(
                        video.id, answer.source.name, emptyList(), null, null, seconds.toInt(), emptyList(), seconds * 1000L,
                        quality = quality, hlsUrl = hls, vodHls = true
                    )
                    hlsFallbackJson = Triple(answer.json, details, answer.source.name)
                }
            } else {
                rememberMeta(video.id, answer.json, details, answer.source.name)
            }
            plan
        } ?: hlsFallback?.also { plan ->
            hlsFallbackJson?.let { (json, details, source) -> rememberMeta(video.id, json, details, source) }
        } ?: throw refusals.failure(tr(TextKey.Broadcast))
    }

    private fun rememberMeta(videoId: String, json: JSONObject, details: JSONObject?, source: String) {
        if (details == null) return
        val views = details.optString("viewCount").toLongOrNull()
        val captions = captionTracks(json, source).ifEmpty { metas[videoId]?.captionTracks.orEmpty() }
        val micro = json.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")
        metas[videoId] = ShortMeta(
            author = details.optString("author").ifBlank { null },
            channelId = details.optString("channelId").ifBlank { null },
            views = views?.let { tr(TextKey.Text0Views, java.text.NumberFormat.getIntegerInstance(LanguagePrefs.locale).format(it)) },
            title = details.optString("title").ifBlank { null },
            description = details.optString("shortDescription").ifBlank { null },
            viewCount = views,
            publishDate = micro?.let { it.optString("publishDate").ifBlank { it.optString("uploadDate") } }?.ifBlank { null },
            captionTracks = captions,
            loudnessDb = loudnessDb(json) ?: metas[videoId]?.loudnessDb,
            liveStart = micro?.optJSONObject("liveBroadcastDetails")?.optString("startTimestamp")?.ifBlank { null } ?: metas[videoId]?.liveStart
        )
    }

    private fun loudnessDb(json: JSONObject): Float? {
        val audio = json.optJSONObject("playerConfig")?.optJSONObject("audioConfig") ?: return null
        if (audio.has("loudnessDb")) return audio.optDouble("loudnessDb").takeIf { !it.isNaN() }?.toFloat()
        if (audio.has("perceptualLoudnessDb") && audio.has("loudnessTargetLkfs")) {
            return (audio.optDouble("perceptualLoudnessDb") - audio.optDouble("loudnessTargetLkfs")).takeIf { !it.isNaN() }?.toFloat()
        }
        return null
    }

    private fun captionList(json: JSONObject): JSONObject? =
        json.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")

    private fun captionTracks(json: JSONObject, source: String): List<CaptionTrack> {
        val tracks = captionList(json)?.optJSONArray("captionTracks") ?: return emptyList()
        return (0 until tracks.length()).mapNotNull { i ->
            val t = tracks.optJSONObject(i) ?: return@mapNotNull null
            val url = t.optString("baseUrl").ifBlank { return@mapNotNull null }
            val lang = t.optString("languageCode").ifBlank { return@mapNotNull null }
            CaptionTrack(lang, ytText(t.opt("name")) ?: lang, url, t.optString("kind") == "asr", source = source)
        }
    }

    private fun bestPerSize(streams: List<MediaStream>): List<MediaStream> =
        streams.groupBy { it.shortSide }
            .map { (_, sameSize) -> sameSize.maxByOrNull { it.bitrate }!! }
            .sortedBy { it.shortSide }

    private fun pickVideos(adaptive: List<MediaStream>, mode: VideoQualityMode): List<MediaStream> {
        val candidates = adaptive.filter { it.isVideo && it.dashable }
        if (mode == VideoQualityMode.HIGH) {
            val families = CODEC_FAMILIES.map { codec -> candidates.filter { it.codecs.startsWith(codec) && StreamSupport.canDecode(it) } }
                .filter { it.isNotEmpty() }
            val best = families.maxByOrNull { family -> family.maxOf { it.shortSide } }
            if (best != null) return bestPerSize(best).takeLast(MAX_HIGH_REPS)
        }
        val family = CODEC_FAMILIES.firstNotNullOfOrNull { codec ->
            candidates.filter { it.codecs.startsWith(codec) && it.shortSide <= MAX_SHORT_SIDE }.takeIf { it.isNotEmpty() }
        }.orEmpty()
        val reps = bestPerSize(family)
        return if (mode == VideoQualityMode.SAVER) reps.take(MAX_SAVER_REPS) else reps.takeLast(MAX_VIDEO_REPS)
    }

    private fun pickAudio(group: List<MediaStream>, mode: AudioQualityMode): MediaStream {
        val pool = group.filter { !it.drc }.ifEmpty { group }
        if (mode == AudioQualityMode.HIGH) return pool.maxByOrNull { it.bitrate }!!
        return pool.filter { it.bitrate <= NORMAL_AUDIO_MAX_BITRATE }.maxByOrNull { it.bitrate } ?: pool.minByOrNull { it.bitrate }!!
    }

    private fun buildPlan(videoId: String, source: String, data: JSONObject, details: JSONObject?, quality: PlayQuality): PlayPlan? {
        val adaptive = streams(data.optJSONArray("adaptiveFormats"))
        val videos = pickVideos(adaptive, quality.video)
        val audioPool = adaptive.filter { !it.isVideo && it.dashable }
        val audioPicked = if (quality.audio == AudioQualityMode.HIGH) audioPool else audioPool.filter { it.mime == "audio/mp4" }.ifEmpty { audioPool }
        val audios = audioPicked.groupBy { it.variantKey }
            .map { (_, group) -> pickAudio(group, quality.audio) }
            .sortedWith(compareBy<MediaStream> { LanguagePrefs.audioRank(it.lang) }.thenBy { it.originalRank }.thenBy { audioLabel(it) })
        val audio = audios.firstOrNull()

        val muxed = streams(data.optJSONArray("formats"))
            .filter { it.mime == "video/mp4" }
            .maxByOrNull { it.height }

        val dash = videos.isNotEmpty() && audio != null
        if (!dash && muxed == null) return null
        val streamIds = (if (dash) videos + listOfNotNull(audio) else listOfNotNull(muxed)).map { it.itag }
        val approxMs = streamIds.mapNotNull { approxMillis(data, it) }.maxOrNull()
        val lengthMs = details?.optString("lengthSeconds")?.toLongOrNull()?.times(1000L)
        val durationMs = listOfNotNull(lengthMs, approxMs).maxOrNull() ?: 60_000L
        val durationSec = ((durationMs + 999L) / 1000L).toInt()
        return PlayPlan(
            videoId, source, if (dash) videos else emptyList(), if (dash) audio else null, muxed, durationSec,
            if (dash) audios else emptyList(), durationMs, quality = quality
        )
    }

    private fun approxMillis(data: JSONObject, itag: Int): Long? {
        for (key in arrayOf("adaptiveFormats", "formats")) {
            val formats = data.optJSONArray(key) ?: continue
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                if (f.optInt("itag") == itag) return f.optString("approxDurationMs").toLongOrNull()
            }
        }
        return null
    }

    private fun streams(formats: JSONArray?): List<MediaStream> = StreamFormat.read(formats).map { format ->
        val f = format.fields
        val uri = format.uri
        val type = f.optString("mimeType")
        val mime = type.substringBefore(';').trim()
        val codecs = type.substringAfter("codecs=\"", "").substringBefore('"')
        val tags = uri.getQueryParameter("xtags")?.split(':')?.mapNotNull { part ->
            part.indexOf('=').takeIf { it > 0 }?.let { part.substring(0, it) to part.substring(it + 1) }
        }?.toMap().orEmpty()
        val track = f.optJSONObject("audioTrack")
        val trackDefault = track?.optBoolean("audioIsDefault") == true
        val lang = tags["lang"] ?: track?.optString("id")?.substringBefore('.')?.ifBlank { null }
        val acont = tags["acont"] ?: when {
            track?.optBoolean("isAutoDubbed") == true -> "dubbed-auto"
            trackDefault -> "original"
            else -> null
        }
        MediaStream(
            url = format.url, mime = mime, codecs = codecs,
            bitrate = f.optInt("bitrate"), width = f.optInt("width"), height = f.optInt("height"), fps = f.optInt("fps", 30),
            size = format.size ?: 0L,
            initRange = format.initRange, indexRange = format.indexRange,
            itag = f.optInt("itag"), sampleRate = f.optString("audioSampleRate").ifBlank { null },
            lang = lang, acont = acont, trackName = track?.optString("displayName")?.ifBlank { null },
            defaultTrack = trackDefault || acont == "original", drc = f.optBoolean("isDrc")
        )
    }

    fun info(context: Context, account: Account?, video: VideoItem): Deferred<ShortInfo> {
        val app = context.applicationContext
        val key = "${account?.id}|${video.id}"
        synchronized(infoJobs) {
            if (infoStale.remove(key)) infoJobs.remove(key)
            if (System.currentTimeMillis() - (infoAt[key] ?: 0L) > INFO_TTL_MS) infoJobs.remove(key)
            infoJobs[key]?.let { if (!it.isCancelled) return it }
            val job = scope.async {
                val fromNext = try {
                    parseInfo(InnerTube.callAny("next", JSONObject().put("videoId", video.id), account))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val result = if (fromNext?.channelId != null) {
                    fromNext
                } else {
                    val meta = metas[video.id] ?: try {
                        plan(app, account, video).await()
                        metas[video.id]
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    ShortInfo(
                        channelId = meta?.channelId ?: video.channelId, author = meta?.author ?: video.channel, avatar = video.avatar,
                        subscribed = null, subscribeParams = null, notifyStates = emptyList(), notifyCurrent = null
                    )
                }
                if (fromNext?.channelId == null) infoStale.add(key)
                result
            }
            infoJobs[key] = job
            infoAt[key] = System.currentTimeMillis()
            if (infoJobs.size > 80) infoJobs.keys.firstOrNull { it != key }?.let { infoJobs.remove(it) }
            return job
        }
    }

    fun commentCount(videoId: String): Deferred<String?> {
        synchronized(commentJobs) {
            commentJobs[videoId]?.let { if (!it.isCancelled) return it }
            val job = scope.async {
                val clean = try {
                    CommentsRepository.first(videoId).total
                        ?.replace(Regex("\\s*(bình luận|comments?)", RegexOption.IGNORE_CASE), "")?.trim()
                        ?.takeIf { c -> c.any(Char::isDigit) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (clean == null) synchronized(commentJobs) { commentJobs.remove(videoId) }
                clean
            }
            commentJobs[videoId] = job
            if (commentJobs.size > 80) commentJobs.keys.firstOrNull { it != videoId }?.let { commentJobs.remove(it) }
            return job
        }
    }

    fun invalidate(videoId: String) {
        synchronized(infoJobs) { infoJobs.keys.removeAll { it.endsWith("|$videoId") } }
        synchronized(descJobs) { descJobs.remove(videoId) }
        descDone.remove(videoId)
    }

    fun cachedDescription(videoId: String): ShortDescription? = descDone[videoId]

    fun description(videoId: String): Deferred<ShortDescription?> {
        synchronized(descJobs) {
            if (descStale.remove(videoId)) descJobs.remove(videoId)
            descJobs[videoId]?.let { if (!it.isCancelled) return it }
            val job = scope.async {
                val parsed = try {
                    parseDescription(InnerTube.call("next", JSONObject().put("videoId", videoId), null))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (parsed == null || parsed.factoids.isEmpty()) descStale.add(videoId) else descDone[videoId] = parsed
                parsed
            }
            descJobs[videoId] = job
            if (descJobs.size > 60) descJobs.keys.firstOrNull { it != videoId }?.let { descJobs.remove(it); descDone.remove(it) }
            return job
        }
    }

    private fun parseDescription(root: JSONObject): ShortDescription {
        val header = findKey(root, "videoDescriptionHeaderRenderer")
        val facts = header?.let { findAllKeys(it, "factoidRenderer") }.orEmpty().mapNotNull { f ->
            val value = ytText(f.opt("value"))?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            value to (ytText(f.opt("label")) ?: "")
        }
        val body = ytTextFullLinks(findKey(root, "expandableVideoDescriptionBodyRenderer")?.opt("descriptionBodyText"))?.ifBlank { null }
            ?: ytTextFullLinks(findKey(root, "attributedDescription"))?.ifBlank { null }
        val publish = header?.let { ytText(it.opt("publishDate")) }?.ifBlank { null }
            ?: ytText(findKey(root, "videoPrimaryInfoRenderer")?.opt("dateText"))?.ifBlank { null }
        val iso = findKey(root, "microformatDataRenderer")?.let { m ->
            m.optString("uploadDate").ifBlank { m.optString("publishDate") }
        }?.ifBlank { null }
        return ShortDescription(
            description = body,
            factoids = facts,
            viewsText = header?.let { ytText(it.opt("views")) }?.ifBlank { null },
            publishText = publish,
            isoDate = iso
        )
    }

    private fun parseInfo(root: JSONObject): ShortInfo? {
        val owner = findKey(root, "videoOwnerRenderer")
        val ownerId = owner?.dig("navigationEndpoint", "browseEndpoint", "browseId") as? String
        val buttons = findAllKeys(root, "subscribeButtonRenderer")
        val button = buttons.firstOrNull { ownerId != null && it.optString("channelId") == ownerId }
            ?: buttons.firstOrNull { it.optString("channelId").isNotBlank() }
        val channelId = ownerId?.takeIf { it.startsWith("UC") } ?: button?.optString("channelId")?.ifBlank { null } ?: return null
        val subscribed = if (button != null && button.has("subscribed")) button.optBoolean("subscribed") else null
        return ShortInfo(
            channelId = channelId,
            author = owner?.let { ytText(it.opt("title")) },
            avatar = owner?.dig("thumbnail", "thumbnails", 0, "url") as? String,
            subscribed = subscribed,
            subscribeParams = findKey(button, "subscribeEndpoint")?.optString("params")?.ifBlank { null },
            notifyStates = VideoRepository.notifyStates(button),
            notifyCurrent = VideoRepository.notifyCurrent(button),
            title = ytText(findKey(root, "videoPrimaryInfoRenderer")?.opt("title"))?.ifBlank { null },
            likes = likeLabel(root),
            liked = likeStatus(root),
            upcoming = upcomingOf(root),
            comments = ytText(findKey(root, "commentsEntryPointHeaderRenderer")?.opt("commentCount"))?.takeIf { c -> c.any(Char::isDigit) }
        )
    }

    private fun likeStatus(root: JSONObject): Boolean? {
        fun status(s: String?): Boolean? = s?.takeIf { it.isNotBlank() }?.let { it == "LIKE" }
        for (name in listOf("videoMetadataRenderer", "musicWatchMetadataRenderer")) {
            val meta = findKey(root, name) ?: continue
            status(meta.optString("likeStatus"))?.let { return it }
            status(meta.dig("likeButton", "likeButtonRenderer", "likeStatus") as? String)?.let { return it }
        }
        val controls = findKey(root, "transportControlsRenderer")
        if (controls != null) {
            val direct = controls.dig("likeButton", "toggleButtonRenderer")
            if (direct is JSONObject && direct.has("isToggled")) return direct.optBoolean("isToggled")
            val buttons = controls.optJSONArray("buttons")
            for (i in 0 until (buttons?.length() ?: 0)) {
                val b = buttons!!.optJSONObject(i) ?: continue
                if (b.optString("type") != "TRANSPORT_CONTROLS_BUTTON_TYPE_LIKE_BUTTON") continue
                status(b.dig("button", "likeButtonRenderer", "likeStatus") as? String)?.let { return it }
                val t = b.dig("button", "toggleButtonRenderer")
                if (t is JSONObject && t.has("isToggled")) return t.optBoolean("isToggled")
            }
        }
        status(findKey(root, "likeButtonRenderer")?.optString("likeStatus"))?.let { return it }
        status(findKey(root, "likeStatusEntity")?.optString("likeStatus"))?.let { return it }
        val vm = findKey(root, "likeButtonViewModel")
        val toggle = vm?.let { findKey(it, "toggleButtonViewModel") }
        if (toggle != null && toggle.has("isToggled")) return toggle.optBoolean("isToggled")
        if (vm != null && vm.has("likeStatus")) return status(vm.optString("likeStatus"))
        return null
    }

    private fun upcomingOf(root: JSONObject): UpcomingEvent? {
        val event = findKey(root, "upcomingEventData")
        val slate = findKey(root, "liveStreamOfflineSlateRenderer")
        val waiting = ytText(findKey(root, "videoViewCountRenderer")?.opt("viewCount"))
            ?.let { Regex("(?i)đang chờ|waiting").containsMatchIn(it) } == true
        val flagged = root.toString().contains("\"isUpcoming\":true")
        val addParams = findKey(root, "addUpcomingEventReminderEndpoint")?.optString("params")?.ifBlank { null }
        val removeParams = findKey(root, "removeUpcomingEventReminderEndpoint")?.optString("params")?.ifBlank { null }
        val toggle = findAllKeys(root, "toggleButtonRenderer").firstOrNull { it.toString().contains("UpcomingEventReminderEndpoint") }
        if (event == null && slate == null && !waiting && !flagged && addParams == null) return null
        val reminderOn = if (event != null && event.has("isReminderSet")) event.optBoolean("isReminderSet") else toggle?.optBoolean("isToggled") == true
        val start = (event?.optString("startTime")?.ifBlank { null } ?: slate?.optString("scheduledStartTime")?.ifBlank { null })
            ?.toLongOrNull()?.times(1000)
            ?: Regex("\"scheduledStartTime\":\"(\\d{9,})\"").find(root.toString())?.groupValues?.get(1)?.toLongOrNull()?.times(1000)
        return UpcomingEvent(
            start, ytText(event?.opt("upcomingEventText"))?.takeUnless { it.contains("DATE_PLACEHOLDER") },
            addParams, removeParams, reminderOn
        )
    }

    suspend fun setReminder(account: Account, on: Boolean, params: String) {
        InnerTube.callAny(
            if (on) "notification/add_upcoming_event_reminder" else "notification/remove_upcoming_event_reminder",
            JSONObject().put("params", params), account
        )
    }

    private fun likeLabel(root: JSONObject): String? {
        val shown = findKey(root, "likeCountEntity")?.dig("likeCountIfIndifferent", "content") as? String
        if (shown != null && shown.any(Char::isDigit)) return shown
        val vm = findKey(root, "likeButtonViewModel")
        val button = vm?.let { findKey(it, "buttonViewModel") }
        (button?.optString("title") ?: "").takeIf { t -> t.any(Char::isDigit) }?.let { return it }
        val raw = Regex("\"likeCount\":\"?(\\d+)").find(root.toString())?.groupValues?.get(1)?.toLongOrNull()
        return raw?.let { countLabel(it) }
    }

    internal fun countLabel(n: Long): String {
        fun fmt(v: Double, unit: String): String {
            val num = if (v < 10) "%.1f".format(java.util.Locale.forLanguageTag("vi"), v).removeSuffix(",0") else v.toLong().toString()
            return "$num $unit"
        }
        return when {
            n < 1_000 -> n.toString()
            n < 1_000_000 -> fmt(n / 1e3, "N")
            n < 1_000_000_000 -> fmt(n / 1e6, "Tr")
            else -> fmt(n / 1e9, "T")
        }
    }

    suspend fun likeStatus(account: Account, videoId: String): Boolean? =
        try {
            likeStatus(InnerTube.callAny("next", JSONObject().put("videoId", videoId), account))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    suspend fun like(account: Account, videoId: String, like: Boolean) {
        val body = JSONObject().put("target", JSONObject().put("videoId", videoId))
        InnerTube.callAny(if (like) "like/like" else "like/removelike", body, account)
    }

    suspend fun dislike(account: Account, videoId: String, dislike: Boolean) {
        val body = JSONObject().put("target", JSONObject().put("videoId", videoId))
        InnerTube.callAny(if (dislike) "like/dislike" else "like/removelike", body, account)
    }
}
