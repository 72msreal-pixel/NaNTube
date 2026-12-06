package com.nan.nantube.data.playlist

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import com.nan.nantube.data.Account
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoPage
import com.nan.nantube.data.storage.VideoJson
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class LocalPlaylist(
    val id: String,
    val title: String,
    val videos: List<VideoItem>,
    val manualOrder: List<String>? = null,
    val description: String = "",
    val coverFile: String? = null
) {
    val cover get() = (manualOrder?.firstOrNull() ?: videos.firstOrNull()?.id)
        ?.let { id -> videos.firstOrNull { it.id == id }?.coverThumbnail }

    fun page(sort: LocalPlaylistSort): VideoPage = VideoPage(orderedVideos(sort), null, total = "${videos.size} video")

    private fun orderedVideos(sort: LocalPlaylistSort): List<VideoItem> {
        val manual = if (sort == LocalPlaylistSort.Manual && manualOrder != null) {
            val byId = videos.associateBy { it.id }
            manualOrder.mapNotNull(byId::get)
        } else videos
        return sort.order(videos, manual)
    }
}

internal object LocalPlaylists {
    private const val FEATURE = "playlist"
    private const val PREFIX = "local:"
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()

    init {
        NanStorage.addReloadListener { revision.update { it + 1 } }
    }

    fun owns(id: String) = id.startsWith(PREFIX)

    suspend fun list(account: Account?): List<LocalPlaylist> = withContext(Dispatchers.IO) {
        runCatching { read(account) }.getOrDefault(emptyList())
    }

    suspend fun find(account: Account?, id: String): LocalPlaylist? = withContext(Dispatchers.IO) {
        read(account).firstOrNull { it.id == id }
    }

    suspend fun updateDetails(
        context: Context,
        account: Account?,
        id: String,
        title: String? = null,
        description: String? = null,
        coverDraft: File? = null
    ) = withContext(Dispatchers.IO + NonCancellable) {
        val name = title?.trim()
        require(name == null || name.isNotEmpty())
        val cover = coverDraft?.let { PlaylistCoverFiles.persist(context, it) }
        var previousCover: String? = null
        try {
            edit(account) { lists ->
                check(lists.any { it.id == id }) { tr(TextKey.NoPlaylistFound) }
                lists.map { list ->
                    if (list.id != id) list else {
                        previousCover = list.coverFile
                        list.copy(
                            title = name ?: list.title,
                            description = description ?: list.description,
                            coverFile = cover?.name ?: list.coverFile
                        )
                    }
                }
            }
        } catch (error: Exception) {
            cover?.delete()
            throw error
        }
        if (cover != null) PlaylistCoverFiles.saved(context, previousCover)?.delete()
    }

    suspend fun delete(context: Context, account: Account?, id: String) = withContext(Dispatchers.IO + NonCancellable) {
        var coverFile: String? = null
        edit(account) { lists ->
            val target = lists.firstOrNull { it.id == id }
            check(target != null) { tr(TextKey.NoPlaylistFound) }
            coverFile = target.coverFile
            lists.filterNot { it.id == id }
        }
        PlaylistCoverFiles.saved(context, coverFile)?.delete()
    }

    suspend fun page(account: Account?, id: String, sort: LocalPlaylistSort = LocalPlaylistSort.Manual): VideoPage =
        find(account, id)?.page(sort) ?: VideoPage(emptyList(), null, total = "0 video")

    private fun read(account: Account?) = decode(NanStorage.readJson(FEATURE, account, strict = true))

    suspend fun create(account: Account?, title: String, video: VideoItem) {
        val name = title.trim()
        require(name.isNotEmpty()) { tr(TextKey.EnterAPlaylistTitle) }
        val playlist = LocalPlaylist(PREFIX + UUID.randomUUID(), name, listOf(video))
        edit(account) { listOf(playlist) + it }
    }

    suspend fun setSaved(account: Account?, id: String, video: VideoItem, saved: Boolean) = edit(account) { lists ->
        check(lists.any { it.id == id }) { tr(TextKey.NoPlaylistFound) }
        lists.map { list ->
            if (list.id != id) list
            else if (!saved) list.copy(
                videos = list.videos.filterNot { it.id == video.id },
                manualOrder = list.manualOrder?.minus(video.id)
            )
            else if (list.videos.any { it.id == video.id }) list
            else list.copy(videos = listOf(video) + list.videos, manualOrder = list.manualOrder?.let { listOf(video.id) + it })
        }
    }

    suspend fun move(account: Account?, id: String, fromId: String, toId: String) = edit(account) { lists ->
        lists.map { list ->
            if (list.id != id) return@map list
            val order = (list.manualOrder ?: list.videos.map { it.id }).toMutableList()
            val from = order.indexOf(fromId)
            val to = order.indexOf(toId)
            if (from < 0 || to < 0 || from == to) list
            else list.copy(manualOrder = order.apply { add(to, removeAt(from)) })
        }
    }

    private suspend fun edit(account: Account?, transform: (List<LocalPlaylist>) -> List<LocalPlaylist>) = withContext(Dispatchers.IO) {
        NanStorage.updateJson(FEATURE, account) { raw ->
            JSONArray(transform(decode(raw)).map { list ->
                JSONObject().put("id", list.id).put("title", list.title)
                    .put("videos", JSONArray(list.videos.map(VideoJson::encode)))
                    .put("manualOrder", list.manualOrder?.let { JSONArray(it) })
                    .put("description", list.description)
                    .put("coverFile", list.coverFile)
            })
        }
        revision.update { it + 1 }
    }

    private fun decode(raw: Any?): List<LocalPlaylist> {
        if (raw == null) return emptyList()
        val lists = raw as JSONArray
        return List(lists.length()) { i ->
            val item = lists.getJSONObject(i)
            val videos = item.getJSONArray("videos")
            LocalPlaylist(
                item.getString("id"), item.getString("title"),
                List(videos.length()) { index -> requireNotNull(VideoJson.decode(videos.getJSONObject(index))) },
                item.optJSONArray("manualOrder")?.let { order -> List(order.length(), order::getString) },
                item.optString("description"),
                item.optString("coverFile").takeIf(String::isNotEmpty)
            )
        }
    }
}
