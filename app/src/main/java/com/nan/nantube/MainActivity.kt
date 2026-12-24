package com.nan.nantube

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.general.GeneralPrefs
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.ShortsSeen
import com.nan.nantube.data.TvStore
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.AppRoot
import com.nan.nantube.ui.NaNTubeTheme
import com.nan.nantube.ui.BackgroundPlay
import com.nan.nantube.ui.PipState
import com.nan.nantube.ui.PlaybackWatchdog
import com.nan.nantube.ui.ShortsBackground
import com.nan.nantube.ui.ShortsMini
import com.nan.nantube.ui.SplashIntro
import com.nan.nantube.ui.StorageAccessPrompt
import com.nan.nantube.ui.openVideo
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.ui.DeepLinkSearch
import com.nan.nantube.ui.OpenList
import com.nan.nantube.ui.PlaylistViewer
import com.nan.nantube.ui.ShortsViewer
import com.nan.nantube.ui.ShortsPool
import com.nan.nantube.ui.WatchViewer
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.findKey
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var accessTick by mutableIntStateOf(0)
    private var hadAccess = false

    private val pipScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_PIP_PREV -> ShortsBackground.prev()
                ACTION_PIP_NEXT -> ShortsBackground.next()
                ACTION_PIP_TOGGLE -> ShortsBackground.toggle()
            }
        }
    }

    private var stopped = true

    private var pipLeftPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppInit.ensure(this)
        PlaybackWatchdog.activityCreated()
        // Bị kill khi đang nghe nhạc (vd. chơi game) thì dựng lại thanh nhạc ở trạng thái tạm dừng.
        com.nan.nantube.ui.MusicPlayer.restore(this, autoplay = false)
        ShortsBackground.attach(this)
        NewUploadsWorker.schedule(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PipState.supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PipState.supported) setupPip()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val direction = if (android.text.TextUtils.getLayoutDirectionFromLocale(LanguagePrefs.locale) == android.view.View.LAYOUT_DIRECTION_RTL) {
                androidx.compose.ui.unit.LayoutDirection.Rtl
            } else androidx.compose.ui.unit.LayoutDirection.Ltr
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides direction) {
                NaNTubeTheme(GeneralPrefs.theme) {
                    var showSplash by rememberSaveable { mutableStateOf(true) }
                    Box(Modifier.fillMaxSize()) {
                        AppRoot()
                        if (!showSplash) StorageAccessPrompt(accessTick, onGrant = ::requestStorageAccess)
                        if (showSplash) SplashIntro(onFinished = { showSplash = false })
                        else if (!PipState.inPip) com.nan.nantube.ui.UpdatePrompt()
                    }
                }
            }
        }
        if (savedInstanceState == null) openVideoFrom(intent)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LanguagePrefs.refreshDevice(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val hadLink = intent.data != null && intent.action == Intent.ACTION_VIEW
        openVideoFrom(intent)
        if (hadLink && PipState.inPip) leavePip()
    }

    /** Đang ở cửa sổ popup hệ thống mà mở link từ app khác: đưa app ra toàn màn hình để xem video mới. */
    private fun leavePip() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    /** Link youtube.com / youtu.be / music.youtube.com mở từ trình duyệt hoặc app khác. Trả về true nếu đã xử lý. */
    private fun openLinkFrom(intent: Intent): Boolean {
        val uri = intent.data ?: return false
        if (intent.action != Intent.ACTION_VIEW) return false
        intent.data = null // tránh mở lại khi activity được dựng lại từ recents
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
        val music = host == "music.youtube.com"
        if (host != "youtu.be" && host != "youtube.com" && host != "youtube-nocookie.com" && !music) return false
        val segs = uri.pathSegments
        val first = segs.firstOrNull()
        val idRegex = Regex("[A-Za-z0-9_-]{11}")
        val videoId = when {
            host == "youtu.be" -> first
            first == "watch" -> uri.getQueryParameter("v")
            first == "shorts" || first == "live" || first == "embed" || first == "v" -> segs.getOrNull(1)
            else -> null
        }?.takeIf { idRegex.matches(it) }
        if (videoId != null) {
            com.nan.nantube.ui.closePopupsFor(videoId)
            if (first != "shorts") {
                ShortsViewer.close()
                ShortsPool.pauseAll()
            }
            openVideo(
                this,
                VideoItem(id = videoId, title = "", channel = null, duration = null, views = null, isShort = first == "shorts", live = first == "live"),
                asMusic = music
            )
            return true
        }
        when {
            first == "channel" -> {
                val id = segs.getOrNull(1)?.takeIf { it.startsWith("UC") } ?: return false
                openChannel(id)
            }
            first == "playlist" || first == "watch" -> {
                val list = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() } ?: return false
                closeViewers()
                PlaylistViewer.open = OpenList.of(list, tr(TextKey.Playlist2), null)
            }
            first == "results" -> {
                val q = (uri.getQueryParameter("search_query") ?: uri.getQueryParameter("q"))?.trim()?.takeIf { it.isNotEmpty() } ?: return false
                DeepLinkSearch.pending = q
            }
            first == "hashtag" -> {
                val tag = segs.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return false
                DeepLinkSearch.pending = "#$tag"
            }
            first != null && first.startsWith("@") -> resolveAndOpen("/$first")
            (first == "c" || first == "user") && segs.size >= 2 -> resolveAndOpen("/$first/${segs[1]}")
            first == "clip" && segs.size >= 2 -> resolveAndOpen("/clip/${segs[1]}")
            else -> return false
        }
        return true
    }

    /** Đổi đường dẫn youtube (@handle, /c/, /user/, /clip/) ra video hoặc kênh rồi mở. */
    private fun resolveAndOpen(path: String) {
        pipScope.launch {
            val json = try {
                InnerTube.call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com$path"), AccountStore.selected)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            val video = findKey(json, "watchEndpoint")?.optString("videoId")?.takeIf { it.length == 11 }
            val channel = findKey(json, "browseEndpoint")?.optString("browseId")?.takeIf { it.startsWith("UC") }
            when {
                video != null -> openVideo(this@MainActivity, VideoItem(id = video, title = "", channel = null, duration = null, views = null, isShort = false))
                channel != null -> openChannel(channel)
            }
        }
    }

    private fun closeViewers() {
        PlaylistViewer.open = null
        ShortsViewer.close()
        WatchViewer.close()
        ChannelViewer.close()
    }

    private fun openChannel(id: String) {
        closeViewers()
        ChannelViewer.open(id)
    }

    private fun openVideoFrom(intent: Intent) {
        if (openLinkFrom(intent)) return
        val id = intent.getStringExtra(EXTRA_VIDEO_ID) ?: return
        intent.removeExtra(EXTRA_VIDEO_ID)
        val video = VideoItem(
            id = id,
            title = intent.getStringExtra(EXTRA_VIDEO_TITLE).orEmpty(),
            channel = intent.getStringExtra(EXTRA_VIDEO_CHANNEL),
            duration = null,
            views = null,
            isShort = intent.getBooleanExtra(EXTRA_VIDEO_SHORT, false),
            live = intent.getBooleanExtra(EXTRA_VIDEO_LIVE, false)
        )
        openVideo(this, video)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun setupPip() {
        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter().apply {
                addAction(ACTION_PIP_PREV)
                addAction(ACTION_PIP_NEXT)
                addAction(ACTION_PIP_TOGGLE)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        addOnPictureInPictureModeChangedListener { info ->
            val inPip = info.isInPictureInPictureMode
            PipState.inPip = inPip
            if (inPip) {
                pipLeftPending = false
            } else if (stopped) {
                // Một số máy đóng PiP khi tắt màn hình: chuyển sang phát nền thay vì dừng
                val power = getSystemService(POWER_SERVICE) as android.os.PowerManager
                if (power.isInteractive) ShortsBackground.stopAll() else ShortsBackground.onAppHidden()
            } else {
                pipLeftPending = true
                ShortsBackground.onAppShown()
            }
        }
        val backToPip = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (enterPip()) return
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        }
        onBackPressedDispatcher.addCallback(backToPip)
        pipScope.launch {
            snapshotFlow { listOf(wantsPip, PipState.playing, PipState.short, PipState.watchId, PipState.watchPlaying, PipState.watchCanPrev, PipState.watchCanNext) }.collect {
                backToPip.isEnabled = wantsPip
                updatePipParams()
            }
        }
    }

    private val wantsPip: Boolean get() = PipPrefs.popup && PipState.armed

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pipAction(action: String, request: Int, icon: Int, label: String, enabled: Boolean = true): RemoteAction {
        val intent = PendingIntent.getBroadcast(
            this, request, Intent(action).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(Icon.createWithResource(this, icon), label, label, intent).also { it.isEnabled = enabled }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(): PictureInPictureParams {
        val watch = PipState.watchId != null
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(PipState.ratio)
            .setActions(
                listOf(
                    pipAction(ACTION_PIP_PREV, 1, R.drawable.ic_pip_prev, if (!watch) tr(TextKey.ShortFirst) else tr(TextKey.PreviousVideo), enabled = !watch || PipState.watchCanPrev),
                    if (if (watch) PipState.watchPlaying else PipState.playing) pipAction(ACTION_PIP_TOGGLE, 2, R.drawable.ic_pip_pause, tr(TextKey.Pause))
                    else pipAction(ACTION_PIP_TOGGLE, 2, R.drawable.ic_pip_play, tr(TextKey.Play)),
                    pipAction(ACTION_PIP_NEXT, 3, R.drawable.ic_pip_next, if (!watch) tr(TextKey.ShortContinued) else tr(TextKey.NextVideo), enabled = !watch || PipState.watchCanNext)
                )
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(wantsPip)
        }
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun updatePipParams() {
        try {
            setPictureInPictureParams(buildPipParams())
        } catch (_: Exception) {
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun enterPip(): Boolean {
        if (!PipState.supported || isInPictureInPictureMode || isFinishing) return false
        return runCatching { enterPictureInPictureMode(buildPipParams()) }.getOrDefault(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        ShortsBackground.keepAlive()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && wantsPip) enterPip()
    }

    override fun onDestroy() {
        PipState.inPip = false
        PlaybackWatchdog.activityDestroyed()
        pipScope.cancel()
        if (PipState.supported) runCatching { unregisterReceiver(pipReceiver) }
        if (isFinishing) ShortsBackground.stopAll()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        stopped = false
        ShortsBackground.onAppShown()
    }

    override fun onStop() {
        stopped = true
        when {
            isFinishing || pipLeftPending -> {
                pipLeftPending = false
                ShortsBackground.stopAll()
            }
            !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) -> ShortsBackground.onAppHidden()
        }
        super.onStop()
    }

    override fun onPause() {
        if (!isFinishing) ShortsBackground.keepAlive()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        pipLeftPending = false
        ShortsBackground.onResumed()
        BackgroundPlay.askOnce(this)
        val now = NanStorage.hasAccess()
        if (now && !hadAccess) NanStorage.onAccessChanged() else NanStorage.refresh()
        hadAccess = now
        accessTick++
    }

    private fun requestStorageAccess() {
        val intent = NanStorage.accessSettingsIntent(this)
        if (intent == null) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    companion object {
        private const val ACTION_PIP_PREV = "com.nan.nantube.action.PIP_PREV"
        private const val ACTION_PIP_NEXT = "com.nan.nantube.action.PIP_NEXT"
        private const val ACTION_PIP_TOGGLE = "com.nan.nantube.action.PIP_TOGGLE"
        private const val EXTRA_VIDEO_ID = "open_video_id"
        private const val EXTRA_VIDEO_TITLE = "open_video_title"
        private const val EXTRA_VIDEO_CHANNEL = "open_video_channel"
        private const val EXTRA_VIDEO_SHORT = "open_video_short"
        private const val EXTRA_VIDEO_LIVE = "open_video_live"

        fun openVideoIntent(context: Context, video: VideoItem): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_VIDEO_ID, video.id)
                .putExtra(EXTRA_VIDEO_TITLE, video.title)
                .putExtra(EXTRA_VIDEO_CHANNEL, video.channel)
                .putExtra(EXTRA_VIDEO_SHORT, video.isShort)
                .putExtra(EXTRA_VIDEO_LIVE, video.live)
    }
}
