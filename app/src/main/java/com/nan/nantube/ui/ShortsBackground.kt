package com.nan.nantube.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ShortsBackground {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null
    private var endJob: Job? = null

    private var audioOnlyWatch: WatchPlayback? = null

    private const val SKIP_MS = 10_000L

    @Volatile
    private var hiddenPlayAllowed = false

    fun mayPlay(): Boolean = appVisible || PipState.inPip || hiddenPlayAllowed

    val hiddenAllowed: Boolean get() = hiddenPlayAllowed

    fun audible(): Boolean = ShortsPool.anyPlaying() || WatchPlayback.anyPlaying()

    @Volatile
    var appVisible = true
        private set

    fun attach(context: Context) {
        appContext = context.applicationContext
        ShortsPool.endedListener = { id -> onSlotEnded(id) }
        PlaybackWatchdog.start(context)
    }

    internal val watchPb: WatchPlayback? get() = (WatchMini.pb ?: PipState.watchPb)?.takeIf { !it.released }

    val isWatchSession: Boolean get() = !ShortsMini.open && !PipState.playingShort && watchPb != null

    private val popupShown: Boolean get() = PipState.inPip

    private val onTheGoSession: Boolean get() = isWatchSession && watchPb?.onTheGo == true

    private val screenOff: Boolean
        get() {
            val context = appContext ?: return false
            val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            return power?.isInteractive == false || keyguard?.isKeyguardLocked == true
        }

    // Phát nền ngay từ lúc phát: rời app / tắt màn hình đều tiếp tục phát (chỉ tắt khi người dùng tắt "phát nền" trong cài đặt)
    private fun backgroundAllowed(): Boolean = onTheGoSession || (PipPrefs.background && (!PipPrefs.watchOnly || popupShown || screenOff))

    val currentVideo: VideoItem?
        get() = when {
            ShortsMini.open -> ShortsMini.current
            isWatchSession -> watchPb?.video
            else -> PipState.video
        }

    val isPlaying: Boolean
        get() = when {
            ShortsMini.open -> !ShortsMini.shownPaused
            isWatchSession -> watchPb?.let { it.wantPlay && !it.ended } == true
            else -> PipState.playingShort
        }

    fun positionMs(): Long {
        val id = currentVideo?.id ?: return 0L
        val player = if (isWatchSession) watchPb?.player else ShortsPool.slot(id)?.player
        return (player?.currentPosition ?: 0L).coerceAtLeast(0L)
    }

    fun durationMs(): Long {
        val id = currentVideo?.id ?: return -1L
        val player = if (isWatchSession) watchPb?.player else ShortsPool.slot(id)?.player
        return player?.duration?.takeIf { it > 0 } ?: -1L
    }

    fun isBuffering(): Boolean {
        val id = currentVideo?.id ?: return false
        return if (isWatchSession) watchPb?.buffering == true else ShortsPool.slot(id)?.buffering == true
    }

    fun seekTo(pos: Long) {
        val id = currentVideo?.id ?: return
        val player = if (isWatchSession) watchPb?.player else ShortsPool.slot(id)?.player
        player?.seekTo(pos)
    }

    private fun watchSeek(delta: Long) {
        val pb = watchPb ?: return
        val now = pb.player.currentPosition.coerceAtLeast(0L)
        val duration = pb.player.duration.takeIf { it > 0 }
        pb.seekTo((now + delta).coerceAtLeast(0L).let { if (duration != null) it.coerceAtMost(duration) else it })
    }

    fun prev() {
        if (ShortsMini.open) ShortsMini.prev() else PipState.controls?.prev()
    }

    fun next() {
        if (ShortsMini.open) ShortsMini.next() else PipState.controls?.next()
    }

    fun toggle() {
        if (!appVisible && backgroundAllowed()) hiddenPlayAllowed = true
        when {
            ShortsMini.open -> ShortsMini.toggle()
            isWatchSession -> watchPb?.toggle()
            else -> PipState.controls?.toggle()
        }
    }

    fun mediaPrev() {
        if (isWatchSession) watchSeek(-SKIP_MS) else prev()
    }

    fun mediaNext() {
        if (isWatchSession) watchSeek(SKIP_MS) else next()
    }

    fun keepAlive() {
        val context = appContext ?: return
        if (!backgroundAllowed() && !(PipPrefs.background && PipPrefs.popup && PipState.armed)) return
        if (isPlaying && currentVideo != null) ShortsPlaybackService.ensure(context)
    }

    fun onAppHidden() {
        appVisible = false
        hiddenPlayAllowed = backgroundAllowed()
        val context = appContext ?: return
        if (!hiddenPlayAllowed) {
            if (ShortsMini.open) ShortsMini.paused = true
            ShortsPool.pauseAll()
            watchPb?.player?.playWhenReady = false
            ShortsPlaybackService.stop(context)
            return
        }
        if (isWatchSession) {
            val pb = watchPb ?: return
            if (!pb.wantPlay) return
            BackgroundPlay.played = true
            pb.setBackgroundAudioOnly(true)
            audioOnlyWatch = pb
            ShortsPlaybackService.ensure(context)
            return
        }
        if (!ShortsMini.open) {
            if (!PipState.playingShort) {
                ShortsPool.pauseAll()
                return
            }
            val (list, at) = PipState.snapshot?.invoke() ?: run {
                ShortsPool.pauseAll()
                return
            }
            if (list.isEmpty()) {
                ShortsPool.pauseAll()
                return
            }
            ShortsMini.beginBackground(list, at)
        } else if (ShortsMini.shownPaused) {
            return
        }
        BackgroundPlay.played = true
        ShortsPool.enterAudioOnly(true)
        applyPlayback()
        ShortsPlaybackService.ensure(context)
    }

    fun onAppShown() {
        appVisible = true
        hiddenPlayAllowed = false
        endJob?.cancel()
        ShortsPool.enterAudioOnly(false)
        audioOnlyWatch?.setBackgroundAudioOnly(false)
        audioOnlyWatch = null
        if (ShortsMini.background) {
            val id = ShortsMini.current?.id
            ShortsMini.endBackground()
            PipState.returnId = id
        }
    }

    fun onResumed() {
        val context = appContext ?: return
        if (!ShortsMini.open && !WatchMini.open && !PipState.inPip) ShortsPlaybackService.stop(context)
    }

    fun stopAll() {
        hiddenPlayAllowed = false
        endJob?.cancel()
        PipState.watchStop?.invoke()
        if (ShortsMini.open) ShortsMini.closeAndStop() else ShortsPool.pauseAll()
        ShortsPool.enterAudioOnly(false)
        WatchMini.close()
        audioOnlyWatch?.setBackgroundAudioOnly(false)
        audioOnlyWatch = null
        appContext?.let { ShortsPlaybackService.stop(it) }
    }

    fun onSessionChanged() {
        if (!ShortsMini.open) {
            if (watchPb != null) ShortsPlaybackService.refresh()
            return
        }
        if (!appVisible) applyPlayback()
        ShortsPlaybackService.refresh()
    }

    fun onPopupOpened() {
        ensureService()
    }

    fun ensureService() {
        val context = appContext ?: return
        if ((ShortsMini.open || WatchMini.open) && PipPrefs.background) ShortsPlaybackService.ensure(context)
    }

    fun onPopupClosed() {
        if (hiddenPlayAllowed && !backgroundAllowed()) stopAll()
        val context = appContext ?: return
        if (appVisible && !ShortsMini.open && !WatchMini.open && !PipState.inPip) ShortsPlaybackService.stop(context)
    }

    private fun applyPlayback() {
        val id = ShortsMini.current?.id ?: return
        val list = ShortsMini.list
        val idx = ShortsMini.index
        ShortsPool.window(listOfNotNull(list.getOrNull(idx), list.getOrNull(idx + 1), list.getOrNull(idx - 1)))
        ShortsPool.setActive(id, !ShortsMini.paused)
    }

    private fun onSlotEnded(id: String) {
        if (appVisible || !ShortsMini.open || PipState.inPip) return
        if (ShortsMini.current?.id != id) return
        endJob?.cancel()
        endJob = scope.launch {
            delay(AUTO_SWIPE_TAIL_MS)
            if (!appVisible && ShortsMini.current?.id == id) ShortsMini.next()
        }
    }
}

object BackgroundPlay {
    private const val PREFS = "nantube_background"
    private const val KEY_ASKED = "battery_asked"

    @Volatile
    var played = false

    fun isExempt(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun request(activity: Activity) {
        try {
            activity.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${activity.packageName}"))
            )
        } catch (_: Exception) {
            try {
                activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    fun askOnce(activity: Activity) {
        if (!PipPrefs.unrestricted || !played || isExempt(activity)) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED, false)) return
        prefs.edit().putBoolean(KEY_ASKED, true).apply()
        request(activity)
    }
}
