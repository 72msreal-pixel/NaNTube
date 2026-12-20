package com.nan.nantube.ui.channel.feed

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import com.nan.nantube.data.Account
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.ChipRow
import com.nan.nantube.ui.IconSort
import com.nan.nantube.ui.channel.ChannelVideoRow
import com.nan.nantube.ui.sort.SortControl

internal fun LazyListScope.channelRows(feed: ChannelFeed, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    val list = feed.paged.items
    if (feed.chips.isNotEmpty()) item(key = "sort") {
        val labels = feed.chips.map { it.label }
        val title = feed.sortTitle
        if (title == null) ChipRow(labels, feed.selected, feed::select)
        else SortControl(title, labels, feed.selected, feed::select, IconSort)
    }
    items(list, key = { it.id }) { ChannelVideoRow(it, list, account, onSaveToPlaylist) }
    channelFeedStatus(feed.paged)
}
