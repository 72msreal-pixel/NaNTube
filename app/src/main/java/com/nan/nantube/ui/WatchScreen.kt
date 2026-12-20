@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nan.nantube.ui

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import com.nan.nantube.data.LiveChatRepo
import com.nan.nantube.data.time.WatchTime
import com.nan.nantube.ui.general.PlayerStats
import com.nan.nantube.ui.general.StatsOverlay
import com.nan.nantube.data.HistoryChip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import android.view.TextureView
import com.nan.nantube.data.CaptionCue
import com.nan.nantube.data.CaptionTrack
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.PlaybackIdentity
import com.nan.nantube.data.ShortsCaptions
import com.nan.nantube.data.SleepTimer
import com.nan.nantube.data.WatchPrefs
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.X
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nan.nantube.LiveReminders
import com.nan.nantube.R
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.LensSearch
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.CommentPage
import com.nan.nantube.data.CommentsRepository
import com.nan.nantube.data.publishedIn
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.data.relativePublished
import com.nan.nantube.data.LikeCounts
import com.nan.nantube.data.ShortDescription
import com.nan.nantube.data.ShortInfo
import com.nan.nantube.data.UpcomingEvent
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.ShortsMedia
import com.nan.nantube.data.ShortsPlayback
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.compactViews
import com.nan.nantube.data.VideoRepository
import com.nan.nantube.data.QualityPrefs
import com.nan.nantube.data.VideoQualityMode
import com.nan.nantube.data.WatchHistory
import com.nan.nantube.data.WatchPositions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object WatchViewer {
    var video by mutableStateOf<VideoItem?>(null)
        private set

    private val history = mutableStateListOf<VideoItem>()

    internal var onTheGo = false

    val canGoBack: Boolean get() = history.isNotEmpty()

    fun open(v: VideoItem) {
        val current = video
        if (current != null && current.id != v.id) {
            history.removeAll { it.id == current.id }
            history.add(current)
            if (history.size > MAX_HISTORY) history.removeAt(0)
        }
        video = v
    }

    fun historySnapshot(): List<VideoItem> = history.toList()

    fun restore(v: VideoItem, prevs: List<VideoItem>, listenOnly: Boolean) {
        onTheGo = listenOnly
        history.clear()
        history.addAll(prevs.filter { it.id != v.id })
        video = v
    }

    fun back() {
        if (history.isEmpty()) return
        video = history.removeAt(history.lastIndex)
    }

    var fullscreen by mutableStateOf(false)
        private set

    var rotationLocked by mutableStateOf(false)

    // Giữ trạng thái khóa màn hình khi đổi video (autoplay/chọn video khác) lúc đang fullscreen.
    internal var screenLocked = false

    fun updateFullscreen(on: Boolean) {
        fullscreen = on && video != null
    }

    fun close() {
        video = null
        fullscreen = false
        onTheGo = false
        screenLocked = false
        history.clear()
    }

    private const val MAX_HISTORY = 50
}

private val Red = Color(0xFFFF0000)

private enum class WatchPanel { Description, Comments, Transcript }
private val NoRipple: androidx.compose.foundation.Indication? = null

private const val MAX_RECOVERY = 4
private const val LIVE_RECOVERY = 2
private const val LIVE_STALL_MS = 20_000L
private const val RETRY_FOREVER_DELAY_MS = 3000L
private const val HIGHEST_SIDE = 100_000
private val AUDIO_REP = Regex("aud(\\d+)_")

internal class WatchPlayback(
    private val context: Context,
    val video: VideoItem,
    private val account: Account?,
    initialOnTheGo: Boolean = false
) {
    val player: ExoPlayer = ExoPlayer.Builder(context, com.nan.nantube.data.AudioEq.RenderersFactory(context))
        .setLoadControl(ShortsMedia.watchLoadControl())
        .build().apply {
            playWhenReady = true
            setWakeMode(C.WAKE_MODE_NETWORK)
            // false: không xin/nhường audio focus, để game hay app khác giành focus cũng không làm ngắt nhạc phát nền
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                false
            )
            PlaybackFocus.attach(context, this)
            com.nan.nantube.data.AudioEq.attach(this, context)
        }

    init {
        instances.add(this)
    }

    var onTheGo by mutableStateOf(initialOnTheGo)
        private set
    private var backgroundAudioOnly = false

    var wantPlay by mutableStateOf(true)
    var locked by mutableStateOf(WatchViewer.screenLocked)
    var buffering by mutableStateOf(true)
    var ended by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var failReason by mutableStateOf<String?>(null)
        private set
    var firstFrame by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
    var bufferedMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var released = false
        private set

    var live by mutableStateOf(video.live)
        private set

    var waiting by mutableStateOf(false)
        private set

    fun holdForLive() {
        if (released || live) return
        job?.cancel()
        waiting = true
        failed = false
        buffering = false
    }

    var started = false
        private set

    var speed by mutableFloatStateOf(1f)
        private set

    var quality by mutableStateOf<Int?>(null)
        private set

    var playingSide by mutableIntStateOf(0)
        private set

    var loop by mutableStateOf(false)
        private set

    var tracks by mutableStateOf<List<CaptionTrack>>(emptyList())
        private set
    var tracksReady by mutableStateOf(false)
        private set

    private val refused = mutableSetOf<String>()
    private var source: String? = null
    private var tries = 0

    private var startedMs = 0L
    private var liveOver = false
    private var bufferingSince = 0L

    private var lastResortUsed = false
    private var defaultQuality = VideoQualityMode.AUTO
    private var job: Job? = null
    private var retryJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        applyAudioOnly()
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady && !ShortsBackground.mayPlay()) {
                    player.playWhenReady = false
                    return
                }
                wantPlay = playWhenReady
                if (!playWhenReady) rememberPosition()
                ShortsBackground.onSessionChanged()
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                bufferingSince = if (buffering) SystemClock.elapsedRealtime() else 0L
                ended = liveOver || state == Player.STATE_ENDED
                if (state == Player.STATE_ENDED && live) finishLive()
                if (ended) rememberPosition()
                ShortsBackground.onSessionChanged()
                if (state == Player.STATE_READY) {
                    tries = 0
                    lastResortUsed = false
                    failReason = null
                    val d = player.duration
                    if (d > 0) durationMs = d
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onPlayerError(error: PlaybackException) {
                if (live && error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                failReason = tr(TextKey.TransmitError0, error.errorCodeName) + (error.cause?.message?.let { " ($it)" } ?: "")
                recover(ShortsMedia.isRefused(error))
            }

            override fun onTracksChanged(tracks: Tracks) {
                applyAudio(tracks)
                applyQuality()
            }
        })
    }

    var audioKey by mutableStateOf<String?>(null)
        private set

    fun selectAudio(key: String?) {
        audioKey = key
        applyAudio(player.currentTracks)
    }

    private fun audioIndex(group: Tracks.Group): Int? =
        group.getTrackFormat(0).id?.let { AUDIO_REP.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun playingAudio(): String? {
        val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 && it.isSelected } ?: return null
        val index = audioIndex(group) ?: return null
        return ShortsPlayback.audioChoices(video.id).firstOrNull { it.index == index }?.key
    }

    private fun applyAudio(tracks: Tracks) {
        if (released) return
        val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
        if (groups.size < 2) return
        val choices = ShortsPlayback.audioChoices(video.id)
        if (choices.isEmpty()) return
        val want = audioKey?.let { key -> choices.firstOrNull { it.key == key } } ?: choices.first()
        val group = groups.firstOrNull { audioIndex(it) == want.index } ?: return
        val params = player.trackSelectionParameters
        if (params.overrides[group.mediaTrackGroup]?.trackIndices == listOf(0)) return
        player.trackSelectionParameters = params.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    fun start(resumeMs: Long? = null) {
        if (released) return
        started = true
        job?.cancel()
        retryJob?.cancel()
        failed = false
        job = scope.launch {
            try {
                val picked = QualityPrefs.current(context, account)
                defaultQuality = picked.video
                val plan = ShortsPlayback.plan(context, account, video, refused, picked).await()
                source = plan.source
                live = plan.hlsUrl != null && !plan.vodHls
                waiting = false
                if (plan.durationMs > 0) durationMs = plan.durationMs
                tracks = if (live) emptyList() else ShortsPlayback.meta(video.id)?.captionTracks.orEmpty()
                tracksReady = true
                val media = withContext(Dispatchers.IO) { ShortsMedia.buildSource(context, plan) }
                if (released) return@launch
                if (live) player.setMediaSource(media)
                else {
                    startedMs = resumeMs ?: WatchPositions.resumeMs(context, account, video, plan.durationMs)
                    player.setMediaSource(media, startedMs)
                }
                player.prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                var cause: Throwable? = e
                var upcoming = false
                while (cause != null && !upcoming) {
                    upcoming = cause.message?.contains(tr(TextKey.HasnTStartedYet)) == true
                    cause = cause.cause
                }
                if (upcoming) {
                    waiting = true
                    buffering = false
                } else {
                    failReason = e.message?.take(300)
                    recover()
                }
            }
        }
    }

    private fun finishLive() {
        if (released || liveOver) return
        liveOver = true
        live = false
        ended = true
        buffering = false
        failed = false
        waiting = false
        job?.cancel()
        retryJob?.cancel()
        player.playWhenReady = false
    }

    private fun recover(mediaRefused: Boolean = false) {
        if (released) return
        if (live && tries >= LIVE_RECOVERY) return finishLive()
        val failedSource = source
        if (mediaRefused && failedSource != null) {
            PlaybackIdentity.noteRefused(video.id, failedSource, startedMs, player.bufferedPosition.coerceAtLeast(0L))
        }
        if (tries >= MAX_RECOVERY) {
            if (lastResortUsed) {
                // Không báo lỗi: cứ im lặng thử lại liên tục (mất mạng, lỗi tạm thời...) cho tới khi phát được
                failed = false
                buffering = true
                retryJob?.cancel()
                retryJob = scope.launch {
                    delay(RETRY_FOREVER_DELAY_MS)
                    if (released) return@launch
                    tries = 0
                    lastResortUsed = false
                    refused.clear()
                    PlaybackIdentity.rerollSoon(video.id, force = true)
                    ShortsPlayback.forget(video.id)
                    start(positionMs.takeIf { it > 0L })
                }
                return
            }
            lastResortUsed = true
            tries = 0
            refused.clear()
            PlaybackIdentity.rerollSoon(video.id)
        }
        buffering = true
        tries++
        val at = player.currentPosition.coerceAtLeast(positionMs)
        failedSource?.let { refused.add(it) }
        ShortsPlayback.forget(video.id)
        start(at.takeIf { it > 0L })
    }

    fun retry() {
        tries = 0
        lastResortUsed = false
        refused.clear()
        if (failed) PlaybackIdentity.rerollSoon(video.id, force = true)
        ShortsPlayback.forget(video.id)
        start(positionMs.takeIf { it > 0L })
    }

    fun toggle() {
        if (liveOver) {
            liveOver = false
            ended = false
            retry()
        } else if (ended) {
            player.seekTo(0)
            player.playWhenReady = true
        } else {
            player.playWhenReady = !player.playWhenReady
        }
    }

    fun seekTo(ms: Long) {
        if (live) return
        positionMs = ms
        player.seekTo(ms)
    }

    fun selectSpeed(value: Float) {
        speed = value
        player.setPlaybackSpeed(value)
    }

    var holdFast by mutableStateOf(false)
        private set

    fun startHoldFast() {
        if (released) return
        holdFast = true
        player.setPlaybackSpeed(WatchPrefs.holdSpeed)
    }

    fun endHoldFast() {
        if (!holdFast) return
        holdFast = false
        if (!released) player.setPlaybackSpeed(speed)
    }

    fun setLooping(on: Boolean) {
        loop = on
        player.repeatMode = if (on) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun selectQuality(value: Int?) {
        quality = value
        applyQuality()
    }

    private fun applyQuality() {
        if (released) return
        val params = player.trackSelectionParameters
        val want = quality ?: when (defaultQuality) {
            VideoQualityMode.HIGH -> HIGHEST_SIDE
            VideoQualityMode.SAVER -> 0
            VideoQualityMode.AUTO -> null
        }
        if (want == null) {
            if (params.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }) {
                player.trackSelectionParameters = params.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
            }
            return
        }
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO || group.length == 0) continue
            var best = -1
            var bestGap = Int.MAX_VALUE
            for (i in 0 until group.length) {
                val f = group.getTrackFormat(i)
                val gap = kotlin.math.abs(minOf(f.width, f.height) - want)
                if (gap < bestGap) {
                    bestGap = gap
                    best = i
                }
            }
            if (best < 0) continue
            if (params.overrides[group.mediaTrackGroup]?.trackIndices == listOf(best)) continue
            player.trackSelectionParameters = params.buildUpon()
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, best))
                .build()
        }
    }

    fun applyStableVolume(on: Boolean) {
        if (released) return
        val db = ShortsPlayback.meta(video.id)?.loudnessDb
        player.volume = if (on && db != null && db > 0f) Math.pow(10.0, -db / 20.0).toFloat().coerceIn(0f, 1f) else 1f
    }

    fun poll() {
        if (released) return
        if (live && bufferingSince > 0L && SystemClock.elapsedRealtime() - bufferingSince > LIVE_STALL_MS) {
            bufferingSince = SystemClock.elapsedRealtime()
            recover()
        }
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        playingSide = player.videoFormat?.let { minOf(it.width, it.height).coerceAtLeast(0) } ?: 0
        val d = player.duration
        if (d > 0) durationMs = d
    }

    fun updateOnTheGo(on: Boolean) {
        if (released || onTheGo == on) return
        onTheGo = on
        if (WatchMini.pb !== this && WatchViewer.video?.id == video.id) WatchViewer.onTheGo = on
        if (!on) firstFrame = false
        applyAudioOnly()
    }

    fun setBackgroundAudioOnly(on: Boolean) {
        if (released || backgroundAudioOnly == on) return
        backgroundAudioOnly = on
        applyAudioOnly()
    }

    private fun applyAudioOnly() {
        val disableVideo = onTheGo || backgroundAudioOnly
        val params = player.trackSelectionParameters
        if (params.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == disableVideo) return
        player.trackSelectionParameters = params.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disableVideo).build()
    }

    fun rememberPosition() {
        if (released || !started || live || player.playbackState == Player.STATE_IDLE) return
        val duration = player.duration
        if (duration <= 0L) return
        WatchPositions.save(context, account, video.id, player.currentPosition, duration)
    }

    fun release() {
        if (released) return
        rememberPosition()
        released = true
        job?.cancel()
        scope.cancel()
        PlaybackFocus.detach(player)
        com.nan.nantube.data.AudioEq.detach(player)
        instances.remove(this)
        player.release()
        if (PipState.watchPb === this) PipState.watchPb = null
    }

    companion object {
        private val instances = java.util.Collections.synchronizedSet(HashSet<WatchPlayback>())

        fun anyPlaying(): Boolean = synchronized(instances) { instances.any { it.player.playWhenReady } }

        fun silenceAll() {
            synchronized(instances) { instances.toList() }.forEach { it.player.playWhenReady = false }
        }
    }
}

