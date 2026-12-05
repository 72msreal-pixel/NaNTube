package com.nan.nantube.ui.channel.shorts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nan.nantube.data.Account
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.ShortCard
import com.nan.nantube.ui.channel.feed.ChannelFeed
import com.nan.nantube.ui.channel.feed.channelFeedStatus

private const val COLUMNS = 3

internal fun LazyListScope.channelShorts(shorts: ChannelFeed, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    val list = shorts.paged.items
    items(list.chunked(COLUMNS), key = { it.first().id }) { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            row.forEach { ShortCard(it, account, onSaveToPlaylist, Modifier.weight(1f), queue = list, tile = true) }
            repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    channelFeedStatus(shorts.paged)
}
