package com.nan.nantube.ui.channel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelAbout
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.ChannelRepository
import com.nan.nantube.data.VideoItem
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.IconArrowLeft
import com.nan.nantube.ui.MoreVerticalIcon
import com.nan.nantube.ui.MusicPlayer
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.ShortsViewer
import com.nan.nantube.ui.StatusBody
import com.nan.nantube.ui.share.ShareMenu
import com.nan.nantube.ui.shortMessage
import kotlinx.coroutines.CancellationException

@Composable
fun ChannelScreen(session: ChannelSession, account: Account?, onSearch: () -> Unit, onSaveToPlaylist: (VideoItem) -> Unit) = key(session) {
    BackHandler(enabled = ShortsViewer.items == null && !MusicPlayer.expanded) { ChannelViewer.back() }
    var error by remember { mutableStateOf<String?>(null) }
    val page = session.page

    LaunchedEffect(Unit) {
        if (session.page == null) error = attempt { session.page = ChannelRepository.page(session.id, account) }
    }
    LaunchedEffect(session.showAbout, page) {
        if (!session.showAbout || session.about != null || page == null) return@LaunchedEffect
        val token = page.aboutToken
        error = attempt {
            session.about = if (token != null) ChannelRepository.about(token)
            else ChannelAbout(page.description, emptyList(), page.url, null, null, null)
        }
    }
    val scrolled by remember { derivedStateOf { session.list.firstVisibleItemIndex > 0 } }

    Surface(Modifier.fillMaxSize(), color = NanColors.Background, contentColor = NanColors.Text) {
        Column(Modifier.statusBarsPadding()) {
            ChannelTopBar(page, showTitle = scrolled || session.showAbout, onSearch = onSearch)
            StatusBody(page == null && error == null, page != null, error, onRetry = {}) {
                if (page == null) return@StatusBody
                if (!session.showAbout) ChannelContent(session, page, account, onSaveToPlaylist)
                else StatusBody(session.about == null && error == null, session.about != null, error, onRetry = {}) {
                    session.about?.let { ChannelAboutContent(it) }
                }
            }
        }
    }
}

private suspend fun attempt(block: suspend () -> Unit): String? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    e.shortMessage ?: tr(TextKey.ResponseIsNotReadable)
}

@Composable
private fun ChannelTopBar(page: ChannelPage?, showTitle: Boolean, onSearch: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TopBarIcon(IconArrowLeft, tr(TextKey.ComeBack)) { ChannelViewer.back() }
        Spacer(Modifier.size(8.dp))
        Text(
            if (showTitle) page?.name.orEmpty() else "",
            fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TopBarIcon(Lucide.Search, tr(TextKey.Search), onSearch)
        ShareMenu(page?.url) { open -> TopBarIcon(MoreVerticalIcon, tr(TextKey.More), open) }
    }
}

@Composable
private fun TopBarIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(24.dp))
    }
}
