package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

class ShowInfo(val updated: String?, val shorts: Boolean)

/** Một trang "chương trình" (show): tập nổi bật, số mùa, menu chọn mùa/sắp xếp và danh sách tập. */
class ShowPage(
    val title: String?,
    val hero: VideoItem?,
    val items: List<VideoItem>,
    val continuation: String?,
    val options: List<HistoryChip>,
    val selected: Int,
    val seasons: Int
)

object ShowRepository {
    private const val PARAMS = "params:"
    private const val SHOW_PARAMS = "kgYCQAE%3D"

    /**
     * Show trên YouTube thực chất là một playlist: `browse` với `VL<playlistId>`.
     * [token] null = tải lần đầu; "params:..." = chọn mùa bằng browse params; còn lại = continuation.
     */
    suspend fun page(playlistId: String, account: Account?, token: String? = null): ShowPage {
        val id = playlistId.removePrefix("VL")
        val personal = account?.let {
            try {
                load(id, it, token)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        return personal ?: load(id, null, token)
    }

    private suspend fun load(id: String, account: Account?, token: String?): ShowPage {
        val json = when {
            token == null -> browse(id, SHOW_PARAMS, account)
            token.startsWith(PARAMS) -> browse(id, token.removePrefix(PARAMS), account)
            else -> InnerTube.call("browse", JSONObject().put("continuation", token), account, asWeb = true)
        }
        val items = VideoRepository.parse(json)
        if (items.isEmpty() && token == null) throw Exception(tr(TextKey.ResponseIsNotReadable))

        val menu = findKey(json, "sortFilterSubMenuRenderer")
        val raw = objects(menu?.opt("subMenuItems"))
        val options = raw.mapNotNull(::option)

        val header = json.optJSONObject("header")
        val title = ytText(findKey(header, "playlistHeaderRenderer")?.opt("title"))
            ?: ytText(findKey(header, "pageHeaderViewModel")?.dig("title", "dynamicTextViewModel", "text"))
            ?: json.dig("metadata", "playlistMetadataRenderer", "title") as? String

        // Nút "Phát" trong header (nếu có) trỏ tới tập nổi bật; nếu không thì dùng tập đầu tiên.
        val heroId = findKey(header, "watchEndpoint")?.optString("videoId")?.ifBlank { null }
        val hero = items.firstOrNull { it.id == heroId } ?: items.firstOrNull()

        return ShowPage(
            title = title,
            hero = hero,
            items = items,
            continuation = VideoRepository.findContinuation(json),
            options = options,
            selected = raw.indexOfFirst { it.optBoolean("selected") }.coerceAtLeast(0),
            // Các lựa chọn có chữ số (vd. "Mùa 1", "Season 2") là mùa; không có thì coi như 1 mùa.
            seasons = options.count { o -> o.label.any(Char::isDigit) }.coerceAtLeast(1)
        )
    }

    private val infos = ConcurrentHashMap<String, ShowInfo>()

    /** Thông tin phụ cho thẻ show: show Shorts có tập mở bằng reelWatchEndpoint; "cập nhật" là mục cuối trong thống kê của trang playlist thường. */
    suspend fun info(playlistId: String): ShowInfo? {
        infos[playlistId]?.let { return it }
        return try {
            coroutineScope {
                val show = async { browse(playlistId, SHOW_PARAMS) }
                val plain = async { browse(playlistId, null) }
                ShowInfo(updated(plain.await()), findKey(show.await().opt("contents"), "reelWatchEndpoint") != null)
            }.also { infos[playlistId] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun updated(json: JSONObject): String? {
        val stats = objects(findKey(json.opt("sidebar"), "playlistSidebarPrimaryInfoRenderer")?.opt("stats"))
            .ifEmpty { objects(findKey(json.opt("header"), "playlistHeaderRenderer")?.opt("byline")) }
        return stats.takeIf { it.size > 1 }?.let { ytText(it.last().optJSONObject("playlistBylineRenderer")?.opt("text") ?: it.last()) }
    }

    private suspend fun browse(id: String, params: String?, account: Account? = null): JSONObject {
        val body = JSONObject().put("browseId", "VL$id")
        params?.let { body.put("params", it) }
        return InnerTube.call("browse", body, account, asWeb = true)
    }

    private fun option(o: JSONObject): HistoryChip? {
        val title = ytText(o.opt("title")) ?: return null
        val token = findKey(o, "browseEndpoint")?.optString("params")?.ifBlank { null }?.let { PARAMS + it }
            ?: findKey(o, "continuationCommand")?.optString("token")?.ifBlank { null }
            ?: findKey(o, "reloadContinuationData")?.optString("continuation")?.ifBlank { null }
        return token?.let { HistoryChip(title, it) }
    }

    private fun objects(node: Any?): List<JSONObject> {
        val array = node as? JSONArray ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }
}
