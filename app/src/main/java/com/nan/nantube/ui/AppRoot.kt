package com.nan.nantube.ui

import com.nan.nantube.ui.channel.posts.HomePostsFeed
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.channel.ChannelScreen
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.ui.time.TimePromptHost
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.composables.icons.lucide.CircleUser
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Search
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.data.general.GeneralPrefs
import com.nan.nantube.ui.incognito.IncognitoBar
import kotlinx.coroutines.launch
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoRepository

private enum class Tab(private val textKey: TextKey?) {
    Main(TextKey.Home), Shorts(null), Music(TextKey.Music2), Search(TextKey.Search), Info(TextKey.You);

    fun icon(selected: Boolean): ImageVector = when (this) {
        Main -> if (selected) HouseFilled else HouseOutline
        Shorts -> if (selected) ShortsFilled else ShortsOutline
        Music -> Lucide.Music
        Search -> Lucide.Search
        Info -> if (PrivacyPrefs.incognito) IconIncognito else Lucide.CircleUser
    }

    val label: String get() = textKey?.let { tr(it) } ?: "Shorts"
}

private enum class AddStep { None, Chooser, Code, Web }

private class AddFlow {
    var step by mutableStateOf(AddStep.None)
    var hint by mutableStateOf<String?>(null)
    var keepSelected = false

    fun web(hint: String? = null, keepSelected: Boolean = false) {
        this.hint = hint
        this.keepSelected = keepSelected
        step = AddStep.Web
    }

    fun close() {
        step = AddStep.None
        hint = null
        keepSelected = false
    }
}

private const val SHORTS_STALE_MS = 10 * 60 * 1000L

private const val HISTORY_POLL_MS = 1_000L
private const val ROTATE_HOLD_MS = 1_000L

