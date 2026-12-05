package com.nan.nantube.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nan.nantube.data.Account
import com.nan.nantube.data.CommentItem
import com.nan.nantube.data.CommentsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val HeartRed = Color(0xFFFF2D3B)

interface CommentNode {
    var item: CommentItem
    var writing: Boolean
    val rootId: String
}

fun CoroutineScope.heartComment(node: CommentNode, account: Account, videoId: String, onError: (Exception) -> Unit) {
    if (node.writing) return
    node.writing = true
    val target = node.item
    val was = target.heartedBy ?: CommentsRepository.heartOf(target.id)
    fun show(url: String?) {
        CommentsRepository.setHeart(target.id, url)
        node.item = node.item.copy(heartedBy = url)
    }
    show(if (was == null) account.photo.orEmpty() else null)
    launch {
        try {
            CommentsRepository.heart(account, videoId, target, node.rootId, hearted = was != null)
        } catch (e: CancellationException) {
            show(was)
            throw e
        } catch (e: Exception) {
            show(was)
            onError(e)
        } finally {
            node.writing = false
        }
    }
}

@Composable
fun CommentHeart(url: String?, canHeart: Boolean, enabled: Boolean, gap: Dp, icon: Dp, onClick: () -> Unit) {
    if (url == null && !canHeart) return
    val locked = LocalChatLocked.current
    val effect = rememberTapEffect()
    val tap = if (canHeart) Modifier.clickable(interactionSource = null, indication = null, enabled = enabled && !locked, role = Role.Button) {
        effect.play(burst = url == null)
        onClick()
    } else Modifier
    Box(Modifier.padding(start = gap).then(tap).padding(vertical = if (url != null) 2.dp else 4.dp)) {
        if (url != null) {
            Avatar("", 20.dp, photoUrl = url)
            Icon(
                YtHeartFilled, null, tint = HeartRed,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 3.dp).size(11.dp)
            )
        } else {
            Icon(YtHeart, null, Modifier.size(icon).tapEffect(effect, ring = false), tint = if (locked) NanColors.TextSecondary else NanColors.Text)
        }
    }
}
