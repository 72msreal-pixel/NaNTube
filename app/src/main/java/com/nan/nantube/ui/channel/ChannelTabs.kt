package com.nan.nantube.ui.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.NanColors

enum class ChannelTab(val ready: Boolean, val title: () -> String, val shown: (ChannelPage) -> Boolean = { true }) {
    HOME(true, { tr(TextKey.Home) }),
    VIDEOS(true, { tr(TextKey.Video) }),
    SHORTS(true, { "Shorts" }),
    LIVE(true, { tr(TextKey.ChannelLiveVideos) }, { it.hasLive }),
    PLAYLISTS(true, { tr(TextKey.Playlist2) }, { it.hasPlaylists || !it.hasPrograms }),
    PROGRAMS(true, { tr(TextKey.ChannelPrograms) }, { it.hasPrograms }),
    POSTS(true, { tr(TextKey.ChannelPosts) }, { it.hasPosts })
}

@Composable
internal fun ChannelTabs(page: ChannelPage, selected: ChannelTab, onSelect: (ChannelTab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(NanColors.Background)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            ChannelTab.entries.filter { it.shown(page) }.forEach { tab ->
                val on = tab == selected
                Column(
                    Modifier.width(IntrinsicSize.Max).clickable(enabled = tab.ready) { onSelect(tab) }.padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        tab.title(),
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                        color = if (on) NanColors.Text else NanColors.TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) NanColors.Text else NanColors.Background))
                }
            }
        }
        HorizontalDivider(color = NanColors.Surface)
    }
}
