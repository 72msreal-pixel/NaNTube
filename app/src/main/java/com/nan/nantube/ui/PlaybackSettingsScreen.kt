package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.WatchPrefs

@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val account = AccountStore.selected
    LaunchedEffect(account?.id) { WatchPrefs.bind(account) }
    BackHandler(onBack = onBack)
    var seekDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.Play), onBack)
        YtSwitchRow(
            title = tr(TextKey.AutomaticallyPlayTheNextVideo),
            subtitle = tr(TextKey.WhenAutoplayIsEnabledSuggestedVideosWill),
            checked = WatchPrefs.autoplay,
            onCheckedChange = WatchPrefs::updateAutoplay
        )
        YtClickRow(tr(TextKey.DoubleTapToRewind), tr(TextKey.Text0Seconds2, WatchPrefs.seekSeconds)) { seekDialog = true }
        YtSwitchRow(
            title = tr(TextKey.PictureWithinPicture),
            subtitle = tr(TextKey.TappingTheHomeButtonWhileWatchingWill),
            checked = PipPrefs.popup,
            onCheckedChange = {
                PipPrefs.updatePopup(it)
                if (!it) {
                    ShortsMini.close()
                    WatchMini.close()
                }
            }
        )
    }
    if (seekDialog) {
        ChoiceDialog(
            title = tr(TextKey.DoubleTapToRewind),
            options = WatchPrefs.SEEK_STEPS,
            label = { tr(TextKey.Text0Seconds3, it) },
            selected = WatchPrefs.seekSeconds,
            onSelect = { WatchPrefs.updateSeekSeconds(it); seekDialog = false },
            onDismiss = { seekDialog = false }
        )
    }
}
