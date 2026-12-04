package com.nan.nantube.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.SearchResult
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.Avatar
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.NotificationSheet
import com.nan.nantube.ui.SubscribeButton
import com.nan.nantube.data.Tick
import com.nan.nantube.ui.VerifiedBadge
import com.nan.nantube.ui.isOwnChannel
import com.nan.nantube.ui.plainClickable
import com.nan.nantube.ui.rememberSubscriber
import com.nan.nantube.ui.rememberTapEffect

@Composable
internal fun ChannelHeader(page: ChannelPage, account: Account?, onAbout: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        page.banner?.let {
            AsyncImage(
                model = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1008f / 276f).clip(RoundedCornerShape(8.dp)).background(NanColors.Surface)
            )
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(page)
            Spacer(Modifier.width(16.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        page.name, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    if (page.tick != Tick.NONE) VerifiedBadge(page.tick, 16.dp, Modifier.padding(start = 8.dp), background = NanColors.Text, tint = NanColors.Background)
                }
                page.handle?.let { Text(it, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium) }
                page.stats?.let { Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = NanColors.TextSecondary) }
            }
        }
        page.description?.let { Summary(it, onAbout) }
        page.linkSummary?.let {
            Row(Modifier.padding(top = 12.dp).plainClickable(onAbout), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Link, null, Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(it, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        ChannelSubscribe(page, account)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Summary(description: String, onMore: () -> Unit) {
    val text = remember(description) { description.replace(Regex("\\s+"), " ").trim() }
    var end by remember(text) { mutableIntStateOf(text.length) }
    val more = NanColors.Text
    Text(
        buildAnnotatedString {
            append(text.take(end).trimEnd())
            append(" ")
            withStyle(SpanStyle(color = more, fontWeight = FontWeight.Medium)) { append(tr(TextKey.More2)) }
        },
        fontSize = 12.sp, lineHeight = 16.sp, color = NanColors.TextSecondary, maxLines = 2,
        onTextLayout = {
            if (it.hasVisualOverflow && end > 0) end = (minOf(end, it.getLineEnd(it.lineCount - 1, true)) - 4).coerceAtLeast(0)
        },
        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().plainClickable(onMore)
    )
}

@Composable
internal fun ChannelSubscribe(page: ChannelPage, account: Account?, modifier: Modifier = Modifier.padding(top = 12.dp).fillMaxWidth().height(40.dp)) {
    val channel = remember(page.id) { SearchResult.Channel(page.id, page.name, page.handle, page.stats, page.avatar) }
    if (isOwnChannel(account, channel)) return
    var checked by remember(page.id, account?.id) { mutableStateOf(account == null) }
    var showNotify by remember { mutableStateOf(false) }
    val effect = rememberTapEffect()
    val subscriber = rememberSubscriber(account, effect)
    LaunchedEffect(page.id, account?.id) {
        account?.let { ChannelSubscriptions.refresh(it, channel) }
        checked = true
    }
    if (!checked && ChannelSubscriptions.state(account, page.id) == null) {
        Box(modifier.clip(RoundedCornerShape(50)).background(NanColors.Surface))
        return
    }

    SubscribeButton(
        channel,
        subscribed = ChannelSubscriptions.isSubscribed(account, channel),
        account = account,
        effect = effect,
        onSubscribe = { subscriber.set(it, true) },
        onNotify = { showNotify = true },
        modifier = modifier
    )
    if (showNotify) {
        NotificationSheet(
            ch = channel,
            account = account,
            onDismiss = { showNotify = false },
            onUnsubscribe = { showNotify = false; subscriber.set(channel, false) }
        )
    }
}

private val LiveRed = Color(0xFFFF0033)

@Composable
private fun ChannelAvatar(page: ChannelPage) {
    if (!page.live) return Avatar(page.name.take(1).uppercase(), 72.dp, photoUrl = page.avatar)
    Box(contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.padding(bottom = 8.dp).border(3.dp, LiveRed, CircleShape).padding(5.dp)) {
            Avatar(page.name.take(1).uppercase(), 72.dp, photoUrl = page.avatar)
        }
        Text(
            tr(TextKey.Direct2), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(LiveRed).padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}
