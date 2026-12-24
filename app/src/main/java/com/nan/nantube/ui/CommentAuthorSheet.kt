package com.nan.nantube.ui

import com.nan.nantube.data.Tick
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.ChannelRepository
import com.nan.nantube.data.CommentItem
import com.nan.nantube.data.CommentsRepository
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.findKey
import org.json.JSONObject
import com.nan.nantube.data.VideoItem
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.channel.ChannelSubscribe
import com.nan.nantube.ui.channel.ChannelViewer
import kotlinx.coroutines.CancellationException

private const val RECENT_LIMIT = 3
private val SHEET_MARGIN = 8.dp
private val SHEET_SHAPE = RoundedCornerShape(12.dp)
private val BUTTON_HEIGHT = 40.dp

val LocalCommentAuthor = compositionLocalOf<((CommentItem) -> Unit)?> { null }

fun <T> commentsOf(nodes: List<T>, children: (T) -> List<T>, item: (T) -> CommentItem): List<CommentItem> =
    nodes.flatMap { listOf(item(it)) + commentsOf(children(it), children, item) }

@Composable
fun CommentAuthorHost(video: VideoItem, account: Account?, loaded: () -> List<CommentItem>, content: @Composable () -> Unit) {
    var target by remember { mutableStateOf<CommentItem?>(null) }
    val open = remember { { c: CommentItem -> target = c } }
    CompositionLocalProvider(LocalCommentAuthor provides open, content = content)
    target?.let { CommentAuthorSheet(it, video, account, loaded()) { target = null } }
}

@Composable
fun CommentAvatar(c: CommentItem, size: Dp) {
    val open = LocalCommentAuthor.current
    Avatar(
        c.author.trimStart('@').take(1).uppercase(), size,
        if (open != null) Modifier.plainClickable { open(c) } else Modifier,
        photoUrl = c.avatar
    )
}

private class AuthorInfo(val page: ChannelPage, val joined: String?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentAuthorSheet(c: CommentItem, video: VideoItem, account: Account?, loaded: List<CommentItem>, onDismiss: () -> Unit) {
    val id by produceState(c.authorChannelId ?: rawChannelId(c.id), c.id) {
        if (value != null || !c.author.startsWith("@")) return@produceState
        value = try {
            InnerTube.call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/${c.author}"), account)
                .let { findKey(it, "browseEndpoint")?.optString("browseId")?.takeIf { b -> b.startsWith("UC") } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val info by produceState<AuthorInfo?>(null, id, account?.id) {
        val channel = id ?: return@produceState
        value = try {
            val page = ChannelRepository.page(channel, account)
            val joined = page.aboutToken?.let { runCatching { ChannelRepository.about(it).joined }.getOrNull() }
            AuthorInfo(page, joined)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val page = info?.page
    val tick = maxOf(rememberTick(c.id, c.tick, id), page?.tick ?: Tick.NONE)
    val name = page?.name ?: c.author
    val handle = page?.handle ?: c.author.takeIf { it.startsWith("@") }
    val meta = listOfNotNull(info?.joined?.let { joinedAgo(it) }, page?.stats?.substringBefore(" • ")?.takeIf { it.isNotBlank() }).joinToString(" • ")
    val mine = loaded.filter { (id != null && it.authorChannelId == id) || it.author == c.author }.distinctBy { it.id }
    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        shape = RectangleShape,
        tonalElevation = 0.dp,
        dragHandle = null
    ) {
        Column(
            Modifier.padding(start = SHEET_MARGIN, end = SHEET_MARGIN, bottom = SHEET_MARGIN)
                .clip(SHEET_SHAPE).background(NanColors.Popup)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(NanColors.TextSecondary.copy(alpha = 0.6f))
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Avatar(name.trimStart('@').take(1).uppercase(), 72.dp, photoUrl = page?.avatar ?: c.avatar)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (tick != Tick.NONE) VerifiedBadge(tick, 15.dp, Modifier.padding(start = 6.dp), background = NanColors.Text, tint = NanColors.Background)
                    }
                    handle?.let { Text(it, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp)) }
                    if (meta.isNotEmpty()) Text(meta, fontSize = 12.sp, lineHeight = 17.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                }
                Icon(MoreHorizontalIcon, null, Modifier.size(24.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                page?.let { ChannelSubscribe(it, account, Modifier.weight(1f).height(BUTTON_HEIGHT)) }
                Box(
                    Modifier.weight(1f).height(BUTTON_HEIGHT).clip(RoundedCornerShape(50)).background(NanColors.Surface)
                        .plainClickable {
                            val target = id ?: return@plainClickable
                            onDismiss()
                            if (ShortsViewer.items != null) ShortsViewer.close()
                            ChannelViewer.open(target)
                        },
                    contentAlignment = Alignment.Center
                ) { Text(tr(TextKey.WatchChannel), fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
            if (mine.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(top = 16.dp), color = NanColors.Divider)
                SectionTitle(tr(TextKey.OnThisVideo), 16.dp)
                Text(tr(TextKey.CommentCountOnVideo, mine.size), fontSize = 12.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))
                SectionTitle(tr(TextKey.RecentCommentsOnVideo), 20.dp)
                mine.take(RECENT_LIMIT).forEach {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp).plainClickable {
                            onDismiss()
                            CommentFocus.open(video.id, it.id)
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(TextKey.CommentedOn, video.title), fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(it.text, fontSize = 12.sp, lineHeight = 18.sp, color = NanColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                        Icon(Lucide.ChevronRight, null, Modifier.padding(start = 12.dp).size(20.dp), tint = NanColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, top: Dp) =
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = top))

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

internal fun rawChannelId(commentId: String): String? =
    CommentsRepository.rawOf[commentId]?.let { Regex("\"channelId\"\\s*:\\s*\"(UC[\\w-]+)\"").find(it)?.groupValues?.get(1) }

private fun joinedDate(text: String): java.util.Calendar? = runCatching {
    val (y, m, d) = Regex("(\\d{1,2})\\D+(\\d{1,2})\\D+(\\d{4})").find(text)?.destructured?.let { (d, m, y) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
        ?: Regex("([A-Za-z]{3})[A-Za-z]*\\.? (\\d{1,2}), (\\d{4})").find(text)!!.destructured.let { (m, d, y) -> Triple(y.toInt(), MONTHS.indexOf(m.lowercase()) + 1, d.toInt()) }
    java.util.Calendar.getInstance().apply { clear(); set(y, m - 1, d) }
}.getOrNull()

private fun joinedAgo(text: String): String {
    val from = joinedDate(text) ?: return text
    val now = java.util.Calendar.getInstance()
    val months = (now[java.util.Calendar.YEAR] - from[java.util.Calendar.YEAR]) * 12 + now[java.util.Calendar.MONTH] - from[java.util.Calendar.MONTH] -
        if (now[java.util.Calendar.DAY_OF_MONTH] < from[java.util.Calendar.DAY_OF_MONTH]) 1 else 0
    val ago = when {
        months >= 12 -> tr(TextKey.YearsAgo, months / 12)
        months > 0 -> tr(TextKey.MonthsAgo, months)
        else -> tr(TextKey.DaysAgo, ((now.timeInMillis - from.timeInMillis) / 86_400_000L).coerceAtLeast(0))
    }
    return tr(TextKey.JoinedRelative, ago)
}
