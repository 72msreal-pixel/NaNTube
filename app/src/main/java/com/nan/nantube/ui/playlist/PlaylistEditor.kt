package com.nan.nantube.ui.playlist

import com.nan.nantube.ui.DismissOnPopup
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.AlignLeft
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Account
import com.nan.nantube.data.playlist.LocalPlaylist
import com.nan.nantube.data.playlist.LocalPlaylists
import com.nan.nantube.data.playlist.PlaylistCoverFiles
import com.nan.nantube.ui.IconClose
import com.nan.nantube.ui.NanColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistEditor(playlist: LocalPlaylist, account: Account?, cover: Any?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf(playlist.title) }
    var description by rememberSaveable { mutableStateOf(playlist.description) }
    var descriptionDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var coverDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingCover by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val draftFile = coverDraft?.let { PlaylistCoverFiles.draft(context, it) }
    val dirty = title != playlist.title || description != playlist.description || draftFile != null

    fun close() {
        if (saving) return
        when {
            descriptionDraft != null -> descriptionDraft = null
            dirty -> confirm = true
            else -> onClose()
        }
    }

    val latestClose = rememberUpdatedState { close() }
    val blocked = rememberUpdatedState(saving || dirty || descriptionDraft != null)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { value ->
        if (value == SheetValue.Hidden && blocked.value) {
            latestClose.value()
            false
        } else true
    })

    DismissOnPopup(::close)
    ModalBottomSheet(
        onDismissRequest = ::close,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        containerColor = NanColors.Background,
        contentColor = NanColors.Text,
        dragHandle = null
    ) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            val keyboard = LocalSoftwareKeyboardController.current
            val editingDescription = descriptionDraft != null
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PlaylistSheetHandle() }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (editingDescription) tr(TextKey.AddDescription) else tr(TextKey.Edit),
                    Modifier.weight(1f), color = NanColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = !saving, role = Role.Button) {
                    keyboard?.hide()
                    close()
                },
                    contentAlignment = Alignment.Center) {
                    Icon(IconClose, tr(TextKey.Close), Modifier.size(24.dp), tint = NanColors.Text)
                }
            }
            if (editingDescription) {
                val focus = remember { FocusRequester() }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    val text = descriptionDraft.orEmpty()
                    BasicTextField(
                        value = text,
                        onValueChange = { descriptionDraft = it },
                        modifier = Modifier.fillMaxSize().focusRequester(focus),
                        textStyle = EditorText,
                        cursorBrush = SolidColor(NanColors.Text),
                        decorationBox = { input ->
                            Box {
                                if (text.isEmpty()) Text(tr(TextKey.DescriptionContent), color = NanColors.TextSecondary, fontSize = 16.sp)
                                input()
                            }
                        }
                    )
                }
                LaunchedEffect(Unit) {
                    focus.requestFocus()
                    keyboard?.show()
                }
                EditorFooter(tr(TextKey.Done), enabled = true) {
                    keyboard?.hide()
                    description = descriptionDraft.orEmpty()
                    descriptionDraft = null
                }
            } else {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    PlaylistCover(draftFile ?: cover, Modifier.align(Alignment.CenterHorizontally)
                        .fillMaxWidth(0.875f), radius = 12.dp, enabled = !saving) { pickingCover = true }
                    val titleFocus = remember { FocusRequester() }
                    var titleFocused by remember { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp)
                        .border(if (titleFocused) 2.dp else 1.dp, if (titleFocused) NanColors.Text else NanColors.Divider, RoundedCornerShape(8.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                            enabled = !saving) { titleFocus.requestFocus() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(tr(TextKey.Title), color = NanColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus)
                                .onFocusChanged { titleFocused = it.isFocused },
                            enabled = !saving,
                            singleLine = true,
                            textStyle = EditorText,
                            cursorBrush = SolidColor(NanColors.Text)
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clickable(enabled = !saving) { descriptionDraft = description }
                            .heightIn(min = 48.dp).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Lucide.AlignLeft, null, Modifier.size(22.dp), tint = NanColors.Text)
                        Column {
                            if (description.isNotEmpty()) Text(tr(TextKey.DescriptionContent), color = NanColors.TextSecondary, fontSize = 12.sp)
                            Text(description.ifEmpty { tr(TextKey.AddDescription) }, color = NanColors.Text, fontSize = 16.sp,
                                fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                EditorFooter(if (saving) tr(TextKey.Saving) else tr(TextKey.Save), dirty && title.isNotBlank() && !saving) {
                    saving = true
                    scope.launch {
                        try {
                            LocalPlaylists.updateDetails(context, account, playlist.id, title, description, draftFile)
                            draftFile?.delete()
                            onClose()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            Toast.makeText(context, tr(TextKey.UnableToSavePlaylist), Toast.LENGTH_SHORT).show()
                        } finally {
                            saving = false
                        }
                    }
                }
            }
        }
        PlaylistCoverPicker(pickingCover, onDismiss = { pickingCover = false }) { file ->
            draftFile?.delete()
            coverDraft = file.name
        }
        if (confirm) DiscardPlaylistChanges(onCancel = { confirm = false }) {
            draftFile?.delete()
            onClose()
        }
    }
}

private val EditorText @Composable @ReadOnlyComposable get() = TextStyle(color = NanColors.Text, fontSize = 16.sp, lineHeight = 22.sp)

@Composable
private fun EditorFooter(label: String, enabled: Boolean, onClick: () -> Unit) {
    HorizontalDivider(color = NanColors.Divider)
    EditorButton(label, Modifier.fillMaxWidth().padding(12.dp), enabled = enabled, onClick = onClick)
}

@Composable
private fun EditorButton(
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    onClick: () -> Unit
) {
    val background = when {
        !enabled -> NanColors.adaptive(Color(0xFF757575), Color(0xFF999999))
        primary -> NanColors.Solid
        else -> NanColors.Divider
    }
    Box(modifier.heightIn(min = 40.dp).clip(CircleShape).background(background)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(8.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (primary) NanColors.OnSolid else NanColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DiscardPlaylistChanges(onCancel: () -> Unit, onDiscard: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(NanColors.Popup).padding(24.dp)) {
            Text(tr(TextKey.RemoveChanges), color = NanColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(tr(TextKey.AreYouSureYouWantToCome),
                Modifier.padding(top = 12.dp, bottom = 12.dp), color = NanColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorButton(tr(TextKey.Cancel), Modifier.weight(1f), primary = false, onClick = onCancel)
                EditorButton(tr(TextKey.Remove), Modifier.weight(1f), onClick = onDiscard)
            }
        }
    }
}
