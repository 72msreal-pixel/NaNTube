package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.os.Build
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import com.nan.nantube.data.Account
import com.nan.nantube.data.LoginKind
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Tick
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.nan.nantube.data.DownloadText

val ChatMetaSize = 11.5.sp
val ChatMetaLine = 14.sp
val ChatBodyLine = 21.sp
const val CHAT_ELLIPSIS = "… "
private val STAMP_PAD = 3.5.dp
private const val STAMP_HEIGHT = 1.2f
private val STAMP_TEXT = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
)
val CHAT_MORE get() = tr(TextKey.ReadMore)

class CommentSeek(private val durationMs: () -> Long, private val seekTo: (Long) -> Unit) {
    fun seek(ms: Long) {
        if (ms in 0..durationMs()) seekTo(ms)
    }
}

val LocalCommentSeek = compositionLocalOf<CommentSeek?> { null }

@Composable
fun ProvideCommentSeek(durationMs: () -> Long, seekTo: (Long) -> Unit, content: @Composable () -> Unit) {
    val duration by rememberUpdatedState(durationMs)
    val seekTo by rememberUpdatedState(seekTo)
    val seek = remember { CommentSeek({ duration() }, { seekTo(it) }) }
    CompositionLocalProvider(LocalCommentSeek provides seek, content = content)
}

private val TIMESTAMP = "(?<![\\d:.])\\d{1,2}(?::\\d{2}){1,2}(?![\\d:])"

private fun mentioned(text: String, emojis: Map<String, String>, blue: Color, stamps: Boolean, links: Boolean = true) = buildAnnotatedString {
    var last = 0
    val emojiPattern = emojis.keys.joinToString("|") { Regex.escape(it) }.takeIf { it.isNotEmpty() }?.let { "$it|" }.orEmpty()
    Regex(emojiPattern + "@[^\\s@]+|https?://\\S+|" + LinkPatterns.bare() + if (stamps) "|$TIMESTAMP" else "").findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        when {
            m.value in emojis || m.value[0].isDigit() -> {
                appendInlineContent(m.value, m.value)
                last = m.range.last + 1
            }
            m.value.startsWith("@") -> {
                withStyle(SpanStyle(color = blue)) { append(m.value) }
                last = m.range.last + 1
            }
            else -> {
                val url = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
                // Bản rút gọn ("Đọc thêm") có link bị cắt dở: không gắn link để chạm vào sẽ mở rộng bình luận thay vì mở link hỏng
                if (links) withLink(LinkAnnotation.Url(LinkPatterns.href(url), TextLinkStyles(SpanStyle(color = blue)))) { append(url) }
                else withStyle(SpanStyle(color = blue)) { append(url) }
                last = m.range.first + url.length
            }
        }
    }
    append(text.substring(last))
}

@Composable
fun ChatBody(
    text: String,
    emojis: Map<String, String>,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = ChatBodyLine,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    color: Color = Color.Unspecified,
    more: Boolean = false
) {
    val size = (fontSize.value * 1.4f).sp
    val colors = NanColors
    val seek = LocalCommentSeek.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val stamps = remember(text, seek) { if (seek == null) emptyList() else Regex(TIMESTAMP).findAll(text).map { it.value }.distinct().toList() }
    val inlines = remember(emojis, size, stamps, fontSize, density) {
        emojis.mapValues { (shortcut, url) ->
            InlineTextContent(Placeholder(size, size, PlaceholderVerticalAlign.TextCenter)) {
                AsyncImage(url, shortcut, Modifier.fillMaxSize())
            }
        } + stamps.associateWith { stamp ->
            val width = with(density) { (measurer.measure(stamp, TextStyle(fontSize = fontSize)).size.width + STAMP_PAD.toPx() * 2).toSp() }
            InlineTextContent(Placeholder(width, fontSize * STAMP_HEIGHT, PlaceholderVerticalAlign.TextCenter)) {
                Box(
                    Modifier.fillMaxSize().background(colors.Blue.copy(alpha = 0.2f), RoundedCornerShape(2.dp))
                        .clickable { seek?.seek(DownloadText.parseTime(stamp)) },
                    contentAlignment = Alignment.Center
                ) { Text(stamp, color = colors.Blue, fontSize = fontSize, lineHeight = fontSize, style = STAMP_TEXT, modifier = Modifier.wrapContentHeight(unbounded = true)) }
            }
        }
    }
    Text(
        remember(text, emojis, more, colors, seek) {
            if (!more) mentioned(text, emojis, colors.Blue, seek != null) else buildAnnotatedString {
                append(mentioned(text, emojis, colors.Blue, seek != null, links = false))
                append(CHAT_ELLIPSIS)
                withStyle(SpanStyle(color = colors.TextSecondary)) { append(CHAT_MORE) }
            }
        }, modifier,
        color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, maxLines = maxLines, overflow = TextOverflow.Ellipsis, inlineContent = inlines
    )
}