@Composable
fun WatchScreen(account: Account?, onSave: (VideoItem) -> Unit) {
    val video = WatchViewer.video ?: return
    WatchPipSession()
    key(video.id) { WatchContent(video, account, onSave) }
}

@Composable
private fun Modifier.evenCutoutPadding(): Modifier {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout
    val side = with(density) { maxOf(cutout.getLeft(density, direction), cutout.getRight(density, direction)).toDp() }
    val top = with(density) { cutout.getTop(density).toDp() }
    val bottom = with(density) { cutout.getBottom(density).toDp() }
    return padding(start = side, end = side, top = top, bottom = bottom)
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

internal fun watchCaptionsOn(pb: WatchPlayback): Boolean =
    !pb.live && WatchPrefs.captionKey != null && (!pb.tracksReady || activeCaption(pb.tracks) != null)

@Composable
internal fun WatchPlaybackEffects(pb: WatchPlayback, account: Account?): String? {
    val context = LocalContext.current
    LaunchedEffect(pb) {
        while (true) {
            pb.poll()
            delay(250)
        }
    }
    LaunchedEffect(pb) {
        while (true) {
            delay(5_000)
            if (pb.player.isPlaying) pb.rememberPosition()
        }
    }
    LaunchedEffect(account?.id) { WatchPrefs.bind(account) }
    DisposableEffect(pb) {
        val pause = { pb.player.playWhenReady = false }
        SleepTimer.attach(pause)
        onDispose { SleepTimer.detach(pause) }
    }
    LaunchedEffect(WatchPrefs.stableVolume, pb.tracksReady) { pb.applyStableVolume(WatchPrefs.stableVolume) }
    LaunchedEffect(pb, account?.id) {
        WatchHistory.track(account, pb.video) {
            if (!pb.released && (pb.firstFrame || pb.onTheGo) && (pb.player.isPlaying || pb.ended)) {
                WatchHistory.Playback(pb.player.currentPosition / 1000f, pb.durationMs.takeIf { it > 0 && !pb.live }?.let { it / 1000f })
            } else null
        }
    }

    LaunchedEffect(pb) {
        WatchTime.track(false, { !pb.released && pb.player.isPlaying }) { pb.player.playWhenReady = false }
    }

    val captionTrack = activeCaption(pb.tracks)
    var cues by remember { mutableStateOf<List<CaptionCue>>(emptyList()) }
    LaunchedEffect(captionTrack?.key, captionTrack?.baseUrl) {
        cues = emptyList()
        val track = captionTrack ?: return@LaunchedEffect
        try {
            cues = ShortsCaptions.load(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(context, e.message?.takeIf { it.startsWith(tr(TextKey.UnableToLoadSubtitles)) } ?: tr(TextKey.UnableToLoadSubtitles))
        }
    }
    val captionText by remember { derivedStateOf { if (cues.isEmpty()) null else ShortsCaptions.textAt(cues, pb.positionMs) } }
    return captionText
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal class WatchStash(
    val videoId: String,
    val info: ShortInfo?,
    val desc: ShortDescription?,
    val comments: CommentPage?,
    val liked: Boolean,
    val disliked: Boolean,
    val chips: androidx.compose.runtime.MutableState<List<HistoryChip>>,
    val related: PagedFeed<VideoItem>,
    val chipFeed: PagedFeed<VideoItem>,
    val accountId: String? = null
)

internal fun makeRelatedFeed(video: VideoItem, chips: androidx.compose.runtime.MutableState<List<HistoryChip>>) =
    PagedFeed<VideoItem>(
        first = { acc, _ ->
            val r = VideoRepository.watchRelatedWithChips(acc, video.id)
            chips.value = r.chips
            r.page
        },
        more = { acc, token -> VideoRepository.watchRelatedMore(acc, token, video.id) },
        keyOf = { it.id },
        prepare = { ChannelAvatars.prefetchFor(it) }
    )

internal fun makeChipFeed(video: VideoItem) =
    PagedFeed<VideoItem>(
        first = { acc, arg ->
            when {
                arg.startsWith("c:") -> VideoRepository.channelVideosPage(acc, arg.removePrefix("c:"))
                arg.startsWith("q:") -> VideoRepository.chipPage(acc, arg.removePrefix("q:"), null, false)
                arg == "h:" -> VideoRepository.homePage(acc)
                else -> VideoRepository.watchRelatedMore(acc, "w:$arg", video.id)
            }
        },
        more = { acc, token ->
            if (token.startsWith("b:")) VideoRepository.homeMore(acc, token)
            else VideoRepository.watchRelatedMore(acc, token, video.id)
        },
        keyOf = { it.id },
        prepare = { ChannelAvatars.prefetchFor(it) }
    )

@Composable
private fun WatchContent(video: VideoItem, account: Account?, onSave: (VideoItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pb = remember { WatchMini.take(video) ?: run { WatchMini.close(); WatchPlayback(context, video, account, initialOnTheGo = WatchViewer.onTheGo) } }
    DisposableEffect(pb) {
        if (!pb.started) pb.start()
        onDispose { if (WatchMini.pb !== pb) pb.release() }
    }
    val stash = remember { WatchMini.takeStash(video.id) }
    val stashMine = stash != null && stash.accountId == account?.id
    val captionText = WatchPlaybackEffects(pb, account)

    var sheet by remember { mutableStateOf<WatchSheetPage?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var controlsShown by remember { mutableStateOf(true) }
    var seekDragging by remember { mutableStateOf(false) }
    var ambientFrame by remember { mutableStateOf<ImageBitmap?>(null) }

    val captionsOn = watchCaptionsOn(pb)

    var info by remember { mutableStateOf<ShortInfo?>(if (stashMine) stash?.info else null) }
    var infoFor by remember { mutableStateOf<String?>(if (stashMine && stash?.info != null) stash.accountId else null) }
    var desc by remember { mutableStateOf<ShortDescription?>(stash?.desc ?: ShortsPlayback.cachedDescription(video.id)) }
    var comments by remember { mutableStateOf<CommentPage?>(if (stashMine) stash?.comments else null) }
    val upcoming: UpcomingEvent? = if (pb.live) null
        else info?.upcoming ?: video.upcoming?.let { UpcomingEvent(null, it) } ?: if (pb.waiting) UpcomingEvent(null, null) else null
    val chatLive = pb.live || upcoming != null
    LaunchedEffect(upcoming != null, pb.live) { if (upcoming != null && !pb.live) pb.holdForLive() }
    var reminderOn by remember(video.id, account?.id) { mutableStateOf(LiveReminders.isOn(context, video.id)) }
    val remindNow = reminderOn
    var liked by remember { mutableStateOf(if (stashMine) stash?.liked ?: false else false) }
    var disliked by remember { mutableStateOf(if (stashMine) stash?.disliked ?: false else false) }
    var infoReady by remember { mutableStateOf(stashMine && stash?.info != null) }
    var descReady by remember { mutableStateOf(stash?.desc != null) }
    var commentsReady by remember { mutableStateOf(stashMine && stash?.comments != null) }
    var subBusy by remember { mutableStateOf(false) }
    val likeEffect = rememberTapEffect()
    val subEffect = rememberTapEffect()
    val playerHolder = remember { arrayOfNulls<PlayerView>(1) }
    var notifyFor by remember { mutableStateOf<com.nan.nantube.data.SearchResult.Channel?>(null) }
    val panelSheet = remember { PanelSheet(scope, 1f, 1f) }
    var panel by remember { mutableStateOf<WatchPanel?>(null) }
    var panelAreaHeight by remember { mutableIntStateOf(0) }
    fun toggleReminder() {
        val want = !remindNow
        reminderOn = want
        if (want) {
            LiveReminders.add(context, video, upcoming?.startMs)
            toast(context, tr(TextKey.EnabledTheAppWillNotifyWhenThe))
        } else {
            LiveReminders.remove(context, video.id)
            toast(context, tr(TextKey.NotificationsTurnedOff))
        }
    }
    fun openPanel(kind: WatchPanel) {
        panel = kind
        panelSheet.open()
    }
    fun closePanel() = panelSheet.close { panel = null }
    val focusedComment = CommentFocus.commentOf(video.id)
    LaunchedEffect(focusedComment) { if (focusedComment != null) openPanel(WatchPanel.Comments) }

    LaunchedEffect(video.id, account?.id) {
        if (infoReady) { infoReady = false; return@LaunchedEffect }
        if (infoFor != account?.id) { liked = false; disliked = false }
        val i = try {
            ShortsPlayback.info(context, account, video).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        info = i
        infoFor = account?.id
        i?.liked?.let { liked = it }
        i?.likes?.let { LikeCounts.remember(video.id, it) }
        LikeCounts.noteState(video.id, liked)
    }
    LaunchedEffect(video.id) {
        if (descReady) { descReady = false; return@LaunchedEffect }
        desc = try {
            ShortsPlayback.description(video.id).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    LaunchedEffect(video.id, account?.id, chatLive) {
        if (chatLive) LiveChatRepo.preload(video.id, account)
    }
    LaunchedEffect(video.id, account?.id, chatLive) {
        if (chatLive) return@LaunchedEffect
        if (commentsReady) { commentsReady = false; return@LaunchedEffect }
        comments = try {
            CommentsRepository.first(video.id, account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    val relatedChipsState = remember { stash?.chips ?: androidx.compose.runtime.mutableStateOf<List<HistoryChip>>(emptyList()) }
    val relatedChips by relatedChipsState
    val related = remember { stash?.related ?: makeRelatedFeed(video, relatedChipsState) }
    LaunchedEffect(account?.id) { related.load(account) }
    val chipFeed = remember { stash?.chipFeed ?: makeChipFeed(video) }
    fun makeStash() = WatchStash(video.id, info?.takeIf { infoFor == account?.id }, desc, comments, liked, disliked, relatedChipsState, related, chipFeed, account?.id)

    val next = related.items.firstOrNull { it.isPlayable && it.id != video.id }

    val latestNext by rememberUpdatedState(next)
    DisposableEffect(pb) {
        val controls = PipControls(
            prev = { WatchViewer.back() },
            next = { latestNext?.let { WatchViewer.open(it) } },
            toggle = { pb.toggle() }
        )
        PipState.controls = controls
        PipState.watchStop = { pb.player.playWhenReady = false }
        PipState.watchPb = pb
        onDispose {
            if (PipState.controls === controls) PipState.controls = null
            PipState.watchStop = null
            if (PipState.watchPb === pb) PipState.watchPb = null
        }
    }
    val pipCanPrev = WatchViewer.canGoBack
    val pipCanNext = next != null
    LaunchedEffect(video.id, pb.wantPlay, pipCanPrev, pipCanNext) {
        PipState.watchId = video.id
        PipState.watchPlaying = pb.wantPlay
        PipState.watchCanPrev = pipCanPrev
        PipState.watchCanNext = pipCanNext
    }
    var sleepStopped by remember { mutableStateOf(false) }
    LaunchedEffect(pb.ended, WatchPrefs.autoplay, next?.id) {
        if (!pb.ended) return@LaunchedEffect
        if (SleepTimer.endOfVideo) {
            SleepTimer.expire()
            sleepStopped = true
            return@LaunchedEffect
        }
        if (sleepStopped) return@LaunchedEffect
        if (WatchPrefs.autoplay && next != null) WatchViewer.open(next)
    }
    var suggestClosed by remember(pb.ended) { mutableStateOf(false) }
    val suggest = next.takeIf { pb.ended && !WatchPrefs.autoplay && !suggestClosed && !sleepStopped && !PipState.inPip && !SleepTimer.endOfVideo }

    val fullscreen = WatchViewer.fullscreen
    var fsComments by remember { mutableStateOf(false) }
    LaunchedEffect(fullscreen) { if (!fullscreen) fsComments = false }
    LaunchedEffect(fullscreen) { if (!fullscreen) pb.locked = false }
    LaunchedEffect(pb.locked) {
        WatchViewer.rotationLocked = pb.locked
        WatchViewer.screenLocked = pb.locked
    }
    DisposableEffect(Unit) { onDispose { WatchViewer.rotationLocked = false } }
    LaunchedEffect(pb.locked) { if (pb.locked) controlsShown = false }
    val fsAnim = remember { Animatable(0f) }
    LaunchedEffect(fsComments, fullscreen) { fsAnim.animateTo(if (fsComments && fullscreen) 1f else 0f, tween(260)) }
    var fsDesc by remember { mutableStateOf(false) }
    LaunchedEffect(fullscreen) { if (!fullscreen) fsDesc = false }
    val descAnim = remember { Animatable(0f) }
    LaunchedEffect(fsDesc, fullscreen) { descAnim.animateTo(if (fsDesc && fullscreen) 1f else 0f, tween(260)) }
    val fsPanelFraction = maxOf(fsAnim.value, descAnim.value)
    val fsPanelWidth = maxOf(300f, LocalConfiguration.current.screenWidthDp * 0.34f).dp
    val fsPanelPx = with(LocalDensity.current) { fsPanelWidth.toPx() }
    val moreAnim = remember { Animatable(0f) }
    var rootHeight by remember { mutableIntStateOf(1) }
    var rootWidth by remember { mutableIntStateOf(1) }

    val minimize = remember { Animatable(0f) }
    val minGap = remember { Animatable(0f) }
    var minDragging by remember { mutableStateOf(false) }
    var minGoalPx by remember { mutableFloatStateOf(0f) }
    val minRun = remember { floatArrayOf(0f, 0f, 1f, 0f) }
    val dens = LocalDensity.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val minStatusPx = WindowInsets.statusBars.getTop(dens).toFloat()
    val minNavPx = WindowInsets.navigationBars.getBottom(dens).toFloat()
    val miniWPx = with(dens) { WATCH_MINI_WIDTH.toPx() }
    val miniMarginPx = with(dens) { 12.dp.toPx() }
    val miniBarPx = with(dens) { 64.dp.toPx() }
    val rootW = rootWidth.coerceAtLeast(1).toFloat()
    val miniScale = (miniWPx / rootW).coerceIn(0.2f, 1f)
    val videoHPx = rootW * 9f / 16f
    val minTx = rootW - miniWPx - miniMarginPx
    val minTy = rootHeight - miniWPx * 9f / 16f - minNavPx - miniBarPx - miniMarginPx - minStatusPx
    val colors = NanColors
    val pageBg = colors.Background
    fun minF(): Float = if (minDragging) ((minGoalPx + minGap.value) / minRun[2]).coerceIn(0f, 1f) else minimize.value
    fun minPlace() = minGoalPx + minGap.value
    fun minGoal() = if (minRun[1] > 0.5f) minRun[0] else minRun[0] * 0.75f
    val detachPx = with(dens) { 72.dp.toPx() }
    val attachPx = with(dens) { 56.dp.toPx() }
    fun minClick(detach: Boolean) {
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            val from = minPlace()
            minRun[1] = if (detach) 1f else 0f
            minGap.snapTo(from - minGoal())
            minGoalPx = minGoal()
            minGap.animateTo(0f, spring(dampingRatio = 0.95f, stiffness = if (detach) 800f else 850f))
        }
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
    val minimizeDrag = rememberDraggableState { d ->
        if (!minDragging) {
            minDragging = true
            minRun[0] = 0f; minRun[1] = 0f
            minRun[2] = (minTy + minRun[3] * videoHPx * (miniScale - 1f)).coerceAtLeast(rootHeight * 0.33f)
            minGoalPx = 0f
            controlsShown = false
        }
        minRun[0] = (minRun[0] + d).coerceAtLeast(0f)
        if (minRun[1] < 0.5f && minRun[0] >= detachPx) minClick(true)
        else if (minRun[1] > 0.5f && minRun[0] <= attachPx) minClick(false)
        minGoalPx = minGoal()
    }
    fun enterPopup(fromDrag: Boolean) {
        sheet = null
        moreOpen = false
        fsComments = false
        fsDesc = false
        scope.launch { moreAnim.snapTo(0f) }
        WatchMini.start(pb, makeStash(), WatchViewer.historySnapshot(), fromDrag = fromDrag)
        WatchViewer.close()
    }
    LaunchedEffect(PipState.inPip) {
        if (!PipState.inPip) return@LaunchedEffect
        sheet = null
        moreOpen = false
        fsComments = false
        fsDesc = false
        moreAnim.snapTo(0f)
    }
    fun minRelease(v: Float) {
        if (!minDragging) return
        val density = dens.density
        val dismiss = if (minRun[1] > 0.5f) v >= -1200f else v > 800f * density
        val travel = minRun[2]
        val cur = minF()
        scope.launch {
            minimize.snapTo(cur)
            minDragging = false
            minGap.snapTo(0f)
            if (!dismiss) {
                val ms = (60f + 150f * cur).toInt().coerceIn(90, 280)
                minimize.animateTo(0f, tween(ms, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
            } else {
                minimize.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 800f), initialVelocity = (v / travel).coerceIn(0f, 8f))
                WatchMini.instantEnter = true
                enterPopup(fromDrag = true)
            }
        }
    }
    fun minimizeNow() {
        if (minDragging || minimize.isRunning || minimize.value > 0f) return
        if (!PipPrefs.popup) {
            WatchViewer.close()
            return
        }
        if (fullscreen) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            enterPopup(fromDrag = true)
            return
        }
        controlsShown = false
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        scope.launch {
            minimize.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 800f))
            WatchMini.instantEnter = true
            enterPopup(fromDrag = true)
        }
    }
    val channelSerial = remember { ChannelViewer.serial }
    LaunchedEffect(ChannelViewer.serial) { if (ChannelViewer.serial != channelSerial) minimizeNow() }
    LaunchedEffect(fullscreen) { if (!fullscreen) moreAnim.snapTo(0f) }
    DisposableEffect(fullscreen) {
        val window = (context as? android.app.Activity)?.window
        if (fullscreen && window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
        } else {
            onDispose { }
        }
    }

    fun sideDrag(anim: Animatable<Float, AnimationVector1D>, dx: Float) {
        scope.launch { anim.snapTo((anim.value - dx / fsPanelPx).coerceIn(0f, 1f)) }
    }

    fun sideSettle(anim: Animatable<Float, AnimationVector1D>, velocity: Float, setOpen: (Boolean) -> Unit) {
        val target = when {
            velocity > 900f -> 0f
            velocity < -900f -> 1f
            anim.value > 0.5f -> 1f
            else -> 0f
        }
        setOpen(target > 0f)
        if (target > 0f) controlsShown = false
        scope.launch { anim.animateTo(target, tween(220)) }
    }
    fun chatSettle(velocity: Float) = sideSettle(fsAnim, velocity) { fsComments = it; if (it) fsDesc = false }
    fun descSettle(velocity: Float) = sideSettle(descAnim, velocity) { fsDesc = it; if (it) fsComments = false }
    val chatDragState = rememberDraggableState { sideDrag(fsAnim, it) }
    val descDragState = rememberDraggableState { sideDrag(descAnim, it) }

    fun moreDrag(dy: Float, gain: Float = 1f) {
        scope.launch { moreAnim.snapTo((moreAnim.value - dy * gain / rootHeight).coerceIn(0f, 1f)) }
    }

    fun moreSettle(velocity: Float) {
        val target = when {
            velocity > 1000f -> 0f
            velocity < -1000f -> 1f
            moreAnim.value > 0.5f -> 1f
            else -> 0f
        }
        scope.launch { moreAnim.animateTo(target, tween(220)) }
    }

    val moreSwipeState = rememberDraggableState { moreDrag(it, gain = 1.6f) }

    fun openMore() {
        controlsShown = false
        scope.launch { moreAnim.animateTo(1f, tween(260)) }
    }

    fun closeMore() {
        scope.launch { moreAnim.animateTo(0f, tween(240)) }
    }

    val moreChips = remember(relatedChips, info) {
        val author = (info?.author ?: video.channel)?.trim()?.replace(Regex("\\s+"), " ")
        val chId = info?.channelId ?: video.channelId
        val q = (info?.title ?: video.title).trim()
        fun clean(t: String) = t.replace(Regex("[\\s\\u00A0\\u2000-\\u200B\\u202F\\u3000]+"), " ").trim()
        buildList<Pair<String, String?>> {
            add(tr(TextKey.All) to null)
            if (relatedChips.size >= 3) {
                relatedChips.take(3).forEach { add(clean(it.label) to it.token) }
            } else {
                if (!chId.isNullOrBlank()) add((if (author.isNullOrBlank()) tr(TextKey.OfTheChannel) else tr(TextKey.By03, author)) to "c:$chId")
                if (q.isNotEmpty()) add(tr(TextKey.RelatedVideos) to "q:$q")
                add(tr(TextKey.ForYou) to "h:")
            }
        }
    }
    var moreChip by remember { mutableIntStateOf(0) }
    val moreSel = moreChip.coerceIn(0, moreChips.lastIndex)
    val moreFeed = if (moreSel == 0) related else chipFeed
    val moreListState = remember(moreSel) { LazyListState() }

    BackHandler(enabled = true) {
        when {
            moreAnim.value > 0.01f -> closeMore()
            fsComments -> fsComments = false
            fsDesc -> fsDesc = false
            fullscreen -> WatchViewer.updateFullscreen(false)
            panel != null -> closePanel()
            else -> WatchViewer.close()
        }
    }

    fun toggleLike() {
        if (account == null) return toast(context, tr(TextKey.PleaseLogInToLikeTheVideo))
        val now = !liked
        val wasDisliked = disliked
        LikeCounts.noteState(video.id, !now)
        liked = now
        if (now) disliked = false
        likeEffect.play(burst = now)
        scope.launch {
            try {
                ShortsPlayback.like(account, video.id, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                liked = !now
                disliked = wasDisliked
                toast(context, e.shortMessage ?: tr(TextKey.DonTLikeTheVideo))
            }
        }
    }

    fun toggleDislike() {
        if (account == null) return toast(context, tr(TextKey.PleaseLogInToRateTheVideo))
        val now = !disliked
        val wasLiked = liked
        disliked = now
        if (now) liked = false
        scope.launch {
            try {
                ShortsPlayback.dislike(account, video.id, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                disliked = !now
                liked = wasLiked
                toast(context, e.shortMessage ?: tr(TextKey.RatingCannotBeChanged))
            }
        }
    }

    fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, video.watchUrl)
        try {
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    fun setSubscribed(channel: com.nan.nantube.data.SearchResult.Channel, subscribe: Boolean) {
        if (account == null) return toast(context, tr(TextKey.PleaseLogInToSubscribeToThe))
        if (subBusy) return
        subBusy = true
        scope.launch {
            try {
                ChannelSubscriptions.set(account, channel, subscribe)
                if (subscribe) subEffect.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(context, e.shortMessage ?: tr(TextKey.RegistrationStatusCannotBeChanged))
            } finally {
                subBusy = false
            }
        }
    }

    val infoMine = infoFor == account?.id
    val loaded = remember(info, infoMine) { info?.toChannel()?.let { if (infoMine) it else it.copy(subscribed = null) } }
    LaunchedEffect(loaded, account?.id) { loaded?.let { ChannelSubscriptions.observe(account, it) } }
    val channel = loaded ?: ChannelSubscriptions.placeholder(account, info?.channelId ?: video.channelId, video.channel)
    val subscribed = channel != null && ChannelSubscriptions.isSubscribed(account, channel)

    fun descExtras(onTranscript: () -> Unit): @Composable ColumnScope.(DescStats) -> Unit = { stats ->
        WatchDescriptionExtras(
            video = video,
            info = info,
            stats = stats,
            channel = channel,
            subscribed = subscribed,
            account = account,
            subEffect = subEffect,
            onLens = {
                val frame = if (pb.firstFrame) LensSearch.grab(playerHolder[0]) else null
                if (frame == null) {
                    toast(context, tr(TextKey.TheVideoFrameHasNotBeenCaptured))
                } else {
                    scope.launch {
                        if (!LensSearch.open(context, frame)) toast(context, tr(TextKey.CanTOpenGoogleLens))
                    }
                }
            },
            onTranscript = onTranscript,
            onSubscribe = { setSubscribed(it, true) },
            onNotify = { notifyFor = it }
        )
    }
    val likeText = LikeCounts.show(video.id, liked) ?: info?.likes ?: desc?.likesText
    val title = (info?.title ?: ShortsPlayback.meta(video.id)?.title)?.takeIf { it.isNotBlank() } ?: video.title

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(pageBg.copy(alpha = (1f - minF()).coerceIn(0f, 1f))) }
            .onSizeChanged { rootHeight = it.height.coerceAtLeast(1); rootWidth = it.width.coerceAtLeast(1) }
    ) {
        if (WatchPrefs.ambient && !fullscreen && !pb.onTheGo) Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - minF() * 5f).coerceIn(0f, 1f) }) { AmbientGlowBackground(ambientFrame) }
        Column(Modifier.fillMaxSize()) {
            Box(
                (if (fullscreen) Modifier.fillMaxSize().padding(end = fsPanelWidth * fsPanelFraction) else Modifier.fillMaxWidth())
                    .drawBehind { drawRect(Color.Black.copy(alpha = (1f - minF() * 3f).coerceIn(0f, 1f))) }
                    .zIndex(1f)
                    .draggable(
                        state = minimizeDrag,
                        orientation = Orientation.Vertical,
                        enabled = !fullscreen && !PipState.inPip && PipPrefs.popup,
                        onDragStarted = { pos ->
                            minRun[3] = ((pos.y - minStatusPx) / videoHPx).coerceIn(0f, 1f)
                        },
                        onDragStopped = { v -> minRelease(v) }
                    )
            ) {
              Box(
                Modifier
                    .then(if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .then(if (PipState.inPip || fullscreen) Modifier else Modifier.statusBarsPadding())
                    .graphicsLayer {
                        val f = minF()
                        if (f > 0f) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            val sc = 1f + (miniScale - 1f) * f
                            scaleX = sc
                            scaleY = sc
                            translationX = minTx * f
                            translationY = minTy * f
                            val fc = f.coerceAtMost(1f)
                            shadowElevation = 8.dp.toPx() * fc
                            shape = RoundedCornerShape((12.dp.toPx() * fc / sc.coerceAtLeast(0.01f)))
                            clip = true
                        }
                    }
                    .background(Color.Black)
              ) {
                WatchPlayerArea(
                    pb = pb,
                    video = video,
                    upcoming = upcoming,
                    reminderOn = remindNow,
                    onUpcomingNotify = { toggleReminder() },
                    hasNext = next != null,
                    hasPrev = WatchViewer.canGoBack,
                    onPrev = { WatchViewer.back() },
                    captionText = captionText,
                    captionsOn = captionsOn,
                    ambient = WatchPrefs.ambient,
                    holder = playerHolder,
                    onFrame = { ambientFrame = it },
                    onClose = { minimizeNow() },
                    onNext = { next?.let { WatchViewer.open(it) } },
                    onCast = { TvScreen.show(video) },
                    onCc = {
                        if (pb.live) {
                            toast(context, tr(TextKey.LiveStreamingWithoutSubtitles))
                        } else if (captionsOn) {
                            WatchPrefs.setCaption(null)
                        } else {
                            val pick = ShortsCaptions.pick(pb.tracks, WatchPrefs.captionLast) ?: ShortsCaptions.defaultTrack(pb.tracks)
                            if (pick == null) toast(context, if (pb.tracksReady) tr(TextKey.ThisVideoHasNoSubtitles2) else tr(TextKey.LoadingSubtitleList))
                            else WatchPrefs.setCaption(pick.key)
                        }
                    },
                    onSettings = { sheet = WatchSheetPage.Main },
                    controls = controlsShown,
                    onControls = { controlsShown = it },
                    suggest = suggest,
                    onSuggestPlay = { next?.let { WatchViewer.open(it) } },
                    onSuggestClose = { suggestClosed = true; controlsShown = true },
                    seeking = seekDragging,
                    fullscreen = fullscreen,
                    onFullscreen = { WatchViewer.updateFullscreen(!fullscreen); controlsShown = true },
                    fsInfo = if (!fullscreen) null else FullscreenInfo(
                        title = title,
                        channel = info?.author ?: video.channel ?: ShortsPlayback.meta(video.id)?.author,
                        liked = liked,
                        disliked = disliked,
                        nextThumb = next?.hqThumbnail,
                        onLike = { toggleLike() },
                        onDislike = { toggleDislike() },
                        onComments = { fsComments = !fsComments; if (fsComments) { fsDesc = false; controlsShown = false } },
                        onDescription = { fsDesc = !fsDesc; if (fsDesc) { fsComments = false; controlsShown = false } },
                        onSave = { onSave(video) },
                        onShare = { share() },
                        onMore = { moreOpen = true },
                        onMoreVideos = { openMore() },
                        onSwipeUpDrag = { moreDrag(it, gain = 1.6f) },
                        onSwipeUpEnd = { moreSettle(it) }
                    )
                )
                if (!PipState.inPip && suggest == null && (!fullscreen || controlsShown)) WatchSeekBar(
                    live = pb.live,
                    positionMs = pb.positionMs,
                    durationMs = pb.durationMs,
                    bufferedMs = pb.bufferedMs,
                    onSeek = { pb.seekTo(it) },
                    active = controlsShown && !pb.locked,
                    readOnly = pb.locked,
                    onDragging = { seekDragging = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = (1f - minF() * 5f).coerceIn(0f, 1f) }
                        .then(if (fullscreen) Modifier.evenCutoutPadding().padding(start = 12.dp, end = 12.dp, bottom = 56.dp) else Modifier)
                )
              }
            }
            LoadMoreEffect(related.listState, related.items.size) { related.loadMore(account) }
            if (!fullscreen) Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = (1f - minF() * 5f).coerceIn(0f, 1f) }.onSizeChanged { panelAreaHeight = it.height }) {
                LazyColumn(Modifier.fillMaxSize(), state = related.listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    item(key = "head") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = NoRipple) { openPanel(WatchPanel.Description) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                title,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildAnnotatedString {
                                val author = info?.author ?: video.channel ?: ShortsPlayback.meta(video.id)?.author
                                if (author != null) {
                                    withStyle(SpanStyle(color = colors.Text, fontWeight = FontWeight.Medium)) { append(author) }
                                    append("  ")
                                }
                                likeText?.let { append(tr(TextKey.Text0Likes, it)) }
                                val views = compactViews(ShortsPlayback.meta(video.id)?.views ?: desc?.viewsText ?: video.views)
                                views?.let { append("$it  ") }
                                (desc?.publishText ?: video.published).takeIf { publishedIn(views) == null }?.let { raw ->
                                    val shown = publishedIn(raw) ?: relativePublished(desc?.isoDate, ShortsPlayback.meta(video.id)?.publishDate, raw) ?: raw
                                    append("$shown  ")
                                }
                                withStyle(SpanStyle(color = colors.Text, fontWeight = FontWeight.Medium)) { append(tr(TextKey.More2)) }
                            }
                            Text(
                                meta,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = NanColors.TextSecondary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    item(key = "actions") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChannelAvatar(
                                video.copy(
                                    channel = info?.author ?: video.channel,
                                    channelId = info?.channelId ?: video.channelId,
                                    avatar = info?.avatar ?: video.avatar
                                ),
                                32.dp,
                                Modifier.plainClickable { (info?.channelId ?: video.channelId)?.let(ChannelViewer::open) }
                            )
                            Spacer(Modifier.width(10.dp))
                            SubscribeButton(channel, subscribed, account, subEffect, { setSubscribed(it, true) }, { notifyFor = it })
                            Spacer(Modifier.weight(1f))
                            WatchAction(if (liked) WatchThumbUp else WatchThumbUpOutline, tr(TextKey.Prefer2), likeEffect) { toggleLike() }
                            WatchAction(if (disliked) WatchThumbDown else WatchThumbDownOutline, tr(TextKey.Dislike)) { toggleDislike() }
                            WatchAction(WatchShare, tr(TextKey.Share)) { share() }
                            WatchAction(WatchMore, tr(TextKey.More)) { moreOpen = true }
                        }
                    }
                    item(key = "comments") {
                        if (chatLive) LiveChatCard(account, onClick = { openPanel(WatchPanel.Comments) })
                        else WatchCommentSeek(pb) { CommentsCard(comments, onClick = { openPanel(WatchPanel.Comments) }) }
                    }
                    items(related.items, key = { it.id }) { VideoCard(it, account, onSave) }
                    if (related.loadingMore || (related.loading && related.items.isEmpty())) item(key = "footer") { LoadingFooter() }
                }
                panel?.let { open ->
                    DraggablePanel(
                        fraction = panelSheet.fraction,
                        onDrag = { panelSheet.drag(it, panelAreaHeight) },
                        onRelease = { panelSheet.settle(it) { panel = null } },
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .then(if (open == WatchPanel.Comments && chatLive) Modifier else Modifier.imePadding()),
                        handleHeight = 20.dp
                    ) {
                        when (open) {
                            WatchPanel.Description -> WatchCommentSeek(pb) {
                                ShortDescriptionContent(
                                    video = video,
                                    info = info,
                                    likesHint = likeText,
                                    bottomInset = true,
                                    onClose = ::closePanel,
                                    compact = true,
                                    extras = descExtras { openPanel(WatchPanel.Transcript) }
                                )
                            }
                            WatchPanel.Transcript -> TranscriptContent(
                                tracks = pb.tracks,
                                positionMs = pb.positionMs,
                                onSeek = { pb.seekTo(it) },
                                onClose = ::closePanel
                            )
                            WatchPanel.Comments ->
                                if (chatLive) LiveChatContent(video = video, account = account, channelId = info?.channelId ?: video.channelId, subscribed = subscribed, onClose = ::closePanel)
                                else WatchComments(pb, video, account, ::closePanel)
                        }
                    }
                }
            }
        }

        if (fullscreen && !fsComments && !fsDesc && !controlsShown && moreAnim.value == 0f && !PipState.inPip) {
            Column(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(72.dp)) {
                listOf(descDragState to ::descSettle, chatDragState to ::chatSettle).forEach { (state, settle) ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .draggable(state = state, orientation = Orientation.Horizontal, enabled = !pb.locked, onDragStopped = { settle(it) })
                            .draggable(state = moreSwipeState, orientation = Orientation.Vertical, enabled = !pb.locked, onDragStopped = { moreSettle(it) })
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = NoRipple) { controlsShown = true }
                    )
                }
            }
        }

        if (fullscreen && fsAnim.value > 0f) {
            FullscreenSidePanel(
                fraction = fsAnim.value, width = fsPanelWidth, dragState = chatDragState, onSettle = ::chatSettle,
                modifier = if (chatLive) Modifier else Modifier.imePadding()
            ) {
                if (chatLive) LiveChatContent(video = video, account = account, channelId = info?.channelId ?: video.channelId, subscribed = subscribed, onClose = { fsComments = false })
                else WatchComments(pb, video, account) { fsComments = false }
            }
        }

        if (fullscreen && descAnim.value > 0f) {
            FullscreenSidePanel(fraction = descAnim.value, width = fsPanelWidth, dragState = descDragState, onSettle = ::descSettle) {
                WatchCommentSeek(pb) {
                    ShortDescriptionContent(
                        video = video,
                        info = info,
                        likesHint = likeText,
                        bottomInset = false,
                        onClose = { fsDesc = false },
                        compact = true,
                        topPadding = 16.dp,
                        extras = descExtras { WatchViewer.updateFullscreen(false); openPanel(WatchPanel.Transcript) }
                    )
                }
            }
        }

        if (fullscreen && moreAnim.value > 0f) {
            FullscreenMorePanel(
                fraction = moreAnim.value,
                chips = moreChips.map { it.first },
                selected = moreSel,
                onChip = { i ->
                    moreChip = i
                    moreChips.getOrNull(i)?.second?.let { chipFeed.load(account, it) }
                },
                feed = moreFeed,
                listState = moreListState,
                onLoadMore = { moreFeed.loadMore(account) },
                onDrag = { moreDrag(it) },
                onRelease = { moreSettle(it) },
                onClose = { closeMore() },
                onOpen = { WatchViewer.open(it) }
            )
        }

        sheet?.let { page ->
            WatchSettingsSheet(
                pb = pb,
                tracks = pb.tracks,
                page = page,
                onPage = { sheet = it },
                onClose = { sheet = null }
            )
        }

        if (moreOpen && !PipState.inPip) {
            WatchMoreSheet(
                onPip = {
                    if (PipPrefs.popup) {
                        enterPopup(fromDrag = false)
                    } else {
                        PipState.openExperiments = true
                    }
                },
                onSave = { onSave(video) },
                onDownload = { DownloadPanel.open(video, account) },
                onClose = { moreOpen = false }
            )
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

@Composable
private fun WatchCommentSeek(pb: WatchPlayback, content: @Composable () -> Unit) =
    ProvideCommentSeek({ pb.durationMs }, pb::seekTo, content)

@Composable
private fun WatchComments(pb: WatchPlayback, video: VideoItem, account: Account?, onClose: () -> Unit) =
    WatchCommentSeek(pb) { VideoChatContent(video = video, account = account, onClose = onClose) }

@Composable
private fun UpcomingBanner(event: UpcomingEvent, notifyOn: Boolean, onNotify: () -> Unit, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(1_000) }
    }
    val start = event.startMs
    val left = start?.let { ((it - now) / 1000).coerceAtLeast(0) }
    LaunchedEffect(left == 0L, start == null) {
        if (left == 0L) {
            delay(4_000)
            while (true) { onStart(); delay(8_000) }
        } else if (start == null) {
            while (true) { delay(30_000); onStart() }
        }
    }
    val title = when {
        left == null -> event.text ?: tr(TextKey.LiveEventComingSoon)
        left == 0L -> tr(TextKey.TheLiveEventIsAboutToStart)
        else -> tr(TextKey.ThisLiveEventWillStartLater) +
            (if (left >= 3600) "%d:%02d:%02d".format(left / 3600, left % 3600 / 60, left % 60) else "%02d:%02d".format(left / 60, left % 60))
    }
    val sub = start?.let { tr(TextKey.StartsAt, java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, LanguagePrefs.locale).format(java.util.Date(it))) }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(14.dp)).background(Color(0xB3212121))
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, fontSize = 13.sp, color = Color(0xFFCCCCCC), maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color(0x40FFFFFF)).clickable(onClick = onNotify)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (notifyOn) BellRingIcon else BellOffIcon, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(if (notifyOn) tr(TextKey.NotificationsEnabled) else tr(TextKey.NotifyMe), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun WatchAction(icon: ImageVector, description: String, effect: TapEffectState? = null, onClick: () -> Unit) {
    Box(Modifier.size(41.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(CircleShape).clickable(onClick = onClick))
        Icon(icon, description, Modifier.size(22.dp).tapEffect(effect, ring = false), tint = NanColors.Text)
    }
}

@Composable
private fun CommentsCard(page: CommentPage?, onClick: () -> Unit) {
    val total = page?.total
        ?.replace(Regex("\\s*(bình luận|comments?)", RegexOption.IGNORE_CASE), "")?.trim()
        ?.takeIf { c -> c.any(Char::isDigit) }
    val first = page?.items?.firstOrNull()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NanColors.adaptive(NanColors.Popup, NanColors.Surface))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(TextKey.Comment), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (total != null) Text(total, fontSize = 12.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(start = 8.dp))
        }
        if (first != null) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF8E2A5B)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(first.author.trimStart('@').take(1).uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    first.avatar?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Spacer(Modifier.width(12.dp))
                ChatBody(first.text, first.emojis, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun WatchPlayerArea(
    pb: WatchPlayback,
    video: VideoItem,
    upcoming: UpcomingEvent?,
    reminderOn: Boolean,
    onUpcomingNotify: () -> Unit,
    hasNext: Boolean,
    hasPrev: Boolean,
    onPrev: () -> Unit,
    captionText: String?,
    captionsOn: Boolean,
    ambient: Boolean,
    holder: Array<PlayerView?>,
    onFrame: (ImageBitmap?) -> Unit,
    onClose: () -> Unit,
    onNext: () -> Unit,
    onCast: () -> Unit,
    onCc: () -> Unit,
    onSettings: () -> Unit,
    controls: Boolean,
    onControls: (Boolean) -> Unit,
    suggest: VideoItem? = null,
    onSuggestPlay: () -> Unit = {},
    onSuggestClose: () -> Unit = {},
    fullscreen: Boolean = false,
    onFullscreen: () -> Unit = {},
    fsInfo: FullscreenInfo? = null,
    seeking: Boolean = false
) {
    var touch by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    var hintStamp by remember { mutableIntStateOf(0) }
    LaunchedEffect(hintStamp) {
        if (hintStamp == 0) return@LaunchedEffect
        delay(1_500)
        hint = null
    }
    LaunchedEffect(Unit) { WatchPrefs.checkA11yExpiry() }
    val a11y = WatchPrefs.a11yPlayer
    val a11yHideMs = WatchPrefs.hideControlsSeconds * 1_000L
    LaunchedEffect(controls, pb.wantPlay, touch, a11y, a11yHideMs, seeking) {
        if (controls && pb.wantPlay && !pb.ended && !seeking) {
            if (a11y && a11yHideMs <= 0L) return@LaunchedEffect
            delay(if (a11y) a11yHideMs else 3_500L)
            onControls(false)
        }
    }
    DisposableEffect(Unit) { onDispose { holder[0]?.player = null } }
    BackHandler(enabled = pb.locked) { onControls(true) }

    LaunchedEffect(ambient, pb.firstFrame, pb.onTheGo) {
        if (!ambient || !pb.firstFrame || pb.onTheGo) return@LaunchedEffect
        while (true) {
            val view = holder[0]?.videoSurfaceView as? TextureView
            if (view != null && view.isAvailable) {
                view.getBitmap(48, 27)?.let { onFrame(it.asImageBitmap()) }
            }
            delay(2_000)
        }
    }

    val fsNow by rememberUpdatedState(fsInfo)
    val swipeUpState = rememberDraggableState { fsNow?.onSwipeUpDrag?.invoke(it) }
    val tapScope = rememberCoroutineScope()
    val doubleTapSeek = remember { DoubleTapSeek(tapScope) }
    val onControlsNow by rememberUpdatedState(onControls)
    val controlsNow by rememberUpdatedState(controls)
    val a11yNow by rememberUpdatedState(a11y)
    val seekEnabledNow by rememberUpdatedState(!pb.failed && !PipState.inPip && suggest == null && !pb.ended && !pb.locked && !pb.live)
    val holdFastEnabledNow by rememberUpdatedState(
        WatchPrefs.holdFast && !a11y && !pb.failed && !PipState.inPip && suggest == null && !pb.ended && !pb.live && pb.wantPlay
    )
    val holdHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        (if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            .background(Color.Black)
            .pointerInput(pb) {
                awaitEachGesture {
                    awaitFirstDown()
                    val up: androidx.compose.ui.input.pointer.PointerInputChange
                    if (holdFastEnabledNow) {
                        var timedOut = true
                        val heldUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            waitForUpOrCancellation().also { timedOut = false }
                        }
                        if (heldUp == null) {
                            if (!timedOut) return@awaitEachGesture
                            holdHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            onControlsNow(false)
                            pb.startHoldFast()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.none { it.pressed }) break
                                }
                            } finally {
                                pb.endHoldFast()
                            }
                            return@awaitEachGesture
                        }
                        up = heldUp
                    } else {
                        up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    }
                    up.consume()
                    if (a11yNow) {
                        if (!controlsNow) onControlsNow(true)
                        return@awaitEachGesture
                    }
                    doubleTapSeek.tap(
                        side = if (up.position.x < size.width / 2f) -1 else 1,
                        enabled = seekEnabledNow,
                        positionMs = pb.positionMs,
                        durationMs = pb.durationMs,
                        stepSeconds = WatchPrefs.seekSeconds,
                        seekTo = { pb.seekTo(it) },
                        hideControls = { onControlsNow(false) },
                        toggleControls = { onControlsNow(!controlsNow) }
                    )
                }
            }
            .draggable(
                state = swipeUpState,
                orientation = Orientation.Vertical,
                enabled = fullscreen && !controls && fsInfo != null && !pb.locked,
                onDragStopped = { fsNow?.onSwipeUpEnd?.invoke(it) }
            )
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.shorts_player_view, null) as PlayerView).also {
                    holder[0] = it
                    it.player = pb.player
                }
            },
            update = {
                it.player = pb.player
                it.keepScreenOn = !pb.onTheGo
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!pb.firstFrame || pb.onTheGo) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = video.hqThumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = if (pb.onTheGo) 0.45f else 1f,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (pb.onTheGo && !controls) Icon(OnTheGoIcon, null, Modifier.size(44.dp), tint = Color.White)
                }
            }
        }
        when {
            (upcoming != null || pb.waiting) && !pb.live -> UpcomingBanner(
                upcoming ?: UpcomingEvent(null, null),
                notifyOn = reminderOn,
                onNotify = onUpcomingNotify,
                onStart = { pb.retry() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            pb.failed -> Box(
                Modifier.fillMaxSize().background(Color(0x99000000)).clickable { pb.retry() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(tr(TextKey.ThisVideoCannotBePlayedTouchTo), fontSize = 14.sp, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    pb.failReason?.let {
                        Text(
                            it, fontSize = 11.sp, color = Color(0xB3FFFFFF), maxLines = 5, overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
            pb.buffering && !pb.ended -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            }
        }

        DoubleTapSeekOverlay(doubleTapSeek)
        if (PlayerStats.shown) StatsOverlay(pb.player, video.id, Modifier.align(Alignment.TopStart))

        if (pb.holdFast) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = if (fullscreen) 24.dp else 12.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(WatchPrefs.holdSpeed.toString().removeSuffix(".0") + "x", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                Icon(IconFastForward, null, Modifier.size(18.dp), tint = Color.White)
            }
        }

        if (captionsOn && captionText != null && !pb.failed) {
            CaptionOverlay(
                captionText,
                Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = if (controls) (if (fullscreen) 130.dp else 34.dp) else 10.dp)
            )
        }

        AnimatedVisibility(visible = pb.locked && controls && !PipState.inPip, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (fullscreen) Modifier.evenCutoutPadding() else Modifier)) {
                Box(Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = if (fullscreen) 16.dp else 0.dp)) {
                    CircleControl(LockOpenIcon, tr(TextKey.Unlock), 40.dp) { pb.locked = false; touch++ }
                }
                ControlsTimeRow(pb, fullscreen, Modifier.align(Alignment.BottomStart)) {
                    Box(Modifier.size(44.dp))
                }
            }
        }

        AnimatedVisibility(visible = controls && !pb.locked && !pb.failed && !PipState.inPip && suggest == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color(0x66000000)).then(if (fullscreen) Modifier.evenCutoutPadding() else Modifier)) {
                Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = if (fullscreen) 16.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    ControlIcon(Lucide.ChevronDown, tr(TextKey.ZoomOut), 30.dp) { onClose() }
                    if (fullscreen && fsInfo != null) {
                        Column(
                            Modifier.weight(1f)
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = NoRipple) { fsInfo.onDescription() }
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(fsInfo.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            fsInfo.channel?.takeIf { it.isNotBlank() }?.let {
                                Text(it, fontSize = 12.sp, color = Color(0xFFCCCCCC), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    AutoplaySwitch(WatchPrefs.autoplay) {
                        val on = !WatchPrefs.autoplay
                        WatchPrefs.updateAutoplay(on)
                        hint = if (on) tr(TextKey.AutoplayIsOn) else tr(TextKey.AutoplayIsOff)
                        hintStamp++
                        touch++
                    }
                    ControlIcon(WatchCast, tr(TextKey.Transmission), 24.dp) { onCast(); touch++ }
                    Box(Modifier.alpha(if (pb.live) 0.4f else 1f)) {
                        ControlIcon(if (captionsOn) WatchCcOn else WatchCc, tr(TextKey.Caption), 28.dp) { onCc(); touch++ }
                    }
                    ControlIcon(Lucide.Settings, tr(TextKey.Settings), 24.dp) { onSettings(); touch++ }
                    if (a11y) ControlIcon(Lucide.X, tr(TextKey.HideControls), 24.dp) { onControls(false) }
                }
                hint?.let {
                    Text(
                        it,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp)
                    )
                }
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (a11y && !fullscreen) 14.dp else 28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.alpha(if (hasPrev) 1f else 0.4f)) {
                        CircleControl(WatchSkipPrev, tr(TextKey.Before), 44.dp) { if (hasPrev) onPrev(); touch++ }
                    }
                    if (a11y) SeekControl(WatchReplay, tr(TextKey.GoBack0Seconds, WatchPrefs.seekSeconds), WatchPrefs.seekSeconds) {
                        pb.seekTo((pb.positionMs - WatchPrefs.seekSeconds * 1_000L).coerceAtLeast(0L))
                        touch++
                    }
                    CircleControl(
                        when {
                            pb.ended -> WatchReplay
                            pb.wantPlay -> WatchPause
                            else -> WatchPlay
                        },
                        tr(TextKey.PlayPause2), 58.dp
                    ) { pb.toggle(); touch++ }
                    if (a11y) SeekControl(WatchForward, tr(TextKey.Advance0Seconds, WatchPrefs.seekSeconds), WatchPrefs.seekSeconds) {
                        val end = if (pb.durationMs > 0L) pb.durationMs else Long.MAX_VALUE
                        pb.seekTo((pb.positionMs + WatchPrefs.seekSeconds * 1_000L).coerceAtMost(end))
                        touch++
                    }
                    Box(Modifier.alpha(if (hasNext) 1f else 0.4f)) {
                        CircleControl(WatchSkipNext, "Sau", 44.dp) { if (hasNext) onNext(); touch++ }
                    }
                }
                ControlsTimeRow(pb, fullscreen, Modifier.align(Alignment.BottomStart)) {
                    Box(if (fullscreen) Modifier.offset(y = 14.dp) else Modifier) {
                        ControlIcon(if (fullscreen) WatchFullscreenExit else WatchFullscreen, if (fullscreen) tr(TextKey.ZoomOut) else tr(TextKey.FullScreen), 22.dp) { onFullscreen(); touch++ }
                    }
                }
                if (fullscreen && fsInfo != null) {
                    Row(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 14.dp, end = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlIcon(if (fsInfo.liked) WatchThumbUp else WatchThumbUpOutline, tr(TextKey.Prefer2), 22.dp) { fsInfo.onLike(); touch++ }
                            ControlIcon(if (fsInfo.disliked) WatchThumbDown else WatchThumbDownOutline, tr(TextKey.Dislike), 22.dp) { fsInfo.onDislike(); touch++ }
                            ControlIcon(YtComment, tr(TextKey.Comment), 22.dp) { fsInfo.onComments() }
                            ControlIcon(YtBookmark, tr(TextKey.Save), 22.dp) { fsInfo.onSave(); touch++ }
                            ControlIcon(WatchShare, tr(TextKey.Share), 22.dp) { fsInfo.onShare(); touch++ }
                            ControlIcon(WatchMore, tr(TextKey.More), 22.dp) { fsInfo.onMore(); touch++ }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).clickable { fsInfo.onMoreVideos() }
                                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr(TextKey.OtherVideos), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                            fsInfo.nextThumb?.let {
                                Spacer(Modifier.width(10.dp))
                                AsyncImage(
                                    model = it,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(52.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                }
            }
        }
        if (suggest != null && !PipState.inPip) {
            EndSuggestion(suggest, onPlay = onSuggestPlay, onClose = onSuggestClose)
        }
    }
}

