package com.nan.nantube.ui.time

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.time.TimePrefs
import com.nan.nantube.data.time.WatchTime
import com.nan.nantube.ui.ChoiceDialog
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.YtDivider
import com.nan.nantube.ui.YtSettingsTopBar
import com.nan.nantube.ui.YtSwitchRow
import com.nan.nantube.ui.YtText
import kotlin.math.abs

private enum class TimeDialog { Bedtime, Break, Shorts }

@Composable
fun TimeManagementScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<TimeDialog?>(null) }
    LaunchedEffect(Unit) {
        WatchTime.ensureLoaded()
        ready = true
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.TimeManagement), onBack)
        if (ready) {
            val week = WatchTime.week()
            val total = week.sum()
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Summary(total, WatchTime.week(1).sum())
                UsageChart(week, WatchTime.today())
                StatRow(tr(TextKey.Today), week.last(), Modifier.padding(top = 20.dp))
                StatRow(tr(TextKey.Last7Days), total)
                Text(
                    tr(TextKey.StatisticsBasedOnTimeSpentWatchingVideos),
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = NanColors.TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
                HorizontalDivider(color = YtDivider)
                Header(tr(TextKey.Reminder))
                ReminderRow(
                    title = tr(TextKey.RemindMeWhenItSTimeTo),
                    subtitle = if (TimePrefs.bedtime >= 0) tr(TextKey.At0, clockText(TimePrefs.bedtime)) else tr(TextKey.TurningOff),
                    on = TimePrefs.bedtime >= 0,
                    onPick = { dialog = TimeDialog.Bedtime },
                    onOff = { TimePrefs.updateBedtime(TimePrefs.OFF) }
                )
                ReminderRow(
                    title = tr(TextKey.RemindMeToPauseWatching),
                    subtitle = if (TimePrefs.breakEvery > 0) tr(TextKey.AfterEach0, minutesText(TimePrefs.breakEvery)) else tr(TextKey.TurnOff),
                    on = TimePrefs.breakEvery > 0,
                    onPick = { dialog = TimeDialog.Break },
                    onOff = { TimePrefs.updateBreakEvery(TimePrefs.OFF) }
                )
                HorizontalDivider(color = YtDivider)
                Header(tr(TextKey.DailyLimit))
                ReminderRow(
                    title = tr(TextKey.LimitViewingOfShortsPage),
                    subtitle = if (TimePrefs.shortsLimit > 0) tr(TextKey.Text0EveryDay, minutesText(TimePrefs.shortsLimit))
                    else tr(TextKey.SetALimitOnHowMuchTime),
                    on = TimePrefs.shortsLimit > 0,
                    onPick = { dialog = TimeDialog.Shorts },
                    onOff = { TimePrefs.updateShortsLimit(TimePrefs.OFF) }
                )
            }
        }
    }
    when (dialog) {
        TimeDialog.Bedtime -> LaunchedEffect(Unit) { showBedtimePicker(context) { dialog = null } }
        TimeDialog.Break -> ChoiceDialog(
            title = tr(TextKey.RemindMeToPauseWatching),
            options = TimePrefs.BREAK_STEPS,
            label = ::minutesText,
            selected = TimePrefs.breakEvery,
            onSelect = { TimePrefs.updateBreakEvery(it); dialog = null },
            onDismiss = { dialog = null }
        )
        TimeDialog.Shorts -> ChoiceDialog(
            title = tr(TextKey.LimitViewingOfShortsPage),
            options = TimePrefs.SHORTS_STEPS,
            label = ::minutesText,
            selected = TimePrefs.shortsLimit,
            onSelect = { TimePrefs.updateShortsLimit(it); dialog = null },
            onDismiss = { dialog = null }
        )
        null -> Unit
    }
}

@Composable
private fun Summary(total: Long, before: Long) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)) {
        Text(tr(TextKey.TheDailyAverageIs0, durationText(total / 7)), fontSize = 17.sp, color = YtText)
        if (before > 0) {
            val change = ((total - before) * 100 / before).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (change >= 0) Lucide.ArrowUp else Lucide.ArrowDown, null, Modifier.size(16.dp), tint = NanColors.TextSecondary)
                Text(tr(TextKey.Text0ComparedToLastWeek, abs(change)), fontSize = 13.5.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun StatRow(title: String, ms: Long, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, fontSize = 17.sp, color = YtText)
        Text(durationText(ms), fontSize = 17.sp, color = NanColors.TextSecondary)
    }
}

@Composable
private fun Header(text: String) =
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = YtText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))

@Composable
private fun ReminderRow(title: String, subtitle: String, on: Boolean, onPick: () -> Unit, onOff: () -> Unit) =
    YtSwitchRow(title, subtitle, on, { if (it) onPick() else onOff() }, onPick)

private fun showBedtimePicker(context: Context, onClose: () -> Unit) {
    val start = TimePrefs.bedtime.takeIf { it >= 0 } ?: TimePrefs.DEFAULT_BEDTIME
    TimePickerDialog(
        context,
        android.R.style.Theme_DeviceDefault_Dialog_Alert,
        { _, hour, minute -> TimePrefs.updateBedtime(hour * 60 + minute) },
        start / 60,
        start % 60,
        true
    ).apply { setOnDismissListener { onClose() } }.show()
}
