package com.nan.nantube.ui.channel

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nan.nantube.data.ChannelAbout
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.PostItem
import com.nan.nantube.data.VideoRepository
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.channel.feed.ChannelFeed
import com.nan.nantube.ui.channel.posts.PostsFeed

class ChannelSession(val id: String) {
    var page by mutableStateOf<ChannelPage?>(null)
    var about by mutableStateOf<ChannelAbout?>(null)
    var showAbout by mutableStateOf(false)
    var tab by mutableStateOf(ChannelTab.HOME)
    val expanded = mutableStateListOf<Int>()
    val list = LazyListState()
    internal val posts = PostsFeed()
    var commentsFor by mutableStateOf<PostItem?>(null)
    internal val videos = ChannelFeed(VideoRepository.CHANNEL_VIDEOS_TAB)
    internal val shorts = ChannelFeed(VideoRepository.CHANNEL_SHORTS_TAB)
    internal val programs = ChannelFeed("", paramsOf = { it.programParams }) { it.hasPrograms }
    internal val live = ChannelFeed(VideoRepository.CHANNEL_LIVE_TAB) { it.hasLive }
    internal val playlists = ChannelFeed(VideoRepository.CHANNEL_PLAYLISTS_TAB, tr(TextKey.NoPlaylistFound)) { it.hasPlaylists }

    internal val feed: ChannelFeed?
        get() = when (tab) {
            ChannelTab.VIDEOS -> videos
            ChannelTab.SHORTS -> shorts
            ChannelTab.LIVE -> live
            ChannelTab.PROGRAMS -> programs
            ChannelTab.PLAYLISTS -> playlists
            else -> null
        }

    internal fun dispose() {
        listOf(videos, shorts, live, programs, playlists).forEach { it.paged.dispose() }
        posts.paged.dispose()
    }
}

object ChannelViewer {
    private val stack = mutableStateListOf<ChannelSession>()

    val current: ChannelSession? get() = stack.lastOrNull()

    var serial by mutableIntStateOf(0)
        private set

    fun open(channelId: String) {
        if (!channelId.startsWith("UC")) return
        serial++
        if (current?.id != channelId) stack.add(ChannelSession(channelId))
    }

    fun back() {
        val session = current ?: return
        if (session.showAbout) session.showAbout = false else stack.removeAt(stack.lastIndex).dispose()
    }

    private val parked = HashMap<Any, List<ChannelSession>>()

    /** Mỗi tab dưới giữ chồng kênh riêng: rời tab thì cất lại, quay về thì mở lại đúng chỗ cũ. */
    fun switch(from: Any, to: Any) {
        if (stack.isEmpty()) parked.remove(from) else parked[from] = stack.toList()
        stack.clear()
        parked.remove(to)?.let(stack::addAll)
    }

    fun close() {
        stack.forEach { it.dispose() }
        stack.clear()
    }
}