@Composable
private fun FullscreenMorePanel(
    fraction: Float,
    chips: List<String>,
    selected: Int,
    onChip: (Int) -> Unit,
    feed: PagedFeed<VideoItem>,
    listState: LazyListState,
    onLoadMore: () -> Unit,
    onDrag: (Float) -> Unit,
    onRelease: (Float) -> Unit,
    onClose: () -> Unit,
    onOpen: (VideoItem) -> Unit
) {
    val dragNow by rememberUpdatedState(onDrag)
    val releaseNow by rememberUpdatedState(onRelease)
    val dragState = rememberDraggableState { dragNow(it) }
    val screen = LocalConfiguration.current
    val cardWidth = ((screen.screenHeightDp - 150) * 16f / 9f).coerceIn(150f, 280f).dp
    val shown = feed.items.filter { it.playlist == null }
    LoadMoreEffect(listState, shown.size, onLoadMore = onLoadMore)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f * fraction))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = NoRipple) { onClose() }
    ) {
        val headerAlpha by animateFloatAsState(
            targetValue = if (fraction >= 0.999f) 1f else 0f,
            animationSpec = tween(if (fraction >= 0.999f) 150 else 80),
            label = "moreHeader"
        )
        Row(
            Modifier
                .fillMaxWidth()
                .zIndex(1f)
                .graphicsLayer { alpha = headerAlpha }
                .draggable(state = dragState, orientation = Orientation.Vertical, onDragStopped = { releaseNow(it) })
                .evenCutoutPadding()
                .padding(start = 18.dp, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr(TextKey.OtherVideos), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
            ControlIcon(Lucide.X, tr(TextKey.Close), 26.dp) { if (headerAlpha > 0.5f) onClose() }
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = (1f - fraction) * size.height }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { releaseNow(it) }
                )
                .evenCutoutPadding()
        ) {
            Spacer(Modifier.weight(1f).fillMaxWidth())
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(chips) { i, label ->
                    val on = i == selected
                    Box(
                        Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) Color(0xFFF1F1F1) else Color(0x33FFFFFF))
                            .clickable { onChip(i) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) Color.Black else Color.White, maxLines = 1)
                    }
                }
            }
            when {
                shown.isEmpty() && (feed.loading || feed.loadingMore) -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                shown.isEmpty() -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text(tr(TextKey.ThereAreNoVideosAvailable), fontSize = 14.sp, color = Color(0xFFCCCCCC))
                }
                else -> LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(shown, key = { it.id }) { v -> MoreVideoCard(v, cardWidth) { onOpen(v) } }
                    if (feed.loadingMore) item(key = "more") {
                        Box(Modifier.width(60.dp).aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun MoreVideoCard(video: VideoItem, width: Dp, onClick: () -> Unit) {
    Column(Modifier.width(width).clip(RoundedCornerShape(12.dp)).clickable { onClick() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF222222))) {
            AsyncImage(
                model = video.hqThumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            video.duration?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Row(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.Top) {
            ChannelAvatar(video, 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(video.title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(video.channel, video.views, video.published.takeIf { publishedIn(video.views) == null }).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, fontSize = 12.sp, color = Color(0xFFAAAAAA), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

private class FullscreenInfo(
    val title: String,
    val channel: String?,
    val liked: Boolean,
    val disliked: Boolean,
    val nextThumb: String?,
    val onLike: () -> Unit,
    val onDislike: () -> Unit,
    val onComments: () -> Unit,
    val onDescription: () -> Unit,
    val onSave: () -> Unit,
    val onShare: () -> Unit,
    val onMore: () -> Unit,
    val onMoreVideos: () -> Unit,
    val onSwipeUpDrag: (Float) -> Unit,
    val onSwipeUpEnd: (Float) -> Unit
)

@Composable
private fun BoxScope.FullscreenSidePanel(
    fraction: Float,
    width: androidx.compose.ui.unit.Dp,
    dragState: androidx.compose.foundation.gestures.DraggableState,
    onSettle: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(width)
            .offset { IntOffset(((1f - fraction) * width.toPx()).roundToInt(), 0) }
            .background(NanColors.Background)
            .draggable(state = dragState, orientation = Orientation.Horizontal, onDragStopped = { onSettle(it) })
            .then(modifier)
    ) {
        Column(Modifier.fillMaxSize(), content = content)
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .size(width = 4.dp, height = 40.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(NanColors.Text.copy(alpha = 0.4f))
        )
    }
}

@Composable
private fun EndSuggestion(video: VideoItem, onPlay: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = NoRipple) { },
        verticalArrangement = Arrangement.Center
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(TextKey.RecommendedVideos), fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
            ControlIcon(Lucide.X, tr(TextKey.Close), 22.dp) { onClose() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(172.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF222222))) {
                AsyncImage(
                    model = video.hqThumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                video.duration?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xB3000000))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                video.channel?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        fontSize = 12.sp,
                        color = MediaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(50)).background(Color(0xFF272727)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) { Text(tr(TextKey.Close), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White) }
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) { Text(tr(TextKey.PlayNow), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.Black) }
        }
    }
}

