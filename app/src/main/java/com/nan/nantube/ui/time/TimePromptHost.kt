package com.nan.nantube.ui.time

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.runtime.Composable
import com.nan.nantube.data.time.TimePrefs
import com.nan.nantube.data.time.TimePrompt
import com.nan.nantube.data.time.TimeReminders
import com.nan.nantube.ui.ConfirmDialog
import com.nan.nantube.ui.ShortsViewer

private class PromptSpec(
    val title: String,
    val message: String,
    val stop: String,
    val close: String,
    val onStop: () -> Unit,
    val onClose: () -> Unit = {}
)

@Composable
fun TimePromptHost() {
    val spec = when (TimeReminders.prompt ?: return) {
        TimePrompt.Bedtime -> PromptSpec(
            tr(TextKey.ItSTimeToGoToBed), tr(TextKey.YouHaveSetAReminderAt0, clockText(TimePrefs.bedtime)),
            tr(TextKey.TurnOffReminders), tr(TextKey.Skip), { TimePrefs.updateBedtime(TimePrefs.OFF) }
        )
        TimePrompt.Break -> PromptSpec(
            tr(TextKey.TimeForABreak), tr(TextKey.YouHaveBeenWatching0Continuously, minutesText(TimePrefs.breakEvery)),
            tr(TextKey.TurnOffReminders), tr(TextKey.Skip), { TimePrefs.updateBreakEvery(TimePrefs.OFF) }
        )
        TimePrompt.ShortsLimit -> PromptSpec(
            tr(TextKey.ShortsViewingLimitHasExpired), tr(TextKey.YouHaveSeenEnoughShorts0Today, minutesText(TimePrefs.shortsLimit)),
            tr(TextKey.TurnOffLimits), tr(TextKey.Close), { TimePrefs.updateShortsLimit(TimePrefs.OFF) }, ShortsViewer::close
        )
    }
    ConfirmDialog(
        title = spec.title,
        message = spec.message,
        confirm = spec.close,
        onCancel = { spec.onStop(); TimeReminders.dismiss() },
        cancel = spec.stop,
        onDismiss = TimeReminders::dismiss
    ) {
        spec.onClose()
        TimeReminders.dismiss()
    }
}
