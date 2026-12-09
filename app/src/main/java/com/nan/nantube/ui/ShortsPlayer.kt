@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nan.nantube.ui

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.text.AnnotatedString
import android.content.Intent
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ThumbsUp
import com.nan.nantube.R
import com.nan.nantube.data.Account
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.ui.incognito.IncognitoShortsBody
import com.nan.nantube.data.Connectivity
import com.nan.nantube.data.CaptionCue
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.SearchResult
import com.nan.nantube.data.ShortDescription
import com.nan.nantube.data.ShortInfo
import com.nan.nantube.data.ShortsCaptions
import com.nan.nantube.data.ShortsFeedback
import com.nan.nantube.data.ShortsMedia
import com.nan.nantube.data.LikeCounts
import com.nan.nantube.data.ShortsPlayback
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.ShortsSeen
import com.nan.nantube.ui.general.PlayerStats
import com.nan.nantube.ui.general.StatsOverlay
import com.nan.nantube.data.time.WatchTime
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoRepository
import com.nan.nantube.data.WatchHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object ShortsViewer {
    var items by mutableStateOf<List<VideoItem>?>(null)
        private set
    var serial by mutableIntStateOf(0)
        private set

    var start by mutableIntStateOf(0)
        private set

    fun open(list: List<VideoItem>, startAt: Int = 0) {
        items = list
        start = startAt.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        serial++
    }

    fun close() {
        items = null
    }
}

object ShortsSheet {
    var open by mutableStateOf(false)
}

private enum class ShortPanel { Description, Menu, Transcript, Comments }

private const val SHEET_PEEK = 0.62f
private const val SHEET_FULL = 0.92f

class ShortsTabState {
    var page by mutableIntStateOf(0)

    var epoch by mutableIntStateOf(0)
    var loadedEpoch = 0

    var pageVersion = -1

    fun pageFor(version: Int) = if (version == pageVersion) page else 0

    fun refresh() {
        epoch++
    }
}

fun shortsFeed() = PagedFeed(
    first = { account, _ -> VideoRepository.shortsPage(account).also { ShortsPool.preloadHead(account, it.items) } },
    more = { account, token -> VideoRepository.shortsMore(account, token) },
    keyOf = { it: VideoItem -> it.id }
)

