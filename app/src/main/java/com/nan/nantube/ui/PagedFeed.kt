package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nan.nantube.data.Account
import com.nan.nantube.data.Paged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val MAX_CACHED = 8
private const val MAX_AGE_MS = 30 * 60 * 1000L
private const val MIN_NEW = 6
private const val MAX_HOPS = 6
private const val RETRY_MS = 1_500L

private class Snapshot<T>(val items: List<T>, val token: String?, val loadedAt: Long, val index: Int, val offset: Int)

class PagedFeed<T : Any>(
    private val first: suspend (Account?, String) -> Paged<T>,
    private val more: (suspend (Account?, String) -> Paged<T>)? = null,
    private val keyOf: (T) -> Any = { it },
    private val emptyMessage: String? = null,
    private val prepare: (suspend (List<T>) -> Unit)? = null,
    private val instant: ((Account?, String) -> Paged<T>?)? = null,
    private val persist: ((Account?, String, Paged<T>) -> Unit)? = null
) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var failures by mutableIntStateOf(0)
        private set

    var moreTicks by mutableIntStateOf(0)
        private set

    var version by mutableIntStateOf(0)
        private set

    var listState by mutableStateOf(LazyListState())
        private set

    private var currentKey: String? = null
    private var loadedAt = 0L
    private var token: String? = null
    private var job: Job? = null
    private var moreJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cache = object : LinkedHashMap<String, Snapshot<T>>(MAX_CACHED, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Snapshot<T>>) = size > MAX_CACHED
    }

    fun load(account: Account?, arg: String = "", force: Boolean = false, keep: Boolean = false) {
        val key = (account?.id ?: "") + "|" + arg
        if (!force && key == currentKey) return
        stash()
        if (force) cache.clear()
        job?.cancel()
        moreJob?.cancel()
        currentKey = key
        token = null
        loadingMore = false
        error = null

        val saved = cache[key]
        if (!force && saved != null && System.currentTimeMillis() - saved.loadedAt < MAX_AGE_MS) {
            items = saved.items
            version++
            token = saved.token
            loadedAt = saved.loadedAt
            listState = LazyListState(saved.index, saved.offset)
            loading = false
            return
        }

        val keeping = keep && items.isNotEmpty()
        val stale = if (!keeping && !force) try { instant?.invoke(account, arg)?.takeIf { it.items.isNotEmpty() } } catch (_: Exception) { null } else null
        if (!keeping) {
            items = stale?.items?.distinctBy(keyOf) ?: emptyList()
            listState = LazyListState()
        }
        val showingStale = stale != null && !keeping
        loading = !showingStale
        job = scope.launch {
            try {
                var attempt = 0
                while (true) {
                    try {
                        val page = first(account, arg)
                        prepare?.let { p -> val prep = scope.launch { p(page.items) }; kotlinx.coroutines.withTimeoutOrNull(120L) { prep.join() } }
                        val fresh = page.items.distinctBy(keyOf)
                        if (keeping) listState = LazyListState()
                        if (showingStale && listState.firstVisibleItemIndex > 0) {
                            val have = items.map(keyOf).toHashSet()
                            items = items + fresh.filter { have.add(keyOf(it)) }
                        } else {
                            items = fresh
                            if (showingStale) listState = LazyListState()
                        }
                        version++
                        token = page.token
                        loadedAt = System.currentTimeMillis()
                        if (items.isEmpty()) error = emptyMessage ?: tr(TextKey.ThereAreNoVideosAvailable)
                        persist?.let { ps -> scope.launch(Dispatchers.IO) { try { ps(account, arg, page) } catch (_: Exception) {} } }
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures++
                        attempt++
                        kotlinx.coroutines.delay((300L * attempt).coerceAtMost(3_000L))
                    }
                }
            } finally {
                if (isActive) loading = false
            }
        }
    }

    fun loadMore(account: Account?) {
        val next = more ?: return
        val t = token ?: return
        if (loading || loadingMore) return
        loadingMore = true
        moreJob = scope.launch {
            try {
                val seen = items.map(keyOf).toHashSet()
                val fresh = ArrayList<T>()
                var cursor: String? = t
                var hops = 0
                while (cursor != null && fresh.size < MIN_NEW && hops < MAX_HOPS) {
                    val page = next(account, cursor)
                    prepare?.let { p -> scope.launch { p(page.items) } }
                    page.items.filterTo(fresh) { seen.add(keyOf(it)) }
                    cursor = page.token
                    hops++
                }
                if (fresh.isNotEmpty()) items = items + fresh
                token = cursor
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                kotlinx.coroutines.delay(RETRY_MS)
            } finally {
                if (isActive) {
                    loadingMore = false
                    moreTicks++
                }
            }
        }
    }

    suspend fun loadMoreAndWait(account: Account?): List<T> {
        loadMore(account)
        moreJob?.join()
        return items
    }

    fun dispose() = scope.cancel()

    fun update(transform: (List<T>) -> List<T>) {
        items = transform(items)
    }

    private fun stash() {
        val key = currentKey ?: return
        if (loading || items.isEmpty()) return
        cache[key] = Snapshot(items, token, loadedAt, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
    }
}

fun <T : Any> singlePageFeed(
    keyOf: (T) -> Any = { it },
    loader: suspend (Account?, String) -> List<T>
) = PagedFeed(first = { account, arg -> Paged(loader(account, arg), null) }, keyOf = keyOf)

@Composable
fun LoadMoreEffect(listState: LazyListState, itemCount: Int, ticks: Int = 0, onLoadMore: () -> Unit) {
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    val action by rememberUpdatedState(onLoadMore)
    val scrolling = listState.isScrollInProgress
    LaunchedEffect(nearEnd, itemCount, scrolling, ticks) {
        if (nearEnd) action()
    }
}

@Composable
fun PagedBody(feed: PagedFeed<*>, onRetry: () -> Unit, media: Boolean = false, list: @Composable () -> Unit) =
    StatusBody(feed.loading, feed.items.isNotEmpty(), feed.error, onRetry, media, list)

@Composable
fun LoadingFooter() {
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = NanColors.Text, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
    }
}
