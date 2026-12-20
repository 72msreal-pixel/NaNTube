package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import org.json.JSONArray
import org.json.JSONObject

private val MUSIC_ICON = Regex("\"(imageName|iconType)\":\"(MUSIC|AUDIO\")")

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String?,
    val duration: String?,
    val views: String?,
    val isShort: Boolean,
    val section: String? = null,
    val progress: Float = 0f,
    val historyFeedbackToken: String? = null,
    val historyPanel: HistoryChip? = null,
    val avatar: String? = null,
    val music: Boolean = false,
    val channelId: String? = null,
    val panelId: String? = null,
    val panelParams: String? = null,
    val published: String? = null,
    val upcoming: String? = null,
    val summary: String? = null,
    val live: Boolean = false,
    val reelParams: String? = null,
    val reelPlayerParams: String? = null,
    val artUrl: String? = null,
    val playlist: SearchResult.Playlist? = null,
    val notInterestedToken: String? = null,
    val dontRecommendToken: String? = null
) {
    val thumbnail: String
        get() = if (isShort) "https://i.ytimg.com/vi/$id/oar2.jpg" else "https://i.ytimg.com/vi/$id/mqdefault.jpg"
    val coverThumbnail: String
        get() = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
    val watchUrl: String
        get() = if (isShort) "https://www.youtube.com/shorts/$id" else "https://www.youtube.com/watch?v=$id"

    val isPlayable: Boolean
        get() = playlist == null && id.length == 11

    val isMusic: Boolean
        get() = music || channel?.endsWith("- Topic") == true ||
            channel?.contains("vevo", ignoreCase = true) == true

    val hqThumbnail: String
        get() = "https://i.ytimg.com/vi/$id/hq720.jpg"
}

private val FULL_COUNT = Regex("\\d{1,3}(?:[.,\\s\\u00a0\\u202f]\\d{3})+|\\d{4,}")

fun compactViews(text: String?): String? {
    if (text == null) return null
    val match = FULL_COUNT.find(text) ?: return text
    val count = match.value.filter(Char::isDigit).toLongOrNull() ?: return text
    val format = android.icu.text.CompactDecimalFormat.getInstance(
        java.util.Locale.forLanguageTag(LanguagePrefs.hl),
        android.icu.text.CompactDecimalFormat.CompactStyle.SHORT
    )
    return text.replaceRange(match.range, format.format(count))
}

private val PUBLISHED_RE = Regex(
    "\\d+\\s*(giây|phút|giờ|ngày|tuần|tháng|năm|seconds?|minutes?|hours?|days?|weeks?|months?|years?)\\s*(trước|ago)",
    RegexOption.IGNORE_CASE
)
private val WATCHING_RE = Regex("đang xem|watching", RegexOption.IGNORE_CASE)

internal fun publishedIn(text: String?): String? = text?.let { PUBLISHED_RE.find(it)?.value }

internal fun relativePublished(vararg sources: String?, now: Long = System.currentTimeMillis()): String? {
    for (text in sources) {
        if (text.isNullOrBlank()) continue
        publishedIn(text)?.let { return it }
        val (time, hasClock) = parsePublished(text.trim()) ?: continue
        val diff = (now - time).coerceAtLeast(0L)
        val days = diff / 86_400_000L
        return when {
            !hasClock && days < 1 -> tr(TextKey.Today)
            diff < 60_000L -> tr(TextKey.Text0SecondsAgo, diff / 1000)
            diff < 3_600_000L -> tr(TextKey.Text0MinutesAgo, diff / 60_000L)
            diff < 86_400_000L -> tr(TextKey.Text0HoursAgo, diff / 3_600_000L)
            days < 8 -> tr(TextKey.Text0DaysAgo, days)
            days < 30 -> tr(TextKey.Text0LastWeek, days / 7)
            days < 365 -> tr(TextKey.Text0LastMonth, days / 30)
            else -> tr(TextKey.Text0YearsAgo, days / 365)
        }
    }
    return null
}

private val VI_DATE = Regex("(\\d{1,2})\\s*thg\\s*(\\d{1,2}),?\\s*(\\d{4})")

internal fun parsePublished(text: String): Pair<Long, Boolean>? {
    VI_DATE.find(text)?.let { m ->
        val cal = java.util.Calendar.getInstance()
        cal.clear()
        cal.set(m.groupValues[3].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[1].toInt())
        return cal.timeInMillis to false
    }
    if (text.length >= 19 && text[10] == 'T') {
        val attempts = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX" to 25,
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to 20,
            "yyyy-MM-dd'T'HH:mm:ss" to 19
        )
        for ((pattern, length) in attempts) {
            try {
                val fmt = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                if (pattern.endsWith("'Z'")) fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
                fmt.parse(text.take(length))?.let { return it.time to true }
            } catch (_: Exception) {
            }
        }
    }
    if (text.length >= 10 && Regex("\\d{4}-\\d{2}-\\d{2}").containsMatchIn(text.take(10))) {
        return try {
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(text.take(10))?.let { it.time to false }
        } catch (_: Exception) {
            null
        }
    }
    return null
}

internal fun isWatchingText(text: String?): Boolean = text != null && WATCHING_RE.containsMatchIn(text)

data class HistoryChip(val label: String, val token: String)

data class VideoPage(
    val items: List<VideoItem>,
    val continuation: String?,
    val chips: List<HistoryChip> = emptyList(),
    val total: String? = null
)

data class Paged<T>(val items: List<T>, val token: String?)

data class NotifyState(val stateId: Int, val title: String, val params: String)

sealed class SearchResult {
    abstract val key: String

    data class Video(val video: VideoItem) : SearchResult() {
        override val key get() = "v:" + video.id
    }

    data class Channel(
        val id: String,
        val title: String,
        val handle: String?,
        val info: String?,
        val avatar: String?,
        val subscribed: Boolean? = null,
        val subscribeParams: String? = null,
        val notifyStates: List<NotifyState> = emptyList(),
        val notifyCurrent: Int? = null
    ) : SearchResult() {
        override val key get() = "c:$id"
        val url: String get() = "https://www.youtube.com/channel/$id"
    }

    data class Playlist(
        val id: String,
        val title: String,
        val channel: String?,
        val count: String?,
        val thumbnail: String?,
        val kind: String? = null
    ) : SearchResult() {
        override val key get() = "p:$id"
        val url: String get() = "https://www.youtube.com/playlist?list=$id"
        val isShow: Boolean get() = kind == SHOW

        companion object {
            const val SHOW = "show"
        }
    }
}

class SearchFilter(
    val label: String,
    val params: String?,
    val grid: Boolean = false,
    val keep: (SearchResult) -> Boolean = { true }
)

val SEARCH_FILTERS get() = listOf(
    SearchFilter(tr(TextKey.All), null),
    SearchFilter("Shorts", "EgIQCQ%3D%3D", grid = true),
    SearchFilter(tr(TextKey.HavenTSeenItYet), null) { it !is SearchResult.Video || it.video.progress <= 0f },
    SearchFilter("Video", "EgIQAQ%3D%3D"),
    SearchFilter(tr(TextKey.RecentlyUploaded), "EgIIAw%3D%3D"),
    SearchFilter(tr(TextKey.Direct), "EgJAAQ%3D%3D"),
    SearchFilter(tr(TextKey.Channel), "EgIQAg%3D%3D"),
    SearchFilter(tr(TextKey.Playlist2), "EgIQAw%3D%3D")
)

class HomeChip(val label: String, val query: String?, val params: String? = null, val music: Boolean = false)

val HOME_CHIPS get() = listOf(
    HomeChip(tr(TextKey.All), null),
    HomeChip(tr(TextKey.Music), "nhạc mới nhất", music = true),
    HomeChip(tr(TextKey.Game), "game hay nhất"),
    HomeChip(tr(TextKey.News), "tin tức mới nhất hôm nay"),
    HomeChip(tr(TextKey.Sport), "thể thao bóng đá highlights"),
    HomeChip(tr(TextKey.Direct), tr(TextKey.Direct), params = "EgJAAQ%3D%3D")
)

