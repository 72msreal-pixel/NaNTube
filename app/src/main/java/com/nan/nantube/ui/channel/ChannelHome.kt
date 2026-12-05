package com.nan.nantube.ui.channel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.ChannelShelf
import com.nan.nantube.data.ShelfLayout
import com.nan.nantube.data.VideoItem
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.ShortCard
import com.nan.nantube.ui.VideoCard

private const val COLLAPSED_COUNT = 4

internal fun LazyListScope.channelHome(
    page: ChannelPage,
    expanded: MutableList<Int>,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit
) {
    page.shelves.forEachIndexed { index, shelf ->
        shelf.title?.let { title ->
            item(key = "title$index") {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp))
            }
        }
        when (shelf.layout) {
            ShelfLayout.FEATURED -> items(shelf.videos, key = { "$index:${it.id}" }) {
                VideoCard(it, account, onSaveToPlaylist)
            }
            ShelfLayout.LIST -> {
                val shown = if (index in expanded) shelf.videos else shelf.videos.take(COLLAPSED_COUNT)
                items(shown, key = { "$index:${it.id}" }) {
                    ChannelVideoRow(it, shelf.videos, account, onSaveToPlaylist, showChannel = true)
                }
                if (shown.size < shelf.videos.size) item(key = "expand$index") { ExpandButton { expanded += index } }
            }
            else -> item(key = "row$index") { ShelfRow(shelf, account, onSaveToPlaylist) }
        }
    }
}

@Composable
private fun ExpandButton(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Lucide.ChevronDown, tr(TextKey.Extend), Modifier.size(24.dp))
    }
}

@Composable
private fun ShelfRow(shelf: ChannelShelf, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(shelf.videos, key = { it.id }) { video ->
            if (shelf.layout == ShelfLayout.SHORTS) {
                ShortCard(video, account, onSaveToPlaylist, Modifier.padding(end = 8.dp).width(160.dp))
            } else {
                ChannelShelfCard(video, shelf.videos, account, onSaveToPlaylist)
            }
        }
    }
}
