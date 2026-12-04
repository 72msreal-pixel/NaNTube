package com.nan.nantube.ui.channel

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.LiveChatRepo
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.LoadMoreEffect
import com.nan.nantube.ui.MusicPlayer
import com.nan.nantube.ui.channel.feed.channelRows
import com.nan.nantube.ui.channel.posts.PostCommentsSheet
import com.nan.nantube.ui.channel.posts.channelPosts
import com.nan.nantube.ui.channel.shorts.channelShorts
import kotlinx.coroutines.launch

private const val TABS_INDEX = 1

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelContent(session: ChannelSession, page: ChannelPage, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    val scope = rememberCoroutineScope()

    session.feed?.let { feed ->
        key(feed) {
            LaunchedEffect(Unit) { feed.open(page) }
            LoadMoreEffect(session.list, feed.paged.items.size, feed.paged.moreTicks) { feed.paged.loadMore(null) }
        }
    }

    val postAccount = remember(account, AccountStore.accounts.size) { account?.let { LiveChatRepo.webTwin(it) ?: it } }
    if (session.tab == ChannelTab.POSTS) {
        LaunchedEffect(postAccount?.id) { session.posts.open(page, postAccount) }
        LoadMoreEffect(session.list, session.posts.paged.items.size, session.posts.paged.moreTicks) { session.posts.paged.loadMore(postAccount) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = session.list,
            contentPadding = PaddingValues(bottom = if (MusicPlayer.current != null) 72.dp else 12.dp)
        ) {
            item(key = "header") { ChannelHeader(page, account) { session.showAbout = true } }
            stickyHeader(key = "tabs") {
                ChannelTabs(page, session.tab) { tab ->
                    if (tab == session.tab) return@ChannelTabs
                    val pinned = session.list.firstVisibleItemIndex >= TABS_INDEX
                    session.tab = tab
                    if (pinned) scope.launch { session.list.scrollToItem(TABS_INDEX) }
                }
            }
            when (session.tab) {
                ChannelTab.VIDEOS -> channelRows(session.videos, account, onSaveToPlaylist)
                ChannelTab.SHORTS -> channelShorts(session.shorts, account, onSaveToPlaylist)
                ChannelTab.LIVE -> channelRows(session.live, account, onSaveToPlaylist)
                ChannelTab.PROGRAMS -> channelRows(session.programs, account, onSaveToPlaylist)
                ChannelTab.PLAYLISTS -> channelRows(session.playlists, account, onSaveToPlaylist)
                ChannelTab.POSTS -> channelPosts(session.posts, postAccount) { session.commentsFor = it }
                else -> channelHome(page, session.expanded, account, onSaveToPlaylist)
            }
        }
        session.commentsFor?.let { post ->
            PostCommentsSheet(post, postAccount, onSaveToPlaylist) { session.commentsFor = null }
        }
    }
}