@Composable
private fun AutoplaySwitch(on: Boolean, onToggle: () -> Unit) {
    val x by animateDpAsState(if (on) 16.dp else 0.dp, tween(150), label = "autoplay")
    Box(
        Modifier
            .width(40.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) Color(0x99555555) else Color(0x66AAAAAA))
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.offset(x = 2.dp + x).size(20.dp).clip(CircleShape).background(if (on) Color.White else Color(0xFF8E8E8E)),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (on) WatchPlay else WatchPause, if (on) tr(TextKey.AutoplayIsOn) else tr(TextKey.AutoplayIsOff), Modifier.size(12.dp), tint = if (on) Color.Black else Color.White)
        }
    }
}

@Composable
private fun AmbientGlowBackground(frame: ImageBitmap?) {
    Box(Modifier.fillMaxWidth().height(420.dp)) {
        Crossfade(targetState = frame, animationSpec = tween(1_200), label = "ambient") { f ->
            if (f != null) {
                Image(
                    bitmap = f,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Medium,
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.6f) }),
                    modifier = Modifier.fillMaxSize().alpha(0.8f)
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, NanColors.Background.copy(alpha = 0.35f), NanColors.Background))
            )
        )
    }
}

/** Hàng thời gian dùng chung cho lúc khóa và chưa khóa để vị trí luôn trùng nhau. */
@Composable
private fun ControlsTimeRow(
    pb: WatchPlayback,
    fullscreen: Boolean,
    modifier: Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp)
            .padding(start = 14.dp, end = if (fullscreen) 12.dp else 4.dp, bottom = if (fullscreen) 76.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (pb.live) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (fullscreen) Modifier.offset(y = 14.dp) else Modifier
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Red))
                Spacer(Modifier.width(6.dp))
                Text(tr(TextKey.Direct), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
            }
        } else Text(
            "${clock(pb.positionMs)} / ${clock(pb.durationMs)}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            modifier = if (fullscreen) Modifier.offset(y = 14.dp) else Modifier
        )
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun ControlIcon(icon: ImageVector, description: String, size: Dp, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(size), tint = Color.White)
    }
}

