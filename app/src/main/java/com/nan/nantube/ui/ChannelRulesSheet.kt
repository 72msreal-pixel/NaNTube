package com.nan.nantube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.data.ChannelRules
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import kotlinx.coroutines.delay

private const val NOTICE_MS = 3_000L
private const val GUIDELINES_URL = "https://www.youtube.com/howyoutubeworks/policies/community-guidelines/"

class RulesChannel(val name: String, val handle: String?, val avatar: String?)

@Composable
fun CommentNotice(channel: RulesChannel, rules: ChannelRules?, onOpenRules: () -> Unit) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var intro by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(NOTICE_MS)
        intro = false
    }
    AnimatedVisibility(intro) {
        Text(
            buildAnnotatedString {
                append(tr(TextKey.RememberToRespectOtherUsersWhenPosting))
                withStyle(SpanStyle(color = NanColors.Blue)) { append(tr(TextKey.LearnMore)) }
            },
            fontSize = 12.sp, lineHeight = 16.sp,
            modifier = Modifier.fillMaxWidth().background(NanColors.Surface)
                .plainClickable { uriHandler.openUri(GUIDELINES_URL) }
                .padding(horizontal = 12.dp, vertical = 12.dp)
        )
    }
    AnimatedVisibility(!intro && rules != null) {
        Row(
            Modifier.fillMaxWidth().background(NanColors.Surface).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(channel.name.trimStart('@').take(1).uppercase(), 24.dp, photoUrl = rules?.ownerAvatar ?: channel.avatar)
            Spacer(Modifier.width(12.dp))
            Text(tr(TextKey.ChannelRulesTitle), fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(tr(TextKey.ViewRules), fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = NanColors.Blue, modifier = Modifier.plainClickable(onOpenRules))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelRulesSheet(channel: RulesChannel, rules: ChannelRules, onDismiss: () -> Unit) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val name = rules.ownerName ?: channel.name
    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(horizontal = 8.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        shape = RectangleShape,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = null
    ) {
        Column(
            Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(NanColors.Popup)
                .padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.padding(top = 8.dp, bottom = 22.dp).size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(NanColors.TextSecondary.copy(alpha = 0.6f))
            )
            Box(Modifier.fillMaxWidth()) {
                Text(
                    name, fontSize = 20.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp)
                )
                Icon(MoreHorizontalIcon, null, Modifier.align(Alignment.TopEnd).size(24.dp))
            }
            (rules.ownerHandle ?: channel.handle)?.let { Text(it, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp)) }
            Avatar(name.trimStart('@').take(1).uppercase(), 72.dp, Modifier.padding(top = 12.dp), photoUrl = rules.ownerAvatar ?: channel.avatar)
            rules.message?.let {
                Text("\u201c$it\u201d", fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
            Text(
                tr(TextKey.RulesHeading), fontSize = 11.5.sp, lineHeight = 16.sp, color = NanColors.TextSecondary,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp)
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rules.rules.forEachIndexed { i, rule ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(NanColors.Text.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(rule, fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
            Box(
                Modifier.padding(top = 28.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(MediaColors.Blue)
                    .plainClickable(onDismiss),
                contentAlignment = Alignment.Center
            ) { Text(tr(TextKey.GotIt), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = NanColors.OnSolid) }
            Text(
                buildAnnotatedString {
                    append(tr(TextKey.RulesFooter))
                    withStyle(SpanStyle(color = NanColors.Blue)) { append(tr(TextKey.CommunityGuidelinesLink)) }
                },
                fontSize = 11.5.sp, lineHeight = 16.sp, color = NanColors.TextSecondary,
                modifier = Modifier.padding(top = 12.dp).plainClickable { uriHandler.openUri(GUIDELINES_URL) }
            )
        }
    }
}
