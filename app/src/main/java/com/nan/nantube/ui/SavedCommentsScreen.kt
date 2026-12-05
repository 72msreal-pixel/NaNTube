package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import android.content.Context
import android.widget.Toast
import com.nan.nantube.data.Account
import com.nan.nantube.data.CommentItem
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.VideoItem

@Composable
fun SavedCommentsScreen(account: Account?, onBack: () -> Unit) {
    val context = LocalContext.current
    var comments by remember(account?.id) { mutableStateOf(SavedComments.all(account)) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            HistoryIcon(onClick = onBack) { Icon(Lucide.ArrowLeft, null, Modifier.size(24.dp)) }
            Text(tr(TextKey.CommentSaved), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        if (comments.isEmpty()) {
            Text(
                tr(TextKey.NoCommentsSavedYet),
                fontSize = 14.sp,
                color = NanColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(32.dp)
            )
        }
        LazyColumn {
            items(comments, key = { it.optString("id") }) { c ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            CommentFocus.open(c.optString("video"), c.optString("id"))
                            openVideo(context, VideoItem(c.optString("video"), "", null, null, null, false))
                        }
                        .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.optString("author"), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.optString("text"), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                    MoreMenu(Modifier.padding(end = 4.dp)) { close ->
                        MenuRow(TrashIcon, tr(TextKey.DeleteFromSaveList)) {
                            close()
                            SavedComments.remove(account, c.optString("id"))
                            comments = SavedComments.all(account)
                        }
                    }
                }
            }
        }
    }
}

fun toggleSavedComment(context: Context, account: Account?, videoId: String, comment: CommentItem) {
    val saved = SavedComments.toggle(account, videoId, comment)
    Toast.makeText(context, tr(if (saved) TextKey.CommentSaved else TextKey.CommentUnsaved), Toast.LENGTH_SHORT).show()
}
