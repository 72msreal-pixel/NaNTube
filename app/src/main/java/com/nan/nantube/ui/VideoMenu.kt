package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.nan.nantube.data.Account
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.PlaylistOption
import com.nan.nantube.data.PlaylistRepository
import com.nan.nantube.data.playlist.LocalPlaylists
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val editScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

private fun showToast(context: Context, text: String) {
    Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
}

private val SheetScrim = Color(0x99000000)

class RemoveFromList(val label: String, val done: String, val action: suspend (VideoItem) -> Unit)

private fun shareVideo(context: Context, video: VideoItem) {
    try {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, video.watchUrl)
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: Exception) {
        showToast(context, tr(TextKey.UnableToOpenSharer))
    }
}

@Composable
internal fun MoreMenu(modifier: Modifier = Modifier, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        MoreButton(width = 32.dp) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = NanColors.Surface,
            tonalElevation = 0.dp
        ) {
            this.content { open = false }
        }
    }
}

@Composable
fun DownloadedMoreButton(
    video: VideoItem,
    onHide: suspend (VideoItem) -> Unit,
    onDelete: suspend (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    MoreMenu(modifier) { close ->
        MenuRow(ShareIcon, tr(TextKey.Share)) {
            close()
            shareVideo(context, video)
        }
        MenuRow(IconClose, tr(TextKey.RemoveFromList)) {
            close()
            runAction(context, tr(TextKey.RemovedFromTheList), tr(TextKey.CannotBeRemovedFromTheList)) { onHide(video) }
        }
        MenuRow(TrashIcon, tr(TextKey.DeleteDownloadedVideos)) {
            close()
            confirm = true
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = tr(TextKey.DeleteDownloadedVideos2),
            message = tr(TextKey.TheVideoWillBeDeletedFromThis),
            confirm = tr(TextKey.Erase),
            onCancel = { confirm = false }
        ) {
            confirm = false
            runAction(context, tr(TextKey.DownloadedVideoDeleted), tr(TextKey.UnableToDeleteDownloadedFile)) { onDelete(video) }
        }
    }
}

@Composable
fun VideoMoreButton(
    video: VideoItem,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    onRemoved: ((VideoItem) -> Unit)? = null,
    removeFromList: RemoveFromList? = null,
    onHidden: ((VideoItem, Boolean) -> Unit)? = null,
    menuTint: Color = NanColors.Text
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var isMusic by remember(video.id) { mutableStateOf(MusicDetector.applyCached(video).isMusic) }
    LaunchedEffect(open) {
        if (open && !isMusic && MusicDetector.needsCheck(video)) {
            isMusic = runCatching { MusicDetector.check(listOf(video.id))[video.id] == true }.getOrDefault(false)
        }
    }

    Box(modifier) {
        MoreButton(width = 32.dp, tint = menuTint) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = NanColors.Surface,
            tonalElevation = 0.dp
        ) {
            if (isMusic) {
                MenuRow(MusicBadgeIcon, tr(TextKey.OpenMusicFormat)) {
                    open = false
                    openVideo(context, video, asMusic = true)
                }
            }
            MenuRow(CastIcon, tr(TextKey.PlayOnAnotherDevice)) {
                open = false
                TvScreen.show(video)
            }
            MenuRow(Lucide.Clock, tr(TextKey.SaveToYourWatchLaterList)) {
                open = false
                runAction(context, tr(TextKey.SavedToWatchLater), tr(TextKey.UnableToSaveVideo)) {
                    PlaylistRepository.addToWatchLater(account, video.id)
                }
            }
            MenuRow(BookmarkOutline, tr(TextKey.SaveToPlaylist)) {
                open = false
                onSaveToPlaylist(video)
            }
            MenuRow(Lucide.Download, tr(TextKey.Download)) {
                open = false
                DownloadPanel.open(video, account)
            }
            MenuRow(ShareIcon, tr(TextKey.Share)) {
                open = false
                try {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, video.watchUrl)
                    context.startActivity(Intent.createChooser(send, null))
                } catch (_: Exception) {
                    showToast(context, tr(TextKey.UnableToOpenSharer))
                }
            }
            if (removeFromList != null) {
                MenuRow(TrashIcon, removeFromList.label) {
                    open = false
                    runAction(context, removeFromList.done, tr(TextKey.UnableToRemoveVideoFromTheList)) {
                        removeFromList.action(video)
                    }
                }
            }
            if (onHidden != null) {
                MenuRow(HideVideoIcon, tr(TextKey.NotInterested)) {
                    open = false
                    runAction(context, tr(TextKey.VideoRemovedFromRecommendations), tr(TextKey.UnableToSendToYoutubePleaseTry)) {
                        VideoRepository.sendFeedback(account, video, VideoRepository.FeedbackKind.NOT_INTERESTED)
                        onHidden(video, false)
                    }
                }
                MenuRow(HideChannelIcon, tr(TextKey.DoNotRecommendThisChannel)) {
                    open = false
                    runAction(context, tr(TextKey.WeWillNoLongerRecommendThisChannel), tr(TextKey.UnableToSendToYoutubePleaseTry)) {
                        VideoRepository.sendFeedback(account, video, VideoRepository.FeedbackKind.DONT_RECOMMEND_CHANNEL)
                        onHidden(video, true)
                    }
                }
            }
            if (onRemoved != null) {
                MenuRow(TrashIcon, tr(TextKey.RemoveFromListOfWatchedVideos)) {
                    open = false
                    runAction(context, tr(TextKey.RemovedFromTheListOfWatchedVideos), tr(TextKey.UnableToDeleteVideoFromHistory)) {
                        VideoRepository.removeFromHistory(account, video)
                        onRemoved(video)
                    }
                }
            }
        }
    }
}

