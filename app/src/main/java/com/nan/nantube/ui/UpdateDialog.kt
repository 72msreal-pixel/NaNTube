package com.nan.nantube.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nan.nantube.BuildConfig
import com.nan.nantube.R
import com.nan.nantube.data.AppUpdater
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import java.util.Locale

private val UpdateRed = Color(0xFFFF0033)
private val UpdatePink = Color(0xFFFF2791)

@Composable
fun UpdatePrompt() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AppUpdater.check() }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (AppUpdater.canInstall(context)) AppUpdater.install(context)
    }

    fun install() {
        if (AppUpdater.canInstall(context)) {
            AppUpdater.install(context)
            return
        }
        Toast.makeText(context, tr(TextKey.UpdateAllowInstall), Toast.LENGTH_LONG).show()
        permission.launch(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        )
    }

    val release = AppUpdater.release ?: return
    val stage = AppUpdater.stage
    if (stage == AppUpdater.Stage.Idle) return

    // Tải xong thì mở trình cài đặt luôn, không bắt bấm thêm
    LaunchedEffect(stage) { if (stage == AppUpdater.Stage.Ready) install() }

    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }

    Dialog(
        onDismissRequest = { if (stage != AppUpdater.Stage.Downloading) AppUpdater.dismiss() },
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 0.85f + 0.15f * enter.value
                    scaleX = s
                    scaleY = s
                    alpha = enter.value.coerceIn(0f, 1f)
                }
                .clip(RoundedCornerShape(28.dp))
                .background(NanColors.Popup)
                .animateContentSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .background(Brush.verticalGradient(listOf(UpdateRed.copy(alpha = 0.28f), Color.Transparent))),
                contentAlignment = Alignment.Center
            ) {
                Image(painterResource(R.drawable.nantube_logo), null, Modifier.size(104.dp))
            }
            Column(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(tr(TextKey.UpdateAvailable), fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                val megabytes = String.format(Locale.US, "%.1f MB", release.size / 1048576f)
                Text(
                    "${BuildConfig.VERSION_NAME}  →  ${release.version}  ·  $megabytes",
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(NanColors.Surface)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    fontSize = 13.sp,
                    color = NanColors.TextSoft,
                    textAlign = TextAlign.Center
                )

                if (release.notes.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NanColors.Surface)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(release.notes, fontSize = 14.sp, lineHeight = 20.sp, color = NanColors.TextSoft)
                    }
                }

                Spacer(Modifier.height(20.dp))

                if (stage == AppUpdater.Stage.Downloading) {
                    val shown by animateFloatAsState(AppUpdater.progress, tween(200), label = "update")
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(NanColors.Surface)) {
                        Box(
                            Modifier
                                .fillMaxWidth(shown)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(UpdateRed, UpdatePink)))
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(tr(TextKey.UpdateDownloading, (AppUpdater.progress * 100).toInt()), fontSize = 14.sp, color = NanColors.TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(tr(TextKey.Cancel)) { AppUpdater.dismiss() }
                } else {
                    if (stage == AppUpdater.Stage.Failed) {
                        Text(tr(TextKey.UpdateFailed), fontSize = 14.sp, color = UpdateRed, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(UpdateRed, UpdatePink)))
                            .clickable {
                                if (stage == AppUpdater.Stage.Ready) install() else AppUpdater.download(context)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val label = if (stage == AppUpdater.Stage.Ready) TextKey.UpdateInstall else TextKey.UpdateNow
                        Text(tr(label), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(tr(TextKey.Later)) { AppUpdater.dismiss() }
                }
            }
        }
    }
}

@Composable
private fun SecondaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = NanColors.TextSecondary)
    }
}
