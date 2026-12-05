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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.AudioQualityMode
import com.nan.nantube.data.QualityPrefs
import com.nan.nantube.data.VideoQualityMode

private class QualityOption<T>(val value: T, val title: String, val subtitle: String)

private val VIDEO_OPTIONS get() = listOf(
    QualityOption(VideoQualityMode.AUTO, tr(TextKey.AutomaticRecommended), tr(TextKey.AdjustForTheBestExperienceOnYour)),
    QualityOption(VideoQualityMode.HIGH, tr(TextKey.HigherImageQuality), tr(TextKey.UseMoreData)),
    QualityOption(VideoQualityMode.SAVER, tr(TextKey.SaveData), tr(TextKey.LowerImageQuality))
)

private val AUDIO_OPTIONS get() = listOf(
    QualityOption(AudioQualityMode.HIGH, tr(TextKey.HigherSoundQuality), tr(TextKey.SelectTheAudioStreamWithTheHighest)),
    QualityOption(AudioQualityMode.NORMAL, tr(TextKey.Normal), tr(TextKey.UseLessData))
)

@Composable
fun QualitySettingsScreen(onBack: () -> Unit) {
    val account = AccountStore.selected
    LaunchedEffect(account?.id) { QualityPrefs.bind(account) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.Quality), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(
                tr(TextKey.YouCanSetPreferredStreamingQualityAs),
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                color = NanColors.TextSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp)
            )
            QualitySection(tr(TextKey.VideoQualityOnMobileNetworks), VIDEO_OPTIONS, QualityPrefs.mobile, QualityPrefs::updateMobile)
            QualitySection(tr(TextKey.VideoQualityOnWiFiNetworks), VIDEO_OPTIONS, QualityPrefs.wifi, QualityPrefs::updateWifi)
            QualitySection(tr(TextKey.SoundQuality), AUDIO_OPTIONS, QualityPrefs.audio, QualityPrefs::updateAudio)
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
private fun <T> QualitySection(title: String, options: List<QualityOption<T>>, selected: T, onSelect: (T) -> Unit) {
    YtSectionDivider()
    YtSectionHeader(title)
    options.forEach { option ->
        Row(
            Modifier.fillMaxWidth().clickable { onSelect(option.value) }.padding(start = 16.dp, end = 12.dp, top = 17.5.dp, bottom = 17.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                YtRowTitle(option.title)
                YtRowSub(option.subtitle)
            }
            RadioButton(
                selected = option.value == selected,
                onClick = { onSelect(option.value) },
                colors = RadioButtonDefaults.colors(selectedColor = YtBlue, unselectedColor = NanColors.TextSecondary)
            )
        }
    }
}