@Composable
fun ShortsFeedScreen(
    feed: PagedFeed<VideoItem>,
    state: ShortsTabState,
    account: Account?,
    onSearch: () -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit
) {
    if (PrivacyPrefs.incognito) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            ShortsHeader(onBack = null, onSearch = onSearch, hasVideo = false)
            IncognitoShortsBody(Modifier.weight(1f))
        }
        return
    }
    LaunchedEffect(account?.id, state.epoch) {
        val force = state.epoch != state.loadedEpoch
        state.loadedEpoch = state.epoch
        feed.load(account, force = force, keep = force)
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        ShortsHeader(
            onBack = null,
            onSearch = onSearch,
            hasVideo = feed.items.getOrNull(state.pageFor(feed.version)) != null
        )
        QuietFeedRetry(feed, account)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (feed.items.isEmpty() && feed.error != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ShortSpinner() }
            else PagedBody(feed, onRetry = { feed.load(account, force = true) }, media = true) {
                YtPullRefresh(feed.loading, onRefresh = { state.refresh() }) {
                    key(feed.version) {
                        ShortsPager(
                            items = feed.items,
                            startPage = state.pageFor(feed.version),
                            account = account,
                            active = ShortsViewer.items == null,
                            bottomInset = false,
                            onPage = { state.page = it; state.pageVersion = feed.version },
                            onNearEnd = { feed.loadMore(account) },
                            onSave = onSaveToPlaylist
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ShortsViewerOverlay(account: Account?, onSearch: () -> Unit, onSave: (VideoItem) -> Unit) {
    val initial = ShortsViewer.items ?: return
    val serial = ShortsViewer.serial
    key(serial) {
        var list by remember { mutableStateOf(initial) }
        var token by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var feedStarted by remember { mutableStateOf(false) }
        val startAt = ShortsViewer.start
        var page by remember { mutableIntStateOf(startAt) }
        val scope = rememberCoroutineScope()

        fun append(items: List<VideoItem>) {
            val seen = list.map { it.id }.toHashSet()
            list = list + items.filter { seen.add(it.id) }
        }

        LaunchedEffect(Unit) {
            if (initial.size - startAt >= 5) return@LaunchedEffect
            feedStarted = true
            try {
                val first = VideoRepository.shortsPage(account)
                append(first.items)
                token = first.token
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        Column(Modifier.fillMaxSize().background(Color.Black).blockTouchThrough()) {
            ShortsHeader(
                onBack = { ShortsViewer.close() },
                onSearch = onSearch,
                hasVideo = list.getOrNull(page) != null
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ShortsPager(
                    items = list,
                    startPage = startAt,
                    account = account,
                    active = true,
                    bottomInset = true,
                    onPage = { page = it },
                    onNearEnd = {
                        val t = token
                        if (t == null && !feedStarted && !busy) {
                            feedStarted = true
                            busy = true
                            scope.launch {
                                try {
                                    val first = VideoRepository.shortsPage(account)
                                    append(first.items)
                                    token = first.token
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                } finally {
                                    busy = false
                                }
                            }
                        } else if (t != null && !busy) {
                            busy = true
                            scope.launch {
                                try {
                                    val next = VideoRepository.shortsMore(account, t)
                                    append(next.items)
                                    token = next.token?.takeIf { next.items.isNotEmpty() }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    onSave = onSave
                )
            }
        }
    }
}

private const val FIRST_FRAME_TIMEOUT_MS = 9_000L

private const val DETAILS_TIMEOUT_MS = 6_000L

private const val DETAILS_POLL_MS = 1_000L

private const val DETAILS_AHEAD = 3

private const val MAX_ZOOM_ASPECT = 0.72f

private const val FEED_RETRY_MS = 4_000L

private const val MAX_AUTO_RECOVERY = 4

@Composable
private fun ShortsPager(
    items: List<VideoItem>,
    startPage: Int,
    account: Account?,
    active: Boolean,
    bottomInset: Boolean,
    onPage: (Int) -> Unit,
    onNearEnd: () -> Unit,
    onSave: (VideoItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = startPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    val page = pagerState.settledPage
    val latest by rememberUpdatedState(items)

    remember(account?.id) { ShortsPool.bind(context, account) }
    DisposableEffect(Unit) { onDispose { ShortsPool.pagerGone() } }

    var userPaused by remember { mutableStateOf(false) }
    var flashTick by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var tick by remember { mutableIntStateOf(0) }
    val likeTexts = remember(account?.id) { mutableStateMapOf<String, String>() }
    var notifyFor by remember { mutableStateOf<SearchResult.Channel?>(null) }
    var subBusy by remember { mutableStateOf(false) }
    val likeEffect = rememberTapEffect()
    val subEffect = rememberTapEffect()
    val liked = remember(account?.id) { mutableStateMapOf<String, Boolean>() }
    val infos = remember(account?.id) { mutableStateMapOf<String, ShortInfo>() }
    fun isLiked(id: String): Boolean = liked[id] ?: false
    val commentCounts = remember { mutableStateMapOf<String, String>() }
    val settled = remember(account?.id) { mutableStateMapOf<String, Boolean>() }
    val settling = remember(account?.id) { HashSet<String>() }
    val pausedNow by rememberUpdatedState(userPaused)
    val sheet = remember { PanelSheet(scope, SHEET_PEEK, SHEET_FULL) }
    var panel by remember { mutableStateOf<ShortPanel?>(null) }
    var boxHeight by remember { mutableIntStateOf(0) }
    var gapBelowPx by remember { mutableIntStateOf(0) }
    val imeBottomPx = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    val imeOverlapPx = if (panel == ShortPanel.Comments) (imeBottomPx - gapBelowPx).coerceAtLeast(0) else 0
    val hostView = androidx.compose.ui.platform.LocalView.current
    val sheetFraction = sheet.fraction

    fun openSheet(kind: ShortPanel) {
        panel = kind
        sheet.open()
    }

    fun closeSheet() = sheet.close { panel = null }

    LaunchedEffect(active) {
        if (panel != null && !active) {
            sheet.snapClosed()
            panel = null
        }
    }
    LaunchedEffect(ShortsChrome.menuRequest, active) {
        if (ShortsChrome.menuRequest && active) {
            ShortsChrome.menuRequest = false
            openSheet(ShortPanel.Menu)
        }
    }
    val clean = ShortsChrome.clean && active
    LaunchedEffect(active) { if (!active) ShortsChrome.reset() }
    DisposableEffect(Unit) { onDispose { ShortsChrome.reset() } }
    LaunchedEffect(panel, active) { ShortsSheet.open = panel != null && active }
    DisposableEffect(Unit) { onDispose { ShortsSheet.open = false } }
    BackHandler(enabled = panel != null) { closeSheet() }
    BackHandler(enabled = clean) { ShortsChrome.clean = false }

    val curVideo = items.getOrNull(page)
    val curSlot = curVideo?.let { ShortsPool.slot(it.id) }

    val shownPaused = userPaused || curSlot?.externalPaused == true
    LaunchedEffect(active, curVideo?.id, shownPaused) {
        if (!active) return@LaunchedEffect
        PipState.shortId = curVideo?.id
        PipState.video = curVideo
        PipState.playing = !shownPaused
    }
    DisposableEffect(active) {
        val controls = if (active) PipControls(
            prev = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
            next = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost((latest.size - 1).coerceAtLeast(0))) } },
            toggle = {
                val id = latest.getOrNull(pagerState.currentPage)?.id
                if (id != null && ShortsPool.slot(id)?.externalPaused == true) ShortsPool.setActive(id, true) else userPaused = !userPaused
            }
        ) else null
        if (controls != null) {
            PipState.controls = controls
            PipState.snapshot = { latest to pagerState.currentPage }
        }
        onDispose {
            if (controls != null && PipState.controls === controls) {
                PipState.controls = null
                PipState.snapshot = null
                PipState.shortId = null
                PipState.video = null
                PipState.playing = false
            }
        }
    }
    LaunchedEffect(PipState.miniRequest, active) {
        if (PipState.miniRequest && active) {
            PipState.miniRequest = false
            ShortsMini.start(latest, pagerState.currentPage)
        }
    }
    var wasInPip by remember { mutableStateOf(false) }
    var cleanBeforePip by remember { mutableStateOf(false) }
    LaunchedEffect(PipState.inPip, active) {
        if (!active) return@LaunchedEffect
        if (PipState.inPip) {
            wasInPip = true
            cleanBeforePip = ShortsChrome.clean
            ShortsChrome.clean = true
            if (panel != null) {
                sheet.snapClosed()
                panel = null
            }
        } else if (wasInPip) {
            wasInPip = false
            ShortsChrome.clean = cleanBeforePip
        }
    }
    val curMeta = curVideo?.let { ShortsPlayback.meta(it.id) }
    val curSettled = curVideo != null && settled[curVideo.id] == true
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(PipState.returnId, active) {
        val id = PipState.returnId ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        val at = latest.indexOfFirst { it.id == id }
        if (at >= 0 && at != pagerState.currentPage) pagerState.scrollToPage(at)
        PipState.returnId = null
    }

    LaunchedEffect(page, active, items.size, account?.id) {
        val list = latest
        if (!active) {
            if (!ShortsMini.open) ShortsPool.pauseAll()
            return@LaunchedEffect
        }
        onPage(page)
        if (page >= list.size - 4) onNearEnd()
        ShortsPool.window(listOfNotNull(list.getOrNull(page), list.getOrNull(page + 1), list.getOrNull(page - 1)))
        list.getOrNull(page + 2)?.let { ShortsPlayback.warm(context, account, it, bytes = false) }
    }
    LaunchedEffect(page) { userPaused = false }

    val dragged by pagerState.interactionSource.collectIsDraggedAsState()
    val leaving by remember(pagerState) { derivedStateOf { !dragged && pagerState.targetPage != pagerState.settledPage } }

    LaunchedEffect(page, active, userPaused, curSettled, curSlot, tick, leaving, ShortsMini.open, PipState.returnId) {
        if (ShortsMini.open) return@LaunchedEffect
        if (PipState.returnId != null) return@LaunchedEffect
        ShortsPool.setActive(if (active) curVideo?.id else null, active && !userPaused && curSettled && !leaving)
    }

    suspend fun fillDetails(video: VideoItem) {
        var firstRound = true
        while (true) {
            if (!firstRound) delay(DETAILS_POLL_MS)
            val descAsk = if (firstRound) ShortsPlayback.description(video.id) else null
            val info = try {
                ShortsPlayback.info(context, account, video).await().also { infos[video.id] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                infos[video.id]
            }
            info?.comments?.let { commentCounts[video.id] = it }
            if (commentCounts[video.id] == null) {
                try {
                    ShortsPlayback.commentCount(video.id).await()?.let { commentCounts[video.id] = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            if (likeTexts[video.id] == null) {
                val likes = LikeCounts.raw(video.id) ?: info?.likes ?: try {
                    ShortsPlayback.description(video.id).await()?.likesText
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                likes?.let { likeTexts[video.id] = LikeCounts.remember(video.id, it) }
            }
            if (descAsk != null) {
                try {
                    descAsk.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            if (firstRound) {
                firstRound = false
                settled[video.id] = true
                settling.remove(video.id)
            }
            if (likeTexts[video.id] != null && commentCounts[video.id] != null) return
        }
    }

    fun likeLabel(video: VideoItem): String? {
        val id = video.id
        if (likeTexts[id] != null) return LikeCounts.show(id, isLiked(id)) ?: likeTexts[id]
        return infos[id]?.likes
    }

    val fills = remember(account?.id) { HashMap<String, Job>() }
    LaunchedEffect(page, items.size, account?.id) {
        val wanted = (page - 1 until page + DETAILS_AHEAD).mapNotNull { latest.getOrNull(it)?.id }.toHashSet()
        val gone = fills.keys.filter { it !in wanted }
        gone.forEach { fills.remove(it)?.cancel() }
        for (i in page until page + DETAILS_AHEAD) {
            val video = latest.getOrNull(i) ?: break
            if (fills.containsKey(video.id)) continue
            fills[video.id] = scope.launch {
                launch {
                    delay(DETAILS_TIMEOUT_MS)
                    settled[video.id] = true
                    settling.remove(video.id)
                }
                fillDetails(video)
            }
        }
    }

    LaunchedEffect(curVideo?.id, curSlot?.frame) { if (curSlot?.frame == true) ShortsSeen.add(curVideo?.id) }
    LaunchedEffect(curVideo?.id, active) {
        val id = curVideo?.id ?: return@LaunchedEffect
        if (active && panel == null && SavedComments.hasVideo(account, id)) openSheet(ShortPanel.Comments)
    }

    LaunchedEffect(curVideo?.id, account?.id, active, tick) {
        val id = curVideo?.id
        if (active && id != null && account != null) {
            val clickedBefore = liked[id]
            val status = ShortsPlayback.likeStatus(account, id)
            if (status != null && liked[id] == clickedBefore) {
                liked[id] = status
                LikeCounts.noteState(id, status)
            }
        }
    }

    LaunchedEffect(curVideo?.id, curSlot, account?.id, active) {
        val video = curVideo ?: return@LaunchedEffect
        val slot = curSlot ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        WatchHistory.track(account, video.copy(isShort = true)) {
            if (!slot.released && slot.frame && (slot.player.isPlaying || slot.ended)) {
                WatchHistory.Playback(slot.player.currentPosition / 1000f,
                    slot.player.duration.takeIf { it > 0 }?.let { it / 1000f })
            } else null
        }
    }

    val slotNow by rememberUpdatedState(curSlot)
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        WatchTime.track(true, { slotNow?.let { !it.released && it.frame && it.player.isPlaying } == true }) {
            slotNow?.player?.playWhenReady = false
        }
    }

    LaunchedEffect(curSlot, curSlot?.frame) {
        val slot = curSlot
        if (slot == null || !slot.frame) {
            progress = 0f
            return@LaunchedEffect
        }
        while (true) {
            val duration = slot.player.duration
            progress = if (duration > 0) (slot.player.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
            if (ShortsChrome.captionKey != null || panel == ShortPanel.Transcript) positionMs = slot.player.currentPosition
            delay(100)
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun like(video: VideoItem) {
        if (account == null) return toast(tr(TextKey.PleaseLogInToLikeTheVideo))
        val now = !isLiked(video.id)
        LikeCounts.noteState(video.id, !now)
        liked[video.id] = now
        likeEffect.play(burst = now)
        scope.launch {
            try {
                ShortsPlayback.like(account, video.id, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                liked[video.id] = !now
                toast(e.shortMessage ?: tr(TextKey.DonTLikeTheVideo))
            }
        }
    }

    fun setSubscribed(channel: SearchResult.Channel, subscribe: Boolean) {
        if (account == null) return toast(tr(TextKey.PleaseLogInToSubscribeToThe))
        if (subBusy) return
        subBusy = true
        scope.launch {
            try {
                ChannelSubscriptions.set(account, channel, subscribe)
                if (subscribe) subEffect.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.shortMessage ?: tr(TextKey.RegistrationStatusCannotBeChanged))
            } finally {
                subBusy = false
            }
        }
    }

    fun share(video: VideoItem) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, video.watchUrl)
        try {
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    var cues by remember { mutableStateOf<List<CaptionCue>>(emptyList()) }
    val captionKey = ShortsChrome.captionKey
    LaunchedEffect(curVideo?.id, curSlot?.ready, captionKey) {
        cues = emptyList()
        val id = curVideo?.id ?: return@LaunchedEffect
        if (captionKey == null || curSlot?.ready != true) return@LaunchedEffect
        val tracks = ShortsPlayback.meta(id)?.captionTracks.orEmpty()
        val track = ShortsCaptions.pick(tracks, captionKey) ?: return@LaunchedEffect
        try {
            cues = ShortsCaptions.load(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, e.message?.takeIf { it.startsWith(tr(TextKey.UnableToLoadSubtitles)) } ?: tr(TextKey.UnableToLoadSubtitles), Toast.LENGTH_LONG).show()
        }
    }
    val captionText by remember {
        androidx.compose.runtime.derivedStateOf { if (cues.isEmpty()) null else ShortsCaptions.textAt(cues, positionMs) }
    }

    val reading = false
    LaunchedEffect(reading) { ShortsPool.hold(reading) }
    DisposableEffect(Unit) { onDispose { ShortsPool.hold(false) } }
    val finished = ShortsPool.autoScroll && !reading && curSlot?.ended == true
    LaunchedEffect(finished, page) {
        if (finished && page + 1 < latest.size) {
            delay(AUTO_SWIPE_TAIL_MS)
            pagerState.animateScrollToPage(page + 1)
        }
    }
    LaunchedEffect(boxHeight) {
        delay(50)
        if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) pagerState.scrollToPage(pagerState.currentPage)
    }
    val scrolling = pagerState.isScrollInProgress
    LaunchedEffect(scrolling) {
        if (scrolling) return@LaunchedEffect
        delay(50)
        if (pagerState.currentPageOffsetFraction != 0f) pagerState.animateScrollToPage(pagerState.currentPage)
    }

    fun sendFeedback(kind: ShortsFeedback.Kind) {
        val video = curVideo ?: return
        closeSheet()
        scope.launch {
            try {
                ShortsFeedback.send(account, video, kind)
                ShortsSeen.add(video.id)
                toast(
                    if (kind == ShortsFeedback.Kind.NOT_INTERESTED) tr(TextKey.VideoRemovedFromRecommendations)
                    else tr(TextKey.WeWillNoLongerRecommendThisChannel)
                )
                if (page + 1 < latest.size) pagerState.animateScrollToPage(page + 1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(
                    if (e is IllegalStateException || e is IllegalArgumentException) e.message ?: tr(TextKey.UnableToSendToYoutubePleaseTry)
                    else tr(TextKey.UnableToSendToYoutubePleaseTry)
                )
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).onSizeChanged { boxHeight = it.height }
            .onGloballyPositioned { c ->
                val bottom = c.positionInWindow().y + c.size.height
                gapBelowPx = (hostView.rootView.height - bottom).toInt().coerceAtLeast(0)
            }
    ) {
        if (items.isNotEmpty()) {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = panel == null,
                beyondViewportPageCount = 1,
                key = { index -> items.getOrNull(index)?.id ?: index }
            ) { index ->
                val video = items[index]
                val current = index == page
                val info = infos[video.id]
                val channel = info?.toChannel()
                    ?: ChannelSubscriptions.placeholder(account, ShortsPlayback.meta(video.id)?.channelId ?: video.channelId, video.channel)
                ShortPage(
                    video = video,
                    current = current,
                    slot = ShortsPool.slot(video.id),
                    likes = likeLabel(video),
                    detailsReady = settled[video.id] == true,
                    sheetFraction = sheetFraction,
                    clean = clean,
                    onTitle = { openSheet(ShortPanel.Description) },
                    paused = userPaused || ShortsPool.slot(video.id)?.externalPaused == true,
                    progress = progress,
                    bottomInset = bottomInset,
                    liked = isLiked(video.id),
                    likeEffect = if (current) likeEffect else null,
                    subEffect = if (current) subEffect else null,
                    account = account,
                    info = info,
                    commentCount = info?.comments ?: commentCounts[video.id],
                    channel = channel,
                    subscribed = channel != null && ChannelSubscriptions.isSubscribed(account, channel),
                    flashTick = flashTick,
                    onTap = {
                        if (ShortsPool.slot(video.id)?.externalPaused == true) ShortsPool.setActive(video.id, true)
                        else userPaused = !userPaused
                        flashTick++
                    },
                    onLike = { like(video) },
                    onComments = { openSheet(ShortPanel.Comments) },
                    onSave = { onSave(video) },
                    onShare = { share(video) },
                    onSubscribe = {
                        when {
                            channel == null -> toast(tr(TextKey.LoadingChannelInformation))
                            account == null -> toast(tr(TextKey.PleaseLogInToSubscribeToThe))
                            ChannelSubscriptions.isSubscribed(account, channel) -> notifyFor = channel
                            else -> setSubscribed(channel, true)
                        }
                    }
                )
            }
        }

        if (sheetFraction == 0f) captionText?.let { text ->
            CaptionOverlay(
                text,
                Modifier.align(Alignment.BottomCenter)
                    .then(if (bottomInset) Modifier.navigationBarsPadding() else Modifier)
                    .padding(start = 16.dp, end = 72.dp, bottom = 150.dp)
            )
        }

        if (PlayerStats.shown && curVideo != null && !PipState.inPip) curSlot?.let {
            StatsOverlay(it.player, curVideo.id, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 48.dp))
        }

        if (clean && sheetFraction == 0f && !PipState.inPip) {
            CleanRestoreButton(
                onClick = { ShortsChrome.clean = false },
                modifier = Modifier.align(Alignment.BottomEnd)
                    .then(if (bottomInset) Modifier.navigationBarsPadding() else Modifier)
                    .padding(end = 12.dp, bottom = 14.dp)
            )
        }

        val openPanel = panel
        if (openPanel != null && curVideo != null) {
            DraggablePanel(
                fraction = sheetFraction,
                onDrag = { sheet.drag(it, boxHeight) },
                onRelease = { sheet.settle(it) { panel = null } },
                modifier = Modifier.align(Alignment.BottomCenter),
                liftPx = imeOverlapPx
            ) {
                key(curVideo.id) { when (openPanel) {
                    ShortPanel.Description -> ProvideCommentSeek({ curSlot?.player?.duration ?: 0L }, { curSlot?.player?.seekTo(it) }) {
                        ShortDescriptionContent(
                            video = curVideo,
                            info = infos[curVideo.id],
                            likesHint = likeLabel(curVideo),
                            bottomInset = true,
                            onClose = { closeSheet() }
                        )
                    }
                    ShortPanel.Menu -> ShortsMenuContent(
                        tracks = curMeta?.captionTracks.orEmpty(),
                        qualities = ShortsPlayback.qualities(curVideo.id),
                        playingQuality = ShortsPool.playingQuality(curVideo.id),
                        audios = ShortsPlayback.audioChoices(curVideo.id),
                        playingAudio = ShortsPool.playingAudio(curVideo.id),
                        onDescription = { openSheet(ShortPanel.Description) },
                        onTranscript = { openSheet(ShortPanel.Transcript) },
                        onClean = {
                            closeSheet()
                            ShortsChrome.clean = true
                        },
                        onDownload = {
                            closeSheet()
                            DownloadPanel.open(curVideo, account)
                        },
                        onPip = { PipState.request() },
                        onNotInterested = { sendFeedback(ShortsFeedback.Kind.NOT_INTERESTED) },
                        onDontRecommend = { sendFeedback(ShortsFeedback.Kind.DONT_RECOMMEND_CHANNEL) },
                        onDismiss = { closeSheet() }
                    )
                    ShortPanel.Comments -> ProvideCommentSeek({ curSlot?.player?.duration ?: 0L }, { curSlot?.player?.seekTo(it) }) {
                        ShortChatContent(video = curVideo, account = account, imeOverlapPx = imeOverlapPx, onClose = { closeSheet() })
                    }
                    ShortPanel.Transcript -> TranscriptContent(
                        tracks = curMeta?.captionTracks.orEmpty(),
                        positionMs = positionMs,
                        onSeek = { ms ->
                            curSlot?.player?.seekTo(ms)
                            userPaused = false
                        },
                        onClose = { closeSheet() }
                    )
                } }
            }
        }

        notifyFor?.let { ch ->
            NotificationSheet(
                ch = ch,
                account = account,
                onDismiss = { notifyFor = null },
                onUnsubscribe = { notifyFor = null; setSubscribed(ch, false) }
            )
        }
    }
}

private val KNOB_SIZE = 10.dp

private val ShortShadow = TextStyle(shadow = Shadow(color = Color(0x80000000), offset = Offset(0f, 1f), blurRadius = 4f))
private val LikedRed = Color(0xFFFF3B47)

@Composable
private fun ShortsHeader(
    onBack: (() -> Unit)?,
    onSearch: () -> Unit,
    hasVideo: Boolean
) {
    if (PipState.inPip) return
    Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding().height(48.dp)) {
        if (!ShortsChrome.clean) {
            Row(Modifier.fillMaxSize().sideInsets().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) TopIcon(IconArrowLeft, onBack)
                Spacer(Modifier.weight(1f))
                if (hasVideo) TopIcon(PipIcon) { PipState.request() }
                TopIcon(YtSearch, onSearch)
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    MoreButton(width = 36.dp, tint = Color.White) { if (hasVideo) ShortsChrome.menuRequest = true }
                }
            }
        }
    }
}

@Composable
private fun Modifier.sideInsets(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

@Composable
private fun ShortSpinner(modifier: Modifier = Modifier) {
    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = modifier.size(36.dp))
}

@Composable
private fun QuietFeedRetry(feed: PagedFeed<VideoItem>, account: Account?) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Connectivity.start(context) }
    val tick = Connectivity.tick
    var seenTick by remember { mutableIntStateOf(tick) }
    val stuck = feed.items.isEmpty() && feed.error != null && !feed.loading
    LaunchedEffect(stuck, tick) {
        if (!stuck) return@LaunchedEffect
        if (tick == seenTick) delay(FEED_RETRY_MS) else seenTick = tick
        feed.load(account, force = true)
    }
}

@Composable
private fun TopIcon(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).plainClickable(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = Color.White)
    }
}

@Composable
private fun ShortPage(
    video: VideoItem,
    current: Boolean,
    slot: ShortSlot?,
    likes: String?,
    detailsReady: Boolean,
    sheetFraction: Float,
    clean: Boolean,
    onTitle: () -> Unit,
    paused: Boolean,
    progress: Float,
    bottomInset: Boolean,
    liked: Boolean,
    account: Account?,
    info: ShortInfo?,
    commentCount: String?,
    channel: SearchResult.Channel?,
    subscribed: Boolean,
    flashTick: Int,
    onTap: () -> Unit,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onSubscribe: () -> Unit,
    likeEffect: TapEffectState? = null,
    subEffect: TapEffectState? = null
) {
    val context = LocalContext.current
    val ready = slot?.frame == true
    val buffering = slot?.buffering == true
    val error = slot?.error
    val vertical = slot?.vertical ?: true
    LaunchedEffect(slot, slot?.ready) {
        if (slot != null && slot.ready && !slot.frame) {
            delay(400)
            if (!slot.frame) slot.player.seekTo(slot.player.currentPosition)
        }
    }
    val meta = ShortsPlayback.meta(video.id)
    val inset = if (bottomInset) Modifier.navigationBarsPadding() else Modifier
    val author = info?.author ?: meta?.author ?: video.channel
    val channelId = info?.channelId ?: meta?.channelId ?: video.channelId
    val title = info?.title ?: meta?.title ?: video.title
    val showSubscribe = info == null || channel != null
    var scrub by remember { mutableStateOf<Float?>(null) }
    var knobBoost by remember { mutableFloatStateOf(0f) }
    var lastMove by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lastMove) {
        delay(120)
        knobBoost = 0f
    }
    val knobScale by animateFloatAsState(1f + knobBoost * 1.2f, label = "knob")
    fun scrubTo(fraction: Float) {
        scrub = fraction.coerceIn(0f, 1f)
    }
    fun commitScrub() {
        val f = scrub ?: return
        scrub = null
        val player = slot?.player ?: return
        if (player.duration > 0) player.seekTo((player.duration * f).toLong())
    }
    val chrome = !clean && scrub == null

    val flash = remember { PlayFlash() }
    val firstTick = remember { flashTick }
    LaunchedEffect(flashTick) {
        if (flashTick != firstTick && current) flash.show(playing = !paused)
    }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val zoom = vertical && sheetFraction == 0f && (boxSize.height == 0 || boxSize.width.toFloat() / boxSize.height < MAX_ZOOM_ASPECT)

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { boxSize = it }.pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) }) {
        val videoArea = Modifier.fillMaxWidth().fillMaxHeight(1f - sheetFraction)
        AsyncImage(
            model = video.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = videoArea
        )
        if (slot != null) {
            val holder = remember { arrayOfNulls<PlayerView>(1) }
            DisposableEffect(Unit) { onDispose { holder[0]?.player = null } }
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.shorts_player_view, null) as PlayerView).also {
                        holder[0] = it
                        it.player = slot.player
                    }
                },
                update = {
                    it.player = slot.player
                    it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                },
                modifier = videoArea
            )
        }

        if (!detailsReady) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = video.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (sheetFraction == 0f && chrome) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
        )

        Box(videoArea.align(Alignment.TopCenter), contentAlignment = Alignment.Center) { PlayFlashDisc(flash) }
        if (sheetFraction == 0f && (error != null || !detailsReady || (current && (!ready || buffering) && !paused && slot != null))) {
            ShortSpinner(Modifier.align(Alignment.Center))
        }
        if (detailsReady && sheetFraction == 0f && chrome) Column(
            Modifier.align(Alignment.BottomEnd).then(inset).sideInsets().padding(end = 4.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShortAction(if (liked) YtHeartFilled else YtHeart, likes ?: tr(TextKey.Prefer2), if (liked) LikedRed else Color.White, onLike, likeEffect, LikedRed, "like|${video.id}")
            ShortAction(YtComment, commentCount ?: tr(TextKey.Comment), Color.White, onComments, countKey = "comment|${video.id}")
            ShortAction(YtBookmark, tr(TextKey.Save), Color.White, onSave)
            ShortAction(YtShare, tr(TextKey.Share), Color.White, onShare)
        }

        if (detailsReady && sheetFraction == 0f && chrome) Column(
            Modifier.align(Alignment.BottomStart).then(inset).sideInsets().fillMaxWidth(0.80f).padding(start = 14.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelAvatar(
                    name = author,
                    size = 40.dp,
                    directUrl = info?.avatar ?: video.avatar,
                    channelId = channelId,
                    videoId = video.id,
                    fallbackLetter = title
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    author ?: "",
                    color = Color.White,
                    style = ShortShadow,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showSubscribe) {
                    Spacer(Modifier.width(10.dp))
                    if (subscribed && channel != null) {
                        PillButton(
                            tr(TextKey.Registered), Color(0x33FFFFFF), Color.White,
                            leading = if (ChannelNotify.isOn(account, channel.id, channel.title)) BellRingIcon else BellOffIcon,
                            trailing = Lucide.ChevronDown,
                            modifier = Modifier.tapEffect(subEffect),
                            onClick = onSubscribe
                        )
                    } else {
                        PillButton(tr(TextKey.Register), Color(0xFFF1F1F1), Color.Black, modifier = Modifier.tapEffect(subEffect), onClick = onSubscribe)
                    }
                }
            }
            if (title.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    title, color = Color.White, style = ShortShadow, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.plainClickable(onTitle)
                )
            }
        }

        if (sheetFraction == 0f && current && ready) {
            val dragging = scrub != null
            val shown = scrub ?: progress
            val barHeight = if (dragging) 3.dp else 2.dp
            val accent = if (dragging) Color(0xFFFF0000) else Color.White
            Box(
                Modifier.align(Alignment.BottomStart).then(inset).fillMaxWidth().height(24.dp)
                    .pointerInput(slot) { detectTapGestures(onTap = { scrubTo(it.x / size.width); commitScrub() }) }
                    .pointerInput(slot) {
                        detectHorizontalDragGestures(
                            onDragStart = { scrubTo(it.x / size.width) },
                            onDragEnd = { commitScrub() },
                            onDragCancel = { scrub = null },
                            onHorizontalDrag = { change, dx ->
                                scrubTo(change.position.x / size.width)
                                val dt = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1L)
                                knobBoost = (kotlin.math.abs(dx) / dt / 2f).coerceIn(0f, 1f)
                                lastMove = change.uptimeMillis
                            }
                        )
                    },
                contentAlignment = Alignment.BottomStart
            ) {
                Box(Modifier.fillMaxWidth().height(barHeight).background(Color(0x55FFFFFF))) {
                    Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(accent))
                }
                if (dragging) Box(Modifier.fillMaxWidth(shown).height(KNOB_SIZE).offset(y = KNOB_SIZE / 2 - barHeight / 2)) {
                    Box(
                        Modifier.align(Alignment.CenterEnd).offset(x = KNOB_SIZE / 2).size(KNOB_SIZE)
                            .scale(knobScale).clip(CircleShape).background(accent)
                    )
                }
            }
            scrub?.let { f ->
                val total = slot?.player?.duration?.coerceAtLeast(0L) ?: 0L
                Text(
                    buildAnnotatedString {
                        append(clock((total * f).toLong(), pad = true))
                        withStyle(SpanStyle(color = Color(0xB3FFFFFF))) { append(" / ${clock(total, pad = true)}") }
                    },
                    style = ShortShadow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomCenter).then(inset).padding(bottom = 40.dp)
                )
            }
        }
    }
}