@Composable
private fun CircleControl(icon: ImageVector, description: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0x55000000)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(size * 0.6f), tint = Color.White)
    }
}

@Composable
private fun SeekControl(icon: ImageVector, description: String, seconds: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color(0x55000000)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(30.dp), tint = Color.White)
        Text(
            "$seconds",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.offset(y = 1.5.dp)
        )
    }
}

@Composable
private fun WatchSeekBar(
    live: Boolean = false,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    readOnly: Boolean = false,
    onDragging: (Boolean) -> Unit = {}
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    var knobBoost by remember { mutableFloatStateOf(0f) }
    var lastMove by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lastMove) {
        delay(120)
        knobBoost = 0f
    }
    val dragging = drag != null
    val onDraggingNow by rememberUpdatedState(onDragging)
    LaunchedEffect(dragging) { onDraggingNow(dragging) }
    DisposableEffect(Unit) { onDispose { onDraggingNow(false) } }
    val knobScale by animateFloatAsState(1f + knobBoost * 1.2f, label = "watchKnob")
    val thumbAmount by animateFloatAsState(if (active || dragging) 1f else 0f, tween(160), label = "watchThumb")
    val trackHeight by animateDpAsState(if (dragging) 3.dp else 2.dp, tween(120), label = "watchTrack")
    val accent by animateColorAsState(if (active || dragging || readOnly) Color(0xFFFF0033) else Color(0xFFCCCCCC), tween(180), label = "watchAccent")
    val played = if (live) 1f else if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val frac = drag ?: played
    val playedNow by rememberUpdatedState(played)
    val buffered = if (durationMs > 0) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(modifier.fillMaxWidth()) {
        drag?.let { f ->
            Text(
                buildAnnotatedString {
                    append(clock((durationMs * f).toLong()))
                    withStyle(SpanStyle(color = Color(0xB3FFFFFF))) { append(" / ${clock(durationMs)}") }
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp)
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(30.dp)
                .then(
                    if (!active || live || readOnly) Modifier else Modifier.pointerInput(durationMs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (durationMs <= 0L || size.width <= 0) return@awaitEachGesture
                            val width = size.width.toFloat()
                            if (kotlin.math.abs(down.position.x - width * playedNow) > 24.dp.toPx()) return@awaitEachGesture
                            down.consume()
                            var frac = playedNow
                            var moved = false
                            drag = frac
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val dx = change.position.x - change.previousPosition.x
                                if (dx != 0f) {
                                    moved = true
                                    frac = (frac + dx / width).coerceIn(0f, 1f)
                                    drag = frac
                                    val dt = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1L)
                                    knobBoost = (kotlin.math.abs(dx) / dt / 2f).coerceIn(0f, 1f)
                                    lastMove = change.uptimeMillis
                                    change.consume()
                                }
                            }
                            if (moved) onSeek((frac * durationMs).toLong().coerceIn(0L, durationMs))
                            drag = null
                        }
                    }
                )
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val track = trackHeight.toPx()
                val top = size.height - track
                drawRect(Color(0xFF444444), Offset(0f, top), Size(size.width, track))
                drawRect(Color(0x33FFFFFF), Offset(0f, top), Size(size.width * buffered, track))
                drawRect(accent, Offset(0f, top), Size(size.width * frac, track))
                if (thumbAmount > 0.01f) {
                    val radius = (if (dragging) 7.dp.toPx() * knobScale else 6.dp.toPx()) * thumbAmount
                    drawCircle(accent, radius, Offset((size.width * frac).coerceIn(radius, size.width - radius), top + track / 2f))
                }
            }
        }
    }
}
