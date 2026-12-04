package com.nan.nantube.data

import java.util.Locale
import android.icu.text.CompactDecimalFormat
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.util.Base64
import java.net.URLDecoder
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

private const val SORT_PARAMS = "params:"
private val TAB_NAME = Regex("[a-z]{4,}")

object ChannelRepository {
    suspend fun page(channelId: String, account: Account?): ChannelPage {
        val forYou = account?.kind == LoginKind.CODE
        val personal = account?.let {
            try {
                load(channelId, it, forYou)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        return personal ?: load(channelId, null, forYou) ?: throw Exception(tr(TextKey.ResponseIsNotReadable))
    }

    private suspend fun load(channelId: String, account: Account?, forYou: Boolean): ChannelPage? =
        ChannelParser.page(channelId, InnerTube.call("browse", JSONObject().put("browseId", channelId), account, asWeb = true), forYou)

    suspend fun tab(channel: ChannelPage, params: String, token: String?): ChannelTabPage {
        val body = when {
            token == null -> VideoRepository.channelTabRequest(channel.id, params)
            token.startsWith(SORT_PARAMS) -> VideoRepository.channelTabRequest(channel.id, token.removePrefix(SORT_PARAMS))
            else -> JSONObject().put("continuation", token)
        }
        return ChannelParser.tab(channel, InnerTube.call("browse", body, null))
    }

    suspend fun about(token: String): ChannelAbout {
        val json = InnerTube.call("browse", JSONObject().put("continuation", token), null)
        return ChannelParser.about(json) ?: throw Exception(tr(TextKey.ResponseIsNotReadable))
    }
}

private object ChannelParser {
    fun page(id: String, json: JSONObject, forYou: Boolean): ChannelPage? {
        val header = findKey(json.optJSONObject("header"), "pageHeaderViewModel") ?: return null
        val name = ytText(header.dig("title", "dynamicTextViewModel", "text"))
            ?: json.dig("metadata", "channelMetadataRenderer", "title") as? String ?: return null
        val avatar = lastThumbnailUrl(findKey(header, "avatarViewModel")?.dig("image", "sources"))
        val meta = metadata(header)
        val handle = meta.firstOrNull { it.startsWith("@") }
        val description = findKey(header, "descriptionPreviewViewModel")
        val shelves = shelves(selectedTab(json), owner(id, name, avatar), forYou)
        return ChannelPage(
            id = id,
            name = name,
            handle = handle,
            stats = meta.filter { it != handle }.joinToString(" • ").ifBlank { null },
            avatar = avatar,
            banner = lastThumbnailUrl(findKey(header, "imageBannerViewModel")?.dig("image", "sources")),
            description = ytText(description?.opt("description")),
            linkSummary = ytText(findKey(header, "attributionViewModel")?.opt("text")),
            tick = ChannelVerified.read(id, header),
            shelves = shelves,
            aboutToken = findKey(description ?: header, "continuationCommand")?.optString("token")?.ifBlank { null },
            tabs = tabSlugs(json),
            tabParams = tabParams(json),
            live = findKey(header, "liveData") != null || shelves.any { shelf -> shelf.videos.any { it.live } }
        )
    }

    fun tab(channel: ChannelPage, json: JSONObject): ChannelTabPage {
        val content = selectedTab(json)?.opt("content") ?: json.opt("onResponseReceivedActions")
            ?: throw Exception(tr(TextKey.ResponseIsNotReadable))
        val root = JSONObject().put("content", content)
        addOwnerRows(root)
        val next = findAllKeys(root, "continuationItemRenderer").lastOrNull()
        val menu = findKey(root, "sortFilterSubMenuRenderer")
        val options = objects(menu?.opt("subMenuItems"))
        val sorts = options.mapNotNull(::sort)
        val owned = owner(channel.id, channel.name, channel.avatar)
        val parsed = VideoRepository.parse(root).map { item ->
            item.playlist?.let { item.copy(channel = channel.name, playlist = it.copy(channel = channel.name)) } ?: owned(item)
        }
        return ChannelTabPage(
            items = parsed.ifEmpty { shows(root, channel) },
            continuation = findKey(next, "continuationCommand")?.optString("token")?.ifBlank { null },
            chips = sorts.ifEmpty { VideoRepository.findChips(root) },
            sortTitle = ytText(menu?.opt("title")).takeIf { sorts.isNotEmpty() },
            sorted = options.indexOfFirst { it.optBoolean("selected") }.coerceAtLeast(0)
        )
    }

    private fun shows(root: JSONObject, channel: ChannelPage): List<VideoItem> =
        findAllKeys(root, "gridShowRenderer").mapNotNull { v ->
            val id = (v.dig("navigationEndpoint", "browseEndpoint", "browseId") as? String)?.removePrefix("VL") ?: return@mapNotNull null
            val title = ytText(v.opt("title")) ?: return@mapNotNull null
            val thumbs = findKey(v.opt("thumbnailRenderer"), "thumbnail")?.opt("thumbnails") as? JSONArray
            val episodes = findKey(v.opt("thumbnailOverlays"), "thumbnailOverlayBottomPanelRenderer")?.let { ytText(it.opt("text")) }
            val show = SearchResult.Playlist(id, title, channel.name, episodes, rawThumbnailUrl(thumbs), SearchResult.Playlist.SHOW)
            VideoItem(id, title, channel.name, null, null, false, playlist = show)
        }.distinctBy { it.id }

    private fun sort(option: JSONObject): HistoryChip? {
        val title = ytText(option.opt("title")) ?: return null
        val token = findKey(option, "browseEndpoint")?.optString("params")?.ifBlank { null }?.let { SORT_PARAMS + it }
            ?: findKey(option, "continuationCommand")?.optString("token")?.ifBlank { null }
            ?: findKey(option, "reloadContinuationData")?.optString("continuation")?.ifBlank { null }
        return token?.let { HistoryChip(title, it) }
    }

    private fun tabSlugs(json: JSONObject): Set<String> =
        objects(json.dig("contents", "twoColumnBrowseResultsRenderer", "tabs"))
            .mapNotNull { it.dig("tabRenderer", "endpoint") }
            .flatMap { endpoint ->
                listOf(endpoint.dig("browseEndpoint", "canonicalBaseUrl"), endpoint.dig("commandMetadata", "webCommandMetadata", "url"))
                    .mapNotNull { (it as? String)?.trimEnd('/')?.substringAfterLast('/')?.lowercase() } +
                    listOfNotNull(paramsName(endpoint.dig("browseEndpoint", "params") as? String))
            }
            .toSet()

    private fun tabParams(json: JSONObject): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (tab in objects(json.dig("contents", "twoColumnBrowseResultsRenderer", "tabs"))) {
            val endpoint = tab.dig("tabRenderer", "endpoint") as? JSONObject ?: continue
            val params = endpoint.dig("browseEndpoint", "params") as? String ?: continue
            val slugs = listOf(endpoint.dig("browseEndpoint", "canonicalBaseUrl"), endpoint.dig("commandMetadata", "webCommandMetadata", "url"))
                .mapNotNull { (it as? String)?.trimEnd('/')?.substringAfterLast('/')?.lowercase() } +
                listOfNotNull(paramsName(params))
            for (slug in slugs) out.putIfAbsent(slug, params)
        }
        return out
    }

    private fun paramsName(params: String?): String? = runCatching {
        TAB_NAME.find(String(Base64.decode(URLDecoder.decode(params, "UTF-8"), Base64.URL_SAFE), Charsets.ISO_8859_1))?.value
    }.getOrNull()

    private fun selectedTab(json: JSONObject): JSONObject? =
        objects(json.dig("contents", "twoColumnBrowseResultsRenderer", "tabs"))
            .mapNotNull { it.optJSONObject("tabRenderer") }
            .firstOrNull { it.optBoolean("selected") }

    private fun owner(id: String, name: String, avatar: String?): (VideoItem) -> VideoItem =
        { it.copy(channel = it.channel ?: name, channelId = id, avatar = avatar) }

    fun about(json: JSONObject): ChannelAbout? {
        val about = findKey(json, "aboutChannelViewModel") ?: return null
        return ChannelAbout(
            description = ytText(about.opt("description")),
            links = objects(about.opt("links")).mapNotNull { link(it.optJSONObject("channelExternalLinkViewModel")) },
            url = about.optString("canonicalChannelUrl").ifBlank { null },
            country = about.optString("country").ifBlank { null },
            joined = ytText(about.opt("joinedDateText")),
            views = ytText(about.opt("viewCountText"))
        )
    }

    private fun link(v: JSONObject?): ChannelLink? {
        val text = ytText(v?.opt("link")) ?: return null
        val url = realLinkUrl(findKey(v?.opt("link"), "urlEndpoint")?.optString("url")) ?: "https://$text"
        return ChannelLink(ytText(v?.opt("title")) ?: text, text, url, lastThumbnailUrl(v?.dig("favicon", "sources")))
    }

    private fun metadata(header: JSONObject): List<String> =
        objects(findKey(header, "contentMetadataViewModel")?.opt("metadataRows"))
            .flatMap { objects(it.opt("metadataParts")) }
            .mapNotNull { ytText(it.opt("text")) }

    private fun shelves(tab: JSONObject?, owned: (VideoItem) -> VideoItem, forYou: Boolean): List<ChannelShelf> {
        val all = ArrayList<ChannelShelf>()
        objects(tab?.dig("content", "sectionListRenderer", "contents"))
            .flatMap { objects(it.dig("itemSectionRenderer", "contents")) }
            .forEach { node -> shelf(node, owned, all.none { it.layout == ShelfLayout.LIST })?.let(all::add) }
        val title = tr(TextKey.ForYou)
        val uploads = all.indexOfFirst { it.layout == ShelfLayout.LIST }
        if (!forYou || uploads < 0 || all.any { it.title == title }) return all
        return all.apply { add(uploads + 1, ChannelShelf(title, all[uploads].videos, ShelfLayout.CAROUSEL)) }
    }

    private fun shelf(node: JSONObject, owned: (VideoItem) -> VideoItem, firstList: Boolean): ChannelShelf? {
        node.optJSONObject("channelVideoPlayerRenderer")?.let { v ->
            return featured(v)?.let { ChannelShelf(null, listOf(owned(it)), ShelfLayout.FEATURED) }
        }
        val reel = node.optJSONObject("reelShelfRenderer")
        val shelf = reel ?: node.optJSONObject("shelfRenderer") ?: return null
        addOwnerRows(shelf)
        val videos = VideoRepository.parse(shelf).map(owned)
        if (videos.isEmpty()) return null
        val link = shelf.optJSONObject("endpoint") ?: shelf.optJSONObject("title")
        val layout = when {
            reel != null || videos.all { it.isShort } -> ShelfLayout.SHORTS
            findKey(link, "webCommandMetadata") != null && videos.none { it.playlist != null } &&
                (firstList || linksToFeed(link)) -> ShelfLayout.LIST
            else -> ShelfLayout.CAROUSEL
        }
        return ChannelShelf(ytText(shelf.opt("title")), videos, layout)
    }

    private fun linksToFeed(link: JSONObject?): Boolean {
        val target = findKey(link, "browseEndpoint")?.optString("browseId")?.ifBlank { null }
            ?: findKey(link, "watchEndpoint")?.optString("playlistId")?.ifBlank { null }
            ?: findKey(link, "watchPlaylistEndpoint")?.optString("playlistId")
        return target.orEmpty().removePrefix("VL").let { it.startsWith("UC") || it.startsWith("UU") }
    }

    private fun featured(v: JSONObject): VideoItem? {
        val id = v.optString("videoId").ifBlank { return null }
        val title = ytText(v.opt("title")) ?: return null
        return VideoItem(
            id, title, null, null, compactViews(ytText(v.opt("viewCountText"))), false,
            published = ytText(v.opt("publishedTimeText"))
        )
    }

    private val FULL_COUNT = Regex("\\d{1,3}(?:[.,\\s\\u00a0\\u202f]\\d{3})+|\\d{4,}")

    private fun compactViews(text: String?): String? {
        if (text == null) return null
        val match = FULL_COUNT.find(text) ?: return text
        val count = match.value.filter(Char::isDigit).toLongOrNull() ?: return text
        val format = CompactDecimalFormat.getInstance(Locale.forLanguageTag(LanguagePrefs.hl), CompactDecimalFormat.CompactStyle.SHORT)
        return text.replaceRange(match.range, format.format(count))
    }

    private fun addOwnerRows(shelf: JSONObject) {
        for (lockup in findAllKeys(shelf, "lockupViewModel")) {
            val meta = findKey(lockup.opt("metadata"), "contentMetadataViewModel") ?: continue
            val parts = objects(meta.opt("metadataRows")).flatMap { objects(it.opt("metadataParts")) }
            if (parts.isEmpty() || !parts.all { part -> ytText(part.opt("text"))?.any(Char::isDigit) == true }) continue
            val row = JSONObject().put("metadataParts", JSONArray().apply { parts.forEach { put(it) } })
            meta.put("metadataRows", JSONArray().put(JSONObject()).put(row))
        }
    }

    private fun objects(node: Any?): List<JSONObject> {
        val array = node as? JSONArray ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }
}