private val DESC_TIMESTAMP = Regex("(?<![\\d:.])\\d{1,2}(?::\\d{2}){1,2}(?![\\d:])")

private fun hashtagged(text: String, tagColor: Color, seek: CommentSeek? = null) = buildAnnotatedString {
    var last = 0
    Regex("(https?://[\\x21-\\x7E]+|www\\.[\\x21-\\x7E]+|" + LinkPatterns.bare("[\\x21-\\x7E]") + ")|(#[^\\s#]+)|(" + DESC_TIMESTAMP.pattern + ")").findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        val link = m.groups[1]?.value
        val stamp = m.groups[3]?.value
        if (stamp != null) {
            // Mốc thời gian: chip xanh như bình luận, bấm để nhảy tới đoạn đó (chỉ khi có player để tua)
            if (seek == null) append(stamp) else {
                val ms = com.nan.nantube.data.DownloadText.parseTime(stamp)
                withLink(
                    LinkAnnotation.Clickable("ts", TextLinkStyles(SpanStyle(color = tagColor, background = tagColor.copy(alpha = 0.2f)))) { seek.seek(ms) }
                ) { append(stamp) }
            }
        } else if (link != null) {
            val url = link.trimEnd('.', ',', ')', '!', '?', ';', ':', '"', '\'')
            val href = LinkPatterns.href(url)
            withLink(LinkAnnotation.Url(href, TextLinkStyles(SpanStyle(color = tagColor)))) { append(url) }
            append(link.substring(url.length))
        } else {
            withStyle(SpanStyle(color = tagColor)) { append(m.value) }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

private val LIVE_TEXT = Regex("trực tiếp|live|stream", RegexOption.IGNORE_CASE)

private val AGO_TEXT = Regex(
    tr(TextKey.DSSecondsMinutesHoursHoursDays),
    RegexOption.IGNORE_CASE
)

private fun dateFromAgo(text: String, now: Long = System.currentTimeMillis()): Pair<String, String>? {
    val m = AGO_TEXT.find(text) ?: return null
    val unit = m.groupValues[2].lowercase()
    val ms = when {
        unit.startsWith("giây") || unit.startsWith("second") -> 1_000L
        unit.startsWith("phút") || unit.startsWith("minute") -> 60_000L
        unit.startsWith("giờ") || unit.startsWith("tiếng") || unit.startsWith("hour") -> 3_600_000L
        unit.startsWith("ngày") || unit.startsWith("day") -> 86_400_000L
        unit.startsWith("tuần") || unit.startsWith("week") -> 7 * 86_400_000L
        unit.startsWith("tháng") || unit.startsWith("month") -> 30 * 86_400_000L
        else -> 365 * 86_400_000L
    }
    return dayOf(now - m.groupValues[1].toLong() * ms)
}

private fun dayOf(ms: Long): Pair<String, String> {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    return cal.get(java.util.Calendar.YEAR).toString() to "${cal.get(java.util.Calendar.DAY_OF_MONTH)} thg ${cal.get(java.util.Calendar.MONTH) + 1}"
}

private fun dateFromStart(iso: String?): Pair<String, String>? {
    iso ?: return null
    val time = try {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).parse(iso.trim())?.time
    } catch (_: Exception) {
        null
    }
    return time?.let { dayOf(it) }
}

private fun dateFrom(vararg sources: String?): Pair<String, String>? {
    for (raw in sources.sortedBy { if (it != null && LIVE_TEXT.containsMatchIn(it)) 1 else 0 }) {
        val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        if (LIVE_TEXT.containsMatchIn(t)) {
            dateFromAgo(t)?.let { return it }
        }
        Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(t)?.let { m ->
            return m.groupValues[1] to "${m.groupValues[3].toInt()} thg ${m.groupValues[2].toInt()}"
        }
        Regex("(\\d{1,2})\\s*thg\\s*(\\d{1,2})\\D{0,3}(\\d{4})").find(t)?.let { m ->
            return m.groupValues[3] to "${m.groupValues[1]} thg ${m.groupValues[2]}"
        }
        Regex("([A-Za-z]{3,9})\\.?\\s+(\\d{1,2}),?\\s+(\\d{4})").find(t)?.let { m ->
            return m.groupValues[3] to "${m.groupValues[2]} ${m.groupValues[1]}"
        }
        return t to tr(TextKey.DatePosted)
    }
    return null
}

@Composable
private fun StatItem(value: String, label: String, modifier: Modifier, compact: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = if (compact) 18.sp else 20.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = if (compact) 13.sp else 14.sp, color = NanColors.TextSecondary)
    }
}

