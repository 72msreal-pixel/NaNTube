package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Forward
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.nan.nantube.data.Account
import com.nan.nantube.data.PlaylistRepository
import com.nan.nantube.data.playlist.LocalPlaylist
import com.nan.nantube.data.playlist.LocalPlaylists
import com.nan.nantube.data.playlist.PlaylistCoverFiles
import com.nan.nantube.data.playlist.LocalPlaylistSort
import com.nan.nantube.ui.playlist.LocalPlaylistSortControl
import com.nan.nantube.ui.playlist.PlaylistCover
import com.nan.nantube.ui.playlist.PlaylistCoverPicker
import com.nan.nantube.ui.playlist.PlaylistDragState
import com.nan.nantube.ui.playlist.PlaylistEditor
import com.nan.nantube.ui.playlist.PlaylistPlayIcon
import com.nan.nantube.ui.playlist.PlaylistRoundAction
import com.nan.nantube.data.VideoDownloads
import com.nan.nantube.data.VideoItem

data class OpenList(val key: String, val title: String, val owner: String? = null, val show: Boolean = false) : java.io.Serializable {
    val isPublic: Boolean get() = key.startsWith(PUBLIC_PREFIX)
    val playlistId: String get() = key.removePrefix(PUBLIC_PREFIX).removePrefix("VL")

    companion object {
        const val PUBLIC_PREFIX = "pl:"
        fun of(id: String, title: String, owner: String?) = OpenList(PUBLIC_PREFIX + id, title, owner)
        fun show(id: String, title: String, owner: String?) = OpenList(PUBLIC_PREFIX + id, title, owner, show = true)
    }
}

object PlaylistViewer {
    var open by androidx.compose.runtime.mutableStateOf<OpenList?>(null)
}

private enum class ListKind { All, Video, Shorts, Music }

