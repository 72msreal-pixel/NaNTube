package com.nan.nantube.ui

import android.os.SystemClock
import android.view.TextureView
import android.view.LayoutInflater
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.nan.nantube.R
import com.nan.nantube.data.Account
import com.nan.nantube.data.VideoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ShortsMini {
    var list by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var paused by mutableStateOf(false)

    var startSerial by mutableIntStateOf(0)
        private set

    val open: Boolean get() = list.isNotEmpty()
    val current: VideoItem? get() = list.getOrNull(index)

    var background by mutableStateOf(false)
        private set

    fun beginBackground(videos: List<VideoItem>, at: Int) {
        if (videos.isEmpty()) return
        list = videos
        index = at.coerceIn(0, videos.lastIndex)
        paused = false
        background = true
    }

    fun endBackground() {
        background = false
        if (list.isNotEmpty()) list = emptyList()
    }

    val shownPaused: Boolean
        get() = paused || current?.let { ShortsPool.slot(it.id)?.externalPaused } == true

    fun start(videos: List<VideoItem>, at: Int) {
        if (videos.isEmpty()) return
        list = videos
        index = at.coerceIn(0, videos.lastIndex)
        paused = false
        startSerial++
        background = false
        ShortsViewer.close()
        WatchMini.close()
        ShortsBackground.onPopupOpened()
        ensureMore()
    }

    fun close() {
        background = false
        if (list.isNotEmpty()) list = emptyList()
        ShortsPool.enterAudioOnly(false)
        ShortsBackground.onPopupClosed()
    }

    fun closeAndStop() {
        paused = true
        ShortsPool.pauseAll()
        close()
    }

    var loader: (suspend () -> List<VideoItem>)? = null
    private val moreScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private var loadingMore = false
    private var pendingNext = false

    fun append(items: List<VideoItem>) {
        if (list.isEmpty()) return
        val seen = list.map { it.id }.toHashSet()
        val add = items.filter { seen.add(it.id) }
        if (add.isNotEmpty()) list = list + add
    }

    private fun ensureMore() {
        if (list.isEmpty() || index < list.size - 4 || loadingMore) return
        val load = loader ?: return
        loadingMore = true
        moreScope.launch {
            try {
                append(load())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                loadingMore = false
                if (pendingNext) {
                    pendingNext = false
                    if (index + 1 < list.size) next() else if (list.isNotEmpty()) {
                        index = 0
                        paused = false
                        ShortsBackground.onSessionChanged()
                    }
                }
            }
        }
    }

    fun next() {
        if (index + 1 < list.size) {
            index++
            paused = false
            ShortsBackground.onSessionChanged()
            ensureMore()
        } else {
            pendingNext = true
            ensureMore()
            if (!loadingMore) pendingNext = false
        }
    }

    fun prev() {
        if (index > 0) {
            index--
            paused = false
            ShortsBackground.onSessionChanged()
        }
    }

    fun toggle() {
        val resume = shownPaused
        paused = !resume
        if (resume) current?.let { ShortsPool.setActive(it.id, true) }
        ShortsBackground.onSessionChanged()
    }

    var expandList: List<VideoItem> = emptyList()
        private set
    var expandIndex = 0
        private set
    var expandSerial by mutableIntStateOf(0)
        private set

    fun expand() {
        expandList = list
        expandIndex = index
        close()
        expandSerial++
    }
}

internal object MiniTouch {
    @Volatile
    var dragged = false
}

internal fun PlayerView.rebind(target: Player?) {
    if (target == null) {
        player = null
        return
    }
    if (player !== target) player = target
    (videoSurfaceView as? TextureView)?.let { target.setVideoTextureView(it) }
}

internal val MINI_WIDTH = 132.dp
internal val MINI_HEIGHT = 132.dp * 16 / 9

