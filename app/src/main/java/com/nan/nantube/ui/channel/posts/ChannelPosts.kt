package com.nan.nantube.ui.channel.posts

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nan.nantube.data.Account
import com.nan.nantube.ui.LocalChatLocked
import com.nan.nantube.ui.postsLocked
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import com.nan.nantube.data.CommentItem
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.findKey
import com.nan.nantube.data.PollChoice
import com.nan.nantube.data.PostItem
import com.nan.nantube.data.PostsRepository
import com.nan.nantube.ui.BottomBarState
import com.nan.nantube.data.VideoItem
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.DraggablePanel
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.PanelSheet
import com.nan.nantube.ui.TapEffectState
import com.nan.nantube.ui.ShortChatContent
import com.nan.nantube.ui.YtComment
import com.nan.nantube.ui.YtShare
import com.nan.nantube.ui.YtThumbDown
import com.nan.nantube.ui.YtThumbDownFilled
import com.nan.nantube.ui.YtThumbUp
import com.nan.nantube.ui.YtThumbUpFilled
import com.nan.nantube.ui.channel.feed.channelFeedStatus
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.ui.openLink
import com.nan.nantube.ui.openVideo
import com.nan.nantube.ui.plainClickable
import com.nan.nantube.ui.rememberTapEffect
import com.nan.nantube.ui.tapEffect
import com.nan.nantube.ui.shortMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Trạng thái thay đổi được của một bài đăng (thích / không thích / thẻ bình luận xem trước). */
internal class PostState(val post: PostItem) {
    var liked by mutableStateOf(post.liked)
    var disliked by mutableStateOf(post.disliked)
    var likes by mutableStateOf(post.likes)
    var preview by mutableStateOf<CommentItem?>(null)
    var previewTotal by mutableStateOf<String?>(null)
    var previewDone by mutableStateOf(false)
    var expanded by mutableStateOf(false)
    var busy = false
    var poll by mutableStateOf(post.poll)
    var pollBusy by mutableStateOf(false)
}