object VideoRepository {
    private const val SEARCH_ANY = "EgIQAQ%3D%3D"
    private const val SEARCH_SHORT = "EgIYAQ%3D%3D"
    private const val SEARCH_SHORTS_ONLY = "EgIQCQ%3D%3D"
    private val SHORTS_TOPICS = listOf(
        "#shorts", "#shorts hài", "#shorts hay nhất", "#shorts nhạc", "#shorts game",
        "#shorts thể thao", "#shorts động vật", "#shorts nấu ăn", "#shorts công nghệ", "#shorts du lịch"
    )

    suspend fun home(account: Account?): List<VideoItem> {
        val json = InnerTube.call("browse", JSONObject().put("browseId", "FEwhat_to_watch"), account)
        val list = parse(json)
        return if (list.isNotEmpty()) list else search("thịnh hành", account)
    }

    suspend fun shorts(account: Account?): List<VideoItem> {
        val query = JSONObject().put("query", "#shorts")
        val filtered = try {
            parse(InnerTube.call("search", JSONObject(query.toString()).put("params", SEARCH_SHORT), account))
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val list = if (filtered.isNotEmpty()) filtered else parse(InnerTube.call("search", query, account))
        val onlyShort = list.filter { it.isShort }
        return if (onlyShort.isNotEmpty()) onlyShort else list
    }

    suspend fun shortsPage(account: Account?): Paged<VideoItem> {
        val reel = try {
            ShortsFeed.first(account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return reel ?: shortsSearchPage(account)
    }

    suspend fun shortsSearchPage(account: Account?, varied: Boolean = false): Paged<VideoItem> {
        val query = if (varied) SHORTS_TOPICS.random() else "#shorts"
        val page = try {
            searchPage(query, SEARCH_SHORTS_ONLY, account).let {
                val list = it.items.shortVideos()
                Paged(if (varied) list.shuffled() else list, it.token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            null
        }
        return if (page != null && page.items.isNotEmpty()) page else Paged(shorts(account), null)
    }

    suspend fun shortsMore(account: Account?, token: String): Paged<VideoItem> {
        if (ShortsFeed.owns(token)) return ShortsFeed.more(account, token)
        val page = searchMore(token, account)
        return Paged(page.items.shortVideos(), page.token)
    }

    private fun List<SearchResult>.shortVideos(): List<VideoItem> =
        filterIsInstance<SearchResult.Video>().map { it.video }.filter { it.isShort }

    suspend fun history(account: Account?): List<VideoItem> {
        if (account == null) return emptyList()
        return parse(InnerTube.call("browse", JSONObject().put("browseId", "FEhistory"), account))
    }

    suspend fun historyPage(account: Account?, query: String? = null): VideoPage = withContext(Dispatchers.Default) {
        if (account == null) return@withContext VideoPage(emptyList(), null)
        ShortDetector.account = account
        val body = JSONObject().put("browseId", "FEhistory")
        if (!query.isNullOrBlank()) body.put("query", query)
        parsePage(InnerTube.call("browse", body, account), withChips = query.isNullOrBlank(), history = true).resolved()
    }

    suspend fun continuePage(account: Account?, token: String, history: Boolean = false): VideoPage = withContext(Dispatchers.Default) {
        if (account != null) ShortDetector.account = account
        val page = parsePage(InnerTube.call("browse", JSONObject().put("continuation", token), account), withChips = false, history = history)
        (if (token in uploadsTokens) tagUploads(page, uploadsTags) else page).resolved()
    }

    suspend fun playlistPage(account: Account?, playlistId: String, guestOk: Boolean = false): VideoPage = withContext(Dispatchers.Default) {
        if (account == null && !guestOk) return@withContext VideoPage(emptyList(), null)
        if (account != null) ShortDetector.account = account
        val page = try {
            val json = InnerTube.call("browse", JSONObject().put("browseId", "VL$playlistId"), account)
            parsePage(json, withChips = false, withCount = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (e: Exception) {
            if (guestOk) null else throw e
        }
        if (page != null && page.items.isNotEmpty()) return@withContext page.resolved()
        if (guestOk) mixPage(playlistId)?.let { return@withContext it.resolved() }
        (page ?: VideoPage(emptyList(), null)).resolved()
    }

    private suspend fun mixPage(playlistId: String): VideoPage? {
        val body = JSONObject().put("playlistId", playlistId)
        val seed = when {
            playlistId.startsWith("RDAMVM") -> playlistId.removePrefix("RDAMVM")
            playlistId.startsWith("RDEM") || playlistId.startsWith("RDCLAK") || playlistId.startsWith("RDGM") -> null
            playlistId.startsWith("RD") && playlistId.length == 13 -> playlistId.substring(2)
            else -> null
        }?.takeIf { it.length == 11 }
        seed?.let { body.put("videoId", it) }
        val json = try {
            InnerTube.call("next", body, null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val out = LinkedHashMap<String, VideoItem>()
        fun take(r: JSONObject) {
            val id = r.optString("videoId")
            val title = ytText(r.opt("title")) ?: return
            if (id.length != 11 || out.containsKey(id)) return
            val channel = ytText(r.opt("shortBylineText")) ?: ytText(r.opt("longBylineText"))
            out[id] = VideoItem(id, title, channel, ytText(r.opt("lengthText")), null, false)
        }
        fun walkPanel(n: Any?) {
            when (n) {
                is JSONObject -> {
                    val wrapper = n.optJSONObject("playlistPanelVideoWrapperRenderer")
                    val direct = n.optJSONObject("playlistPanelVideoRenderer")
                    when {
                        wrapper != null -> wrapper.optJSONObject("primaryRenderer")?.optJSONObject("playlistPanelVideoRenderer")?.let(::take)
                        direct != null -> take(direct)
                        else -> { val k = n.keys(); while (k.hasNext()) walkPanel(n.opt(k.next())) }
                    }
                }
                is JSONArray -> for (i in 0 until n.length()) walkPanel(n.opt(i))
            }
        }
        walkPanel(json.opt("contents"))
        if (out.isEmpty()) return null
        return VideoPage(out.values.toList(), null, emptyList(), "${out.size} video")
    }

    private val previews = java.util.concurrent.ConcurrentHashMap<String, List<VideoItem>>()

    suspend fun playlistPreview(account: Account?, playlistId: String): List<VideoItem> {
        previews[playlistId]?.let { return it }
        return try {
            val json = InnerTube.call("browse", JSONObject().put("browseId", "VL$playlistId"), account)
            parse(json).filter { it.id.length == 11 }.take(12).map(ShortDetector::applyCached)
                .also { if (it.isNotEmpty()) previews[playlistId] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun VideoPage.resolved(): VideoPage {
        return copy(items = ShortDetector.resolve(items))
    }

    private suspend fun List<SearchResult>.resolvedResults(): List<SearchResult> {
        val videos = filterIsInstance<SearchResult.Video>().map { it.video }
        if (videos.none { ShortDetector.needsCheck(it) }) return map { r ->
            if (r is SearchResult.Video) SearchResult.Video(ShortDetector.applyCached(r.video)) else r
        }
        val fixed = ShortDetector.resolve(videos).associateBy { it.id }
        return map { r -> if (r is SearchResult.Video) SearchResult.Video(fixed[r.video.id] ?: r.video) else r }
    }

    private class ShortTags(val ids: Set<String>, val complete: Boolean)

    private const val MAX_SHORTS_TAB_PAGES = 12
    private val uploadsTokens: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    @Volatile private var uploadsTags: ShortTags? = null
    @Volatile private var tagsCache: Triple<String, Long, ShortTags?>? = null

    private suspend fun channelShortTags(account: Account?, channel: String): ShortTags? {
        tagsCache?.let { (c, at, tags) -> if (c == channel && System.currentTimeMillis() - at < 120_000L) return tags }
        val ids = LinkedHashSet<String>()
        var body = channelTabRequest(channel, CHANNEL_SHORTS_TAB)
        var pages = 0
        var complete = false
        try {
            while (true) {
                val json = InnerTube.call("browse", body, account)
                parse(json).filter { it.isShort }.forEach { ids.add(it.id) }
                pages++
                val next = findContinuation(json)
                if (next == null) { complete = true; break }
                if (pages >= MAX_SHORTS_TAB_PAGES) break
                body = JSONObject().put("continuation", next)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            complete = false
        }
        val tags = if (ids.isEmpty() && !complete) null else ShortTags(ids, complete && ids.isNotEmpty())
        tagsCache = Triple(channel, System.currentTimeMillis(), tags)
        return tags
    }

    private fun tagUploads(page: VideoPage, tags: ShortTags?): VideoPage {
        if (tags == null) return page
        val shorts = page.items.filter { it.id in tags.ids }.map { it.id }
        ShortDetector.declare(shorts, emptyList())
        page.continuation?.let { uploadsTokens.add(it) }
        return page
    }

    suspend fun uploadsPage(account: Account?): VideoPage = withContext(Dispatchers.Default) {
        val handle = account?.handle ?: return@withContext VideoPage(emptyList(), null)
        val channel = InnerTube.channelId(handle, account)?.takeIf { it.startsWith("UC") } ?: return@withContext VideoPage(emptyList(), null)
        ShortDetector.account = account
        val tags = channelShortTags(account, channel)
        uploadsTags = tags
        val json = InnerTube.call("browse", JSONObject().put("browseId", "VLUU" + channel.substring(2)), account)
        tagUploads(parsePage(json, withChips = false, withCount = true), tags).resolved()
    }

    suspend fun homePage(account: Account?): Paged<VideoItem> {
        val verdictKey = account?.id ?: "guest"
        val emptyAt = homeEmptyAt[verdictKey]
        val verdictFresh = emptyAt != null && System.currentTimeMillis() - emptyAt < HOME_VERDICT_TTL_MS
        return kotlinx.coroutines.coroutineScope {
            val topics = if (verdictFresh) async { topicHome(account) } else null
            val probe = homeProbe(account)
            if (probe.items.isNotEmpty()) {
                topics?.cancel()
                homeEmptyAt.remove(verdictKey)
                return@coroutineScope fillFirstPage(account, probe)
            }
            homeEmptyAt[verdictKey] = System.currentTimeMillis()
            topics?.await() ?: topicHome(account)
        }
    }

    private val homeEmptyAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val HOME_VERDICT_TTL_MS = 30 * 60 * 1000L

    private const val FIRST_FILL = 12
    private const val FIRST_FILL_HOPS = 3

    private suspend fun homeProbe(account: Account?): Paged<VideoItem> {
        val json = try {
            val tv: JSONObject? = if (account?.kind == LoginKind.CODE) tvHome(account) else null
            tv ?: InnerTube.call("browse", JSONObject().put("browseId", "FEwhat_to_watch"), account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            null
        }
        val items = json?.let { parse(it).filter { v -> !v.isShort } }.orEmpty()
        return Paged(items, json?.let { findContinuation(it) }?.let { "b:$it" })
    }

    private suspend fun fillFirstPage(account: Account?, first: Paged<VideoItem>): Paged<VideoItem> {
        var items = first.items
        var token = first.token
        var hops = 0
        while (items.size < FIRST_FILL && token != null && hops < FIRST_FILL_HOPS) {
            val more = try {
                homeMore(account, token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRejected) {
                throw e
            } catch (_: Exception) {
                break
            }
            val have = items.map { it.id }.toHashSet()
            items = items + more.items.filter { have.add(it.id) }
            token = more.token
            hops++
        }
        return Paged(items, token)
    }

    private val TOPIC_QUERIES get() = HOME_CHIPS.filter { it.query != null && it.params == null }
        .map { Triple(it.query!!, null as String?, it.music) }

    private suspend fun topicHome(account: Account?): Paged<VideoItem> = kotlinx.coroutines.coroutineScope {
        val main = async { chipPage(account, "thịnh hành", null, false) }
        val others = TOPIC_QUERIES.map { (q, p, music) ->
            async { try { chipPage(account, q, p, music) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        }
        val first = main.await()
        val lists = listOf(first.items) + others.mapNotNull { it.await()?.items }
        val out = LinkedHashMap<String, VideoItem>()
        var i = 0
        while (lists.any { i < it.size }) {
            lists.forEach { l -> l.getOrNull(i)?.let { out.putIfAbsent(it.id, it) } }
            i++
        }
        Paged(out.values.toList(), first.token)
    }

    private suspend fun tvHome(account: Account): JSONObject? = try {
        InnerTube.mtTvBrowse(account, JSONObject().put("browseId", "default")).takeIf { parse(it).isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AuthRejected) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun chipPage(account: Account?, query: String, params: String?, music: Boolean): Paged<VideoItem> {
        if (!music) {
            val page = searchPage(query, params, account)
            return Paged(page.items.toVideos(false), page.token?.let { "s:$it" })
        }
        // Chip Âm nhạc, lần lượt: tìm kiếm thường -> tìm qua web (kèm acc nếu cần) -> YouTube Music -> không có video.
        val direct = try {
            searchPage(query, params, account).let { page ->
                Paged(page.items.toVideos(true), page.token?.let { "sm:$it" })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (direct != null && direct.items.isNotEmpty()) return direct

        val viaWeb = musicViaWeb(query, params, account)
        if (viaWeb.isNotEmpty()) return Paged(viaWeb, null)

        val viaMusic = try {
            MusicRepository.search(query, account)
                .flatMap { it.items }
                .mapNotNull { it.asVideo()?.copy(music = true) }
                .distinctBy { it.id }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        return Paged(viaMusic, null)
    }

    // Gọi search bằng client web: acc code dùng web + bearer, acc web dùng cookie, cuối cùng thử ẩn danh.
    private suspend fun musicViaWeb(query: String, params: String?, account: Account?): List<VideoItem> {
        val body = { JSONObject().put("query", query).put("params", params ?: SEARCH_ANY) }
        val tries = ArrayList<Account?>()
        if (account != null) {
            tries.add(account)
            LiveChatRepo.webTwin(account)?.let { tries.add(it) }
        }
        tries.add(null)
        for (acc in tries) {
            try {
                val json = InnerTube.call("search", body(), acc, asWeb = true)
                val videos = parseResults(json).toVideos(true)
                if (videos.isNotEmpty()) return videos
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRejected) {
                if (acc == null) throw e
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    suspend fun homeMore(account: Account?, token: String): Paged<VideoItem> {
        val raw = token.substringAfter(':')
        if (token.startsWith("b:")) {
            val body = JSONObject().put("continuation", raw)
            val json = if (account?.kind == LoginKind.CODE) {
                try {
                    InnerTube.mtTvBrowse(account, body)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AuthRejected) {
                    throw e
                } catch (_: Exception) {
                    InnerTube.call("browse", body, account)
                }
            } else InnerTube.call("browse", body, account)
            return Paged(parse(json).filter { !it.isShort }, findContinuation(json)?.let { "b:$it" })
        }
        val music = token.startsWith("sm:")
        val page = searchMore(raw, account)
        return Paged(page.items.toVideos(music), page.token?.let { (if (music) "sm:" else "s:") + it })
    }

    suspend fun watchRelated(account: Account?, videoId: String): Paged<VideoItem> = watchRelatedWithChips(account, videoId).page

    class WatchRelated(val page: Paged<VideoItem>, val chips: List<HistoryChip>)

    suspend fun watchRelatedWithChips(account: Account?, videoId: String): WatchRelated {
        val json = InnerTube.callAny("next", JSONObject().put("videoId", videoId), account, webFirst = true)
        val items = parse(json).filter { !it.isShort && it.id != videoId }
        return WatchRelated(Paged(items, findContinuation(json)?.let { "w:$it" }), findChips(json))
    }

    internal const val CHANNEL_VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA"
    internal const val CHANNEL_SHORTS_TAB = "EgZzaG9ydHPyBgUKA5oBAA=="
    internal const val CHANNEL_PLAYLISTS_TAB = "EglwbGF5bGlzdHPyBgQKAkIA"
    internal const val CHANNEL_LIVE_TAB = "EgdzdHJlYW1z8gYECgJ6AA=="

    internal fun channelTabRequest(channelId: String, params: String): JSONObject =
        JSONObject().put("browseId", channelId).put("params", params)

    suspend fun channelVideosPage(account: Account?, channelId: String): Paged<VideoItem> {
        val json = InnerTube.call("browse", channelTabRequest(channelId, CHANNEL_VIDEOS_TAB), account)
        return Paged(parse(json).filter { !it.isShort }, findContinuation(json)?.let { "b:$it" })
    }

    suspend fun watchRelatedMore(account: Account?, token: String, videoId: String): Paged<VideoItem> {
        val json = InnerTube.callAny("next", JSONObject().put("continuation", token.removePrefix("w:")), account, webFirst = true)
        val items = parse(json).filter { !it.isShort && it.id != videoId }
        return Paged(items, findContinuation(json)?.let { "w:$it" })
    }

    private fun List<SearchResult>.toVideos(music: Boolean): List<VideoItem> =
        filterIsInstance<SearchResult.Video>()
            .map { it.video }
            .filter { !it.isShort }
            .map { if (music) it.copy(music = true) else it }

    suspend fun searchPage(query: String, params: String?, account: Account?): Paged<SearchResult> {
        val body = JSONObject().put("query", query)
        if (params != null) body.put("params", params)
        val json = searchCall(body, account)
        var results = parseResults(json)
        if (params == null && results.count { it is SearchResult.Video } < MIN_VIDEOS_FIRST_PAGE) {
            val extra = try {
                parseResults(searchCall(JSONObject().put("query", query).put("params", SEARCH_ANY), account))
                    .filterIsInstance<SearchResult.Video>()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRejected) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (extra.isNotEmpty()) {
                val have = results.map { it.key }.toHashSet()
                results = results + extra.filter { have.add(it.key) }
            }
        }
        return Paged(results.resolvedResults(), findContinuation(json))
    }

    suspend fun searchMore(token: String, account: Account?): Paged<SearchResult> {
        val json = searchCall(JSONObject().put("continuation", token), account)
        return Paged(parseResults(json).resolvedResults(), findContinuation(json))
    }

    private const val MIN_VIDEOS_FIRST_PAGE = 8

    private suspend fun searchCall(body: JSONObject, account: Account?): JSONObject {
        if (account == null) return InnerTube.call("search", body, null)
        val own = try {
            InnerTube.call("search", body, account).takeIf { account.kind == LoginKind.WEB || parseResults(it).isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return own ?: InnerTube.call("search", body, null)
    }

    suspend fun durationViaSearch(account: Account?, videoId: String): String? {
        val json = searchCall(JSONObject().put("query", videoId), account)
        return parseResults(json).filterIsInstance<SearchResult.Video>()
            .firstOrNull { it.video.id == videoId }?.video?.duration?.takeIf { it.isNotBlank() && it != "SHORTS" }
    }

    suspend fun search(query: String, account: Account?): List<VideoItem> =
        parse(InnerTube.call("search", JSONObject().put("query", query).put("params", SEARCH_ANY), account))

    suspend fun removeFromHistory(account: Account?, video: VideoItem) {
        requireNotNull(account) { tr(TextKey.PleaseLogInToDeleteWatchedVideos) }
        val token = video.historyFeedbackToken ?: video.historyPanel?.let { panel ->
            val body = JSONObject().put("panelId", panel.label).put("params", panel.token)
            historyToken(InnerTube.call("get_panel", body, account))
        }
        if (token == null) {
            error(tr(TextKey.YoutubeDoesNotPayForDeletionsFor))
        }
        val body = JSONObject().put("feedbackTokens", JSONArray().put(token))
        val result = InnerTube.call("feedback", body, account)
        check(result.dig("feedbackResponses", 0, "isProcessed") == true) {
            tr(TextKey.YoutubeHasNotConfirmedRemovingTheVideo)
        }
    }

    enum class FeedbackKind { NOT_INTERESTED, DONT_RECOMMEND_CHANNEL }

    private val NOT_INTERESTED_ICON = Regex("\"(?:iconType|imageName)\"\\s*:\\s*\"NOT_INTERESTED\"")
    private val DONT_RECOMMEND_ICON = Regex("\"(?:iconType|imageName)\"\\s*:\\s*\"(?:REMOVE_CIRCLE|DISABLE)\"")

    private fun feedbackKindOf(entry: JSONObject): FeedbackKind? {
        val title = (ytText(entry.opt("text")) ?: ytText(entry.opt("title"))).orEmpty().lowercase()
        if (title.contains("không đề xuất kênh") || title.contains("không đề xuất video nào từ kênh") ||
            title.contains("don't recommend channel") || title.contains("do not recommend channel")) return FeedbackKind.DONT_RECOMMEND_CHANNEL
        if (title.contains("không quan tâm") || title.contains("not interested")) return FeedbackKind.NOT_INTERESTED
        val json = entry.toString()
        if (NOT_INTERESTED_ICON.containsMatchIn(json)) return FeedbackKind.NOT_INTERESTED
        if (DONT_RECOMMEND_ICON.containsMatchIn(json)) return FeedbackKind.DONT_RECOMMEND_CHANNEL
        return null
    }

    internal fun feedbackTokens(root: Any?): Map<FeedbackKind, String> {
        val out = LinkedHashMap<FeedbackKind, String>()
        val entries = findAllKeys(root, "menuServiceItemRenderer") + findAllKeys(root, "listItemViewModel")
        for (entry in entries) {
            val kind = feedbackKindOf(entry) ?: continue
            val token = findKey(entry, "feedbackEndpoint")?.optString("feedbackToken")?.takeIf { it.isNotBlank() } ?: continue
            out.putIfAbsent(kind, token)
        }
        return out
    }

    private fun withFeedbackTokens(item: VideoItem, renderer: JSONObject): VideoItem {
        if (item.isShort || item.playlist != null) return item
        val tokens = feedbackTokens(renderer)
        if (tokens.isEmpty()) return item
        return item.copy(
            notInterestedToken = tokens[FeedbackKind.NOT_INTERESTED],
            dontRecommendToken = tokens[FeedbackKind.DONT_RECOMMEND_CHANNEL]
        )
    }

    suspend fun sendFeedback(account: Account?, video: VideoItem, kind: FeedbackKind) {
        requireNotNull(account) { tr(TextKey.PleaseLogInToUseThisFunction) }
        fun stored() = if (kind == FeedbackKind.NOT_INTERESTED) video.notInterestedToken else video.dontRecommendToken
        var token = stored()
        if (token == null && video.panelId != null && video.panelParams != null) {
            val body = JSONObject().put("panelId", video.panelId).put("params", video.panelParams)
            token = feedbackTokens(InnerTube.call("get_panel", body, account))[kind]
        }
        token ?: error(tr(TextKey.YoutubeDoesnTOfferThisActionFor))
        val result = InnerTube.call("feedback", JSONObject().put("feedbackTokens", JSONArray().put(token)), account)
        val processed = result.dig("feedbackResponses", 0, "isProcessed")
        check(processed != false) { tr(TextKey.YoutubeHasNotConfirmedThisOperation) }
    }

    private fun historyAction(item: VideoItem?, renderer: JSONObject, history: Boolean): VideoItem? {
        if (item != null && !history) return withFeedbackTokens(item, renderer)
        if (item == null) return null
        val panel = findKey(renderer, "getPanelEndpoint")
        val id = panel?.optString("panelId").orEmpty()
        val params = panel?.optString("params").orEmpty()
        return item.copy(
            historyFeedbackToken = historyToken(renderer),
            historyPanel = if (id.isNotBlank() && params.isNotBlank()) HistoryChip(id, params) else null
        )
    }

    private fun historyToken(renderer: JSONObject): String? {
        val entries = findAllKeys(renderer, "menuServiceItemRenderer") + findAllKeys(renderer, "listItemViewModel")
        val remove = entries.firstNotNullOfOrNull { entry ->
            val title = (ytText(entry.opt("text")) ?: ytText(entry.opt("title"))).orEmpty().lowercase()
            val icon = findKey(entry, "icon")?.optString("iconType").orEmpty()
            if ((title.contains("lịch sử") || title.contains("video đã xem")) &&
                (title.contains("xóa") || title.contains("xoá")) ||
                title.contains("remove from watch history") || title.contains("remove from history") ||
                icon == "REMOVE_FROM_WATCH_HISTORY") {
                findKey(entry, "feedbackEndpoint")?.optString("feedbackToken")?.takeIf { it.isNotBlank() }
            } else null
        }
        if (remove != null) return remove
        val endpoints = findAllKeys(renderer, "feedbackEndpoint")
        return endpoints.singleOrNull()?.takeIf { it.dig("uiActions", "hideEnclosingContainer") == true }
            ?.optString("feedbackToken")?.takeIf { it.isNotBlank() }
    }

    fun parse(root: JSONObject, history: Boolean = false): List<VideoItem> {
        val out = LinkedHashMap<String, VideoItem>()
        walk(root, out, null, history)
        return out.values.toList()
    }

    fun parsePage(root: JSONObject, withChips: Boolean, withCount: Boolean = false, history: Boolean = false): VideoPage =
        VideoPage(
            parse(root, history), findContinuation(root),
            if (withChips) findChips(root) else emptyList(),
            if (withCount) findVideoCount(root) else null
        )

    private val COUNT_RE = Regex("^\\d[\\d.,\\u00a0 ]*video[s]?$", RegexOption.IGNORE_CASE)

    private fun findVideoCount(root: Any?): String? {
        var found: String? = null
        fun go(n: Any?) {
            if (found != null) return
            when (n) {
                is JSONObject -> {
                    n.optString("content").trim().takeIf { COUNT_RE.matches(it) }?.let { found = it; return }
                    ytText(n.opt("numVideosText"))?.trim()?.takeIf { COUNT_RE.matches(it) }?.let { found = it; return }
                    val keys = n.keys()
                    while (keys.hasNext() && found == null) go(n.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until n.length()) go(n.opt(i))
            }
        }
        go(root)
        return found
    }

    internal fun findContinuation(root: Any?): String? = listLevelContinuation(root) ?: lastContinuation(root)

    private val CHIP_BRANCHES = setOf("chipCloudChipRenderer", "feedFilterChipBarRenderer", "chipBarViewModel")

    private val LIST_HOLDERS = setOf(
        "sectionListRenderer", "gridRenderer", "playlistVideoListRenderer",
        "sectionListContinuation", "gridContinuation", "playlistVideoListContinuation", "horizontalListContinuation"
    )

    private fun tokenOf(continuations: JSONArray?): String? {
        if (continuations == null) return null
        var reload: String? = null
        for (i in 0 until continuations.length()) {
            val c = continuations.optJSONObject(i) ?: continue
            (c.optJSONObject("nextContinuationData") ?: c.optJSONObject("nextRadioContinuationData"))
                ?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
            if (reload == null) reload = c.optJSONObject("reloadContinuationData")?.optString("continuation")?.takeIf { it.isNotBlank() }
        }
        return reload
    }

    private fun listLevelContinuation(root: Any?): String? {
        var bestDepth = Int.MAX_VALUE
        var best: String? = null
        fun go(n: Any?, depth: Int) {
            when (n) {
                is JSONObject -> {
                    val keys = n.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k in CHIP_BRANCHES) continue
                        val v = n.opt(k)
                        if (v is JSONObject && k in LIST_HOLDERS) {
                            tokenOf(v.optJSONArray("continuations"))?.let {
                                if (depth <= bestDepth) { bestDepth = depth; best = it }
                            }
                        }
                        go(v, depth + 1)
                    }
                }
                is JSONArray -> for (i in 0 until n.length()) go(n.opt(i), depth + 1)
            }
        }
        go(root, 0)
        return best
    }

    private fun lastContinuation(root: Any?): String? {
        var last: String? = null
        var reload: String? = null
        fun go(n: Any?) {
            when (n) {
                is JSONObject -> {
                    val keys = n.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = n.opt(k)
                        when {
                            k in CHIP_BRANCHES -> Unit
                            k == "continuationCommand" && v is JSONObject ->
                                v.optString("token").takeIf { it.isNotBlank() }?.let { last = it }
                            k == "nextContinuationData" && v is JSONObject ->
                                v.optString("continuation").takeIf { it.isNotBlank() }?.let { last = it }
                            k == "reloadContinuationData" && v is JSONObject ->
                                v.optString("continuation").takeIf { it.isNotBlank() }?.let { reload = it }
                            else -> go(v)
                        }
                    }
                }
                is JSONArray -> for (i in 0 until n.length()) go(n.opt(i))
            }
        }
        go(root)
        return last ?: reload
    }

    internal fun findChips(root: Any?): List<HistoryChip> =
        (findAllKeys(root, "chipCloudChipRenderer") + findAllKeys(root, "chipViewModel")).mapNotNull { c ->
            val label = ytText(c.opt("text")) ?: return@mapNotNull null
            val token = (c.dig("navigationEndpoint", "continuationCommand", "token") as? String)
                ?: findKey(c, "continuationCommand")?.optString("token")
            if (token.isNullOrBlank()) null else HistoryChip(label, token)
        }.distinctBy { it.label }

    private fun add(out: MutableMap<String, VideoItem>, item: VideoItem?, section: String?) {
        if (item != null && (item.id.length == 11 || item.playlist != null) && item.title.isNotBlank() && !out.containsKey(item.id)) {
            out[item.id] = if (item.section == null && section != null) item.copy(section = section) else item
        }
    }

    private fun sectionTitle(v: JSONObject): String? =
        ytText(v.dig("header", "itemSectionHeaderRenderer", "title"))
            ?: ytText(v.opt("headline"))

    private val VIDEO_KEYS = listOf(
        "videoRenderer", "gridVideoRenderer", "compactVideoRenderer", "playlistVideoRenderer"
    )

    private fun walk(node: Any?, out: MutableMap<String, VideoItem>, section: String?, history: Boolean) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject) {
                        when {
                            k in VIDEO_KEYS -> add(out, historyAction(classic(v), v, history), section)
                            k == "tvMusicVideoRenderer" -> add(out, historyAction(musicTv(v), v, history), section)
                            k == "reelItemRenderer" -> add(out, historyAction(reel(v), v, history), section)
                            k == "shortsLockupViewModel" -> add(out, historyAction(shortsLockup(v), v, history), section)
                            k == "lockupViewModel" -> add(out, historyAction(
                                if (PLAYLIST_LOCKUPS.any { v.optString("contentType").contains(it) }) playlistItem(playlistLockup(v)) else lockup(v),
                                v, history
                            ), section)
                            k == "tileRenderer" -> add(out, historyAction(
                                if (isPlaylistTile(v)) playlistItem(tilePlaylist(v)) else tile(v),
                                v, history
                            ), section)
                            k == "itemSectionRenderer" || k == "shelfRenderer" ->
                                walk(v, out, sectionTitle(v) ?: section, history)
                            else -> walk(v, out, section, history)
                        }
                    } else {
                        walk(v, out, section, history)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), out, section, history)
        }
    }

    private fun musicTv(v: JSONObject): VideoItem? {
        val id = (v.dig("navigationEndpoint", "watchEndpoint", "videoId") as? String)?.takeIf { it.isNotBlank() } ?: return null
        val title = ytText(v.opt("primaryText")) ?: return null
        return VideoItem(
            id, title, ytText(v.opt("secondaryText")), ytText(v.opt("lengthText")), ytText(v.opt("tertiaryText")), false,
            music = true,
            artUrl = squareArt(v.dig("thumbnail", "thumbnails") as? JSONArray),
            channelId = channelIdOf(v)
        )
    }

    private fun classic(v: JSONObject): VideoItem? {
        val id = v.optString("videoId")
        val title = ytText(v.opt("title")) ?: return null
        val channel = ytText(v.opt("ownerText")) ?: ytText(v.opt("longBylineText")) ?: ytText(v.opt("shortBylineText"))
        val duration = ytText(v.opt("lengthText")) ?: overlayTime(v.opt("thumbnailOverlays"))
        val views = ytText(v.opt("shortViewCountText")) ?: ytText(v.opt("viewCountText")) ?: ytText(v.opt("videoInfo"))
        val short = duration == "SHORTS" || overlayStyle(v.opt("thumbnailOverlays")) == "SHORTS" ||
            v.dig("navigationEndpoint", "reelWatchEndpoint") != null
        return VideoItem(
            id, title, channel, duration.takeIf { it != "SHORTS" }, views, short,
            progress = resumeProgress(v.opt("thumbnailOverlays")),
            avatar = avatarOf(v),
            music = MUSIC_ICON.containsMatchIn(v.opt("thumbnailOverlays")?.toString().orEmpty()),
            artUrl = squareArt(v.dig("thumbnail", "thumbnails") as? JSONArray),
            channelId = channelIdOf(v),
            published = ytText(v.opt("publishedTimeText")) ?: publishedIn(views),
            upcoming = upcomingText(v.optJSONObject("upcomingEventData")),
            summary = episodeSummary(v.optJSONObject("upcomingEventData")),
            live = overlayStyle(v.opt("thumbnailOverlays")) == "LIVE" ||
                isWatchingText(ytText(v.opt("viewCountText")) ?: ytText(v.opt("shortViewCountText")))
        )
    }

    private fun upcomingText(event: JSONObject?): String? {
        val text = ytText(event?.opt("upcomingEventText")) ?: return null
        val startMs = event?.optString("startTime")?.toLongOrNull()?.times(1000) ?: return null
        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(startMs))
        return text.replace("DATE_PLACEHOLDER", date)
    }

    private fun episodeSummary(event: JSONObject?): String? =
        event?.takeUnless { it.has("startTime") }?.let { ytText(it.opt("upcomingEventText")) }
            ?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()

    private fun avatarOf(v: JSONObject): String? {
        val thumbs = (findKey(v, "channelThumbnailWithLinkRenderer")?.dig("thumbnail", "thumbnails") as? JSONArray)
            ?: (findKey(v, "avatarViewModel")?.dig("image", "sources") as? JSONArray)
            ?: return null
        if (thumbs.length() == 0) return null
        return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    private fun channelIdOf(v: JSONObject): String? =
        findAllKeys(v, "browseEndpoint").firstNotNullOfOrNull { e ->
            e.optString("browseId").takeIf { it.startsWith("UC") && it.length == 24 }
        }

    private fun menuPanel(v: JSONObject): Pair<String, String>? {
        val e = v.dig("onLongPressCommand", "showEngagementPanelEndpoint") as? JSONObject ?: return null
        val tag = e.dig("identifier", "tag") as? String
        val params = e.dig("globalConfiguration", "params") as? String
        return if (!tag.isNullOrBlank() && !params.isNullOrBlank()) tag to params else null
    }

    private fun resumeProgress(overlays: Any?): Float {
        if (overlays !is JSONArray) return 0f
        for (i in 0 until overlays.length()) {
            val r = overlays.optJSONObject(i)?.optJSONObject("thumbnailOverlayResumePlaybackRenderer") ?: continue
            return (r.optInt("percentDurationWatched", 0) / 100f).coerceIn(0f, 1f)
        }
        return 0f
    }

    private fun overlayTime(overlays: Any?): String? {
        if (overlays !is JSONArray) return null
        for (i in 0 until overlays.length()) {
            val r = overlays.optJSONObject(i)?.optJSONObject("thumbnailOverlayTimeStatusRenderer") ?: continue
            ytText(r.opt("text"))?.let { return it }
        }
        return null
    }

    private val DURATION_IN_JSON = Regex("\"(?:simpleText|text|label)\":\"(\\d{1,2}(?::\\d{2}){1,2})\"")

    private fun overlayStyle(overlays: Any?): String? {
        if (overlays !is JSONArray) return null
        for (i in 0 until overlays.length()) {
            val r = overlays.optJSONObject(i)?.optJSONObject("thumbnailOverlayTimeStatusRenderer") ?: continue
            return r.optString("style").ifBlank { null }
        }
        return null
    }

    private fun reel(v: JSONObject): VideoItem? {
        val id = v.optString("videoId")
        val title = ytText(v.opt("headline")) ?: return null
        return VideoItem(id, title, null, null, ytText(v.opt("viewCountText")), true)
    }

    private fun shortsLockup(v: JSONObject): VideoItem? {
        val id = (v.dig("onTap", "innertubeCommand", "reelWatchEndpoint", "videoId") as? String)
            ?: v.optString("entityId").removePrefix("shorts-shelf-item-").takeIf { it.length == 11 }
            ?: return null
        val title = ytText(v.dig("overlayMetadata", "primaryText")) ?: return null
        return VideoItem(id, title, null, null, ytText(v.dig("overlayMetadata", "secondaryText")), true)
    }

    private fun lockup(v: JSONObject): VideoItem? {
        val type = v.optString("contentType")
        val reelId = findKey(v, "reelWatchEndpoint")?.optString("videoId")?.takeIf { it.isNotBlank() }
        val short = type.contains("SHORT") || reelId != null
        if (type != "LOCKUP_CONTENT_TYPE_VIDEO" && !short) return null
        val id = reelId ?: v.optString("contentId")
        val meta = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = ytText(meta.opt("title")) ?: return null
        val rows = meta.dig("metadata", "contentMetadataViewModel", "metadataRows") as? JSONArray
        fun part(row: Int): String? = ytText(rows.dig(row, "metadataParts", 0, "text"))
        var progress = 0f
        val overlays = (v.dig("contentImage", "thumbnailViewModel", "overlays")
            ?: v.dig("contentImage", "collectionThumbnailViewModel", "primaryThumbnail", "thumbnailViewModel", "overlays")) as? JSONArray
        if (overlays != null) {
            for (i in 0 until overlays.length()) {
                val pct = overlays.dig(i, "thumbnailBottomOverlayViewModel", "progressBar", "thumbnailOverlayProgressBarViewModel", "startPercent")
                if (pct is Number) progress = (pct.toFloat() / 100f).coerceIn(0f, 1f)
            }
        }
        val duration = lockupBadge(overlays)
        val allParts = buildList {
            for (r in 0 until (rows?.length() ?: 0)) {
                val parts = rows.dig(r, "metadataParts") as? JSONArray ?: continue
                for (j in 0 until parts.length()) ytText(parts.dig(j, "text"))?.let { add(it) }
            }
        }
        return VideoItem(
            id, title, part(0), duration.takeIf { !short }, part(1), short,
            progress = progress,
            avatar = avatarOf(meta),
            music = MUSIC_ICON.containsMatchIn(overlays?.toString().orEmpty()),
            artUrl = squareArt(v.dig("contentImage", "thumbnailViewModel", "image", "sources") as? JSONArray),
            channelId = channelIdOf(meta) ?: channelIdOf(v),
            published = allParts.firstNotNullOfOrNull { publishedIn(it) },
            live = allParts.any { isWatchingText(it) } || duration.equals("LIVE", ignoreCase = true) ||
                duration.equals("TRỰC TIẾP", ignoreCase = true)
        )
    }

    private fun squareArt(thumbs: JSONArray?): String? {
        val t = thumbs?.optJSONObject(thumbs.length() - 1) ?: return null
        val w = t.optInt("width")
        val h = t.optInt("height")
        if (w <= 0 || h <= 0 || kotlin.math.abs(w.toFloat() / h - 1f) > 0.05f) return null
        return t.optString("url").takeIf { it.isNotBlank() }?.let { if (it.startsWith("//")) "https:$it" else it }
    }

    private fun lockupBadge(overlays: JSONArray?): String? {
        if (overlays == null) return null
        for (i in 0 until overlays.length()) {
            val badges = (overlays.dig(i, "thumbnailOverlayBadgeViewModel", "thumbnailBadges")
                ?: overlays.dig(i, "thumbnailBottomOverlayViewModel", "badges")) as? JSONArray ?: continue
            for (j in 0 until badges.length()) {
                ytText(badges.dig(j, "thumbnailBadgeViewModel", "text"))?.let { return it }
            }
        }
        return null
    }

    private fun tile(v: JSONObject): VideoItem? {
        val reelId = v.dig("onSelectCommand", "reelWatchEndpoint", "videoId") as? String
        val id = (v.dig("onSelectCommand", "watchEndpoint", "videoId") as? String) ?: reelId ?: return null
        val meta = v.optJSONObject("metadata")?.optJSONObject("tileMetadataRenderer") ?: return null
        val track = v.dig("header", "trackTileHeaderRenderer") as? JSONObject
        val title = ytText(meta.opt("title")) ?: ytText(track?.opt("title")) ?: return null
        val lines = meta.optJSONArray("lines")
        fun line(i: Int) = tileLine(lines, i)
        val tileOverlays = v.dig("header", "tileHeaderRenderer", "thumbnailOverlays")
        val duration = overlayTime(tileOverlays) ?: ytText(track?.opt("duration"))
            ?: DURATION_IN_JSON.find(tileOverlays?.toString().orEmpty())?.groupValues?.get(1)
        val short = reelId != null || v.optString("contentType").contains("SHORT") ||
            v.optString("style") == "TILE_STYLE_YTLR_SHORTS" ||
            overlayStyle(tileOverlays) == "SHORTS" || duration == "SHORTS"
        val channelId = channelIdOf(v)
        val panel = if (!short) menuPanel(v) else null
        val meta1 = line(1)
        val meta2 = line(2)
        return VideoItem(
            id, title, line(0), duration.takeIf { !short }, meta1, short,
            progress = resumeProgress(tileOverlays),
            music = MUSIC_ICON.containsMatchIn(tileOverlays?.toString().orEmpty()),
            channelId = channelId, panelId = panel?.first, panelParams = panel?.second,
            published = publishedIn(meta1) ?: publishedIn(meta2),
            live = isWatchingText(meta1) || isWatchingText(meta2) || overlayStyle(tileOverlays) == "LIVE"
        )
    }

    private fun tileLine(lines: JSONArray?, i: Int): String? {
        val items = lines.dig(i, "lineRenderer", "items") as? JSONArray ?: return null
        return buildString {
            for (j in 0 until items.length()) {
                val t = ytText(items.dig(j, "lineItemRenderer", "text"))
                if (t != null && t.any { it.isLetterOrDigit() }) {
                    if (isNotEmpty()) append(" · ")
                    append(t)
                }
            }
        }.ifBlank { null }
    }

    fun parseResults(root: JSONObject): List<SearchResult> {
        val out = LinkedHashMap<String, SearchResult>()
        walkResults(root, out)
        return out.values.toList()
    }

    private fun putResult(out: MutableMap<String, SearchResult>, r: SearchResult?) {
        if (r != null && !out.containsKey(r.key)) out[r.key] = r
    }

    private fun putVideo(out: MutableMap<String, SearchResult>, item: VideoItem?) {
        if (item != null && item.id.length == 11 && item.title.isNotBlank()) putResult(out, SearchResult.Video(item))
    }

    private val CHANNEL_KEYS = setOf("channelRenderer", "compactChannelRenderer", "gridChannelRenderer", "pivotChannelRenderer")
    private const val TILE_CHANNEL = "TILE_CONTENT_TYPE_CHANNEL"

    private val AD_KEYS = setOf("adSlotRenderer", "searchPyvRenderer", "promotedSparklesWebRenderer", "promotedVideoRenderer")

    private fun walkResults(node: Any?, out: MutableMap<String, SearchResult>) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject) {
                        when {
                            k in AD_KEYS -> Unit
                            k in VIDEO_KEYS -> putVideo(out, classic(v))
                            k == "reelItemRenderer" -> putVideo(out, reel(v))
                            k == "shortsLockupViewModel" -> putVideo(out, shortsLockup(v))
                            k == "lockupViewModel" -> lockupResult(v)?.let { putResult(out, it) }
                            k == "tileRenderer" -> when {
                                isChannelTile(v) -> putResult(out, tileChannel(v))
                                isPlaylistTile(v) -> putResult(out, tilePlaylist(v))
                                else -> putVideo(out, tile(v))
                            }
                            k in CHANNEL_KEYS -> putResult(out, channelResult(v))
                            k == "playlistRenderer" -> putResult(out, playlistResult(v))
                            else -> walkResults(v, out)
                        }
                    } else {
                        walkResults(v, out)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) walkResults(node.opt(i), out)
        }
    }

    private fun lockupResult(v: JSONObject): SearchResult? {
        val type = v.optString("contentType")
        if (PLAYLIST_LOCKUPS.any { type.contains(it) }) return playlistLockup(v)
        if (type.contains("CHANNEL")) return channelLockup(v)
        return lockup(v)?.takeIf { it.id.length == 11 && it.title.isNotBlank() }?.let { SearchResult.Video(it) }
    }

    private val PLAYLIST_LOCKUPS = listOf("PLAYLIST", "ALBUM", "PODCAST")
    private val KIND_WORDS get() = listOf("đĩa nhạc", "album", "đĩa đơn", "single", "ep", tr(TextKey.Playlist), "playlist", "podcast")
    private val COUNT_IN_TEXT = Regex("\\d[\\d.,\\u00a0]*\\s*(video|videos|bài hát|bài|tracks?|songs?)", RegexOption.IGNORE_CASE)
    private val DOT_SPLIT = Regex("\\s*[•·]\\s*")

    private fun lockupTexts(meta: JSONObject): List<String> {
        val rows = meta.dig("metadata", "contentMetadataViewModel", "metadataRows") as? JSONArray
        return (0 until (rows?.length() ?: 0)).flatMap { r ->
            val parts = rows.dig(r, "metadataParts") as? JSONArray
            (0 until (parts?.length() ?: 0)).mapNotNull { ytText(parts.dig(it, "text")) }
        }.flatMap { it.split(DOT_SPLIT) }.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun playlistLockup(v: JSONObject): SearchResult? {
        val id = v.optString("contentId").ifBlank { return null }
        val meta = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = ytText(meta.opt("title")) ?: return null
        val texts = lockupTexts(meta)
        val count = findKey(v, "thumbnailBadgeViewModel")?.let { ytText(it.opt("text")) }
            ?: texts.firstOrNull { COUNT_IN_TEXT.containsMatchIn(it) }
        val kind = texts.firstOrNull { t -> KIND_WORDS.any { t.equals(it, ignoreCase = true) } }
        val channel = texts.firstOrNull { it != count && it != kind && !COUNT_IN_TEXT.containsMatchIn(it) }
        val thumb = rawThumbnailUrl(findKey(v, "thumbnailViewModel")?.dig("image", "sources") as? JSONArray)
        return SearchResult.Playlist(id, title, channel, count, thumb, kind)
    }

    private fun playlistItem(r: SearchResult?): VideoItem? {
        val pl = r as? SearchResult.Playlist ?: return null
        return VideoItem(pl.id, pl.title, pl.channel, null, null, false, playlist = pl)
    }

    private fun isPlaylistTile(v: JSONObject): Boolean =
        v.optString("contentType").let { it == "TILE_CONTENT_TYPE_PLAYLIST" || it == "TILE_CONTENT_TYPE_RADIO" } ||
            tileBrowseId(v)?.startsWith("VL") == true

    private fun tilePlaylist(v: JSONObject): SearchResult? {
        val id = (v.dig("onSelectCommand", "watchEndpoint", "playlistId") as? String)?.takeIf { it.isNotBlank() }
            ?: tileBrowseId(v)?.removePrefix("VL")?.takeIf { it.isNotBlank() }
            ?: return null
        val meta = v.dig("metadata", "tileMetadataRenderer") as? JSONObject ?: return null
        val title = ytText(meta.opt("title")) ?: return null
        val lines = meta.optJSONArray("lines")
        val texts = (0 until (lines?.length() ?: 0)).mapNotNull { tileLine(lines, it) }
            .flatMap { it.split(DOT_SPLIT) }.map { it.trim() }.filter { it.isNotEmpty() }
        val overlays = v.dig("header", "tileHeaderRenderer", "thumbnailOverlays")
        val overlayText = overlays?.toString().orEmpty()
        val count = COUNT_IN_TEXT.find(overlayText)?.value
            ?: overlayTime(overlays)?.takeIf { t -> t.isNotBlank() && t.all { it.isDigit() || it in ".,\u00a0 " } }?.let { "$it video" }
            ?: texts.firstOrNull { COUNT_IN_TEXT.containsMatchIn(it) }
        val kind = texts.firstOrNull { t -> KIND_WORDS.any { t.equals(it, ignoreCase = true) } }
        val channel = texts.firstOrNull { it != count && it != kind && !COUNT_IN_TEXT.containsMatchIn(it) }
        val thumb = rawThumbnailUrl(v.dig("header", "tileHeaderRenderer", "thumbnail", "thumbnails") as? JSONArray)
        return SearchResult.Playlist(id, title, channel, count, thumb, kind)
    }

    private fun playlistResult(v: JSONObject): SearchResult? {
        val id = v.optString("playlistId").ifBlank { return null }
        val title = ytText(v.opt("title")) ?: return null
        val channel = ytText(v.opt("longBylineText")) ?: ytText(v.opt("shortBylineText"))
        val count = ytText(v.opt("videoCountText")) ?: v.optString("videoCount").ifBlank { null }?.let { "$it video" }
        val thumb = rawThumbnailUrl(v.dig("thumbnails", 0, "thumbnails") as? JSONArray)
            ?: rawThumbnailUrl(v.dig("thumbnail", "thumbnails") as? JSONArray)
        return SearchResult.Playlist(id, title, channel, count, thumb)
    }

    private fun channelResult(v: JSONObject): SearchResult? {
        val id = v.optString("channelId").ifBlank { return null }
        val title = ytText(v.opt("title")) ?: return null
        val avatar = v.dig("thumbnail", "thumbnails", 0, "url") as? String
        val texts = listOfNotNull(ytText(v.opt("subscriberCountText")), ytText(v.opt("videoCountText")))
        val fromUrl = (v.dig("navigationEndpoint", "browseEndpoint", "canonicalBaseUrl") as? String)
            ?.takeIf { it.startsWith("/@") }?.substring(1)
        val handle = texts.firstOrNull { it.startsWith("@") } ?: fromUrl
        val info = texts.filter { it != handle }.joinToString(" • ").ifBlank { null }
        val button = v.dig("subscribeButton", "subscribeButtonRenderer") as? JSONObject
        return SearchResult.Channel(id, title, handle, info, avatar, button?.optBoolean("subscribed") ?: false, subscribeParams(button), notifyStates(button), notifyCurrent(button))
    }

    private fun tileBrowseId(v: JSONObject) = v.dig("onSelectCommand", "browseEndpoint", "browseId") as? String

    private fun isChannelTile(v: JSONObject) = v.optString("contentType") == TILE_CHANNEL || tileBrowseId(v)?.startsWith("UC") == true

    private fun channelLockup(v: JSONObject): SearchResult? {
        val id = v.optString("contentId").ifBlank { return null }
        val meta = v.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val title = ytText(meta.opt("title")) ?: return null
        val rows = meta.dig("metadata", "contentMetadataViewModel", "metadataRows") as? JSONArray
        val texts = (0 until (rows?.length() ?: 0)).flatMap { r ->
            val parts = rows.dig(r, "metadataParts") as? JSONArray
            (0 until (parts?.length() ?: 0)).mapNotNull { ytText(parts.dig(it, "text")) }
        }
        val handle = texts.firstOrNull { it.startsWith("@") }
        val info = texts.filter { it != handle }.joinToString(" • ").ifBlank { null }
        val avatar = findKey(v, "avatarViewModel")?.dig("image", "sources", 0, "url") as? String
        return SearchResult.Channel(id, title, handle, info, avatar, false)
    }

    private fun tileChannel(v: JSONObject): SearchResult? {
        val id = tileBrowseId(v) ?: v.optString("contentId").ifBlank { null } ?: return null
        val meta = v.dig("metadata", "tileMetadataRenderer") as? JSONObject ?: return null
        val title = ytText(meta.opt("title")) ?: return null
        val lines = meta.optJSONArray("lines")
        val texts = (0 until (lines?.length() ?: 0)).mapNotNull { tileLine(lines, it) }
        val handle = texts.firstOrNull { it.startsWith("@") }
        val info = texts.filter { it != handle }.joinToString(" • ").ifBlank { null }
        val avatar = v.dig("header", "tileHeaderRenderer", "thumbnail", "thumbnails", 0, "url") as? String
        val button = findKey(v, "subscribeButtonRenderer")
        return SearchResult.Channel(id, title, handle, info, avatar, button?.optBoolean("subscribed") ?: false, subscribeParams(button), notifyStates(button), notifyCurrent(button))
    }

    internal fun notifyStates(button: JSONObject?): List<NotifyState> {
        val states = findKey(button, "subscriptionNotificationToggleButtonRenderer")?.optJSONArray("states") ?: return emptyList()
        return (0 until states.length()).mapNotNull { i ->
            val st = states.optJSONObject(i) ?: return@mapNotNull null
            val params = st.dig("inlineMenuButton", "buttonRenderer", "serviceEndpoint", "modifyChannelNotificationPreferenceEndpoint", "params") as? String
            val title = ytText(st.dig("inlineMenuButton", "buttonRenderer", "text"))
            if (params.isNullOrBlank() || title.isNullOrBlank()) null else NotifyState(st.optInt("stateId", i), title, params)
        }
    }

    internal fun notifyCurrent(button: JSONObject?): Int? =
        findKey(button, "subscriptionNotificationToggleButtonRenderer")?.let { if (it.has("currentStateId")) it.optInt("currentStateId") else null }

    private fun subscribeParams(button: JSONObject?): String? =
        findKey(button, "subscribeEndpoint")?.optString("params")?.ifBlank { null }
}