internal val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
internal val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
internal val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal const val MINI_ENTER_MS = 250
internal const val MINI_EXIT_MS = 200
internal const val MINI_FADE_IN_MS = 150
internal const val MINI_FADE_OUT_MS = 90
private const val MINI_POP_MS = 260
private const val SNAP_STIFFNESS = 550f
private const val SNAP_DAMPING = 0.75f
private const val THROW_S = 0.18f
private const val FLING_VELOCITY_DP = 450f
private const val DOCK_VELOCITY_DP = 900f
private const val UNDOCK_VELOCITY_DP = 600f
private const val UNDOCK_FRACTION = 0.4f
private val DOCK_HANDLE_W = 26.dp
private val DOCK_HANDLE_H = 84.dp
private const val FLY_MIN_MS = 110
private const val TAP_AFTER_DRAG_MS = 250L
private const val FLY_MAX_MS = 240
internal const val AUTO_SWIPE_TAIL_MS = 400L

internal fun miniIcon(name: String, filled: Boolean, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()

internal val MiniClose: ImageVector by lazy { miniIcon("MiniClose", false, "M18 6 6 18", "m6 6 12 12") }
internal val MiniExpand: ImageVector by lazy { miniIcon("MiniExpand", false, "M15 3h6v6", "m21 3-7 7", "m3 21 7-7", "M9 21H3v-6") }
internal val MiniChevronLeft: ImageVector by lazy { miniIcon("MiniChevronLeft", false, "m15 18-6-6 6-6") }
internal val MiniChevronRight: ImageVector by lazy { miniIcon("MiniChevronRight", false, "m9 18 6-6-6-6") }
internal val MiniPlay: ImageVector by lazy { miniIcon("MiniPlay", true, "M8,5v14l11,-7z") }
internal val MiniPause: ImageVector by lazy { miniIcon("MiniPause", true, "M6,19h4V5H6v14zM14,5v14h4V5h-4z") }
internal val MiniPrev: ImageVector by lazy { miniIcon("MiniPrev", true, "M6,6h2v12H6zM9.5,12l8.5,6V6z") }
internal val MiniNext: ImageVector by lazy { miniIcon("MiniNext", true, "M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z") }

@Composable
fun ShortsMiniWindow(account: Account?) {
    if (ShortsMini.background) return
    val video = ShortsMini.current ?: return
    MiniContent(video, account)
}

internal class MiniDock {
    var side by mutableIntStateOf(0)
    var y by mutableFloatStateOf(0f)
    fun reset() { side = 0 }
}

internal class MiniFrameScope(val controlsAlpha: Float, val controlsEnabled: Boolean, val pop: Float, val closeShrink: () -> Unit)

@Composable
internal fun MiniFrame(
    width: Dp,
    height: Dp,
    paused: Boolean,
    changeKey: Any,
    onSilence: () -> Unit,
    onClosed: () -> Unit,
    instantEnter: Boolean = false,
    posState: androidx.compose.runtime.MutableState<Offset>? = null,
    dock: MiniDock? = null,
    showOnDrag: Boolean = false,
    onTap: (() -> Unit)? = null,
    content: @Composable BoxScope.(MiniFrameScope) -> Unit
) {
    val density = LocalDensity.current
    val inPip = PipState.inPip
    var controlsVisible by remember { mutableStateOf(true) }
    var showTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(controlsVisible, paused, changeKey, showTick) {
        if (controlsVisible && !paused) {
            delay(3000)
            controlsVisible = false
        }
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var closing by remember { mutableStateOf(false) }

    val cardScale = remember { Animatable(if (inPip || instantEnter) 1f else 0.9f) }
    val cardAlpha = remember { Animatable(if (inPip || instantEnter) 1f else 0f) }
    LaunchedEffect(Unit) {
        launch { cardScale.animateTo(1f, tween(MINI_ENTER_MS, easing = EmphasizedDecelerate)) }
        cardAlpha.animateTo(1f, tween(MINI_FADE_IN_MS, easing = StandardEasing))
    }

    val nudge = remember { Animatable(1f) }
    var firstVideo by remember { mutableStateOf(true) }
    LaunchedEffect(changeKey) {
        if (firstVideo) {
            firstVideo = false
            return@LaunchedEffect
        }
        nudge.snapTo(1f)
        nudge.animateTo(1f, keyframes {
            durationMillis = MINI_POP_MS
            0.965f at (MINI_POP_MS * 35 / 100) using StandardEasing
            1.015f at (MINI_POP_MS * 75 / 100) using StandardEasing
        })
    }

    val pop = remember { Animatable(1f) }
    var firstPause by remember { mutableStateOf(true) }
    LaunchedEffect(paused) {
        if (firstPause) {
            firstPause = false
            return@LaunchedEffect
        }
        pop.snapTo(1f)
        pop.animateTo(1f, keyframes {
            durationMillis = MINI_POP_MS
            0.78f at (MINI_POP_MS * 35 / 100) using StandardEasing
            1.12f at (MINI_POP_MS * 75 / 100) using StandardEasing
        })
    }

    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible && !inPip) 1f else 0f,
        animationSpec = tween(if (controlsVisible) MINI_FADE_IN_MS else MINI_FADE_OUT_MS, easing = StandardEasing),
        label = "miniControls"
    )
    val controlsEnabled = controlsVisible && !inPip && !closing

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val w = with(density) { width.toPx() }
        val h = with(density) { height.toPx() }
        val margin = with(density) { 12.dp.toPx() }
        val barPx = with(density) { 64.dp.toPx() }
        val navPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val statusPx = WindowInsets.statusBars.getTop(density).toFloat()
        val homeX = maxW - w - margin
        val homeY = maxH - h - navPx - barPx - margin
        val leftX = margin
        val topY = min(statusPx + margin, max(homeY, 0f))
        val initial = Offset(homeX, homeY)

        val posHolder = posState ?: remember { mutableStateOf(Offset.Unspecified) }
        var pos by posHolder
        val settle = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        var settling by remember { mutableStateOf(false) }
        var settleJob by remember { mutableStateOf<Job?>(null) }
        var lastDragAt by remember { mutableStateOf(0L) }

        fun restPos() = if (pos.isSpecified) pos else initial
        val pull = remember { Animatable(0f) }
        val handleAppear = remember { Animatable(if ((dock?.side ?: 0) != 0) 1f else 0f) }
        val handleSlide = remember { Animatable(0f) }
        var undocking by remember { mutableStateOf(false) }
        val fullPull = w + margin
        fun dockActive() = dock != null && dock.side != 0
        fun dockCardX(): Float = if ((dock?.side ?: 0) > 0) maxW - pull.value else -w + pull.value
        fun visual(): Offset =
            if (dockActive()) Offset(dockCardX(), dock!!.y) else if (settling) settle.value else restPos()
        fun clampDrag(o: Offset) = Offset(
            o.x.coerceIn(-w, maxW),
            o.y.coerceIn(0f, (maxH - h).coerceAtLeast(0f))
        )
        fun overhang(x: Float): Float = if (x < 0f) x else max(0f, x + w - maxW)

        fun settleTo(from: Offset, target: Offset, velocity: Offset) {
            settleJob?.cancel()
            settleJob = scope.launch {
                settle.snapTo(from)
                settling = true
                settle.animateTo(target, spring(dampingRatio = SNAP_DAMPING, stiffness = SNAP_STIFFNESS), velocity)
                pos = target
                settling = false
            }
        }

        fun dockAway(from: Offset, dir: Int, vx: Float) {
            val d = dock ?: return
            if (closing) return
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val target = if (dir > 0) maxW else -w
            val speed = max(abs(vx), FLING_VELOCITY_DP * density.density * 2f)
            val ms = (1000f * abs(target - from.x) / speed).roundToInt().coerceIn(FLY_MIN_MS, FLY_MAX_MS)
            val y = from.y.coerceIn(0f, (maxH - h).coerceAtLeast(0f))
            controlsVisible = false
            settleJob?.cancel()
            settleJob = scope.launch {
                settle.snapTo(Offset(from.x, y))
                settling = true
                settle.animateTo(Offset(target, y), tween(ms, easing = LinearEasing))
                pull.snapTo(0f)
                handleSlide.snapTo(0f)
                handleAppear.snapTo(0f)
                d.y = y
                pos = Offset(if (dir > 0) homeX else leftX, y)
                d.side = dir
                settling = false
            }
        }

        fun undock() {
            val d = dock ?: return
            if (d.side == 0 || undocking) return
            undocking = true
            val side = d.side
            val y = d.y.coerceIn(topY, max(topY, homeY))
            scope.launch {
                launch { handleSlide.animateTo(1f, tween(200, easing = StandardEasing)) }
                pull.animateTo(fullPull, spring(dampingRatio = SNAP_DAMPING, stiffness = SNAP_STIFFNESS))
                pos = Offset(if (side > 0) homeX else leftX, y)
                d.side = 0
                handleSlide.snapTo(0f)
                undocking = false
                controlsVisible = true
                showTick++
            }
        }

        fun closeShrink() {
            if (closing) return
            closing = true
            onSilence()
            controlsVisible = false
            scope.launch {
                launch { cardScale.animateTo(0.9f, tween(MINI_EXIT_MS, easing = EmphasizedAccelerate)) }
                cardAlpha.animateTo(0f, tween(MINI_EXIT_MS, easing = EmphasizedAccelerate))
                onClosed()
            }
        }

        fun release(vx: Float, vy: Float) {
            val from = restPos()
            if (dock != null) {
                val flung = abs(vx) > DOCK_VELOCITY_DP * density.density && abs(vx) > abs(vy) * 1.2f
                val over = overhang(from.x)
                if (flung || abs(over) > w / 2f) {
                    val dir = if (flung) (if (vx > 0f) 1 else -1) else (if (over > 0f) 1 else -1)
                    dockAway(from, dir, vx)
                    return
                }
            }
            val centerX = from.x + w / 2f + vx * THROW_S
            val x = if (abs(centerX - (homeX + w / 2f)) < abs(centerX - (leftX + w / 2f))) homeX else leftX
            var y = (from.y + vy * THROW_S).coerceIn(topY, max(topY, homeY))
            val snap = with(density) { 48.dp.toPx() }
            if (homeY - y < snap) y = homeY else if (y - topY < snap) y = topY
            val target = Offset(x, y)
            pos = from
            settleTo(from, target, Offset(vx, vy))
        }

        val cardModifier = if (inPip) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .offset { visual().let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                .graphicsLayer {
                    val s = cardScale.value * nudge.value
                    scaleX = s
                    scaleY = s
                    val fade = if (dock != null && !dockActive()) 1f - 0.85f * min(1f, abs(overhang(visual().x)) / w) else 1f
                    alpha = cardAlpha.value * fade
                }
                .size(width, height)
                .shadow(8.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        MiniTouch.dragged = false
                    }
                }
                .pointerInput(maxW, maxH, homeX, homeY, topY) {
                    val tracker = VelocityTracker()
                    var total = Offset.Zero
                    var active = false
                    detectDragGestures(
                        onDragStart = {
                            MiniTouch.dragged = true
                            active = !closing
                            lastDragAt = SystemClock.uptimeMillis()
                            if (showOnDrag && active) {
                                controlsVisible = true
                                showTick++
                            }
                            if (active) {
                                settleJob?.cancel()
                                if (settling) {
                                    pos = settle.value
                                    settling = false
                                }
                                tracker.resetTracking()
                                total = Offset.Zero
                            }
                        },
                        onDrag = { change, drag ->
                            lastDragAt = SystemClock.uptimeMillis()
                            if (active) {
                                change.consume()
                                total += drag
                                tracker.addPosition(change.uptimeMillis, total)
                                pos = clampDrag(restPos() + drag)
                            }
                        },
                        onDragEnd = {
                            lastDragAt = SystemClock.uptimeMillis()
                            if (active) {
                                active = false
                                val v = tracker.calculateVelocity()
                                release(v.x, v.y)
                            }
                        },
                        onDragCancel = {
                            lastDragAt = SystemClock.uptimeMillis()
                            if (active) {
                                active = false
                                release(0f, 0f)
                            }
                        }
                    )
                }
        }

        if (dockActive() && !inPip) {
            val side = dock!!.side
            val hw = with(density) { DOCK_HANDLE_W.toPx() }
            val hh = with(density) { DOCK_HANDLE_H.toPx() }
            val threshold = fullPull * UNDOCK_FRACTION
            val corner = 14.dp
            Box(
                Modifier
                    .offset {
                        val cardX = dockCardX()
                        val x = if (side > 0) cardX - hw + (handleSlide.value + 1f - handleAppear.value) * hw
                        else cardX + w - (handleSlide.value + 1f - handleAppear.value) * hw
                        val y = (dock.y + (h - hh) / 2f).coerceIn(0f, (maxH - hh).coerceAtLeast(0f))
                        IntOffset(x.roundToInt(), y.roundToInt())
                    }
                    .graphicsLayer { alpha = 1f - handleSlide.value }
                    .size(DOCK_HANDLE_W, DOCK_HANDLE_H)
                    .clip(
                        if (side > 0) RoundedCornerShape(topStart = corner, bottomStart = corner)
                        else RoundedCornerShape(topEnd = corner, bottomEnd = corner)
                    )
                    .background(Color(0xE6000000))
                    .pointerInput(side, fullPull, maxW) { detectTapGestures(onTap = { undock() }) }
                    .pointerInput(side, fullPull, maxW) {
                        val tracker = VelocityTracker()
                        var total = 0f
                        var crossed = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                if (!undocking) {
                                    tracker.resetTracking()
                                    total = 0f
                                    crossed = pull.value > threshold
                                }
                            },
                            onHorizontalDrag = { change, dx ->
                                if (undocking) return@detectHorizontalDragGestures
                                change.consume()
                                total += dx
                                tracker.addPosition(change.uptimeMillis, Offset(total, 0f))
                                val np = (pull.value - dx * side).coerceIn(0f, fullPull)
                                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { pull.snapTo(np) }
                                val now = np > threshold
                                if (now != crossed) {
                                    crossed = now
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                if (undocking) return@detectHorizontalDragGestures
                                val vIn = -tracker.calculateVelocity().x * side
                                if (pull.value > threshold || vIn > UNDOCK_VELOCITY_DP * density.density) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    undock()
                                } else {
                                    scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                                }
                            },
                            onDragCancel = {
                                if (!undocking) scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (side > 0) MiniChevronLeft else MiniChevronRight, null, Modifier.size(22.dp), tint = Color.White)
            }
        }
        LaunchedEffect(dock?.side) {
            if ((dock?.side ?: 0) != 0 && handleAppear.value < 1f) {
                handleAppear.animateTo(1f, tween(240, easing = EmphasizedDecelerate))
            }
        }

        Box(
            cardModifier
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures(onTap = {
                        val afterDrag = MiniTouch.dragged || SystemClock.uptimeMillis() - lastDragAt < TAP_AFTER_DRAG_MS
                        if (!closing && !afterDrag) {
                            if (onTap != null) onTap() else controlsVisible = !controlsVisible
                        }
                    }) }
        ) {
            content(MiniFrameScope(controlsAlpha, controlsEnabled, pop.value, ::closeShrink))
        }
    }
}