@Composable
fun rememberTick(c: com.nan.nantube.data.CommentItem, byCreator: Boolean, ownerId: String?): Tick {
    val known = c.authorChannelId ?: ownerId.takeIf { byCreator } ?: rawChannelId(c.id)
        ?: com.nan.nantube.data.ChannelVerified.cachedId(c.author)
    var channelId by remember(c.id, known) { mutableStateOf(known) }
    LaunchedEffect(c.id, known) {
        if (known == null && c.tick != Tick.ARTIST) {
            kotlinx.coroutines.delay(700)
            channelId = com.nan.nantube.data.ChannelVerified.idOf(c.author)
        }
    }
    return rememberTick(c.id, c.tick, channelId)
}

@Composable
fun rememberTick(key: String, flagged: Tick, channelId: String?): Tick {
    var tick by remember(key, flagged, channelId) {
        mutableStateOf(maxOf(flagged, com.nan.nantube.data.ChannelVerified.cached(channelId) ?: Tick.NONE))
    }
    LaunchedEffect(key, flagged, channelId) {
        if (tick != Tick.ARTIST && channelId != null) {
            if (com.nan.nantube.data.ChannelVerified.cached(channelId) == null) kotlinx.coroutines.delay(700)
            tick = maxOf(flagged, com.nan.nantube.data.ChannelVerified.check(channelId))
        }
    }
    return tick
}

@Composable
fun ChatNameTag(
    name: String,
    byCreator: Boolean,
    tick: Tick,
    modifier: Modifier = Modifier,
    color: Color = NanColors.TextSecondary,
    fontSize: TextUnit = ChatMetaSize,
    lineHeight: TextUnit = ChatMetaLine,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    Row(
        (if (byCreator) Modifier.height(17.dp).clip(RoundedCornerShape(50)).background(NanColors.Solid).padding(start = 5.dp, end = 4.dp) else Modifier)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, maxLines = 1, overflow = overflow, softWrap = overflow != TextOverflow.Visible,
            color = if (byCreator) NanColors.OnSolidSoft else color,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (tick != Tick.NONE) VerifiedBadge(
            tick, 12.dp, Modifier.padding(start = 4.dp),
            background = if (byCreator) NanColors.Background else NanColors.TextSecondary,
            tint = if (byCreator) NanColors.Text else NanColors.OnSolidSoft
        )
    }
}

private val ArtistBadgeShape = GenericShape { size, _ ->
    val steps = 96
    for (i in 0..steps) {
        val angle = 2 * PI * i / steps - PI / 2
        val scale = 0.92 + 0.08 * abs(cos(4 * angle))
        val x = (size.width / 2 * (1 + scale * cos(angle))).toFloat()
        val y = (size.height / 2 * (1 + scale * sin(angle))).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val ArtistNoteIcon: ImageVector by lazy {
    ImageVector.Builder("ArtistNote", 24.dp, 24.dp, 24f, 24f).apply {
        listOf(
            "M7.4,15.3a2.7,2.7 0 1,0 5.4,0a2.7,2.7 0 1,0 -5.4,0Z",
            "M10.9,6.2L12.2,5.9L16.6,8.4V11L12.8,9.1V15.3H10.9Z"
        ).forEach { addPath(pathData = PathParser().parsePathString(it).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()
}

@Composable
fun VerifiedBadge(tick: Tick, size: Dp, modifier: Modifier = Modifier, background: Color = NanColors.TextSecondary, tint: Color = NanColors.OnSolidSoft) {
    val artist = tick == Tick.ARTIST
    Box(modifier.size(size).clip(if (artist) ArtistBadgeShape else CircleShape).background(background), contentAlignment = Alignment.Center) {
        Icon(if (artist) ArtistNoteIcon else Lucide.Check, null, Modifier.size(if (artist) size else size * 2 / 3), tint = tint)
    }
}

@Composable
fun rememberChatCopier(): (value: String, done: String) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    return { value, done ->
        clipboard.setText(AnnotatedString(value))
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun Modifier.copyOnLongPress(text: String, onCopy: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val copy by rememberUpdatedState(onCopy)
    return pointerInput(text) {
        detectTapGestures(onLongPress = {
            if (text.isNotEmpty()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                copy()
            }
        })
    }
}

val LocalChatLocked = compositionLocalOf { false }

val Account?.postsLocked: Boolean get() = this?.kind == LoginKind.CODE

@Composable
fun WebLoginNotice(account: Account) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(ChatInfoIcon, null, Modifier.size(24.dp), tint = NanColors.TextSecondary)
        Spacer(Modifier.width(14.dp))
        Text(tr(TextKey.ThisFeatureDoesNotWorkWithAccounts), fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(NanColors.Text)
                .clickable { WebSignInRequest.open(account.email) }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) { Text(tr(TextKey.LogIn), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = NanColors.OnSolid) }
    }
}
