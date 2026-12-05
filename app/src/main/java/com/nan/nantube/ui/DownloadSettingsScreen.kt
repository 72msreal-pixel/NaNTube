package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.data.LanguagePrefs
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.DownloadPrefs
import com.nan.nantube.data.VideoDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DOWNLOAD_HELP_URL get() = "https://support.google.com/youtube/answer/6141269?hl=${LanguagePrefs.hl}"

@Composable
fun DownloadSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = AccountStore.selected
    LaunchedEffect(account?.id) { DownloadPrefs.bind(account) }
    BackHandler(onBack = onBack)

    var qualityDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var usedBytes by remember { mutableLongStateOf(0L) }
    var freeBytes by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(reload) {
        usedBytes = runCatching { VideoDownloads.usedBytes(context.applicationContext) }.getOrDefault(0L)
        freeBytes = withContext(Dispatchers.IO) {
            runCatching { StatFs(Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(-1L)
        }
    }

    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.DownloadableContent), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            YtSectionHeader(tr(TextKey.Download))
            YtClickRow(tr(TextKey.DownloadQuality), DownloadPrefs.qualityLabel(DownloadPrefs.quality)) { qualityDialog = true }
            YtSwitchRow(
                title = tr(TextKey.DownloadOverWiFiOnly),
                checked = DownloadPrefs.wifiOnly,
                onCheckedChange = DownloadPrefs::updateWifiOnly
            )
            YtClickRow(tr(TextKey.DownloadHelp), tr(TextKey.FindAnswersToYourQuestionsAboutHow)) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_HELP_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            YtClickRow(tr(TextKey.DeleteAllDownloads)) { if (!deleting) confirmDelete = true }
            Spacer(Modifier.height(6.dp))
            YtSectionDivider()
            YtSectionHeader(tr(TextKey.AvailableSpace))
            YtSectionDivider()
            StorageBar(usedBytes, freeBytes)
            Spacer(Modifier.height(96.dp))
        }
    }

    if (qualityDialog) {
        QualityDialog(
            selected = DownloadPrefs.quality,
            onSelect = { DownloadPrefs.updateQuality(it); qualityDialog = false },
            onDismiss = { qualityDialog = false }
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = tr(TextKey.DeleteAllDownloadedVideos),
            text = tr(TextKey.AnyVideoAndAudioDownloadedUsingNantube),
            confirm = tr(TextKey.Erase),
            onConfirm = {
                confirmDelete = false
                deleting = true
                scope.launch {
                    try {
                        val count = VideoDownloads.deleteAll(context.applicationContext, account)
                        Toast.makeText(
                            context.applicationContext,
                            if (count > 0) tr(TextKey.Deleted0LoadedItem, count) else tr(TextKey.ThereAreNoVideosToDelete),
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(context.applicationContext, tr(TextKey.CannotDelete0, e.message ?: tr(TextKey.UnknownError)), Toast.LENGTH_SHORT).show()
                    }
                    deleting = false
                    reload++
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun StorageBar(usedBytes: Long, freeBytes: Long) {
    val total = if (freeBytes >= 0) usedBytes + freeBytes else 0L
    val fraction = if (total > 0) (usedBytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.5.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(8.dp).background(StorageFree)) {
            if (usedBytes > 0) Box(Modifier.weight(fraction.coerceIn(0.01f, 1f)).fillMaxSize().background(YtBlue))
            if (fraction < 0.99f) Box(Modifier.weight((1f - fraction).coerceAtLeast(0.01f)).fillMaxSize())
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(YtBlue))
            Spacer(Modifier.width(6.dp))
            Text(tr(TextKey.Used0, sizeText(usedBytes)), fontSize = 13.5.sp, color = YtText, modifier = Modifier.weight(1f))
            Text(
                if (freeBytes >= 0) tr(TextKey.Text0ForFree, sizeText(freeBytes)) else "—",
                fontSize = 13.5.sp,
                color = YtText
            )
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(8.dp).background(StorageFree))
        }
    }
}

private val StorageFree @Composable @ReadOnlyComposable get() = NanColors.TextSoft

private fun sizeText(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    val locale = LanguagePrefs.locale
    return if (bytes >= gb) String.format(locale, "%.2f GB", bytes / gb)
    else String.format(locale, "%d MB", bytes / (1024L * 1024))
}

@Composable
private fun QualityDialog(selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().background(NanColors.Popup, RoundedCornerShape(28.dp)).padding(top = 24.dp, bottom = 8.dp)) {
            Text(
                tr(TextKey.DownloadQuality),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = YtText,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            DownloadPrefs.QUALITY_STEPS.forEach { step ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(step) }.padding(start = 24.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DownloadPrefs.qualityLabel(step), fontSize = 15.sp, color = NanColors.Text, modifier = Modifier.weight(1f))
                    RadioButton(
                        selected = step == selected,
                        onClick = { onSelect(step) },
                        colors = RadioButtonDefaults.colors(selectedColor = YtBlue, unselectedColor = NanColors.TextSecondary)
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    tr(TextKey.Cancel),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = YtBlue,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().background(NanColors.Popup, RoundedCornerShape(28.dp)).padding(top = 24.dp, bottom = 8.dp)) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = YtText,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            Text(
                text,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = NanColors.TextSoft,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            Row(Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    tr(TextKey.Cancel),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = YtBlue,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 12.dp)
                )
                Text(
                    confirm,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = YtBlue,
                    modifier = Modifier.clickable(onClick = onConfirm).padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
        }
    }
}