private fun runAction(context: Context, success: String, failure: String, block: suspend () -> Unit) {
    editScope.launch {
        try {
            block()
            showToast(context, success)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showToast(context, e.shortMessage ?: failure)
        }
    }
}

@Composable
internal fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = NanColors.Text)
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 16.sp, color = NanColors.Text, maxLines = 1)
    }
}

@Composable
private fun SheetHandle() {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF606060))
        )
    }
}

@Composable
fun SaveToPlaylistSheet(video: VideoItem, account: Account?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var options by remember(video.id, account?.id) { mutableStateOf<List<PlaylistOption>?>(null) }
    var local by remember(video.id, account?.id) { mutableStateOf<List<PlaylistOption>>(emptyList()) }
    var covers by remember(video.id, account?.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var saved by remember(video.id, account?.id) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var pending by remember(video.id, account?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var showCreate by remember(video.id, account?.id) { mutableStateOf(false) }

    BackHandler(onBack = onDismiss)

    LaunchedEffect(video.id, account?.id) {
        LocalPlaylists.changes.collect {
            val lists = LocalPlaylists.list(account)
            local = lists.map { list ->
                PlaylistOption(list.id, list.title, "PRIVATE", list.videos.any { it.id == video.id }, list.cover)
            }
        }
    }
    LaunchedEffect(video.id, account?.id) {
        options = if (account == null) emptyList() else try {
            PlaylistRepository.options(account, video.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    LaunchedEffect(options, video.id, account?.id) {
        val list = options ?: return@LaunchedEffect
        coroutineScope {
            list.forEach { o ->
                launch {
                    val cover = try {
                        VideoRepository.playlistPage(account, o.id).items.firstOrNull()?.coverThumbnail
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (cover != null) covers = covers + (o.id to cover)
                }
            }
        }
    }

    fun toggle(o: PlaylistOption) {
        if (o.id in pending) return
        val target = !(saved[o.id] ?: o.saved)
        saved = saved + (o.id to target)
        pending = pending + o.id
        editScope.launch {
            try {
                if (LocalPlaylists.owns(o.id)) LocalPlaylists.setSaved(account, o.id, video, target)
                else if (target) PlaylistRepository.add(account, o.id, video.id)
                else PlaylistRepository.remove(account, o.id, video.id)
                showToast(context, if (target) tr(TextKey.SavedTo0, o.title) else tr(TextKey.RemovedFrom02, o.title))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                saved = saved + (o.id to !target)
                showToast(context, e.shortMessage ?: tr(TextKey.UnableToUpdatePlaylist))
            } finally {
                pending = pending - o.id
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(SheetScrim).plainClickable(onDismiss)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.75f).dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(NanColors.Popup)
                    .plainClickable { }
                    .navigationBarsPadding()
            ) {
                SheetHandle()
                Text(
                    tr(TextKey.SaveTo),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = NanColors.Text,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
                val list = options.orEmpty() + local
                if (list.isNotEmpty() || options == null) {
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(list, key = { it.id }) { o ->
                            PlaylistChoiceRow(o, o.cover ?: covers[o.id], saved[o.id] ?: o.saved) { toggle(o) }
                        }
                        if (options == null) item {
                            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = NanColors.Text, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(NanColors.Divider)
                        .clickable { showCreate = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(PlusIcon, null, Modifier.size(22.dp), tint = NanColors.Text)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(TextKey.NewPlaylist), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = NanColors.Text)
                }
            }
        }
        if (showCreate) {
            NewPlaylistDialog(
                video = video,
                account = account,
                onClose = { showCreate = false },
                onCreated = onDismiss
            )
        }
    }
}

@Composable
private fun PlaylistChoiceRow(option: PlaylistOption, coverUrl: String?, saved: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(80.dp)) {
            Box(
                Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(NanColors.adaptive(Color(0xFF7A7A7A), Color(0xFF8A8A8A)))
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NanColors.Surface)
            ) {
                if (!coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(option.title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            option.privacyLabel?.let { Text(it, fontSize = 14.sp, color = NanColors.TextSecondary, maxLines = 1) }
        }
        Icon(
            if (saved) BookmarkFilled else BookmarkOutline,
            null,
            Modifier.size(28.dp),
            tint = NanColors.Text
        )
    }
}

@Composable
private fun NewPlaylistDialog(video: VideoItem, account: Account?, onClose: () -> Unit, onCreated: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val field = RoundedCornerShape(12.dp)
    val canCreate = title.isNotBlank() && !creating

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { requester.requestFocus() }

    fun create() {
        val name = title.trim()
        if (name.isEmpty() || creating) return
        creating = true
        editScope.launch {
            try {
                LocalPlaylists.create(account, name, video)
                showToast(context, tr(TextKey.SavedTo02, name))
                onCreated()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                creating = false
                showToast(context, e.shortMessage ?: tr(TextKey.UnableToCreatePlaylist))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(SheetScrim).plainClickable(onClose).imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(NanColors.Popup)
                    .plainClickable { }
                    .padding(24.dp)
            ) {
                Text(tr(TextKey.NewPlaylist), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = NanColors.Text)
                Spacer(Modifier.height(20.dp))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(field)
                        .border(if (focused) 2.dp else 1.dp, if (focused) NanColors.Text else NanColors.Divider, field)
                        .plainClickable { requester.requestFocus() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(tr(TextKey.Title), fontSize = 14.sp, lineHeight = 18.sp, color = NanColors.TextSecondary)
                    BasicTextField(
                        value = title,
                        onValueChange = { if (it.length <= 150) title = it },
                        singleLine = true,
                        textStyle = TextStyle(color = NanColors.Text, fontSize = 16.sp),
                        cursorBrush = SolidColor(NanColors.Text),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { create() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .focusRequester(requester)
                            .onFocusChanged { focused = it.isFocused }
                    )
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pill = RoundedCornerShape(50)
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(pill)
                            .border(1.dp, NanColors.Divider, pill)
                            .clickable(onClick = onClose)
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr(TextKey.Cancel), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = NanColors.Text)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(pill)
                            .background(if (canCreate) NanColors.Solid else NanColors.Divider)
                            .clickable(enabled = canCreate) { create() }
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            tr(TextKey.Create),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (canCreate) NanColors.OnSolid else NanColors.adaptive(Color(0xFF8A8A8A), Color(0xFF606060))
                        )
                    }
                }
            }
        }
    }
}
