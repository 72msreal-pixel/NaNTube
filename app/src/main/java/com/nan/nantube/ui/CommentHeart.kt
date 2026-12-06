package com.nan.nantube.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val was = CommentsRepository.heartUrl(target, account)
    fun show(url: String?) {
        CommentsRepository.setHeart(target.id, url)
        node.item = node.item.copy(heartedBy = url, hearted = url != null)
    }
    show(if (was == null) account.photo.orEmpty() else null)
    launch {
        try {
            // Yêu cầu đã gửi đi thì phải chạy đến cùng: đóng khung chat làm huỷ coroutine này từng khiến
            // app hoàn tác tim trên màn hình trong khi YouTube đã ghi nhận => mở lại chat là mất tim.
            withContext(NonCancellable) {
                CommentsRepository.heart(account, videoId, target, node.rootId, hearted = was != null)
            }
        } catch (e: CancellationException) {
            // Yêu cầu đã hoàn tất thành công ở trên; chỉ phần chờ kết quả bị huỷ => giữ nguyên trạng thái mới.
        } catch (e: Exception) {
            show(was)
            onError(e)
        } finally {
            node.writing = false
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommentHeart(url: String?, canHeart: Boolean, enabled: Boolean, gap: Dp, icon: Dp, report: () -> String, onClick: () -> Unit) {
    if (url == null && !canHeart) return
    val locked = LocalChatLocked.current
    val effect = rememberTapEffect()
    val copy = rememberChatCopier()
    val tap = Modifier.combinedClickable(
        interactionSource = null, indication = null, role = Role.Button,
        onLongClick = { copy(report(), "Đã chép log tim") },
        onClick = {
            if (canHeart && enabled && !locked) {
                effect.play(burst = url == null)
                onClick()
            }
        }
    )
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
