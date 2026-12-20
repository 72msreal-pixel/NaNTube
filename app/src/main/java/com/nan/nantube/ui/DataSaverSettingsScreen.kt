package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.QualityPrefs
import com.nan.nantube.data.VideoQualityMode

@Composable
fun DataSaverSettingsScreen(onBack: () -> Unit) {
    val account = AccountStore.selected
    LaunchedEffect(account?.id) { QualityPrefs.bind(account) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.SaveData), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            YtSwitchRow(
                title = tr(TextKey.DataSavingMode),
                subtitle = tr(TextKey.AutomaticallyAdjustSettingsToSaveMobileData),
                checked = QualityPrefs.mobile == VideoQualityMode.SAVER,
                onCheckedChange = { QualityPrefs.updateMobile(if (it) VideoQualityMode.SAVER else VideoQualityMode.AUTO) }
            )
            YtSectionHeader(tr(TextKey.DefaultInstallationMode))
            YtSwitchRow(
                title = tr(TextKey.ReducedVideoQuality),
                subtitle = tr(TextKey.ApplicableWhenViewingUsingWiFi),
                checked = QualityPrefs.wifi == VideoQualityMode.SAVER,
                onCheckedChange = { QualityPrefs.updateWifi(if (it) VideoQualityMode.SAVER else VideoQualityMode.AUTO) }
            )
        }
    }
}