internal fun LazyListScope.channelPosts(feed: PostsFeed, account: Account?, onComments: (PostItem) -> Unit) {
    val list = feed.paged.items
    items(list, key = { it.id }) { post -> PostCard(feed.state(post), account, onComments) }
    channelFeedStatus(feed.paged)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PostCard(state: PostState, account: Account?, onComments: (PostItem) -> Unit) {
    val post = state.post
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewerStart by remember(post.id) { mutableStateOf<Int?>(null) }
    val likeEffect = rememberTapEffect()
    val dislikeEffect = rememberTapEffect()

    // Chỉ nạp bình luận xem trước khi bài đăng thật sự trượt vào màn hình (LazyColumn chỉ dựng mục đang thấy).
    LaunchedEffect(post.id, account?.id) {
        if (state.previewDone) return@LaunchedEffect
        try {
            val page = PostsRepository.comments(post, account)
            state.preview = page.items.firstOrNull()
            state.previewTotal = page.total
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        state.previewDone = true
    }

    LaunchedEffect(post.id, account?.id) {
        if (post.poll == null || account == null) return@LaunchedEffect
        val loaded = try {
            PostsRepository.poll(post, account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (loaded != null && !state.pollBusy) state.poll = loaded
    }

    fun pick(index: Int) {
        val current = state.poll ?: return
        if (account == null) {
            Toast.makeText(context, tr(TextKey.LogIn), Toast.LENGTH_SHORT).show()
            return
        }
        if (account.postsLocked || state.pollBusy || current.selected == index) return
        if (current.selected != null && current.choices[index].action == null) return
        state.pollBusy = true
        state.poll = current.select(index)
        scope.launch {
            try {
                PostsRepository.votePoll(account, post, current, index)?.takeIf { it.selected != null }?.let { state.poll = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.poll = current
                Toast.makeText(context, e.shortMessage ?: tr(TextKey.UnknownError), Toast.LENGTH_SHORT).show()
            } finally {
                state.pollBusy = false
            }
        }
    }

    fun vote(like: Boolean) {
        if (account == null) {
            Toast.makeText(context, tr(TextKey.LogIn), Toast.LENGTH_SHORT).show()
            return
        }
        if (account.postsLocked) return
        if (state.busy) return
        state.busy = true
        val turnOn = if (like) !state.liked else !state.disliked
        // Hiệu ứng bắn tia như nút thích ở màn xem video: chỉ khi vừa BẬT thích; không thích thì chỉ nhún nhẹ.
        (if (like) likeEffect else dislikeEffect).play(burst = like && turnOn)
        val wasLiked = state.liked
        val wasDisliked = state.disliked
        val wasLikes = state.likes
        if (like) {
            state.liked = turnOn
            if (turnOn) state.disliked = false
        } else {
            state.disliked = turnOn
            if (turnOn) state.liked = false
        }
        val count = wasLikes?.toIntOrNull()
        if (count != null || wasLikes == null) {
            val delta = (if (state.liked) 1 else 0) - (if (wasLiked) 1 else 0)
            state.likes = ((count ?: 0) + delta).coerceAtLeast(0).takeIf { it > 0 }?.toString()
        }
        scope.launch {
            try {
                PostsRepository.vote(account, post, like, turnOn)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.liked = wasLiked
                state.disliked = wasDisliked
                state.likes = wasLikes
                Toast.makeText(context, e.shortMessage ?: tr(TextKey.UnknownError), Toast.LENGTH_SHORT).show()
            } finally {
                state.busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = NanColors.Surface)
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = post.avatar, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(36.dp).clip(CircleShape).background(NanColors.Surface)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(post.author, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                post.published?.let { Text(it, fontSize = 13.sp, color = NanColors.TextSecondary, maxLines = 1) }
            }
        }

        if (post.text.isNotBlank()) {
            val readMore = tr(TextKey.ReadMore)
            val blue = NanColors.Blue
            val rich = remember(post.id, blue) {
                richPostText(
                    post.text, blue,
                    onLink = { url -> openLink(context, url) },
                    onMention = { handle ->
                        scope.launch {
                            val id = try {
                                val json = InnerTube.call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/$handle"), account)
                                findKey(json, "browseEndpoint")?.optString("browseId")?.takeIf { it.startsWith("UC") }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            if (id != null) ChannelViewer.open(id) else openLink(context, "https://www.youtube.com/$handle")
                        }
                    }
                )
            }
            // Chỗ cắt chữ để "…Đọc thêm" nằm ngay cuối dòng thứ hai (giống YouTube), thay vì xuống dòng riêng.
            var cut by remember(post.id) { mutableStateOf<Int?>(null) }
            val shown = cut?.takeIf { !state.expanded }?.let { end ->
                val keep = post.text.take(end).trimEnd().length
                buildAnnotatedString {
                    append(rich.subSequence(0, keep))
                    withStyle(SpanStyle(color = NanColors.TextSecondary, fontWeight = FontWeight.Medium)) { append("… $readMore") }
                }
            }
            Text(
                shown ?: rich,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = if (state.expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = {
                    if (!state.expanded && cut == null && it.hasVisualOverflow && it.lineCount >= 2) {
                        cut = (it.getLineEnd(1, visibleEnd = true) - readMore.length - 5).coerceAtLeast(0)
                    }
                },
                modifier = Modifier.fillMaxWidth()
                    .clickable(enabled = cut != null && !state.expanded) { state.expanded = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        } else Spacer(Modifier.height(10.dp))

        when {
            post.images.size == 1 -> SingleImage(post.images[0]) { viewerStart = 0 }
            post.images.size > 1 -> ImageCarousel(post.images) { viewerStart = it }
            post.video != null -> VideoAttachment(post.video) { openVideo(context, post.video) }
        }
        state.poll?.let { poll ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                poll.choices.forEachIndexed { index, choice ->
                    PollOption(choice, poll.showResults, index == poll.selected, poll.selected == null || choice.action != null) { pick(index) }
                }
                poll.votes?.let { Text(it, fontSize = 13.sp, color = NanColors.TextSecondary) }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PostAction(if (state.liked) YtThumbUpFilled else YtThumbUp, state.likes, effect = likeEffect, compact = true, enabled = !account.postsLocked) { vote(true) }
            Spacer(Modifier.width(14.dp))
            PostAction(if (state.disliked) YtThumbDownFilled else YtThumbDown, null, effect = dislikeEffect, compact = true, enabled = !account.postsLocked) { vote(false) }
            Spacer(Modifier.weight(1f))
            PostAction(YtShare, null) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, post.url)
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            }
            Spacer(Modifier.width(20.dp))
            PostAction(YtComment, post.comments ?: state.previewTotal) { onComments(post) }
        }

        val first = state.preview
        if (first != null || (post.comments ?: state.previewTotal) != null) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NanColors.Surface)
                    .clickable { onComments(post) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(tr(TextKey.Comment), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (first != null) {
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = first.avatar, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(24.dp).clip(CircleShape).background(NanColors.Background)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(first.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    viewerStart?.let { start -> ImageViewer(post.images, start) { viewerStart = null } }
}

@Composable
private fun PollOption(choice: PollChoice, showResults: Boolean, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val result = choice.result.takeIf { showResults }
    val ratio = result?.ratio ?: result?.percent?.filter { it.isDigit() }?.toFloatOrNull()?.div(100f) ?: 0f
    val accent = if (selected) NanColors.Blue else LocalContentColor.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(NanColors.Surface)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        if (result != null) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f)).fillMaxHeight().background(accent.copy(alpha = if (selected) 0.25f else 0.1f)))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(choice.text, fontSize = 15.sp, color = accent, modifier = Modifier.weight(1f))
            result?.percent?.let { Text(it, fontSize = 15.sp, color = accent, modifier = Modifier.padding(start = 12.dp)) }
        }
    }
}

/** [compact]: cỡ nhỏ (thích / không thích); mặc định là cỡ thường (chia sẻ, bình luận). */
@Composable
private fun PostAction(icon: ImageVector, label: String?, effect: TapEffectState? = null, compact: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val iconSize = if (compact) 20.dp else 24.dp
    val textSize = if (compact) 13.sp else 14.sp
    val gap = if (compact) 6.dp else 8.dp
    // Không clip hàng này: tia bắn của tapEffect vẽ ra ngoài khung icon.
    val tint = if (enabled) LocalContentColor.current else NanColors.TextSecondary
    Row((if (enabled) Modifier.plainClickable(onClick) else Modifier).padding(horizontal = 4.dp, vertical = if (compact) 6.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(iconSize).tapEffect(effect, ring = false), tint = tint)
        if (!label.isNullOrBlank()) Text(label, fontSize = textSize, color = tint, modifier = Modifier.padding(start = gap))
    }
}

/** Tô xanh + bấm được: liên kết (https://, www.), hashtag (#…) và nhắc kênh (@…). */
private fun richPostText(text: String, blue: Color, onLink: (String) -> Unit, onMention: (String) -> Unit): AnnotatedString {
    val style = TextLinkStyles(SpanStyle(color = blue))
    return buildAnnotatedString {
        var last = 0
        Regex("(https?://\\S+|www\\.\\S+)|(#[\\p{L}\\p{N}_]+)|((?<![\\p{L}\\p{N}_.])@[\\p{L}\\p{N}._-]+)").findAll(text).forEach { m ->
            append(text.substring(last, m.range.first))
            val link = m.groups[1]?.value
            val tag = m.groups[2]?.value
            when {
                link != null -> {
                    val url = link.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
                    val href = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
                    withLink(LinkAnnotation.Clickable("url", style) { onLink(href) }) { append(url) }
                    append(link.substring(url.length))
                }
                tag != null -> withLink(LinkAnnotation.Clickable("tag", style) { onLink("https://www.youtube.com/hashtag/" + tag.drop(1)) }) { append(tag) }
                else -> {
                    val handle = m.value.trimEnd('.', '-', '_')
                    withLink(LinkAnnotation.Clickable("mention", style) { onMention(handle) }) { append(handle) }
                    append(m.value.substring(handle.length))
                }
            }
            last = m.range.last + 1
        }
        append(text.substring(last))
    }
}

/** Một ảnh: giữ đúng tỉ lệ gốc (ngang, dọc, vuông đều hiện đủ), chỉ giới hạn ở mức cực đoan. */
@Composable
private fun SingleImage(url: String, onOpen: () -> Unit) {
    var ratio by remember(url) { mutableStateOf<Float?>(null) }
    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Fit,
        onSuccess = { ratio = it.result.drawable.let { d -> d.intrinsicWidth.toFloat() / d.intrinsicHeight.coerceAtLeast(1) } },
        modifier = Modifier.fillMaxWidth()
            .aspectRatio((ratio ?: (16 / 9f)).coerceIn(0.5f, 3f))
            .background(NanColors.Surface)
            .clickable(onClick = onOpen)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageCarousel(images: List<String>, onOpen: (Int) -> Unit) {
    val pager = rememberPagerState(pageCount = { images.size })
    // Khung theo tỉ lệ ảnh đầu (kẹp 4:5 … 16:9) để mọi trang cùng chiều cao, ảnh khác tỉ lệ được cắt vừa khung.
    var ratio by remember(images) { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            AsyncImage(
                model = images[page], contentDescription = null, contentScale = ContentScale.Crop,
                onSuccess = {
                    if (page == 0 && ratio == null) ratio = it.result.drawable.let { d -> d.intrinsicWidth.toFloat() / d.intrinsicHeight.coerceAtLeast(1) }
                },
                modifier = Modifier.fillMaxWidth().aspectRatio((ratio ?: 1f).coerceIn(0.8f, 16 / 9f)).clip(RoundedCornerShape(12.dp)).background(NanColors.Surface)
                    .clickable { onOpen(page) }
            )
        }
        Text(
            "${pager.currentPage + 1}/${images.size}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 22.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xB3000000)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun VideoAttachment(video: VideoItem, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(12.dp)).background(NanColors.Surface).clickable(onClick = onOpen)) {
            AsyncImage(model = video.hqThumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            video.duration?.let {
                Text(
                    it, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000)).padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        if (video.title.isNotBlank()) Text(video.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

private const val SHEET_PEEK = 0.7f
private const val SHEET_FULL = 0.92f

/** Panel bình luận của bài đăng: dùng lại giao diện bình luận của Shorts. */
@Composable
internal fun PostCommentsSheet(post: PostItem, account: Account?, onSave: (VideoItem) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val sheet = remember { PanelSheet(scope, SHEET_PEEK, SHEET_FULL) }
    var boxHeight by remember { mutableIntStateOf(0) }
    BottomBarState.HideWhileShown()
    LaunchedEffect(Unit) { sheet.open() }
    BackHandler { sheet.close { onClose() } }
    val pseudo = remember(post.id) {
        VideoItem(id = post.id, title = post.text.take(80), channel = post.author, duration = null, views = null, isShort = false, channelId = post.channelId)
    }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { boxHeight = it.height }
            .background(Color.Black.copy(alpha = 0.5f * (sheet.fraction / SHEET_PEEK).coerceIn(0f, 1f)))
            .plainClickable { sheet.close { onClose() } }
    ) {
        DraggablePanel(
            fraction = sheet.fraction,
            onDrag = { sheet.drag(it, boxHeight) },
            onRelease = { sheet.settle(it) { onClose() } },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            CompositionLocalProvider(LocalChatLocked provides account.postsLocked) {
                ShortChatContent(
                    video = pseudo,
                    account = account,
                    onSave = onSave,
                    firstPage = { acc -> PostsRepository.comments(post, acc) },
                    onClose = { sheet.close { onClose() } }
                )
            }
        }
    }
}
