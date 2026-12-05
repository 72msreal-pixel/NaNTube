package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.nan.nantube.data.Account
import com.nan.nantube.data.CommentPage
import com.nan.nantube.data.CommentsRepository
import kotlinx.coroutines.CancellationException

object CommentFocus {
    private var request by mutableStateOf<Pair<String, String>?>(null)
    var flashId by mutableStateOf<String?>(null)

    fun open(videoId: String, commentId: String) {
        request = videoId to commentId
    }

    fun commentOf(videoId: String): String? = request?.takeIf { it.first == videoId }?.second

    fun done() {
        request = null
    }
}

@Composable
fun CommentFocusEffect(videoId: String, account: Account?, ready: Boolean, onFound: suspend (CommentPage) -> Unit) {
    val context = LocalContext.current
    val target = CommentFocus.commentOf(videoId)
    LaunchedEffect(target, ready) {
        if (target == null || !ready) return@LaunchedEffect
        val found = try {
            CommentsRepository.focused(videoId, target, account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (found == null) {
            Toast.makeText(context, tr(TextKey.ThisCommentCouldNotBeFoundIt), Toast.LENGTH_SHORT).show()
        } else {
            onFound(found.page)
            CommentFocus.flashId = found.commentId
        }
        CommentFocus.done()
    }
}

@Composable
fun Modifier.commentGlow(id: String): Modifier {
    val glow = remember { Animatable(0f) }
    val lit = CommentFocus.flashId == id
    LaunchedEffect(lit) {
        if (!lit) return@LaunchedEffect
        glow.animateTo(0.4f, tween(350))
        glow.animateTo(0f, tween(650))
        CommentFocus.flashId = null
    }
    return drawBehind { drawRect(Color(0xFFFFD54F).copy(alpha = glow.value)) }
}
