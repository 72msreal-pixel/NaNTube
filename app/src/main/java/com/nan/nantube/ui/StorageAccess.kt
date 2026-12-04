package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nan.nantube.data.NanStorage

@Composable
fun StorageAccessPrompt(tick: Int, onGrant: () -> Unit) {
    var dismissed by remember { mutableStateOf(false) }
    val granted = remember(tick) { NanStorage.hasAccess() }
    if (granted || dismissed) return
    AlertDialog(
        onDismissRequest = { dismissed = true },
        containerColor = NanColors.Popup,
        title = { Text(tr(TextKey.KeepDataWhenUninstallingApp)) },
        text = {
            Text(
                tr(TextKey.NantubeWillSaveDownloadedVideosAndSaved) +
                    tr(TextKey.UninstallTheAppAndReinstallItThe),
                color = NanColors.TextSoft
            )
        },
        confirmButton = {
            TextButton(onClick = { dismissed = true; onGrant() }) { Text(tr(TextKey.GrantPermissions), color = NanColors.Blue) }
        },
        dismissButton = {
            TextButton(onClick = { dismissed = true }) { Text(tr(TextKey.Later), color = NanColors.TextSecondary) }
        }
    )
}