@Composable
fun PlaylistScreen(
    list: OpenList,
    account: Account?,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onAddVideo: () -> Unit,
    onBack: () -> Unit
) {
    if (list.key == LibraryCovers.LIST_COMMENTS) {
        SavedCommentsScreen(account, onBack)
        return
    }
    if (list.show && list.isPublic) {
        ShowScreen(list, account, onSaveToPlaylist, onBack)
        return
    }
    val context = LocalContext.current
    val downloads = list.key == LibraryCovers.LIST_DOWNLOADS
    val listAccount = account.takeUnless { downloads }
    val local = LocalPlaylists.owns(list.key)
    var sort by rememberSaveable(list.key, listAccount?.id) { mutableStateOf(LocalPlaylistSort.Manual) }
    var localPlaylist by remember(list.key, listAccount?.id) { mutableStateOf<LocalPlaylist?>(null) }
    var editingPlaylist by rememberSaveable(list.key, listAccount?.id) { mutableStateOf(false) }
    var pickingCover by rememberSaveable(list.key, listAccount?.id) { mutableStateOf(false) }
    var savingCover by remember(list.key, listAccount?.id) { mutableStateOf(false) }
    val feed = remember(list.key, listAccount?.id, if (downloads) account?.id else null, context) {
        HistoryFeed(localOnly = local) { acc ->
            when {
                downloads -> VideoDownloads.page(context, account)
                local -> {
                    val playlist = LocalPlaylists.find(acc, list.key)
                    localPlaylist = playlist
                    checkNotNull(playlist).page(sort)
                }
                else -> LibraryCovers.page(list.key, acc)
            }
        }
    }
    LaunchedEffect(feed, sort) {
        if (downloads) VideoDownloads.changes(context).collect { feed.refresh(null) }
        else if (local) LocalPlaylists.changes.collect { feed.refresh(listAccount) }
        else feed.refresh(listAccount)
    }
    LaunchedEffect(feed, feed.items.size) { if (!downloads && !local) feed.classifyShorts() }
    LaunchedEffect(feed, feed.items.size) { if (!downloads && !local) feed.classifyMusic() }

    var kind by remember { mutableStateOf(ListKind.All) }
    var picking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectingAll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun endPicking() {
        picking = false
        selected = emptySet()
    }
    BackHandler(enabled = picking) { endPicking() }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var voiceOpen by remember { mutableStateOf(false) }
    var voiceTick by remember { mutableStateOf(0) }
    val shown = remember(feed.items, kind, query) { feed.items.matching(kind, query) }

    suspend fun loadEverything(onCount: (Int) -> Unit): List<VideoItem> {
        var fails = 0
        while (feed.hasMore) {
            onCount(feed.items.size)
            if (feed.loading || feed.loadingMore) {
                kotlinx.coroutines.delay(300)
                continue
            }
            feed.loadMore(listAccount)
            if (feed.moreFailed) {
                if (++fails >= 5) break
                kotlinx.coroutines.delay(MORE_RETRY_MS)
            }
        }
        onCount(feed.items.size)
        return feed.items
    }

    val listState = rememberLazyListState()
    val drag = remember(listState, feed) { PlaylistDragState(listState) }
    val canReorder = local && sort == LocalPlaylistSort.Manual && !picking && !searching && query.isBlank()
    fun moveVideo(from: String, to: String) {
        scope.launch {
            try {
                LocalPlaylists.move(listAccount, list.key, from, to)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, tr(TextKey.CannotChangeVideoPosition), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, feed.items.size, shown.size, feed.hasMore, feed.loading, feed.loadingMore, feed.moreFailed) {
        if (nearEnd && feed.hasMore && !feed.loading && !feed.loadingMore) {
            if (feed.moreFailed) kotlinx.coroutines.delay(MORE_RETRY_MS)
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { feed.loadMore(account) }
        }
    }

    val title = localPlaylist?.title ?: list.title
    val description = localPlaylist?.description.orEmpty()
    val removal: RemoveFromList? = if (downloads || list.isPublic) null else when (list.key) {
        LibraryCovers.LIST_LIKED -> RemoveFromList(tr(TextKey.RemoveFromLikedVideos), tr(TextKey.UnlikedTheVideo)) { v ->
            PlaylistRepository.unlike(listAccount, v.id)
            feed.remove(listAccount, v.id)
        }
        LibraryCovers.LIST_LATER -> RemoveFromList(tr(TextKey.RemoveFromWatchLaterList), tr(TextKey.RemovedFromWatchLater)) { v ->
            PlaylistRepository.remove(listAccount, PlaylistRepository.WATCH_LATER, v.id)
            feed.remove(listAccount, v.id)
        }
        LibraryCovers.LIST_SOUNDS -> RemoveFromList(tr(TextKey.RemoveFromAudioList), tr(TextKey.RemovedFromAudioList)) { v ->
            PlaylistRepository.remove(listAccount, PlaylistRepository.SOUNDS, v.id)
            feed.remove(listAccount, v.id)
        }
        else -> if (local) RemoveFromList(tr(TextKey.RemoveFromPlaylist), tr(TextKey.RemovedFrom0, title)) { v ->
            LocalPlaylists.setSaved(listAccount, list.key, v, false)
        } else null
    }
    val deleteDownload: (suspend (VideoItem) -> Unit)? = if (downloads) ({ v: VideoItem -> VideoDownloads.delete(context, account, v) }) else null
    val hideDownload: (suspend (VideoItem) -> Unit)? = if (downloads) ({ v: VideoItem -> VideoDownloads.hide(context, account, v) }) else null

    val first = feed.items.firstOrNull()
    val coverFile = localPlaylist?.coverFile
    val customCover = remember(context, coverFile) { PlaylistCoverFiles.saved(context, coverFile) }
    val cover = customCover ?: first?.coverThumbnail
    val canEditPlaylist = localPlaylist != null && !savingCover
    val openDownloads = {
        PlaylistDownloadPanel.open(
            PlaylistDownloadTarget(
                title = title,
                countLabel = feed.total,
                account = listAccount,
                loadAll = { onCount -> loadEverything(onCount) },
                onPick = { picking = true }
            )
        )
    }
    Box(Modifier.fillMaxSize()) {
        if (cover != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .graphicsLayer {
                        translationY = if (listState.firstVisibleItemIndex == 0) -listState.firstVisibleItemScrollOffset.toFloat() else -100000f
                    }
            ) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(48.dp).alpha(0.6f)
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color(0x33000000), NanColors.Background))
                    )
                )
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HistoryIcon(onClick = { if (searching) { searching = false; query = "" } else onBack() }) {
                    Icon(Lucide.ArrowLeft, null, Modifier.size(24.dp))
                }
                Spacer(Modifier.weight(1f))
                HistoryIcon(onClick = { searching = true }) { Icon(Lucide.Search, null, Modifier.size(24.dp)) }
                if (!downloads) HistoryIcon(onClick = { }) { VerticalDots() }
            }
            val focusManagerMic = androidx.compose.ui.platform.LocalFocusManager.current
            if (searching) {
                val requester = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { requester.requestFocus() }
                var fieldValue by remember(voiceTick) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length))) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(NanColors.Surface)
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(tr(TextKey.SearchInTheList), fontSize = 15.sp, color = NanColors.TextSecondary)
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { fieldValue = it; query = it.text },
                            singleLine = true,
                            textStyle = TextStyle(color = NanColors.Text, fontSize = 15.sp),
                            cursorBrush = SolidColor(NanColors.Text),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth().then(Modifier.androidxFocus(requester))
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable {
                                query = ""
                                fieldValue = androidx.compose.ui.text.input.TextFieldValue("")
                                try { requester.requestFocus() } catch (_: Exception) {}
                            },
                            contentAlignment = Alignment.Center
                        ) { Icon(IconClose, tr(TextKey.DeleteText), Modifier.size(18.dp)) }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(NanColors.Surface).clickable {
                        focusManagerMic.clearFocus()
                        voiceOpen = true
                    },
                    contentAlignment = Alignment.Center
                ) { Icon(IconMic, tr(TextKey.SearchByVoice), Modifier.size(20.dp)) }
                }
            }
            val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

            LazyColumn(
                Modifier.fillMaxSize().pointerInput(searching) {
                    if (!searching) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        focusManager.clearFocus()
                        searching = false
                    }
                },
                state = listState, contentPadding = PaddingValues(bottom = if (picking) 96.dp else 16.dp)) {
                item {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (local) 16.dp else 8.dp, bottom = if (local) 12.dp else 8.dp)) {
                        PlaylistCover(
                            cover, Modifier.fillMaxWidth(), radius = if (local) 8.dp else 12.dp,
                            enabled = canEditPlaylist, onEdit = if (local) ({ pickingCover = true }) else null
                        )
                        Text(title, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                        if (list.isPublic) {
                            list.owner?.let { Text(tr(TextKey.By0, it), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp)) }
                        } else if (listAccount != null) {
                            Row(Modifier.padding(top = if (local) 6.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(listAccount.name.take(1).uppercase(), 26.dp, photoUrl = listAccount.photo)
                                Text(tr(TextKey.By02, listAccount.name), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                        val meta = listOfNotNull(
                            if (downloads) tr(TextKey.OnThisDevice) else tr(TextKey.Playlist2),
                            tr(TextKey.Private).takeIf { !downloads && !list.isPublic && list.key != LibraryCovers.LIST_UPLOADS },
                            feed.total
                        ).joinToString(" • ")
                        Text(meta, fontSize = 12.sp, lineHeight = 16.sp, color = NanColors.TextSoft, modifier = Modifier.padding(top = if (local) 8.dp else 10.dp))
                        if (description.isNotBlank()) Text(
                            description, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        if (!downloads) Row(
                            Modifier.padding(top = if (local) 10.dp else 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(NanColors.Solid)
                                    .clickable(enabled = first != null) { first?.let { openVideo(context, it, feed.items) } },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(if (local) PlaylistPlayIcon else Lucide.Play, null, Modifier.size(20.dp), tint = NanColors.OnSolid)
                                if (local) Spacer(Modifier.width(6.dp))
                                Text(if (local) tr(TextKey.BroadcastAll) else tr(TextKey.BroadcastAll2), color = NanColors.OnSolid, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                            if (local) {
                                PlaylistRoundAction(Lucide.Plus, tr(TextKey.AddVideos), onClick = onAddVideo)
                                PlaylistRoundAction(Lucide.Pencil, tr(TextKey.EditPlaylists), enabled = canEditPlaylist) { editingPlaylist = true }
                                PlaylistRoundAction(Lucide.Forward, tr(TextKey.Share))
                                PlaylistRoundAction(Lucide.ArrowDown, tr(TextKey.Download), enabled = first != null, onClick = openDownloads)
                            } else {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(NanColors.Divider)
                                        .clickable(enabled = first != null, onClick = openDownloads),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Lucide.Download, tr(TextKey.Download), Modifier.size(20.dp)) }
                            }
                        }
                    }
                }
                if (local) item(key = "sort") { LocalPlaylistSortControl(sort) { sort = it } }
                else item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ListKind.entries.toList()) { k ->
                            val on = k == kind
                            Box(
                                Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (on) NanColors.Solid else NanColors.Surface)
                                    .clickable { kind = k }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    when (k) { ListKind.All -> tr(TextKey.All); ListKind.Video -> tr(TextKey.Video); ListKind.Shorts -> "Shorts"; ListKind.Music -> tr(TextKey.Music) },
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (on) NanColors.OnSolid else NanColors.Text,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                when {
                    feed.loading && feed.items.isEmpty() -> item {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = NanColors.Text, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                        }
                    }
                    shown.isEmpty() -> item {
                        Text(
                            when {
                                feed.error != null && feed.items.isEmpty() -> feed.error.orEmpty()
                                feed.loading || feed.loadingMore || feed.classifying -> tr(TextKey.Loading)
                                kind == ListKind.Shorts -> tr(TextKey.ThereAreNoShorts)
                                kind == ListKind.Music -> tr(TextKey.ThereSNoMusic)
                                else -> tr(TextKey.ThereAreNoVideosAvailable)
                            },
                            color = NanColors.TextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(32.dp)
                        )
                    }
                    else -> items(shown, key = { if (local) PlaylistDragState.rowKey(it.id) else "${it.id}|${it.music}" }) { row ->
                        val play: (() -> Unit)? = if (downloads && row.music) {
                            { MusicPlayer.playVideos(context, account, shown.filter { it.music }, row, tr(TextKey.MusicLoaded), local = true) }
                        } else null
                        val pick: (() -> Unit)? = if (picking && !downloads) {
                            { selected = if (row.id in selected) selected - row.id else selected + row.id }
                        } else null
                        val dragging = drag.source == row.id
                        val rowModifier = when {
                            dragging -> Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset }.background(NanColors.Surface)
                            drag.target == row.id -> Modifier.background(NanColors.Surface)
                            else -> Modifier
                        }
                        HistoryVideoRow(
                            row, listAccount, onSaveToPlaylist, displayOnly = downloads, queue = shown,
                            onClick = pick ?: play, selectMode = picking && !downloads, selected = row.id in selected,
                            removeFromList = removal, onDeleteDownload = deleteDownload, onHideDownload = hideDownload,
                            modifier = rowModifier, localPlaylistStyle = local,
                            reorderHandle = if (canReorder) drag.handle(row.id, ::moveVideo) else null
                        )
                    }
                }
                if (feed.loadingMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = NanColors.Text, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
        if (picking) {
            val count = selected.size
            val allSelected = shown.isNotEmpty() && shown.all { it.id in selected }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(NanColors.adaptive(Color(0xF2161616), Color(0xF2FFFFFF)))
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(NanColors.Surface).clickable { endPicking() },
                    contentAlignment = Alignment.Center
                ) { Icon(IconClose, tr(TextKey.CancelSelection), Modifier.size(20.dp)) }
                Text(
                    tr(TextKey.Selected0, count), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp)
                )
                Box(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(NanColors.Surface)
                        .clickable(enabled = !selectingAll) {
                            if (allSelected) {
                                selected = emptySet()
                            } else {
                                selectingAll = true
                                scope.launch {
                                    try {
                                        val currentQuery = query
                                        val all = loadEverything { }
                                        selected = selected + all.matching(kind, currentQuery).map { it.id }
                                    } finally {
                                        selectingAll = false
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            selectingAll -> tr(TextKey.Selecting)
                            allSelected -> tr(TextKey.DeselectAll)
                            else -> tr(TextKey.SelectAll)
                        },
                        fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (count > 0) NanColors.Solid else NanColors.Divider)
                        .clickable(enabled = count > 0) {
                            val picked = feed.items.filter { it.id in selected }
                            endPicking()
                            when {
                                picked.size == 1 -> DownloadPanel.open(picked[0], listAccount)
                                picked.size > 1 -> PlaylistDownloadPanel.open(
                                    PlaylistDownloadTarget(
                                        title = title,
                                        countLabel = "${picked.size} video",
                                        account = listAccount,
                                        loadAll = { _ -> picked },
                                        onPick = { },
                                        picked = true
                                    )
                                )
                            }
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tint = if (count > 0) NanColors.OnSolid else NanColors.adaptive(Color(0xFF8A8A8A), Color(0xFF606060))
                    Icon(Lucide.Download, null, Modifier.size(20.dp), tint = tint)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(TextKey.Download), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tint, maxLines = 1)
                }
            }
        }
        if (voiceOpen) {
            VoiceSearchOverlay(
                onResult = { said -> query = said; voiceTick++; searching = true; voiceOpen = false },
                onClose = { voiceOpen = false }
            )
        }
    }
    if (local) {
        PlaylistCoverPicker(pickingCover, onDismiss = { pickingCover = false }) { file ->
            savingCover = true
            scope.launch {
                try {
                    LocalPlaylists.updateDetails(context, listAccount, list.key, coverDraft = file)
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (_: Exception) {
                    android.widget.Toast.makeText(context, tr(TextKey.CoverImageCouldNotBeSaved), android.widget.Toast.LENGTH_SHORT).show()
                } finally {
                    file.delete()
                    savingCover = false
                }
            }
        }
        if (editingPlaylist) localPlaylist?.let { playlist ->
            PlaylistEditor(playlist, listAccount, cover) { editingPlaylist = false }
        }
    }
}

private fun List<VideoItem>.matching(kind: ListKind, query: String): List<VideoItem> {
    val q = query.trim()
    return filter {
        val matchesKind = when (kind) {
            ListKind.All -> true
            ListKind.Video -> !it.isShort && !it.music
            ListKind.Shorts -> it.isShort
            ListKind.Music -> it.isMusic
        }
        matchesKind && (q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.channel?.contains(q, ignoreCase = true) == true)
    }
}

private fun Modifier.androidxFocus(requester: androidx.compose.ui.focus.FocusRequester): Modifier =
    this.then(Modifier.focusRequester(requester))
