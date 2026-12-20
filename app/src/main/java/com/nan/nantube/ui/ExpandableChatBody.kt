package com.nan.nantube.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

private const val COLLAPSED_LINES = 4
private const val EMOJI_STAND_IN = "MM"

private fun collapsedEnd(text: String, emojis: Map<String, String>, measurer: TextMeasurer, style: TextStyle, width: Int): Int? {
    val emojiRegex = emojis.keys.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.joinToString("|") { Regex.escape(it) }?.let(::Regex)
    fun lines(s: String) = measurer.measure(AnnotatedString(s), style, constraints = Constraints(maxWidth = width), maxLines = COLLAPSED_LINES + 1).lineCount
    fun flat(s: String) = emojiRegex?.replace(s, EMOJI_STAND_IN) ?: s
    if (lines(flat(text)) <= COLLAPSED_LINES) return null
    var lo = 0
    var hi = text.length
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (lines(flat(text.substring(0, mid).trimEnd()) + CHAT_ELLIPSIS + CHAT_MORE) <= COLLAPSED_LINES) lo = mid else hi = mid - 1
    }
    return emojiRegex?.findAll(text)?.firstOrNull { lo > it.range.first && lo <= it.range.last }?.range?.first ?: lo
}

@Composable
fun ExpandableChatBody(text: String, emojis: Map<String, String>, modifier: Modifier = Modifier) {
    var expanded by remember(text) { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = ChatBodyLine)
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val end = remember(text, emojis, width, style) { collapsedEnd(text, emojis, measurer, style, width) }
        if (end == null || expanded) ChatBody(text, emojis)
        else ChatBody(
            text.substring(0, end).trimEnd(), emojis,
            Modifier.clickable(interactionSource = null, indication = null) { expanded = true },
            more = true
        )
    }
}
