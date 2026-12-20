package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.WatchPrefs

@Composable
fun AccessibilitySettingsScreen(onBack: () -> Unit) {
    val account = AccountStore.selected
    LaunchedEffect(account?.id) { WatchPrefs.bind(account) }
    LaunchedEffect(Unit) { WatchPrefs.checkA11yExpiry() }
    BackHandler(onBack = onBack)
    var hideDialog by remember { mutableStateOf(false) }
    var autoOffDialog by remember { mutableStateOf(false) }
    val on = WatchPrefs.a11yPlayer
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.AccessibilitySupport), onBack)
        YtSwitchRow(
            title = tr(TextKey.AccessibilityPlayer),
            subtitle = tr(TextKey.ShowAccessibilityControlsInThePlayer),
            checked = on,
            onCheckedChange = WatchPrefs::updateA11yPlayer
        )
        Column(Modifier.alpha(if (on) 1f else 0.4f)) {
            YtClickRow(tr(TextKey.HidePlayerControls), hideLabel(WatchPrefs.hideControlsSeconds)) {
                if (on) hideDialog = true
            }
            YtClickRow(tr(TextKey.AutomaticallyTurnOffTheAccessibilityPlayer), autoOffLabel(WatchPrefs.a11yAutoOffDays)) {
                if (on) autoOffDialog = true
            }
        }
    }
    if (hideDialog) {
        ChoiceDialog(
            title = tr(TextKey.HidePlayerControls),
            options = WatchPrefs.HIDE_STEPS,
            label = ::hideLabel,
            selected = WatchPrefs.hideControlsSeconds,
            onSelect = { WatchPrefs.updateHideControlsSeconds(it); hideDialog = false },
            onDismiss = { hideDialog = false }
        )
    }
    if (autoOffDialog) {
        ChoiceDialog(
            title = tr(TextKey.AutomaticallyTurnOffTheAccessibilityPlayer),
            options = WatchPrefs.AUTO_OFF_DAYS,
            label = ::autoOffLabel,
            selected = WatchPrefs.a11yAutoOffDays,
            onSelect = { WatchPrefs.updateA11yAutoOffDays(it); autoOffDialog = false },
            onDismiss = { autoOffDialog = false }
        )
    }
}

private fun hideLabel(seconds: Int): String = if (seconds <= 0) tr(TextKey.Never) else tr(TextKey.Text0Seconds, seconds)

private fun autoOffLabel(days: Int): String = if (days <= 0) tr(TextKey.Never) else tr(TextKey.Text0Days, days)
