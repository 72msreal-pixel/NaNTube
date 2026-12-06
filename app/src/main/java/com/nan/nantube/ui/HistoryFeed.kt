package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nan.nantube.data.Account
import com.nan.nantube.data.playlist.LocalPlaylists
import com.nan.nantube.data.PlaylistRepository
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.HistoryChip
import com.nan.nantube.data.HomeCache
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.VideoDownloads
import com.nan.nantube.data.Paged
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoPage
import com.nan.nantube.data.VideoRepository
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val ROUND = 12

private const val MAX_EMPTY_PAGES = 10

const val MORE_RETRY_MS = 3_000L

private const val CACHE_ITEMS = 20

private const val RELOAD_MS = 30_000L

class HistoryFeed(
    private val forHistory: Boolean = false,
    private val localOnly: Boolean = false,
    private val cacheKey: String? = null,
    private val firstPage: suspend (Account?) -> VideoPage
) {
    private var remoteItems by mutableStateOf<List<VideoItem>>(emptyList())
    val items: List<VideoItem> get() = remoteItems
    var chips by mutableStateOf<List<HistoryChip>>(emptyList())
        private set
    var total by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var moreFailed by mutableStateOf(false)
        private set
    private var continuation by mutableStateOf<String?>(null)
    var loadedKey: String? = null
        private set

    private var removed = emptySet<String>()

    fun seed(account: Account?) {
        val key = cacheKey ?: return
        if (remoteItems.isNotEmpty()) return
        HomeCache.read(account, key, Long.MAX_VALUE)?.let { remoteItems = it.items }
    }

    fun remove(account: Account?, id: String) {
        if (loadedKey != null && loadedKey != account?.id) return
        removed = removed + id
        remoteItems = remoteItems.filterNot { it.id == id }
    }

    val hasMore: Boolean get() = continuation != null

    var classifying by mutableStateOf(false)
        private set

    suspend fun classifyShorts() {
        if (remoteItems.none { ShortDetector.needsCheck(it) }) return
        classifying = true
        try {
            val tried = HashSet<String>()
            while (true) {
                val todo = remoteItems.filter { it.id !in tried && ShortDetector.needsCheck(it) }.take(ROUND)
                if (todo.isEmpty()) break
                tried.addAll(todo.map { it.id })
                val found = ShortDetector.check(todo.map { it.id })
                if (found.values.any { it }) {
                    remoteItems = remoteItems.map { v -> if (found[v.id] == true && !v.isShort) v.copy(isShort = true) else v }
                }
            }
        } finally {
            classifying = false
        }
    }

    suspend fun classifyMusic() {
        if (remoteItems.none { MusicDetector.needsCheck(it) }) return
        val tried = HashSet<String>()
        while (true) {
            val todo = remoteItems.filter { it.id !in tried && MusicDetector.needsCheck(it) }.take(ROUND)
            if (todo.isEmpty()) break
            tried.addAll(todo.map { it.id })
            val found = MusicDetector.check(todo.map { it.id })
            if (found.values.any { it }) {
                remoteItems = remoteItems.map { v -> if (found[v.id] == true && !v.music) v.copy(music = true) else v }
            }
        }
    }

    suspend fun refresh(account: Account?, silent: Boolean = false) {
        val key = account?.id ?: ""
        if (loadedKey != null && loadedKey != key) {
            remoteItems = emptyList()
            removed = emptySet()
            chips = emptyList()
            continuation = null
        }
        if (!silent) {
            loading = true
            error = null
        }
        val before = remoteItems
        try {
            var attempt = 0
            while (true) {
                try {
                    val page = firstPage(account)
                    val fresh = page.items.filterNot { it.id in removed }.map(ShortDetector::applyCached).map(MusicDetector::applyCached)
                    val freshIds = fresh.map { it.id }
                    val loadedMore = remoteItems.size > fresh.size
                    if (!silent || !loadedMore) {
                        if (!silent || freshIds != remoteItems.map { it.id }) {
                            if (!localOnly) ChannelAvatars.prefetchFor(page.items)
                            remoteItems = fresh
                            continuation = page.continuation
                            total = page.total
                        }
                    } else if (freshIds != remoteItems.take(fresh.size).map { it.id }) {
                        if (!localOnly) ChannelAvatars.prefetchFor(page.items)
                        val head = freshIds.toHashSet()
                        remoteItems = fresh + remoteItems.filter { it.id !in head }
                        total = page.total
                    }
                    if (page.chips.isNotEmpty() || loadedKey != key) chips = page.chips
                    loadedKey = key
                    if (cacheKey != null && remoteItems !== before) {
                        HomeCache.write(account, cacheKey, Paged(remoteItems.take(CACHE_ITEMS), null), keepShorts = true)
                    }
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (silent) break
                    if (localOnly) {
                        error = tr(TextKey.UnableToReadPlaylist)
                        break
                    }
                    attempt++
                    kotlinx.coroutines.delay((800L * attempt).coerceAtMost(4_000L))
                }
            }
        } finally {
            if (!silent) loading = false
        }
    }

    suspend fun loadMore(account: Account?) {
        var token = continuation ?: return
        if (loading || loadingMore) return
        loadingMore = true
        try {
            var emptyPages = 0
            while (true) {
                val page = VideoRepository.continuePage(account, token, history = forHistory)
                ChannelAvatars.prefetchFor(page.items, 2_000L)
                val seen = remoteItems.mapTo(HashSet()) { it.id }
                val added = page.items.filter { it.id !in removed && seen.add(it.id) }.map(ShortDetector::applyCached).map(MusicDetector::applyCached)
                val next = page.continuation?.takeIf { it != token }
                moreFailed = false
                if (added.isNotEmpty()) {
                    remoteItems = remoteItems + added
                    continuation = next
                    return
                }
                emptyPages++
                if (next == null || emptyPages >= MAX_EMPTY_PAGES) {
                    continuation = null
                    return
                }
                token = next
                continuation = next
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            moreFailed = true
        } finally {
            loadingMore = false
        }
    }
}

class LibraryCovers {
    var covers by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var music by mutableStateOf<Set<String>>(emptySet())
        private set
    private var key: String? = null
    private var loadedAt = 0L

    fun seed(account: Account?) {
        if (account == null || key != null) return
        key = account.id
        val saved = HomeCache.readJson(account, CACHE_KEY, Long.MAX_VALUE) ?: return
        saved.optJSONObject("covers")?.let { o -> covers = o.keys().asSequence().associateWith { o.getString(it) } }
        saved.optJSONArray("music")?.let { a -> music = (0 until a.length()).map { a.getString(it) }.toSet() }
    }

    suspend fun load(account: Account?, context: Context) {
        val k = account?.id ?: ""
        if (key != k) {
            covers = emptyMap()
            music = emptySet()
            key = k
            loadedAt = 0L
        }
        if (account == null) return
        val now = SystemClock.elapsedRealtime()
        val withRemote = now - loadedAt >= RELOAD_MS
        if (withRemote) loadedAt = now
        coroutineScope {
            (if (withRemote) REMOTE + LOCAL else LOCAL).forEach { list -> launch { fetch(list, account, context) } }
        }
        HomeCache.writeJson(account, CACHE_KEY, JSONObject().put("covers", JSONObject(covers)).put("music", JSONArray(music.toList())))
    }

    private suspend fun fetch(list: String, account: Account, context: Context) {
        val items = try {
            when (list) {
                LIST_DOWNLOADS -> VideoDownloads.page(context, account).items
                LIST_COMMENTS -> withContext(Dispatchers.IO) {
                    SavedComments.all(account).mapNotNull { it.optString("video").takeIf(String::isNotBlank) }
                        .map { VideoItem(it, "", null, null, null, false) }
                }
                else -> page(list, account).items
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        covers = items.firstOrNull()?.let { covers + (list to it.coverThumbnail) } ?: (covers - list)
        if (list == LIST_SOUNDS || (isRemote(list) && items.map(MusicDetector::applyCached).any { it.isMusic })) music = music + list
    }

    companion object {
        private const val CACHE_KEY = "library_covers"

        const val LIST_LIKED = "liked"
        const val LIST_LATER = "later"
        const val LIST_UPLOADS = "uploads"
        const val LIST_DOWNLOADS = "downloads"
        const val LIST_SOUNDS = "sounds"
        const val LIST_COMMENTS = "comments"

        private val REMOTE = listOf(LIST_LIKED, LIST_LATER, LIST_UPLOADS, LIST_SOUNDS)

        private val LOCAL = listOf(LIST_DOWNLOADS, LIST_COMMENTS)

        fun isRemote(list: String) = list in REMOTE

        fun isLocal(list: String) = list in LOCAL || LocalPlaylists.owns(list)

        suspend fun page(list: String, account: Account?): VideoPage = when (list) {
            LIST_LIKED -> VideoRepository.playlistPage(account, "LL")
            LIST_LATER -> VideoRepository.playlistPage(account, "WL")
            LIST_SOUNDS -> VideoRepository.playlistPage(account, PlaylistRepository.SOUNDS)
            else -> when {
                LocalPlaylists.owns(list) -> LocalPlaylists.page(account, list)
                list.startsWith(OpenList.PUBLIC_PREFIX) -> VideoRepository.playlistPage(account, list.removePrefix(OpenList.PUBLIC_PREFIX).removePrefix("VL"), guestOk = true)
                else -> VideoRepository.uploadsPage(account)
            }
        }
    }
}
