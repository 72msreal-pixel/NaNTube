package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.nan.nantube.data.Account
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoRepository
import com.nan.nantube.data.publishedIn
import com.nan.nantube.ui.channel.ChannelViewer
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

fun openLink(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

fun openVideo(context: android.content.Context, video: VideoItem, queue: List<VideoItem> = emptyList(), asMusic: Boolean = false) {
    val cached = ShortDetector.applyCached(video)
    if (!cached.isShort && ShortDetector.needsCheck(cached)) {
        MainScope().launch {
            val found = withTimeoutOrNull(3_000L) { ShortDetector.check(listOf(cached.id)) }
            routeVideo(context, if (found?.get(cached.id) == true) cached.copy(isShort = true) else cached, queue, asMusic)
        }
        return
    }
    routeVideo(context, cached, queue, asMusic)
}

/** Mở video xem mới thì đóng popup đang chạy (trừ chính video đó, để mở rộng lại), tránh popup còn hiện và trùng âm. */
internal fun closePopupsFor(videoId: String?) {
    if (ShortsMini.open) ShortsMini.closeAndStop()
    if (WatchMini.pb?.video?.id != videoId) WatchMini.close()
}

private fun routeVideo(context: android.content.Context, video: VideoItem, queue: List<VideoItem>, asMusic: Boolean) {
    if (!video.isShort && asMusic) {
        val songs = queue.map(ShortDetector::applyCached).map(MusicDetector::applyCached)
            .filter { !it.isShort && it.isMusic && it.id.length == 11 }
            .toMutableList()
        if (songs.none { it.id == video.id }) songs.add(0, video)
        WatchViewer.close()
        MusicPlayer.playVideos(context, ShortDetector.account, songs, video, tr(TextKey.Playlist2), local = false)
        return
    }
    if (!video.isShort) {
        if (video.id.length != 11) return openLink(context, video.watchUrl)
        closePopupsFor(video.id)
        WatchViewer.open(video)
        return
    }
    val shorts = LinkedHashMap<String, VideoItem>()
    for (v in queue.map(ShortDetector::applyCached)) if (v.isShort && v.id.length == 11 && (v.id == video.id || !shorts.containsKey(v.id))) shorts.putIfAbsent(v.id, v)
    shorts.putIfAbsent(video.id, video)
    val list = shorts.values.toList()
    ShortsViewer.open(list, list.indexOfFirst { it.id == video.id })
}

fun LazyListScope.shortRows(videos: List<VideoItem>, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    items(videos.shortPairs(), key = { it.first().id }) { pair ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            pair.forEach { ShortCard(it, account, onSaveToPlaylist, Modifier.weight(1f)) }
        }
    }
}

fun List<VideoItem>.shortPairs(): List<List<VideoItem>> = windowed(2, 2)

@Composable
fun SearchBox(query: String, placeholder: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(44.dp)
            .clip(pill)
            .border(1.dp, NanColors.Divider, pill)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Lucide.Search, null, Modifier.size(20.dp), tint = NanColors.TextSecondary)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(placeholder, fontSize = 16.sp, color = NanColors.TextSecondary)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = NanColors.Text, fontSize = 16.sp),
                cursorBrush = SolidColor(NanColors.Text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StatusBody(loading: Boolean, hasItems: Boolean, error: String?, onRetry: () -> Unit, media: Boolean = false, list: @Composable () -> Unit) {
    val colors = if (media) MediaColors else NanColors
    when {
        loading && !hasItems -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.Text, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
        }
        error != null && !hasItems -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(error, color = colors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        else -> list()
    }
}

private fun subtitle(video: VideoItem): String =
    listOfNotNull(video.channel, video.views, video.published.takeIf { publishedIn(video.views) == null }, video.upcoming)
        .joinToString(" · ")

@Composable
fun VideoCard(
    item: VideoItem,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onHidden: ((VideoItem, Boolean) -> Unit)? = null
) {
    item.playlist?.let { PlaylistCard(it, account); return }
    val context = LocalContext.current
    val video = MusicDetector.applyCached(item)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { openVideo(context, video) }
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        Box(
            Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth()
                .aspectRatio(if (video.artUrl != null && !video.isShort) 1f else 16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(NanColors.Surface)
        ) {
            var url by remember(video.id) { mutableStateOf(video.artUrl?.takeIf { !video.isShort } ?: if (video.isShort) video.coverThumbnail else video.hqThumbnail) }
            AsyncImage(
                model = url,
                onError = { if (url != video.coverThumbnail) url = video.coverThumbnail },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.isShort) {
                ShortsBadge()
            } else {
                DurationBadge(video.duration, video.isMusic, video.live)
            }
            WatchProgress(video.watchedProgress())
        }
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp)) {
            Box(Modifier.plainClickable { video.channelId?.let(ChannelViewer::open) ?: openVideo(context, video) }) {
                LiveAwareAvatar(video, 36.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = subtitle(video)
                if (sub.isNotEmpty()) {
                    Text(
                        sub,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp),
                        color = NanColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            VideoMoreButton(video, account, onSaveToPlaylist, onHidden = onHidden)
        }
    }
}

@Composable
fun ShortCard(
    video: VideoItem,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit,
    modifier: Modifier,
    queue: List<VideoItem> = emptyList(),
    tile: Boolean = false
) {
    val context = LocalContext.current
    Box(
        modifier
            .aspectRatio(if (tile) 3f / 5f else 2f / 3f)
            .clip(RoundedCornerShape(if (tile) 0.dp else 8.dp))
            .background(NanColors.Surface)
            .clickable { openVideo(context, video, queue) }
    ) {
        AsyncImage(
            model = video.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Text(
            if (tile) video.views.orEmpty() else video.title,
            color = Color.White,
            fontSize = if (tile) 13.sp else 17.sp,
            lineHeight = if (tile) 18.sp else 21.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                .padding(start = if (tile) 6.dp else 12.dp, end = if (tile) 6.dp else 12.dp, top = 32.dp, bottom = 10.dp)
        )
        VideoMoreButton(video, account, onSaveToPlaylist, Modifier.align(Alignment.TopEnd), menuTint = Color.White)
        WatchProgress(video.watchedProgress())
    }
}