@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.Main) }
    var playlistSearchReturn by rememberSaveable { mutableStateOf<Tab?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var openList by rememberSaveable { mutableStateOf<OpenList?>(null) }
    var saveVideo by remember { mutableStateOf<VideoItem?>(null) }
    LaunchedEffect(WatchMini.pb) { if (WatchMini.pb != null) saveVideo = null }
    var showAccounts by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    val add = remember { AddFlow() }
    var homeChip by remember { mutableStateOf(0) }
    LaunchedEffect(WebSignInRequest.requested) {
        if (WebSignInRequest.requested) {
            add.web(WebSignInRequest.hint, keepSelected = true)
            WebSignInRequest.requested = false
        }
    }

    val account = AccountStore.selected.takeUnless { PrivacyPrefs.incognito }
    LaunchedEffect(account?.id) {
        com.nan.nantube.data.PipPrefs.bind(account)
        com.nan.nantube.ui.general.PlayerStats.bind(account)
    }
    LaunchedEffect(AccountStore.selected?.id) {
        com.nan.nantube.data.time.TimePrefs.bind(AccountStore.selected)
        com.nan.nantube.data.SabrPrefs.bind(AccountStore.selected)
    }
    LaunchedEffect(AccountStore.selected?.id) { LanguagePrefs.bind(AccountStore.selected) }
    val feedKey = listOf(LanguagePrefs.tag, LanguagePrefs.gl, GeneralPrefs.restricted)
    val mainFeed = remember(feedKey) { homeFeed() }
    val homeShorts = remember(feedKey) { homeShortsFeed() }
    val homePosts = remember(feedKey) { HomePostsFeed() }
    val shorts = remember(feedKey) { shortsFeed() }
    val shortsTab = remember { ShortsTabState() }
    val searchUi = remember(account?.id) { SearchUi.of(account) }
    val searchingFromPlaylist = tab == Tab.Search && playlistSearchReturn != null
    val openPlaylistSearch = {
        playlistSearchReturn = tab
        searchUi.startNew()
        tab = Tab.Search
    }
    val closeSearch = {
        tab = playlistSearchReturn ?: Tab.Main
        playlistSearchReturn = null
    }
    val musicUi = remember { MusicUi() }
    val historyFeed = remember(account?.id) {
        HistoryFeed(forHistory = true, cacheKey = "history") { acc -> VideoRepository.historyPage(acc) }.also { it.seed(account) }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val libraryCovers = remember(account?.id) { LibraryCovers().also { it.seed(account) } }

    LaunchedEffect(account?.id) { shorts.load(account) }
    LaunchedEffect(account?.id) { musicUi.home.load(account, musicUi.submitted) }
    LaunchedEffect(account?.id) {
        if (account == null) return@LaunchedEffect
        launch { libraryCovers.load(account, context) }
    }
    val mainReady = mainFeed.items.isNotEmpty() || mainFeed.error != null || mainFeed.failures > 0
    LaunchedEffect(mainReady) { if (mainReady) SplashGate.ready = true }

    var foreground by remember { mutableStateOf(true) }
    val watching = account != null && foreground && (tab == Tab.Shorts || tab == Tab.Info)
    val infoVisible = foreground && tab == Tab.Info
    LaunchedEffect(historyFeed, watching, infoVisible) {
        if (account == null) return@LaunchedEffect
        if (account.kind == com.nan.nantube.data.LoginKind.WEB) {
            if (infoVisible || historyFeed.loadedKey == null) {
                historyFeed.refresh(account, silent = !infoVisible || historyFeed.loadedKey != null)
                historyFeed.classifyShorts()
            }
            return@LaunchedEffect
        }
        if (!watching) {
            if (historyFeed.loadedKey == null) historyFeed.refresh(account, silent = true)
            return@LaunchedEffect
        }
        while (true) {
            historyFeed.refresh(account, silent = historyFeed.loadedKey != null)
            historyFeed.classifyShorts()
            kotlinx.coroutines.delay(HISTORY_POLL_MS)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var stoppedAt = 0L
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) foreground = false
            if (event == Lifecycle.Event.ON_START) foreground = true
            if (event == Lifecycle.Event.ON_STOP) {
                stoppedAt = SystemClock.elapsedRealtime()
            } else if (event == Lifecycle.Event.ON_START && stoppedAt != 0L &&
                SystemClock.elapsedRealtime() - stoppedAt > SHORTS_STALE_MS
            ) {
                shortsTab.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    val shortsOpen = tab == Tab.Shorts || ShortsViewer.items != null
    val lockPortrait = WatchViewer.video != null || (shortsOpen && !GeneralPrefs.rotateShorts)
    val watchFullscreen = WatchViewer.fullscreen && WatchViewer.video != null
    NanSystemBars(
        activity?.window,
        darkStatus = (shortsOpen && PlaylistViewer.open == null) || WatchViewer.video != null || MusicPlayer.expanded,
        darkNavigation = (shortsOpen && PlaylistViewer.open == null) || watchFullscreen || MusicPlayer.expanded
    )
    DisposableEffect(lockPortrait, watchFullscreen, activity) {
        activity?.requestedOrientation = when {
            watchFullscreen -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            lockPortrait -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose { activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    // Xoay máy: dọc <-> ngang tự vào/thoát toàn màn hình như YouTube (không xoay khi đã khóa màn hình hoặc tắt tự xoay của hệ thống)
    val watchOpen = WatchViewer.video != null
    DisposableEffect(watchOpen, activity) {
        val ctx = activity
        if (!watchOpen || ctx == null) return@DisposableEffect onDispose { }
        var sawLandscape = false
        // Phải giữ nguyên hướng xoay liên tục ROTATE_HOLD_MS mới áp dụng, tránh xoay nhầm.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var pending = 0 // 0 = không có, 1 = ngang, 2 = dọc
        val apply = Runnable {
            val target = pending
            if (WatchViewer.rotationLocked || PipState.inPip) return@Runnable
            val autoRotate = try {
                android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, 1) == 1
            } catch (_: Exception) { true }
            if (!autoRotate) return@Runnable
            if (target == 1) {
                sawLandscape = true
                if (!WatchViewer.fullscreen) WatchViewer.updateFullscreen(true)
            } else if (target == 2) {
                // vào toàn màn hình bằng nút khi đang cầm dọc thì chưa thoát cho tới khi người dùng xoay ngang rồi xoay lại
                if (WatchViewer.fullscreen && sawLandscape) {
                    WatchViewer.updateFullscreen(false)
                    sawLandscape = false
                }
            }
        }
        val listener = object : android.view.OrientationEventListener(ctx) {
            override fun onOrientationChanged(angle: Int) {
                if (angle == android.view.OrientationEventListener.ORIENTATION_UNKNOWN || WatchViewer.rotationLocked || PipState.inPip) {
                    handler.removeCallbacks(apply)
                    pending = 0
                    return
                }
                // Vùng nhận rộng (±35°) để xoay dễ như YouTube; vùng chết chỉ còn ~20° giữa hai hướng
                val landscape = angle in 55..125 || angle in 235..305
                val portrait = angle <= 35 || angle >= 325
                val want = when {
                    landscape -> 1
                    portrait -> 2
                    else -> 0
                }
                if (want == pending) return // vẫn giữ nguyên hướng, để bộ đếm chạy tiếp
                handler.removeCallbacks(apply)
                pending = want
                if (want != 0) handler.postDelayed(apply, ROTATE_HOLD_MS)
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose {
            listener.disable()
            handler.removeCallbacks(apply)
        }
    }

    LaunchedEffect(ShortsMini.startSerial) {
        if (ShortsMini.startSerial == 0 || (tab != Tab.Main && tab != Tab.Shorts)) return@LaunchedEffect
        ShortsViewer.close()
        ChannelViewer.close()
        tab = Tab.Main
        showHistory = false
        showSettings = false
        openList = null
        PlaylistViewer.open = null
    }
    DisposableEffect(account?.id) {
        ShortsMini.loader = { shorts.loadMoreAndWait(account) }
        onDispose { ShortsMini.loader = null }
    }
    LaunchedEffect(PipState.openExperiments) {
        if (!PipState.openExperiments) return@LaunchedEffect
        ShortsViewer.close()
        ChannelViewer.close()
        WatchViewer.close()
        tab = Tab.Info
        showHistory = false
        openList = null
        PlaylistViewer.open = null
        showSettings = true
    }
    LaunchedEffect(DeepLinkSearch.pending) {
        val query = DeepLinkSearch.pending ?: return@LaunchedEffect
        DeepLinkSearch.pending = null
        ShortsViewer.close()
        ChannelViewer.close()
        WatchViewer.close()
        showHistory = false
        showSettings = false
        openList = null
        PlaylistViewer.open = null
        playlistSearchReturn = null
        searchUi.startNew()
        searchUi.search(query)
        tab = Tab.Search
    }
    LaunchedEffect(ShortsMini.expandSerial) {
        if (ShortsMini.expandSerial == 0) return@LaunchedEffect
        val list = ShortsMini.expandList
        val video = list.getOrNull(ShortsMini.expandIndex) ?: return@LaunchedEffect
        val at = shorts.items.indexOfFirst { it.id == video.id }
        if (at >= 0) {
            shortsTab.page = at
            shortsTab.pageVersion = shorts.version
            showHistory = false
            showSettings = false
            openList = null
            PlaylistViewer.open = null
            tab = Tab.Shorts
        } else {
            ShortsViewer.open(list, ShortsMini.expandIndex)
        }
    }
    LaunchedEffect(tab, ShortsViewer.items) {
        if (tab == Tab.Shorts || ShortsViewer.items != null) {
            ShortsMini.close()
            WatchMini.pause()
        }
    }

    BackHandler(enabled = tab != Tab.Main) { tab = Tab.Main }
    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = showHistory && tab == Tab.Info) { showHistory = false }
    BackHandler(enabled = openList != null && tab == Tab.Info) { openList = null }
    BackHandler(enabled = showAccounts) { showAccounts = false }
    BackHandler(enabled = showNotifications) { showNotifications = false }
    BackHandler(enabled = PlaylistViewer.open != null) { PlaylistViewer.open = null }
    BackHandler(enabled = searchingFromPlaylist, onBack = closeSearch)
    BackHandler(enabled = ShortsViewer.items != null) { ShortsViewer.close() }
    BackHandler(enabled = MusicPlayer.expanded) { MusicPlayer.expanded = false }

    Surface(Modifier.fillMaxSize(), color = NanColors.Background, contentColor = NanColors.Text) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when {
                        tab == Tab.Search && (searchingFromPlaylist || PlaylistViewer.open == null) -> SearchScreen(
                            ui = searchUi,
                            account = account,
                            onBack = closeSearch,
                            onSaveToPlaylist = { saveVideo = it }
                        )
                        PlaylistViewer.open != null -> PlaylistScreen(
                            list = PlaylistViewer.open!!,
                            account = account,
                            onSaveToPlaylist = { saveVideo = it },
                            onAddVideo = openPlaylistSearch,
                            onBack = { PlaylistViewer.open = null }
                        )
                        tab == Tab.Info && showSettings -> SettingsScreen(onBack = { showSettings = false }, onAccounts = { showAccounts = true })
                        tab == Tab.Info && openList != null -> PlaylistScreen(
                            list = openList!!,
                            account = account,
                            onSaveToPlaylist = { saveVideo = it },
                            onAddVideo = openPlaylistSearch,
                            onBack = { openList = null }
                        )
                        tab == Tab.Info && showHistory -> HistoryScreen(
                            base = historyFeed,
                            account = account,
                            onSaveToPlaylist = { saveVideo = it },
                            onBack = { showHistory = false }
                        )
                        tab == Tab.Info -> InfoScreen(
                            account = account,
                            history = historyFeed,
                            covers = libraryCovers,
                            onOpenHistory = { showHistory = true },
                            onOpenList = { openList = it },
                            onSaveToPlaylist = { saveVideo = it },
                            onAccountClick = { showAccounts = true },
                            onSettingsClick = { showSettings = true },
                            onSearchClick = { searchUi.startNew(); tab = Tab.Search },
                            onBellClick = { showNotifications = true },
                            onSignIn = { showAccounts = true; add.step = AddStep.Chooser }
                        )
                        tab == Tab.Main -> MainFeedScreen(
                            feed = mainFeed,
                            shortsFeed = homeShorts,
                            posts = homePosts,
                            account = account,
                            chip = homeChip,
                            onChip = { homeChip = it },
                            onSearch = { searchUi.startNew(); tab = Tab.Search },
                            onVoice = { searchUi.startNew(); searchUi.voiceOpen = true; tab = Tab.Search },
                            onNotifications = { showNotifications = true },
                            onSaveToPlaylist = { saveVideo = it }
                        )
                        tab == Tab.Shorts -> ShortsFeedScreen(
                            feed = shorts,
                            state = shortsTab,
                            account = account,
                            onSearch = { searchUi.startNew(); tab = Tab.Search },
                            onSaveToPlaylist = { saveVideo = it }
                        )
                        tab == Tab.Music -> MusicScreen(musicUi, account) { saveVideo = it }
                    }
                    if (PlaylistViewer.open == null || searchingFromPlaylist) ChannelViewer.current?.let { session ->
                        ChannelScreen(
                            session = session,
                            account = account,
                            onSearch = { ChannelViewer.close(); searchUi.startNew(); tab = Tab.Search },
                            onSaveToPlaylist = { saveVideo = it }
                        )
                    }
                    if (MusicPlayer.current != null && !MusicPlayer.expanded) {
                        Box(Modifier.align(Alignment.BottomCenter)) { MiniMusicBar() }
                    }
                }
                AnimatedVisibility(visible = !(tab == Tab.Shorts && ShortsSheet.open) && !PipState.inPip && !BottomBarState.hidden) {
                    BottomBar(selected = tab, onSelect = {
                        if (it == tab) ChannelViewer.close() else ChannelViewer.switch(tab, it)
                        playlistSearchReturn = null
                        tab = it
                        showHistory = false
                        openList = null
                        PlaylistViewer.open = null
                        if (it == Tab.Info) showSettings = false
                    })
                }
            }
            if (showNotifications) {
                NotificationsScreen(
                    account = AccountStore.selected,
                    onBack = { showNotifications = false },
                    onSignIn = { showNotifications = false; showAccounts = true; add.step = AddStep.Chooser }
                )
            }
            if (ShortsViewer.items != null) {
                ShortsViewerOverlay(
                    account = account,
                    onSearch = { ShortsViewer.close(); searchUi.startNew(); tab = Tab.Search },
                    onSave = { saveVideo = it }
                )
            }
            if (WatchViewer.video != null) WatchScreen(account = account, onSave = { saveVideo = it })
            MusicPlayerHost()
            if (TvScreen.open) TvConnectScreen()
            TimePromptHost()
            if (searchUi.voiceOpen) {
                VoiceSearchOverlay(
                    onResult = { searchUi.voiceResult = it; searchUi.voiceOpen = false },
                    onClose = { searchUi.voiceOpen = false }
                )
            }
            saveVideo?.let { video ->
                SaveToPlaylistSheet(video, account, onDismiss = { saveVideo = null })
            }
            DownloadSheet()
            PlaylistDownloadSheet()
            if (showAccounts) {
                AccountPopup(
                    onDismiss = { showAccounts = false },
                    onAdd = { add.step = AddStep.Chooser }
                )
            }
            when (add.step) {
                AddStep.None -> Unit
                AddStep.Chooser -> AddAccountChooser(
                    onDismiss = add::close,
                    onManual = { add.web() },
                    onCode = { add.step = AddStep.Code }
                )
                AddStep.Code -> CodeSignInScreen(onSuccess = add::close, onClose = add::close)
                AddStep.Web -> WebSignInScreen(
                    loginHint = add.hint,
                    keepSelected = add.keepSelected,
                    onSuccess = add::close,
                    onClose = add::close
                )
            }
            if (tab != Tab.Shorts && ShortsViewer.items == null) ShortsMiniWindow(account)
            if (tab != Tab.Shorts && ShortsViewer.items == null && WatchViewer.video == null) WatchMiniWindow(account)
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val immersive = selected == Tab.Shorts
    val colors = if (immersive) MediaColors else NanColors
    Column(Modifier.fillMaxWidth().background(if (immersive) Color.Black else colors.Background)) {
        if (!immersive) HorizontalDivider(color = NanColors.Surface)
        Row(Modifier.fillMaxWidth()) {
            Tab.entries.forEach { t ->
                val tint = if (t == selected) colors.Text else colors.TextSecondary
                Column(
                    Modifier.weight(1f).clickable { onSelect(t) }.padding(top = 8.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(t.icon(t == selected), null, Modifier.size(26.dp), tint = tint)
                    Spacer(Modifier.height(2.dp))
                    Text(t.label, fontSize = 11.5.sp, lineHeight = 14.sp, color = tint)
                }
            }
        }
        if (PrivacyPrefs.incognito) IncognitoBar()
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** Từ khóa tìm kiếm đến từ link ngoài (youtube.com/results, /hashtag/...), AppRoot nhận và mở màn tìm kiếm. */
object DeepLinkSearch {
    var pending by androidx.compose.runtime.mutableStateOf<String?>(null)
}
