package com.nan.nantube.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nan.nantube.data.Account
import com.nan.nantube.data.SearchResult
import com.nan.nantube.data.ShowInfo
import com.nan.nantube.data.ShowRepository
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.publishedIn
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.DurationBadge
import com.nan.nantube.ui.IconShow
import com.nan.nantube.ui.MoreButton
import com.nan.nantube.ui.OpenList
import com.nan.nantube.ui.PlaylistViewer
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.PlaylistCard
import com.nan.nantube.ui.ShortsOutline
import com.nan.nantube.ui.VideoMoreButton
import com.nan.nantube.ui.WatchProgress
import com.nan.nantube.ui.openVideo
import com.nan.nantube.ui.playlist.COUNT_DIGITS
import com.nan.nantube.ui.playlist.PlaylistThumbnail
import com.nan.nantube.ui.share.ShareMenu
import com.nan.nantube.ui.watchedProgress

@Composable
internal fun ChannelShelfCard(video: VideoItem, queue: List<VideoItem>, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    video.playlist?.let {
        Box(Modifier.width(320.dp)) { PlaylistCard(it, account) }
        return
    }
    val context = LocalContext.current
    Column(Modifier.padding(end = 12.dp).width(288.dp).clickable { openVideo(context, video, queue) }) {
        Thumbnail(video, Modifier.fillMaxWidth(), corner = 12.dp)
        Row(Modifier.padding(top = 8.dp)) {
            VideoTexts(video, 15.sp, Modifier.weight(1f), FontWeight.Medium)
            VideoMoreButton(video, account, onSaveToPlaylist)
        }
    }
}

@Composable
internal fun ChannelVideoRow(
    video: VideoItem,
    queue: List<VideoItem>,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit,
    showChannel: Boolean = false
) {
    video.playlist?.let { if (it.isShow) ShowRow(it) else ChannelPlaylistRow(it); return }
    val context = LocalContext.current
    ChannelRow({ openVideo(context, video, queue) }) {
        Thumbnail(video, Modifier.width(160.dp))
        Spacer(Modifier.width(12.dp))
        VideoTexts(video, 14.sp, Modifier.weight(1f), owner = video.channel.takeIf { showChannel })
        VideoMoreButton(video, account, onSaveToPlaylist)
    }
}

@Composable
private fun ChannelPlaylistRow(playlist: SearchResult.Playlist) {
    ChannelRow({ PlaylistViewer.open = OpenList.of(playlist.id, playlist.title, playlist.channel) }) {
        PlaylistThumbnail(playlist.thumbnail, playlist.countLabel ?: tr(TextKey.List), Modifier.width(160.dp), corner = 8.dp)
        PlaylistTexts(playlist, listOfNotNull(playlist.channel, tr(TextKey.Playlist2)).joinToString(" · "))
    }
}

@Composable
private fun ShowRow(show: SearchResult.Playlist) {
    val info by produceState<ShowInfo?>(null, show.id) { value = ShowRepository.info(show.id) }
    ChannelRow({ PlaylistViewer.open = OpenList.show(show.id, show.title, show.channel) }) {
        val icon = info?.let { if (it.shorts) ShortsOutline else IconShow }
        PlaylistThumbnail(show.thumbnail, show.countLabel.orEmpty(), Modifier.width(160.dp), corner = 8.dp, icon = icon)
        PlaylistTexts(show, show.channel, info?.updated)
    }
}

private val SearchResult.Playlist.countLabel get() = count?.let { COUNT_DIGITS.find(it)?.value ?: it }

@Composable
private fun RowScope.PlaylistTexts(playlist: SearchResult.Playlist, vararg lines: String?) {
    Spacer(Modifier.width(12.dp))
    RowTexts(playlist.title, lines.filterNotNull(), 14.sp, Modifier.weight(1f))
    ShareMenu(playlist.url) { open -> MoreButton(width = 32.dp, onClick = open) }
}

@Composable
private fun ChannelRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        content = content
    )
}

@Composable
private fun Thumbnail(video: VideoItem, modifier: Modifier, corner: Dp = 8.dp) {
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(corner)).background(NanColors.Surface)) {
        AsyncImage(
            model = if (video.isShort) video.coverThumbnail else video.hqThumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        DurationBadge(video.duration, video.isMusic, video.live)
        WatchProgress(video.watchedProgress())
    }
}

@Composable
private fun VideoTexts(video: VideoItem, titleSize: TextUnit, modifier: Modifier, titleWeight: FontWeight? = null, owner: String? = null) {
    val info = listOfNotNull(video.views, video.published.takeIf { publishedIn(video.views) == null }, video.upcoming ?: video.summary).joinToString(" · ")
    RowTexts(video.title, listOfNotNull(owner, info), titleSize, modifier, titleWeight)
}

@Composable
private fun RowTexts(title: String, lines: List<String>, titleSize: TextUnit, modifier: Modifier, titleWeight: FontWeight? = null) {
    Column(modifier) {
        Text(title, fontSize = titleSize, lineHeight = titleSize * 1.3f, fontWeight = titleWeight, maxLines = 2, overflow = TextOverflow.Ellipsis)
        lines.filter { it.isNotEmpty() }.forEach {
            Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
