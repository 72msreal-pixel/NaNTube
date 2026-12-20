package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.SabrPrefs
import com.nan.nantube.data.ShortsPlayback

@Composable
fun ExperimentsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Lucide.ArrowLeft,
                null,
                Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack).padding(10.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(tr(TextKey.TestNewFeatures), fontSize = 22.sp)
        }
        NanSwitchRow(
            title = tr(TextKey.WatchVideosInPopupFormat),
            subtitle = tr(TextKey.ShortsAndVideosShrinkIntoFloatingWindows),
            checked = PipPrefs.popup,
            onCheckedChange = {
                PipPrefs.updatePopup(it)
                if (!it) {
                    ShortsMini.close()
                    WatchMini.close()
                }
            }
        )
        NanSwitchRow(
            title = tr(TextKey.SupportVideoBackgroundPlay),
            subtitle = tr(TextKey.TurnOffTheScreenOrOpenAnother),
            checked = PipPrefs.background,
            onCheckedChange = {
                PipPrefs.updateBackground(it)
                if (!it && ShortsBackground.appVisible) ShortsPlaybackService.stop(context)
                if (it) ShortsBackground.ensureService()
            }
        )
        NanSwitchRow(
            title = tr(TextKey.OnlyPlaysInTheBackgroundWhileWatching),
            subtitle = tr(TextKey.OnlyPlayInTheBackgroundWhileWatching),
            checked = PipPrefs.watchOnly,
            onCheckedChange = { PipPrefs.updateWatchOnly(it) }
        )
        NanSwitchRow(
            title = tr(TextKey.PlayVideosUsingSabr),
            subtitle = tr(TextKey.YoutubeAutomaticallyChoosesTheQualityOfEach),
            checked = SabrPrefs.enabled,
            onCheckedChange = {
                SabrPrefs.update(it)
                ShortsPlayback.forgetAll()
            }
        )
        var refresh by remember { mutableIntStateOf(0) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        val exempt = remember(refresh) { BackgroundPlay.isExempt(context) }
        NanSwitchRow(
            title = tr(TextKey.UnlimitedBackgroundRunning),
            subtitle = when {
                !PipPrefs.unrestricted -> tr(TextKey.TheDeviceMayMuteAfterAFew)
                exempt -> tr(TextKey.VideoPlayingInTheBackgroundIsNot)
                else -> tr(TextKey.PermissionHasNotBeenGrantedSoThe)
            },
            checked = PipPrefs.unrestricted,
            onCheckedChange = {
                PipPrefs.updateUnrestricted(it)
                if (it && !exempt) (context as? android.app.Activity)?.let { activity -> BackgroundPlay.request(activity) }
            }
        )
    }
}