internal class DescStats(val date: String?, val views: String?, val likes: String?)

@Composable
internal fun ColumnScope.ShortDescriptionContent(
    video: VideoItem,
    info: ShortInfo?,
    likesHint: String?,
    bottomInset: Boolean,
    onClose: () -> Unit,
    compact: Boolean = false,
    topPadding: Dp = 0.dp,
    extras: @Composable ColumnScope.(DescStats) -> Unit = {}
) {
    val meta = ShortsPlayback.meta(video.id)
    val title = info?.title ?: meta?.title ?: video.title
    val author = info?.author ?: meta?.author ?: video.channel
    val channelId = info?.channelId ?: meta?.channelId ?: video.channelId
    var desc by remember(video.id) { mutableStateOf(ShortsPlayback.cachedDescription(video.id)) }
    var descDone by remember(video.id) { mutableStateOf(desc != null) }
    LaunchedEffect(video.id) {
        if (descDone) return@LaunchedEffect
        desc = try {
            ShortsPlayback.description(video.id).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        descDone = true
    }
    val facts = desc?.factoids.orEmpty()
    fun fact(vararg keys: String) = facts.firstOrNull { f -> keys.any { f.second.contains(it, ignoreCase = true) } }
    val likeFact = fact(tr(TextKey.Prefer), "like")
    val viewFact = fact("xem", "view")
    val dateFact = facts.firstOrNull { it != likeFact && it != viewFact }
    val description = desc?.description?.takeIf { it.isNotBlank() } ?: meta?.description?.takeIf { it.isNotBlank() } ?: title
    val seek = LocalCommentSeek.current
    val blue = NanColors.Blue
    val likes = likesHint ?: info?.likes ?: likeFact?.first
    val views = viewFact?.first ?: if (!descDone) null else (meta?.viewCount?.let { ShortsPlayback.countLabel(it) }
        ?: desc?.viewsText?.replace(Regex("\\s*(lượt xem|views?)", RegexOption.IGNORE_CASE), "")?.trim())
    val date = dateFact?.takeUnless { LIVE_TEXT.containsMatchIn(it.first) }?.let { it.first to it.second.ifBlank { tr(TextKey.DatePosted) } }
        ?: dateFromStart(meta?.liveStart)
        ?: if (!descDone) null else dateFrom(desc?.isoDate, meta?.publishDate, desc?.publishText)
    val stats = DescStats(
        date = date?.let { if (it.second == tr(TextKey.DatePosted)) it.first else "${it.second}, ${it.first}" },
        views = meta?.viewCount?.let { java.text.NumberFormat.getIntegerInstance(com.nan.nantube.data.LanguagePrefs.locale).format(it) }
            ?: desc?.viewsText?.replace(Regex("\\s*(lượt xem|views?)", RegexOption.IGNORE_CASE), "")?.trim()?.takeIf { it.isNotEmpty() }
            ?: views,
        likes = likes
    )

    val scroll = rememberScrollState()
    Box(Modifier.weight(1f).fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).then(if (bottomInset) Modifier.navigationBarsPadding() else Modifier)
                .padding(start = if (compact) 16.dp else 18.dp, end = if (compact) 16.dp else 18.dp, top = topPadding, bottom = 28.dp)
        ) {
            Text(
                hashtagged(title, NanColors.Blue),
                fontSize = if (compact) 20.sp else 22.sp, lineHeight = if (compact) 28.sp else 30.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 40.dp)
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelAvatar(
                    name = author, size = 30.dp, directUrl = info?.avatar ?: video.avatar,
                    channelId = channelId, videoId = video.id, fallbackLetter = title
                )
                Spacer(Modifier.width(10.dp))
                Text(author ?: "", fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                StatItem(likes ?: "—", tr(TextKey.Likes), Modifier.weight(1f), compact)
                StatItem(views ?: "—", tr(TextKey.View), Modifier.weight(1f), compact)
                StatItem(date?.first ?: "—", date?.second ?: tr(TextKey.DatePosted), Modifier.weight(1f), compact)
            }
            Spacer(Modifier.height(16.dp))
            if (compact) {
                CollapsibleDescription(remember(description, seek, blue) { hashtagged(description, blue, seek) })
            } else {
                Text(
                    remember(description, seek, blue) { hashtagged(description, blue, seek) },
                    fontSize = 16.sp, lineHeight = 23.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NanColors.Surface).padding(14.dp)
                )
            }
            extras(stats)
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = topPadding).size(30.dp).clip(CircleShape).plainClickable(onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(IconClose, tr(TextKey.Close), Modifier.size(22.dp), tint = NanColors.Text)
        }
    }
}

