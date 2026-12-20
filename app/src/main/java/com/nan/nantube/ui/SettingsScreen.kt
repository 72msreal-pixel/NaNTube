package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Accessibility
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.User
import com.nan.nantube.BuildConfig
import com.nan.nantube.R
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.LoginKind
import com.nan.nantube.ui.general.GeneralSettingsScreen
import com.nan.nantube.ui.time.TimeManagementScreen

private val GENERAL = TextKey.General
private val LANGUAGE = TextKey.Language
private val EXPERIMENTS = TextKey.TestNewFeatures
private val QUALITY = TextKey.Quality
private val PLAYBACK = TextKey.Play
private val CAPTIONS = TextKey.Caption
private val DATA_SAVER = TextKey.SaveData
private val DOWNLOADS = TextKey.DownloadableContent
private val ACCESSIBILITY = TextKey.AccessibilitySupport
private val LIVE_CHAT = TextKey.LiveChat
private val TIME = TextKey.TimeManagement
private val NOTIFICATIONS = TextKey.Notification
private val TV = TextKey.WatchOnTv
private val MANAGE_ACCOUNT = TextKey.SwitchOrManageAccounts
private val ACTIVITY_LOG = TextKey.ManageAllActivityLogs
private const val ACTIVITY_URL = "https://myactivity.google.com/product/youtube"
private val PRIVACY = TextKey.Privacy
private val YOUR_DATA = TextKey.YourDataInNantube
private const val YOUR_DATA_URL = "https://myaccount.google.com/yourdata/youtube"
private val OPENABLE_PAGES = setOf(GENERAL, LANGUAGE, EXPERIMENTS, TIME, NOTIFICATIONS, QUALITY, PLAYBACK, DATA_SAVER, DOWNLOADS, LIVE_CHAT, ACCESSIBILITY, ACTIVITY_LOG, YOUR_DATA, PRIVACY)

private data class SettingItem(val icon: ImageVector, val title: TextKey)

private val accountItems = listOf(
    SettingItem(Lucide.Settings, GENERAL),
    SettingItem(Lucide.User, MANAGE_ACCOUNT),
    SettingItem(Lucide.Languages, LANGUAGE),
    SettingItem(Lucide.Timer, TIME),
    SettingItem(Lucide.Bell, NOTIFICATIONS),
    SettingItem(Lucide.History, ACTIVITY_LOG),
    SettingItem(Lucide.ShieldCheck, YOUR_DATA),
    SettingItem(Lucide.Lock, PRIVACY),
    SettingItem(Lucide.FlaskConical, EXPERIMENTS)
)

private val videoItems = listOf(
    SettingItem(Lucide.Sparkles, TextKey.Quality),
    SettingItem(Lucide.Play, TextKey.Play),
    SettingItem(Lucide.MessageSquare, TextKey.Caption),
    SettingItem(Lucide.SlidersHorizontal, TextKey.SaveData),
    SettingItem(Lucide.Download, DOWNLOADS),
    SettingItem(Lucide.Radio, LIVE_CHAT),
    SettingItem(Lucide.Accessibility, ACCESSIBILITY),
    SettingItem(Lucide.Tv, TextKey.WatchOnTv)
)

@Composable
fun SettingsScreen(onBack: () -> Unit, onAccounts: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableStateOf<TextKey?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(PipState.openExperiments) {
        if (PipState.openExperiments) {
            page = EXPERIMENTS
            PipState.openExperiments = false
        }
    }
    page?.let {
        SettingsPage(it) { page = null }
        return
    }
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
            Text(tr(TextKey.Settings), fontSize = 22.sp)
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item { SectionHeader(tr(TextKey.Account)) }
            items(accountItems) { item ->
                SettingRow(tr(item.title), onClick = {
                    when (item.title) {
                        MANAGE_ACCOUNT -> onAccounts()
                        in OPENABLE_PAGES -> page = item.title
                        else -> Unit
                    }
                }) { Icon(item.icon, null, Modifier.size(24.dp)) }
            }
            item { HorizontalDivider(color = NanColors.Surface) }
            item { SectionHeader(tr(TextKey.PrioritizeVideoAndAudio)) }
            items(videoItems) { item ->
                SettingRow(tr(item.title), onClick = {
                    when (item.title) {
                        CAPTIONS -> openSystemCaptionSettings(context)
                        TV -> TvScreen.show()
                        in OPENABLE_PAGES -> page = item.title
                        else -> Unit
                    }
                }) { Icon(item.icon, null, Modifier.size(24.dp)) }
            }
            item { HorizontalDivider(color = NanColors.Surface) }
            item { SectionHeader(tr(TextKey.Introduce)) }
            item {
                SettingRow("NaNTube", tr(TextKey.Version0, BuildConfig.VERSION_NAME)) {
                    Image(painterResource(R.drawable.nantube_logo), null, Modifier.size(24.dp))
                }
            }
        }
    }
}

internal fun googleUrl(base: String): String =
    AccountStore.selected?.takeIf { it.kind == LoginKind.WEB }?.let { "$base?authuser=${it.authUser}" } ?: base

@Composable
private fun SettingsPage(page: TextKey, onBack: () -> Unit) {
    when (page) {
        GENERAL -> GeneralSettingsScreen(onBack = onBack)
        LANGUAGE -> LanguageSettingsScreen(onBack = onBack)
        EXPERIMENTS -> ExperimentsScreen(onBack = onBack)
        TIME -> TimeManagementScreen(onBack = onBack)
        NOTIFICATIONS -> NotificationSettingsScreen(onBack = onBack)
        QUALITY -> QualitySettingsScreen(onBack = onBack)
        PLAYBACK -> PlaybackSettingsScreen(onBack = onBack)
        DATA_SAVER -> DataSaverSettingsScreen(onBack = onBack)
        DOWNLOADS -> DownloadSettingsScreen(onBack = onBack)
        LIVE_CHAT -> LiveChatSettingsScreen(onBack = onBack)
        ACCESSIBILITY -> AccessibilitySettingsScreen(onBack = onBack)
        ACTIVITY_LOG -> WebPageScreen(tr(TextKey.YoutubeActivityLog), googleUrl(ACTIVITY_URL), onBack)
        PRIVACY -> PrivacySettingsScreen(onBack = onBack)
        YOUR_DATA -> WebPageScreen(tr(TextKey.YourDataInYoutube), googleUrl(YOUR_DATA_URL), onBack)
        else -> Unit
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
    )
}

@Composable
private fun SettingRow(title: String, subtitle: String? = null, onClick: () -> Unit = {}, leading: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(20.dp))
        Column {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) {
                Text(subtitle, fontSize = 13.sp, color = NanColors.TextSecondary)
            }
        }
    }
}

private fun openSystemCaptionSettings(context: android.content.Context) {
    val intents = listOf(
        android.content.Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS),
        android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
    )
    for (intent in intents) {
        if (runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
