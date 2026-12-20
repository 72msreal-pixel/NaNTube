package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ThumbsUp
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.SearchResult
import com.nan.nantube.data.ShortInfo
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.channel.ChannelViewer

@Composable
internal fun SubscribeButton(
    channel: SearchResult.Channel?,
    subscribed: Boolean,
    account: Account?,
    effect: TapEffectState,
    onSubscribe: (SearchResult.Channel) -> Unit,
    onNotify: (SearchResult.Channel) -> Unit,
    modifier: Modifier = Modifier
) {
    if (subscribed && channel != null) {
        PillButton(
            tr(TextKey.Registered), NanColors.Text.copy(alpha = 51f / 255f), NanColors.Text,
            leading = if (ChannelNotify.isOn(account, channel.id, channel.title)) BellRingIcon else BellOffIcon,
            trailing = Lucide.ChevronDown,
            modifier = modifier.tapEffect(effect)
        ) { onNotify(channel) }
    } else {
        PillButton(tr(TextKey.Register), NanColors.Solid, NanColors.OnSolid, modifier = modifier.tapEffect(effect)) {
            channel?.let(onSubscribe)
        }
    }
}

@Composable
private fun ExtraSection(title: String, subtitle: String, button: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, fontSize = 13.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50))
                .border(BorderStroke(1.dp, NanColors.Divider), RoundedCornerShape(50))
                .plainClickable(onClick),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon?.let { Icon(it, null, Modifier.size(20.dp), tint = NanColors.Text); Spacer(Modifier.width(10.dp)) }
            Text(button, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = NanColors.TextSecondary)
        Spacer(Modifier.width(16.dp))
        Text(label, fontSize = 14.sp, color = NanColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun VideoDetails(stats: DescStats) {
    Column(Modifier.fillMaxWidth().padding(top = 32.dp)) {
        Text(tr(TextKey.VideoDetails), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        stats.date?.let { DetailRow(CalendarIcon, tr(TextKey.Day), it) }
        stats.views?.let { DetailRow(PlaySquareIcon, tr(TextKey.View), it) }
        stats.likes?.let { DetailRow(Lucide.ThumbsUp, tr(TextKey.Likes), it) }
    }
}

@Composable
internal fun WatchDescriptionExtras(
    video: VideoItem,
    info: ShortInfo?,
    stats: DescStats,
    channel: SearchResult.Channel?,
    subscribed: Boolean,
    account: Account?,
    subEffect: TapEffectState,
    onLens: () -> Unit,
    onTranscript: () -> Unit,
    onSubscribe: (SearchResult.Channel) -> Unit,
    onNotify: (SearchResult.Channel) -> Unit
) {
    val author = info?.author ?: video.channel
    ExtraSection(tr(TextKey.SearchInThisVideo), tr(TextKey.BuyProductsTranslateTextAndMore), tr(TextKey.GoogleLens), LensIcon, onLens)
    ExtraSection(tr(TextKey.Transcript), tr(TextKey.FollowVideoContentWithTranscripts), tr(TextKey.ShowTranscript), onClick = onTranscript)
    Spacer(Modifier.height(28.dp))
    val channelId = info?.channelId ?: video.channelId
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).plainClickable { channelId?.let(ChannelViewer::open) }, verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(
                video.copy(channel = author, channelId = channelId, avatar = info?.avatar ?: video.avatar),
                40.dp
            )
            Spacer(Modifier.width(12.dp))
            Text(
                author.orEmpty(),
                fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        SubscribeButton(channel, subscribed, account, subEffect, onSubscribe, onNotify)
    }
    VideoDetails(stats)
}
