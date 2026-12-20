package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nan.nantube.data.NanStorage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide

@Composable
fun StorageAccessPrompt(tick: Int, onGrant: () -> Unit) {
    var dismissed by remember { mutableStateOf(false) }
    val granted = remember(tick) { NanStorage.hasAccess() }
    if (granted || dismissed) return
    NanPrompt(
        title = tr(TextKey.KeepDataWhenUninstallingApp),
        onDismiss = { dismissed = true },
        hero = {
            Box(Modifier.size(72.dp).clip(CircleShape).background(PromptBrush), contentAlignment = Alignment.Center) {
                Icon(Lucide.Folder, null, Modifier.size(34.dp), tint = Color.White)
            }
        }
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            tr(TextKey.NantubeWillSaveDownloadedVideosAndSaved) + tr(TextKey.UninstallTheAppAndReinstallItThe),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = NanColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        PrimaryButton(tr(TextKey.GrantPermissions)) { dismissed = true; onGrant() }
        Spacer(Modifier.height(6.dp))
        SecondaryButton(tr(TextKey.Later)) { dismissed = true }
    }
}
