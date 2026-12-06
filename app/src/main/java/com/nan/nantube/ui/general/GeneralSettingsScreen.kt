package com.nan.nantube.ui.general

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.data.general.GeneralPrefs
import com.nan.nantube.data.general.ThemeMode
import com.nan.nantube.ui.ChoiceDialog
import com.nan.nantube.ui.YtClickRow
import com.nan.nantube.ui.YtSettingsTopBar
import com.nan.nantube.ui.YtSwitchRow

private enum class Pick { Theme, Voice, Location }

private val VOICE_OPTIONS = listOf<String?>(null) + LanguagePrefs.SUPPORTED

@Composable
fun GeneralSettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var pick by remember { mutableStateOf<Pick?>(null) }
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.General), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            YtClickRow(tr(TextKey.Interface), GeneralPrefs.theme.label) { pick = Pick.Theme }
            YtSwitchRow(
                title = tr(TextKey.RotateVideoShorts),
                subtitle = tr(TextKey.EnableALandscapeLayoutForShortsVideos),
                checked = GeneralPrefs.rotateShorts,
                onCheckedChange = GeneralPrefs::updateRotateShorts
            )
            YtClickRow(tr(TextKey.LanguageForVoiceSearch), LanguagePrefs.voice?.let(LanguagePrefs::name) ?: tr(TextKey.Default)) {
                pick = Pick.Voice
            }
            YtClickRow(tr(TextKey.Location), LanguagePrefs.gl.takeIf { it.isNotEmpty() }?.let(LanguagePrefs::countryName) ?: tr(TextKey.Default)) { pick = Pick.Location }
            YtSwitchRow(
                title = tr(TextKey.RestrictedMode),
                subtitle = tr(TextKey.ThisModeHelpsHideVideosThatAre),
                checked = GeneralPrefs.restricted,
                onCheckedChange = GeneralPrefs::updateRestricted
            )
            YtSwitchRow(
                title = tr(TextKey.TurnOnDetailedStatistics),
                checked = GeneralPrefs.stats,
                onCheckedChange = GeneralPrefs::updateStats
            )
        }
    }
    when (pick) {
        Pick.Theme -> ChoiceDialog(
            title = tr(TextKey.Interface),
            options = ThemeMode.entries,
            label = ThemeMode::label,
            selected = GeneralPrefs.theme,
            onSelect = { GeneralPrefs.updateTheme(it); pick = null },
            onDismiss = { pick = null }
        )
        Pick.Voice -> ChoiceDialog(
            title = tr(TextKey.LanguageForVoiceSearch),
            options = VOICE_OPTIONS,
            label = { it?.let(LanguagePrefs::name) ?: tr(TextKey.Default) },
            selected = LanguagePrefs.voice,
            onSelect = { LanguagePrefs.updateVoice(it); pick = null },
            onDismiss = { pick = null }
        )
        Pick.Location -> ChoiceDialog(
            title = tr(TextKey.Location),
            options = remember(LanguagePrefs.tag) { LanguagePrefs.countries() },
            label = LanguagePrefs::countryName,
            selected = LanguagePrefs.gl,
            onSelect = { LanguagePrefs.updateLocation(it); pick = null },
            onDismiss = { pick = null }
        )
        null -> Unit
    }
}
