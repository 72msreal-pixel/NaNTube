package com.nan.nantube.ui.incognito

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.ui.IconIncognito
import com.nan.nantube.ui.IconMic
import com.nan.nantube.ui.MediaTheme
import com.nan.nantube.ui.NanColors

private val TITLE get() = tr(TextKey.YouAreInIncognitoMode)
private val OFF get() = tr(TextKey.TurnOffIncognitoMode)

private fun turnOff() = PrivacyPrefs.updateIncognito(false)

@Composable
fun IncognitoAvatar(size: Dp, background: Color = NanColors.Divider, tint: Color = NanColors.TextSoft) {
    Box(Modifier.size(size).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Icon(IconIncognito, null, Modifier.size(size * 0.55f), tint = tint)
    }
}

@Composable
fun IncognitoAccountRow() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IncognitoAvatar(36.dp)
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr(TextKey.Anonymous), fontSize = 14.sp)
            Text(TITLE, fontSize = 12.sp, color = NanColors.TextSecondary)
        }
        Icon(Lucide.Check, null, Modifier.size(20.dp), tint = NanColors.Blue)
    }
}

@Composable
fun IncognitoBar() {
    Box(Modifier.fillMaxWidth().background(NanColors.Popup).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(TITLE, fontSize = 14.sp)
    }
}

@Composable
private fun OffButton(label: String, container: Color, content: Color, height: Dp) {
    Box(
        Modifier.fillMaxWidth().height(height).clip(CircleShape).background(container).clickable { turnOff() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = content)
    }
}

@Composable
fun IncognitoHomeBody() {
    Column(
        Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(NanColors.Popup).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(IconIncognito, null, Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(TITLE, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            tr(TextKey.YourActivityDuringThisSessionWillNot),
            fontSize = 14.sp,
            color = NanColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        OffButton(OFF, NanColors.Divider, NanColors.Text, 44.dp)
    }
}

@Composable
fun IncognitoShortsBody(modifier: Modifier = Modifier) = MediaTheme {
    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(tr(TextKey.RecommendationsAreOff), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Text(
            tr(TextKey.InIncognitoModeViewingLogsWillBe) +
                tr(TextKey.WeUseWatchLogsToTailorYour) +
                tr(TextKey.YouCanSearchForVideosToWatch),
            fontSize = 15.sp
        )
        Spacer(Modifier.height(24.dp))
        OffButton(tr(TextKey.TurnOffIncognitoMode2), NanColors.Text, NanColors.OnSolid, 52.dp)
    }
}

@Composable
fun IncognitoProfileBody() {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(80.dp))
        IncognitoAvatar(96.dp, NanColors.TextSoft, NanColors.Background)
        Spacer(Modifier.height(40.dp))
        Text(
            tr(TextKey.WhenYouTurnOnIncognitoModeThe),
            fontSize = 18.sp,
            color = NanColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Text(
            OFF,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = NanColors.Blue,
            modifier = Modifier.clip(CircleShape).clickable { turnOff() }.padding(12.dp)
        )
    }
}

@Composable
fun IncognitoSearchBody(onVoice: () -> Unit) {
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IncognitoAvatar(64.dp, NanColors.Divider, NanColors.Text)
            Spacer(Modifier.height(36.dp))
            Text(tr(TextKey.TheSearchLogIsPausedWhenYou), fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp).clip(CircleShape).background(NanColors.Solid).clickable(onClick = onVoice),
            contentAlignment = Alignment.Center
        ) {
            Icon(IconMic, tr(TextKey.SearchByVoice), Modifier.size(24.dp), tint = NanColors.OnSolid)
        }
    }
}
