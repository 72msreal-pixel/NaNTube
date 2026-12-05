package com.nan.nantube.ui.share

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.NanColors

@Composable
internal fun ShareMenu(url: String?, trigger: @Composable (open: () -> Unit) -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        trigger { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = NanColors.Surface) {
            DropdownMenuItem(text = { Text(tr(TextKey.Share)) }, onClick = {
                expanded = false
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url ?: return@DropdownMenuItem)
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            })
        }
    }
}
