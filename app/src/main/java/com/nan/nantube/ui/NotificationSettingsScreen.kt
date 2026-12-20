package com.nan.nantube.ui

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Radio
import com.nan.nantube.LiveReminder
import com.nan.nantube.LiveReminders
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.NotifyPrefs
import com.nan.nantube.data.SubChannel
import java.util.Date

private const val DIALOG_INTERVAL = 0
private const val DIALOG_MODE = 1

private fun modeLabel(mode: Int) =
    if (mode == NotifyPrefs.MODE_ONE) tr(TextKey.SubmitEachVideoNewestFirst) else tr(TextKey.SendThemAllAtOnce)

private fun liveSubtitle(r: LiveReminder): String? =
    listOfNotNull(
        r.channel.ifBlank { null },
        r.start.takeIf { it > 0 }?.let { tr(TextKey.StartsAt, java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, LanguagePrefs.locale).format(Date(it))) }
    ).joinToString(" · ").ifBlank { null }

@Composable
fun NotificationSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val account = AccountStore.selected
    BackHandler(onBack = onBack)
    var dialog by remember { mutableStateOf<Int?>(null) }
    var channels by remember(account?.id) { mutableStateOf<List<SubChannel>>(emptyList()) }
    var lives by remember(account?.id) { mutableStateOf(LiveReminders.all(context, account?.id)) }
    LaunchedEffect(account?.id) { NotifyPrefs.bind(account) }
    LaunchedEffect(account?.id) { channels = account?.let { ChannelSubscriptions.list(it) }.orEmpty() }
    val activeChannels = channels.filter { ChannelNotify.isOn(account, it.id, it.name) }

    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.Notification), onBack)
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                YtSwitchRow(
                    title = tr(TextKey.TurnOnNotifications),
                    subtitle = tr(TextKey.ReportNewVideosAndLiveStreams),
                    checked = NotifyPrefs.enabled,
                    onCheckedChange = { NotifyPrefs.updateEnabled(context, it) }
                )
            }
            item { YtClickRow(tr(TextKey.TestTime), NotifyPrefs.intervalLabel(NotifyPrefs.intervalMin)) { dialog = DIALOG_INTERVAL } }
            item { YtClickRow(tr(TextKey.NotificationFormat), modeLabel(NotifyPrefs.mode)) { dialog = DIALOG_MODE } }
            item { YtSectionDivider() }
            item {
                FloatingDropdown(tr(TextKey.TheChannelHasNotificationsTurnedOn), activeChannels) { c ->
                    RemovableRow(c.name ?: c.id, null, { ChannelAvatar(c.name, 40.dp, directUrl = c.avatar, channelId = c.id) }) {
                        ChannelNotify.set(account, c.id, c.name, false)
                    }
                }
            }
            item {
                FloatingDropdown(tr(TextKey.LiveIsAboutToPlayAndNotifications), lives) { r ->
                    RemovableRow(r.title, liveSubtitle(r), { Icon(Lucide.Radio, null, Modifier.size(40.dp).padding(8.dp), tint = YtText) }) {
                        LiveReminders.remove(context, r.id)
                        lives = LiveReminders.all(context, account?.id)
                    }
                }
            }
        }
    }

    when (dialog) {
        DIALOG_INTERVAL -> ChoiceDialog(
            title = tr(TextKey.TestTime),
            options = NotifyPrefs.INTERVALS,
            label = NotifyPrefs::intervalLabel,
            selected = NotifyPrefs.intervalMin,
            onSelect = { NotifyPrefs.updateInterval(context, it); dialog = null },
            onDismiss = { dialog = null }
        )
        DIALOG_MODE -> ChoiceDialog(
            title = tr(TextKey.NotificationFormat),
            options = listOf(NotifyPrefs.MODE_ALL, NotifyPrefs.MODE_ONE),
            label = ::modeLabel,
            selected = NotifyPrefs.mode,
            onSelect = { NotifyPrefs.updateMode(context, it); dialog = null },
            onDismiss = { dialog = null }
        )
    }
}

@Composable
private fun <T> FloatingDropdown(title: String, list: List<T>, row: @Composable (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { expanded = true }.padding(horizontal = 16.dp, vertical = 17.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            YtRowTitle(title)
            YtRowSub("${list.size}")
        }
        Icon(Lucide.ChevronDown, null, Modifier.size(20.dp), tint = YtText)
    }
    if (expanded) {
        Dialog(onDismissRequest = { expanded = false }) {
            Column(Modifier.fillMaxWidth().background(NanColors.Popup, RoundedCornerShape(28.dp)).padding(top = 24.dp, bottom = 8.dp)) {
                Text(
                    title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = YtText,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
                )
                if (list.isEmpty()) {
                    Text(tr(TextKey.ThereAreNoEntriesYet), fontSize = 13.5.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) { items(list) { row(it) } }
                }
                Row(Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.End) {
                    Text(
                        tr(TextKey.Close),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = YtBlue,
                        modifier = Modifier.clickable { expanded = false }.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RemovableRow(title: String, subtitle: String?, leading: @Composable () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) YtRowSub(subtitle)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
            Icon(TrashIcon, null, Modifier.size(22.dp), tint = YtText)
        }
    }
}