@Composable
private fun MiniContent(video: VideoItem, account: Account?) {
    val context = LocalContext.current
    val list = ShortsMini.list
    val idx = ShortsMini.index
    val inPip = PipState.inPip

    remember(account?.id) { ShortsPool.bind(context, account) }
    DisposableEffect(Unit) { onDispose { ShortsPool.pagerGone() } }

    LaunchedEffect(video.id, list) {
        ShortsPool.window(listOfNotNull(list.getOrNull(idx), list.getOrNull(idx + 1), list.getOrNull(idx - 1)))
    }
    val slot = ShortsPool.slot(video.id)
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(video.id, slot, ShortsMini.paused, tick) {
        ShortsPool.setActive(video.id, !ShortsMini.paused)
    }
    val ended = slot?.ended == true
    LaunchedEffect(ended, video.id) {
        if (ended && ShortsPool.autoScroll) {
            delay(AUTO_SWIPE_TAIL_MS)
            ShortsMini.next()
        }
    }

    val shownPaused = ShortsMini.shownPaused
    LaunchedEffect(video.id, shownPaused) {
        PipState.shortId = video.id
        PipState.video = video
        PipState.playing = !shownPaused
    }
    DisposableEffect(Unit) {
        val controls = PipControls(
            prev = { ShortsMini.prev() },
            next = { ShortsMini.next() },
            toggle = { ShortsMini.toggle() }
        )
        PipState.controls = controls
        onDispose {
            if (PipState.controls === controls) {
                PipState.controls = null
                PipState.shortId = null
                PipState.video = null
                PipState.playing = false
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    MiniFrame(
        width = MINI_WIDTH,
        height = MINI_HEIGHT,
        paused = ShortsMini.paused,
        changeKey = video.id,
        onSilence = { ShortsMini.paused = true },
        onClosed = { ShortsMini.close() }
    ) { f ->
        AsyncImage(
            model = video.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        val holder = remember { arrayOfNulls<PlayerView>(1) }
        DisposableEffect(Unit) { onDispose { holder[0]?.player = null } }
        LaunchedEffect(tick, slot) {
            for (wait in longArrayOf(0L, 150L, 500L)) {
                delay(wait)
                holder[0]?.rebind(slot?.player)
            }
        }
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.shorts_player_view, null) as PlayerView).also {
                    holder[0] = it
                    it.rebind(slot?.player)
                }
            },
            update = {
                it.rebind(slot?.player)
                it.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            modifier = Modifier.fillMaxSize()
        )

        if (f.controlsAlpha > 0.001f && !inPip) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = f.controlsAlpha }
            ) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color(0x99000000), Color(0x40000000), Color(0x99000000)))
                    )
                )
                MiniButton(Modifier.align(Alignment.TopStart).padding(2.dp), 36.dp, f.controlsEnabled, f.closeShrink) {
                    MiniIcon(MiniClose, 22.dp)
                }
                MiniButton(Modifier.align(Alignment.TopEnd).padding(2.dp), 36.dp, f.controlsEnabled, { ShortsMini.expand() }) {
                    MiniIcon(MiniExpand, 22.dp)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniButton(Modifier, 36.dp, f.controlsEnabled, { ShortsMini.prev() }) { MiniIcon(MiniPrev, 24.dp) }
                    MiniButton(
                        Modifier.padding(horizontal = 2.dp).graphicsLayer {
                            scaleX = f.pop
                            scaleY = f.pop
                        },
                        44.dp, f.controlsEnabled, { ShortsMini.toggle() }
                    ) {
                        Crossfade(targetState = ShortsMini.shownPaused, animationSpec = tween(MINI_FADE_IN_MS), label = "playPause") { paused ->
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                MiniIcon(if (paused) MiniPlay else MiniPause, 32.dp)
                            }
                        }
                    }
                    MiniButton(Modifier, 36.dp, f.controlsEnabled, { ShortsMini.next() }) { MiniIcon(MiniNext, 24.dp) }
                }
            }
        }
    }
}

@Composable
internal fun MiniButton(
    modifier: Modifier,
    size: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 600f),
        label = "miniPress"
    )
    val clickNow by rememberUpdatedState(onClick)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = { if (!MiniTouch.dragged) clickNow() }
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
internal fun MiniIcon(icon: ImageVector, size: Dp) {
    Icon(icon, null, Modifier.size(size), tint = Color.White)
}
