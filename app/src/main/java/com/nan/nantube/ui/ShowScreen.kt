package com.nan.nantube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nan.nantube.data.Account
import com.nan.nantube.data.ShowPage
import com.nan.nantube.data.ShowRepository
import com.nan.nantube.data.VideoItem
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.channel.ChannelVideoRow
import com.nan.nantube.ui.share.ShareMenu
import com.nan.nantube.ui.sort.SortControl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Trang một "chương trình" (show) như app YouTube: tập nổi bật + nút "Phát tập này",
 * số mùa, menu chọn mùa/sắp xếp và danh sách các tập.
 */
@Composable
fun ShowScreen(list: OpenList, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var page by remember(list.key) { mutableStateOf<ShowPage?>(null) }
    var episodes by remember(list.key) { mutableStateOf<List<VideoItem>>(emptyList()) }
    var continuation by remember(list.key) { mutableStateOf<String?>(null) }
    var selected by remember(list.key) { mutableIntStateOf(0) }
    var loading by remember(list.key) { mutableStateOf(true) }
    var loadingMore by remember(list.key) { mutableStateOf(false) }
    var error by remember(list.key) { mutableStateOf<String?>(null) }

    suspend fun first(token: String?) {
        loading = true
        error = null
        try {
            val loaded = ShowRepository.page(list.playlistId, account, token)
            if (token == null || page == null) page = loaded
            episodes = loaded.items
            continuation = loaded.continuation
            if (token == null) selected = loaded.selected
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: tr(TextKey.ResponseIsNotReadable)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(list.key, account?.id) { first(null) }

    fun loadMore() {
        val token = continuation ?: return
        if (loading || loadingMore) return
        loadingMore = true
        scope.launch {
            try {
                val next = ShowRepository.page(list.playlistId, account, token)
                val seen = episodes.mapTo(HashSet()) { it.id }
                episodes = episodes + next.items.filter { it.id !in seen }
                continuation = next.continuation
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                loadingMore = false
            }
        }
    }
    LoadMoreEffect(listState, episodes.size) { loadMore() }

    val show = page
    val hero = show?.hero
    val url = "https://www.youtube.com/playlist?list=${list.playlistId}"

    Column(Modifier.fillMaxSize().background(NanColors.Background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(onBack) { Icon(IconArrowLeft, tr(TextKey.ComeBack), Modifier.size(24.dp)) }
            Spacer(Modifier.size(8.dp))
            Text(
                show?.title ?: list.title,
                fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ShareMenu(url) { open -> RoundIcon(open) { Icon(MoreVerticalIcon, tr(TextKey.More), Modifier.size(24.dp)) } }
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
            if (show != null && hero != null) {
                item(key = "hero") { ShowHero(hero, if (show.seasons > 1) selected + 1 else 1) }
                item(key = "play") {
                    Row(
                        Modifier.padding(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 8.dp).height(44.dp)
                            .clip(RoundedCornerShape(50)).border(BorderStroke(1.dp, NanColors.Text), RoundedCornerShape(50))
                            .clickable { openVideo(context, hero, episodes) }.padding(horizontal = 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(WatchPlay, null, Modifier.size(24.dp))
                        Text(tr(TextKey.ShowPlayEpisode), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
                item(key = "seasons") {
                    Text(
                        tr(TextKey.ShowSeasons, show.seasons),
                        fontSize = 16.sp, color = NanColors.TextSecondary,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp)
                    )
                }
                if (show.options.isNotEmpty()) item(key = "menu") {
                    SortControl(
                        show.options.getOrNull(selected)?.label ?: tr(TextKey.ShowTopEpisodes),
                        show.options.map { it.label }, selected,
                        { index ->
                            selected = index
                            scope.launch { first(show.options[index].token) }
                        }
                    )
                }
            }
            when {
                loading && episodes.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NanColors.Text, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                    }
                }
                episodes.isEmpty() -> item(key = "empty") {
                    Text(
                        error ?: tr(TextKey.ShowNoEpisodes), color = NanColors.TextSecondary, fontSize = 14.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                }
                else -> items(episodes, key = { it.id }) { ChannelVideoRow(it, episodes, account, onSaveToPlaylist, showChannel = true) }
            }
            if (loadingMore) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NanColors.Text, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ShowHero(video: VideoItem, season: Int) {
    val onImage = Color.White
    Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(NanColors.Surface)) {
        if (video.isShort) {
            // Short là ảnh dọc: nền mờ phủ kín + ảnh gốc ở giữa, giống ảnh 3.
            AsyncImage(video.coverThumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(40.dp).alpha(0.6f))
            AsyncImage(video.coverThumbnail, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            AsyncImage(video.hqThumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000), NanColors.Background))
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Text(tr(TextKey.ShowEpisodeLabel, season, 1), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = onImage.copy(alpha = 0.7f))
            Text(
                video.title, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, color = onImage,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
            )
            video.duration?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 14.sp, color = onImage.copy(alpha = 0.7f), modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun RoundIcon(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}
