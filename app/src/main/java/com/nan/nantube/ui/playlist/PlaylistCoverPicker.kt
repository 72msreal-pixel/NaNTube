package com.nan.nantube.ui.playlist

import com.nan.nantube.ui.DismissOnPopup
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.playlist.PlaylistCoverFiles
import com.nan.nantube.ui.NanColors
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object CapturePlaylistCover : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri(null, input)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistCoverPicker(open: Boolean, onDismiss: () -> Unit, onPick: (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }

    fun showError(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val image = try {
                PlaylistCoverFiles.stage(context, uri)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showError(tr(TextKey.TheSelectedImageCannotBeRead))
                return@launch
            }
            onPick(image)
        }
    }
    val camera = rememberLauncherForActivityResult(CapturePlaylistCover) { captured ->
        val file = cameraFile?.let { PlaylistCoverFiles.draft(context, it) }
        cameraFile = null
        if (file != null) scope.launch {
            if (captured && withContext(Dispatchers.IO) { PlaylistCoverFiles.isImage(file) }) onPick(file)
            else {
                file.delete()
                if (captured) showError(tr(TextKey.UnableToReadThePhotoJustTaken))
            }
        }
    }

    if (!open) return
    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(horizontal = 8.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(14.dp),
        containerColor = NanColors.Popup,
        contentColor = NanColors.Text,
        scrimColor = NanColors.OnSolid.copy(alpha = 0.6f),
        dragHandle = { PlaylistSheetHandle() }
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            CoverOption(Lucide.Image, tr(TextKey.ChooseFromTheLibrary)) {
                onDismiss()
                try {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: Exception) {
                    showError(tr(TextKey.CannotOpenPhotoGallery))
                }
            }
            CoverOption(Lucide.Camera, tr(TextKey.TakeAPhoto)) {
                onDismiss()
                try {
                    val file = PlaylistCoverFiles.newDraft(context, "jpg")
                    cameraFile = file.name
                    camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
                } catch (_: Exception) {
                    cameraFile?.let { PlaylistCoverFiles.draft(context, it).delete() }
                    cameraFile = null
                    showError(tr(TextKey.CannotOpenTheCamera))
                }
            }
        }
    }
}

@Composable
private fun CoverOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, Modifier.size(24.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
