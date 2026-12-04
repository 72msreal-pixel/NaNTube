package com.nan.nantube.ui

import com.nan.nantube.ui.channel.posts.PostCommentsSheet
import com.nan.nantube.ui.channel.posts.PostCard
import com.nan.nantube.ui.channel.posts.HomePostsFeed
import com.nan.nantube.data.PostItem
import com.nan.nantube.data.LiveChatRepo
import com.nan.nantube.data.AccountStore
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.nan.nantube.R
import com.nan.nantube.data.NotificationRepository
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.ui.home.HomeSearchHeader
import com.nan.nantube.ui.incognito.IncognitoHomeBody
import com.nan.nantube.data.TvStore
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.HOME_CHIPS
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.HomeCache
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoRepository

fun homeFeed() = PagedFeed<VideoItem>(
    first = { account, arg ->
        val chip = HOME_CHIPS.getOrNull(arg.toIntOrNull() ?: 0) ?: HOME_CHIPS[0]
        if (chip.query == null) VideoRepository.homePage(account)
        else VideoRepository.chipPage(account, chip.query, chip.params, chip.music)
    },
    more = { account, token -> VideoRepository.homeMore(account, token) },
    keyOf = { it.id },
    prepare = { ChannelAvatars.prefetchFor(it) },
    instant = { account, arg -> HomeCache.read(account, arg) },
    persist = { account, arg, page -> HomeCache.write(account, arg, page) }
)

private const val VIDEOS_PER_SHORT_ROW = 6

private const val FIRST_VIDEOS = 4

private const val ROWS_PER_BLOCK = 2

fun homeShortsFeed() = PagedFeed<VideoItem>(
    first = { _, _ -> VideoRepository.shortsSearchPage(ShortDetector.account, varied = true) },
    more = { account, token -> VideoRepository.shortsMore(account, token) },
    keyOf = { it.id }
)