@Composable
private fun CollapsibleDescription(text: AnnotatedString) {
    var expanded by remember(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NanColors.Surface).padding(14.dp)) {
        val lineHeightPx = with(LocalDensity.current) { 20.sp.toPx() }
        val fade = overflows && !expanded
        Text(
            text,
            fontSize = 14.sp, lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Clip,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = if (fade) {
                Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Black, Color.Black.copy(alpha = 0.12f)),
                                startY = size.height - lineHeightPx,
                                endY = size.height
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - lineHeightPx),
                            size = androidx.compose.ui.geometry.Size(size.width, lineHeightPx),
                            blendMode = BlendMode.DstIn
                        )
                    }
            } else Modifier
        )
        if (overflows || expanded) {
            Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
                    .border(BorderStroke(1.dp, NanColors.Divider), RoundedCornerShape(50))
                    .plainClickable { expanded = !expanded },
                contentAlignment = Alignment.Center
            ) {
                Text(if (expanded) tr(TextKey.HideLess) else tr(TextKey.SeeMore), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private const val COLLAPSED_LINES = 7

@Composable
private fun ShortAction(
    icon: ImageVector, label: String, tint: Color, onClick: () -> Unit,
    effect: TapEffectState? = null, ringColor: Color = Color.White, countKey: Any? = null
) {
    Column(
        Modifier.plainClickable(onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, Modifier.size(30.dp).tapEffect(effect, ringColor, ring = false), tint = tint)
        Spacer(Modifier.height(3.dp))
        if (countKey != null) CountText(label, countKey, color = Color.White, style = ShortShadow, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        else Text(label, color = Color.White, style = ShortShadow, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
internal fun PillButton(
    text: String,
    background: Color,
    textColor: Color,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(background).plainClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading?.let { Icon(it, null, Modifier.size(16.dp), tint = textColor); Spacer(Modifier.width(5.dp)) }
        Text(text, color = textColor, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        trailing?.let { Spacer(Modifier.width(3.dp)); Icon(it, null, Modifier.size(16.dp), tint = textColor) }
    }
}
