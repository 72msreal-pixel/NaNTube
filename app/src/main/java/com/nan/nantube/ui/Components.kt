package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Play
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.ShortsSeen
import com.nan.nantube.data.VideoItem
import kotlinx.coroutines.delay

fun Modifier.plainClickable(onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick
    )
}

@Composable
fun MoreButton(modifier: Modifier = Modifier, width: Dp = 36.dp, tint: Color = NanColors.Text, onClick: () -> Unit = {}) {
    Box(
        modifier.size(width = width, height = 36.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(width = 16.dp, height = 4.dp)) {
            val r = size.height / 2f
            for (x in listOf(r, size.width / 2f, size.width - r)) {
                drawCircle(tint, r, Offset(x, r))
            }
        }
    }
}

@Composable
fun Avatar(letter: String, size: Dp, modifier: Modifier = Modifier, photoUrl: String? = null, pending: Boolean = false) {
    var failed by remember(photoUrl) { mutableStateOf(false) }
    val hasPhoto = !photoUrl.isNullOrBlank() && !failed
    val base = modifier.size(size).clip(CircleShape)
    Box(
        if (hasPhoto || pending) base.background(NanColors.Surface)
        else base.background(Brush.linearGradient(listOf(Color(0xFFFF4D4D), Color(0xFF8A0F1B)))),
        contentAlignment = Alignment.Center
    ) {
        if (!hasPhoto && !pending) {
            Text(letter, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
        }
        if (hasPhoto) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(if (photoUrl!!.startsWith("//")) "https:$photoUrl" else photoUrl)
                    .crossfade(150)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun ChannelAvatar(
    name: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    directUrl: String? = null,
    channelId: String? = null,
    panelId: String? = null,
    panelParams: String? = null,
    fallbackLetter: String? = null,
    videoId: String? = null,
    lastResortUrl: String? = null
) {
    var url by remember(directUrl, channelId, name) {
        mutableStateOf(directUrl?.takeIf { it.isNotBlank() } ?: ChannelAvatars.cached(channelId, name))
    }
    var resolved by remember(directUrl, channelId, name) { mutableStateOf(url != null) }
    LaunchedEffect(directUrl, channelId, name, panelId, panelParams) {
        if (url == null) {
            delay(150)
            url = ChannelAvatars.resolve(ChannelAvatars.Request(channelId, name, panelId, panelParams, videoId))
                ?: lastResortUrl
        }
        resolved = true
    }
    Avatar((name ?: fallbackLetter ?: "?").trim().take(1).uppercase(), size, modifier, photoUrl = url, pending = !resolved)
}

@Composable
fun ChannelAvatar(video: VideoItem, size: Dp, modifier: Modifier = Modifier) =
    ChannelAvatar(
        name = video.channel,
        size = size,
        modifier = modifier,
        directUrl = video.avatar,
        channelId = video.channelId,
        panelId = video.panelId,
        panelParams = video.panelParams,
        fallbackLetter = video.title,
        videoId = video.id,
        lastResortUrl = if (video.isMusic || video.channel?.contains(", ") == true) video.coverThumbnail else null
    )

@Composable
fun ThumbPlaceholder(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    duration: String? = null,
    cornerIcon: ImageVector? = null,
    progress: Float = 0f,
    imageUrl: String? = null
) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(colors))) {
        if (imageUrl.isNullOrBlank()) {
            Icon(
                Lucide.Play,
                null,
                Modifier.align(Alignment.Center).size(26.dp),
                tint = Color.White.copy(alpha = 0.55f)
            )
        } else {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (cornerIcon != null) {
            CornerIcon(cornerIcon)
        } else if (duration != null) {
            Text(
                duration,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress)
                    .height(3.dp)
                    .background(Color.Red)
            )
        }
    }
}

fun VideoItem.watchedProgress(): Float =
    if (progress > 0f) progress else if (isShort && ShortsSeen.contains(id)) 1f else 0f

@Composable
fun BoxScope.WatchProgress(progress: Float) {
    if (progress <= 0f) return
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth(progress.coerceAtMost(1f))
            .height(3.dp)
            .background(Color.Red)
    )
}

@Composable
fun BoxScope.CornerIcon(icon: ImageVector, iconSize: Dp = 16.dp) {
    Box(
        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(28.dp).clip(CircleShape).background(Color(0xCC000000)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = Color.White)
    }
}

@Composable
fun BoxScope.ShortsBadge() = CornerIcon(ShortsFilled, 18.dp)

@Composable
fun BoxScope.DurationBadge(duration: String?, music: Boolean, live: Boolean = false) {
    val isLive = live
    if (isLive) {
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFE62117))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveIcon(14.dp, Color.White)
            Spacer(Modifier.width(4.dp))
            Text(tr(TextKey.Direct2), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        return
    }
    if (duration == null) return
    Row(
        Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xCC000000))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (music) {
            Icon(MusicBadgeIcon, null, Modifier.size(13.dp), tint = Color.White)
            Spacer(Modifier.width(3.dp))
        }
        Text(duration, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
    }
}

@Composable
fun LiveIcon(size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val c = center
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.13f, center = c)
        for (r in listOf(w * 0.29f, w * 0.46f)) {
            val box = Size(r * 2, r * 2)
            val topLeft = Offset(c.x - r, c.y - r)
            drawArc(tint, -45f, 90f, false, topLeft, box, style = stroke)
            drawArc(tint, 135f, 90f, false, topLeft, box, style = stroke)
        }
    }
}

val VideoItem.isLiveNow: Boolean
    get() = live

@Composable
fun LiveAwareAvatar(video: VideoItem, size: Dp) {
    if (!video.isLiveNow) {
        ChannelAvatar(video, size)
        return
    }
    val red = Color(0xFFE62117)
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().border(2.dp, red, CircleShape).padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            ChannelAvatar(video, size - 10.dp)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 0.dp)
                .clip(RoundedCornerShape(50))
                .background(red)
                .border(1.5.dp, NanColors.Background, RoundedCornerShape(50))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            LiveIcon(9.dp, NanColors.Text)
        }
    }
}

private val connectFail = Regex("^(Failed to connect) to .*")

val Throwable.shortMessage: String?
    get() = message?.replace(connectFail, "$1")

@Composable
fun ConfirmDialog(
    title: String,
    message: String?,
    confirm: String,
    onCancel: () -> Unit,
    cancel: String = tr(TextKey.Cancel),
    onDismiss: () -> Unit = onCancel,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(horizontal = 40.dp).clip(RoundedCornerShape(28.dp)).background(NanColors.Popup).padding(24.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (message != null) Text(message, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 14.dp))
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(50)).background(NanColors.Divider).clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) { Text(cancel, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(50)).background(NanColors.Text).clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) { Text(confirm, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NanColors.OnSolid) }
            }
        }
    }
}
