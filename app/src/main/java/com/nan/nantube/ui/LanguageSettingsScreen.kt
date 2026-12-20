package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.LanguagePrefs

private val DEVICE_DEFAULT get() = tr(TextKey.DeviceDefault)
private val DEVICE_LANGUAGE get() = tr(TextKey.DeviceLanguage)
private val OPTIONS = listOf<String?>(null) + LanguagePrefs.SUPPORTED

private fun label(tag: String?, none: String) = tag?.let(LanguagePrefs::name) ?: none

@Composable
fun LanguageSettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var appDialog by remember { mutableStateOf(false) }
    var videoPage by remember { mutableStateOf(false) }
    if (videoPage) {
        VideoLanguagePage { videoPage = false }
        return
    }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.Language), onBack)
        YtClickRow(tr(TextKey.AppLanguage), label(LanguagePrefs.app, DEVICE_DEFAULT)) { appDialog = true }
        Row(
            Modifier.fillMaxWidth().clickable { videoPage = true }.padding(start = 16.dp, end = 24.dp, top = 17.5.dp, bottom = 17.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                YtRowTitle(tr(TextKey.PreferredLanguage))
                YtRowSub(tr(TextKey.TheLanguageYouPreferForWatchingVideos))
                Text(
                    tr(TextKey.LearnMore),
                    fontSize = 13.5.sp,
                    color = YtBlue,
                    modifier = Modifier.clickable { uri.openUri("https://support.google.com/youtube/answer/13339776") }
                )
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(24.dp), tint = YtText)
        }
    }
    if (appDialog) {
        ChoiceDialog(
            title = tr(TextKey.AppLanguage),
            options = OPTIONS,
            label = { it?.let(LanguagePrefs::nativeName) ?: DEVICE_DEFAULT },
            selected = LanguagePrefs.app,
            onSelect = { LanguagePrefs.updateApp(it); appDialog = false },
            onDismiss = { appDialog = false }
        )
    }
}

@Composable
private fun VideoLanguagePage(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.PreferredLanguage), onBack)
        LazyColumn(Modifier.fillMaxSize()) {
            items(OPTIONS) { tag ->
                ChoiceRow(label(tag, DEVICE_LANGUAGE), tag == LanguagePrefs.video) { LanguagePrefs.updateVideo(tag) }
            }
        }
    }
}