@Composable
fun MainFeedScreen(
    feed: PagedFeed<VideoItem>,
    shortsFeed: PagedFeed<VideoItem>,
    posts: HomePostsFeed,
    account: Account?,
    chip: Int,
    onChip: (Int) -> Unit,
    onSearch: () -> Unit,
    onVoice: () -> Unit,
    onNotifications: () -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit
) {
    if (PrivacyPrefs.incognito) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            HomeTopBar(account, onSearch, onNotifications)
            HomeSearchHeader(onSearch, onVoice)
            IncognitoHomeBody()
        }
        return
    }
    LaunchedEffect(account?.id, chip) { feed.load(account, chip.toString()) }
    val withShorts = chip == 0
    LaunchedEffect(account?.id, withShorts) { if (withShorts) shortsFeed.load(account) }
    val postAccount = remember(account, AccountStore.accounts.size) { account?.let { LiveChatRepo.webTwin(it) ?: it } }
    LaunchedEffect(postAccount?.id, withShorts) { if (withShorts) posts.paged.load(postAccount) }
    var commentsFor by remember(postAccount?.id) { mutableStateOf<PostItem?>(null) }
    LaunchedEffect(feed.items.size, account?.id) {
        ShortDetector.account = account
        MusicDetector.classify({ feed.items }) { ids ->
            feed.update { list -> list.map { if (it.id in ids) it.copy(music = true) else it } }
        }
    }

    LaunchedEffect(feed.items.size, account?.id) {
        ShortDetector.account = account
        MusicDetector.fillDurations({ feed.items }) { found ->
            feed.update { list -> list.map { v -> found[v.id]?.let { v.copy(duration = it) } ?: v } }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        HomeTopBar(account, onSearch, onNotifications)
        ChipRow(HOME_CHIPS.map { it.label }, chip, onChip)
        PagedBody(feed, onRetry = { feed.load(account, chip.toString(), force = true) }) {
            LoadMoreEffect(feed.listState, feed.items.size) {
                feed.loadMore(account)
                if (withShorts && shortsFeed.items.size / (2 * ROWS_PER_BLOCK) <= feed.items.size / VIDEOS_PER_SHORT_ROW + 1) shortsFeed.loadMore(account)
                if (withShorts && posts.paged.items.size <= feed.items.size / VIDEOS_PER_SHORT_ROW + 1) posts.paged.loadMore(postAccount)
            }
            YtPullRefresh(feed.loading, onRefresh = {
                feed.load(account, chip.toString(), force = true, keep = true)
                if (withShorts) {
                    shortsFeed.load(account, force = true, keep = true)
                    posts.paged.load(postAccount, force = true, keep = true)
                }
            }) {
                LazyColumn(Modifier.fillMaxSize(), state = feed.listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                    val onHidden: (VideoItem, Boolean) -> Unit = { v, wholeChannel ->
                        feed.update { list ->
                            list.filterNot { x ->
                                x.id == v.id || (wholeChannel && (
                                    (v.channelId != null && x.channelId == v.channelId) ||
                                        (v.channelId == null && v.channel != null && x.channel == v.channel)))
                            }
                        }
                    }
                    if (!withShorts) {
                        items(feed.items, key = { it.id }) { VideoCard(it, account, onSaveToPlaylist, onHidden = onHidden) }
                    } else {
                        val videoIds = feed.items.map { it.id }.toHashSet()
                        val pairs = shortsFeed.items.filter { it.id !in videoIds }.shortPairs()
                        val videos = feed.items
                        val lead = minOf(FIRST_VIDEOS, videos.size)
                        if (lead > 0) items(videos.subList(0, lead), key = { it.id }) { VideoCard(it, account, onSaveToPlaylist, onHidden = onHidden) }
                        fun post(index: Int) {
                            val entry = posts.paged.items.getOrNull(index) ?: return
                            item(key = "post-" + entry.id) { PostCard(posts.state(entry), postAccount) { commentsFor = it } }
                        }
                        post(0)
                        val blocks = (videos.size - lead + VIDEOS_PER_SHORT_ROW - 1) / VIDEOS_PER_SHORT_ROW
                        for (b in 0 until blocks) {
                            for (r in 0 until ROWS_PER_BLOCK) {
                                val pair = pairs.getOrNull(b * ROWS_PER_BLOCK + r) ?: continue
                                item(key = "short-row-" + pair.first().id) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        pair.forEach { ShortCard(it, account, onSaveToPlaylist, Modifier.weight(1f)) }
                                    }
                                }
                            }
                            val from = lead + b * VIDEOS_PER_SHORT_ROW
                            items(videos.subList(from, minOf(from + VIDEOS_PER_SHORT_ROW, videos.size)), key = { it.id }) {
                                VideoCard(it, account, onSaveToPlaylist, onHidden = onHidden)
                            }
                            post(b + 1)
                        }
                    }
                    if (feed.loadingMore) item { LoadingFooter() }
                }
            }
        }
    }
    commentsFor?.let { PostCommentsSheet(it, postAccount, onSaveToPlaylist) { commentsFor = null } }
    }
}

@Composable
private fun HomeTopBar(account: Account?, onSearch: () -> Unit, onNotifications: () -> Unit) {
    var unseen by remember { mutableStateOf(0) }
    LaunchedEffect(account?.id) { unseen = NotificationRepository.unseenCount(account) }

    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(R.drawable.nantube_logo),
            contentDescription = "NaNTube",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text("NaNTube", fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
        Spacer(Modifier.weight(1f))
        TopBarButton(CastIcon, tr(TextKey.ConnectToTv), tint = if (TvStore.paired != null) NanColors.Blue else NanColors.Text, onClick = { TvScreen.show() })
        Box {
            TopBarButton(Lucide.Bell, tr(TextKey.Notification)) {
                unseen = 0
                onNotifications()
            }
            if (unseen > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 3.dp)
                        .height(14.dp)
                        .widthIn(min = 14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFCC0000))
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (unseen > 9) "9+" else unseen.toString(),
                        fontSize = 9.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        TopBarButton(Lucide.Search, tr(TextKey.Search), onClick = onSearch)
    }
}

@Composable
private fun TopBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = NanColors.Text,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(23.dp), tint = tint)
    }
}

@Composable
fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(labels) { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) NanColors.Solid else NanColors.Surface)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (on) NanColors.OnSolid else NanColors.Text,
                    maxLines = 1
                )
            }
        }
    }
}
