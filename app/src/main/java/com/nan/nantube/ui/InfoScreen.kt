package com.nan.nantube.ui

import org.json.JSONObject
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.data.findKey
import com.nan.nantube.data.Tick
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.ThumbsUp
import com.composables.icons.lucide.Video
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.nan.nantube.data.Account
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.ui.incognito.IncognitoProfileBody
import com.nan.nantube.data.playlist.LocalPlaylists
import com.nan.nantube.data.playlist.PlaylistCoverFiles
import com.nan.nantube.data.playlist.LocalPlaylist
import com.nan.nantube.data.VideoItem
import java.text.Collator

private data class LibraryItem(
    val key: String,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val colors: List<Color>,
    val hasMenu: Boolean = true
)

private val libraryItems get() = listOf(
    LibraryItem(LibraryCovers.LIST_LIKED, tr(TextKey.LikedVideo), tr(TextKey.Private), Lucide.ThumbsUp, listOf(Color(0xFF4A1F2E), Color(0xFF14070C))),
    LibraryItem(LibraryCovers.LIST_LATER, tr(TextKey.WatchLater), tr(TextKey.Private), Lucide.Clock, listOf(Color(0xFF7A7A7A), Color(0xFF2E2E2E))),
    LibraryItem(LibraryCovers.LIST_COMMENTS, tr(TextKey.CommentSaved), tr(TextKey.Private), Lucide.MessageSquare, listOf(Color(0xFF1F3A5A), Color(0xFF080F1A))),
    LibraryItem(LibraryCovers.LIST_UPLOADS, tr(TextKey.YourVideos), null, Lucide.Video, listOf(Color(0xFF3A3F2A), Color(0xFF12140D)), hasMenu = false),
    LibraryItem(LibraryCovers.LIST_DOWNLOADS, tr(TextKey.LoadedContent), tr(TextKey.WatchOffline), Lucide.Download, listOf(Color(0xFF1F4A3A), Color(0xFF07140F))),
    LibraryItem(LibraryCovers.LIST_SOUNDS, tr(TextKey.SoundList), tr(TextKey.Private), Lucide.Music, listOf(Color(0xFF2E2A5A), Color(0xFF0C0B1A)))
)

private enum class LibraryFilter(private val textKey: TextKey, val keeps: (String, Set<String>) -> Boolean) {
    Downloaded(TextKey.Downloaded, { key, _ -> key == LibraryCovers.LIST_DOWNLOADS }),
    Playlists(TextKey.Playlist2, { key, _ -> LocalPlaylists.owns(key) || key == LibraryCovers.LIST_LIKED || key == LibraryCovers.LIST_LATER || key == LibraryCovers.LIST_COMMENTS }),
    Music(TextKey.Music, { key, music -> key == LibraryCovers.LIST_SOUNDS || key in music });

    val label: String get() = tr(textKey)
}

private val byTitle = Comparator<LibraryItem> { a, b ->
    Collator.getInstance(LanguagePrefs.locale).compare(a.title, b.title)
}

private enum class LibrarySort(private val textKey: TextKey?, val order: Comparator<LibraryItem>?) {
    Recent(TextKey.Recently, null),
    AtoZ(null, byTitle),
    ZtoA(null, byTitle.reversed());

    val label: String get() = textKey?.let { tr(it) } ?: if (this == AtoZ) "A-Z" else "Z-A"
}

private const val HISTORY_ROW_MAX = 20
private const val HISTORY_ROW_STEP = 4

@Composable
fun InfoScreen(
    account: Account?,
    history: HistoryFeed,
    covers: LibraryCovers,
    onAccountClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onBellClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenList: (OpenList) -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onSignIn: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(account?.id) { covers.load(account, context) }
    var local by remember(account?.id) { mutableStateOf<List<LocalPlaylist>>(emptyList()) }
    LaunchedEffect(account?.id) {
        LocalPlaylists.changes.collect { local = LocalPlaylists.list(account) }
    }

    var visible by remember(account?.id) { mutableIntStateOf(HISTORY_ROW_STEP) }
    val rowItems = history.items.take(HISTORY_ROW_MAX)
    val shown = rowItems.take(visible)
    val rowState = rememberLazyListState()
    val atEnd by remember(rowState) {
        derivedStateOf {
            val last = rowState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= 0 && last >= rowState.layoutInfo.totalItemsCount - 1
        }
    }
    LaunchedEffect(atEnd, shown.size, rowItems.size, history.hasMore, history.loading, history.loadingMore) {
        if (!atEnd) return@LaunchedEffect
        if (shown.size < rowItems.size) {
            visible = minOf(visible + HISTORY_ROW_STEP, HISTORY_ROW_MAX)
        } else if (rowItems.size < HISTORY_ROW_MAX && history.hasMore && !history.loading && !history.loadingMore) {
            history.loadMore(account)
        }
    }

    var ownChannelId by remember(account?.id, account?.handle) { mutableStateOf<String?>(null) }
    LaunchedEffect(account?.id, account?.handle) {
        if (account != null) ownChannelId = resolveOwnChannel(account)
    }
    var sort by remember { mutableStateOf(LibrarySort.Recent) }
    var filter by remember { mutableStateOf<LibraryFilter?>(null) }
    var showSort by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<LibraryItem?>(null) }
    val localCovers = remember(local, context) {
        local.associate { list ->
            val file = PlaylistCoverFiles.saved(context, list.coverFile)
            list.id to (file?.let { android.net.Uri.fromFile(it).toString() } ?: list.cover)
        }
    }
    val rows = remember(local, covers.music, filter, sort, LanguagePrefs.tag) {
        val music = covers.music + local.filter { list -> list.videos.any { it.isMusic } }.map { it.id }
        (local.map { list ->
            LibraryItem(list.id, list.title, tr(TextKey.Private), BookmarkOutline, listOf(Color(0xFF39485E), Color(0xFF151C28)))
        } + libraryItems)
            .filter { filter?.keeps?.invoke(it.key, music) ?: true }
            .let { list -> sort.order?.let { list.sortedWith(it) } ?: list }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(onAccountClick, onSettingsClick, onSearchClick, onBellClick)
            if (PrivacyPrefs.incognito) {
                IncognitoProfileBody()
                return@Column
            }
            LazyColumn(Modifier.fillMaxSize()) {
                val ownId = ownChannelId
                item { ProfileHeader(account, ownId) }
                item {
                    if (account == null) PillButton(tr(TextKey.LogIn), onSignIn) else PillButton(tr(TextKey.WatchChannel)) {
                        scope.launch {
                            val target = ownId ?: resolveOwnChannel(account)
                            if (target != null) ChannelViewer.open(target)
                            else Toast.makeText(context.applicationContext, tr(TextKey.ResponseIsNotReadable), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                item { SectionTitle(tr(TextKey.VideoViewed), withArrow = true, onClick = if (account != null) onOpenHistory else null) }
                item {
                    if (shown.isEmpty()) {
                        Text(
                            when {
                                account == null -> tr(TextKey.LogInToViewVideoHistory)
                                history.loading -> tr(TextKey.Loading)
                                history.error != null -> history.error.orEmpty()
                                else -> tr(TextKey.ThereAreNoVideosYet)
                            },
                            fontSize = 14.sp,
                            color = NanColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    } else {
                        LazyRow(
                            state = rowState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shown, key = { it.id }) { WatchedCard(it, account, onSaveToPlaylist, shown) { video -> history.remove(account, video.id) } }
                        }
                    }
                }
                item { SectionTitle(tr(TextKey.Library)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item { LibraryChip(sort.label, dropdown = true) { showSort = true } }
                        items(LibraryFilter.entries) { f ->
                            LibraryChip(f.label, selected = f == filter) { filter = if (f == filter) null else f }
                        }
                    }
                }
                if (rows.isEmpty()) {
                    item {
                        Text(
                            tr(TextKey.ThereAreNoEntries),
                            fontSize = 14.sp,
                            color = NanColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                        )
                    }
                }
                items(rows, key = { it.key }) { item ->
                    LibraryRow(
                        item,
                        localCovers[item.key] ?: covers.covers[item.key],
                        onDelete = if (LocalPlaylists.owns(item.key)) ({ pendingDelete = item }) else null
                    ) {
                        if (LibraryCovers.isLocal(item.key) || (account != null && LibraryCovers.isRemote(item.key))) {
                            onOpenList(OpenList(item.key, item.title))
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
        pendingDelete?.let { item ->
            ConfirmDialog(
                title = tr(TextKey.DeletePlaylist),
                message = tr(TextKey.Text0WillBeDeletedFromThisDevice, item.title),
                confirm = tr(TextKey.Erase),
                onCancel = { pendingDelete = null }
            ) {
                pendingDelete = null
                scope.launch {
                    try {
                        LocalPlaylists.delete(context, account, item.key)
                        Toast.makeText(context.applicationContext, tr(TextKey.PlaylistRemoved), Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context.applicationContext, tr(TextKey.UnableToDeletePlaylist), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        if (showSort) {
            SortSheet(sort, onPick = { sort = it; showSort = false }, onDismiss = { showSort = false })
        }
    }
}

@Composable
private fun SortSheet(current: LibrarySort, onPick: (LibrarySort) -> Unit, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).plainClickable(onDismiss)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(NanColors.Popup)
                .plainClickable { }
                .padding(bottom = 8.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 12.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF606060))
            )
            LibrarySort.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(option) }.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(24.dp)) {
                        if (option == current) Icon(Lucide.Check, null, Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(24.dp))
                    Text(option.label, fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun TopBar(onAccountClick: () -> Unit, onSettingsClick: () -> Unit, onSearchClick: () -> Unit, onBellClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val pill = RoundedCornerShape(50)
        Row(
            Modifier
                .clip(pill)
                .border(1.dp, NanColors.Divider, pill)
                .clickable(onClick = onAccountClick)
                .padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr(TextKey.Account), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(4.dp))
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp))
        }
        Spacer(Modifier.weight(1f))
        TopIcon(Lucide.Bell, onBellClick)
        TopIcon(Lucide.Search, onSearchClick)
        TopIcon(Lucide.Settings, onSettingsClick)
    }
}

@Composable
private fun TopIcon(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(24.dp))
    }
}

@Composable
private fun ProfileHeader(account: Account?, channelId: String?) {
    val tick = rememberTick(channelId.orEmpty(), Tick.NONE, channelId)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar((account?.name ?: "?").take(1).uppercase(), 72.dp, photoUrl = account?.photo)
        Spacer(Modifier.width(16.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(account?.name ?: tr(TextKey.NotLoggedInYet), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (tick != Tick.NONE) VerifiedBadge(tick, 16.dp, Modifier.padding(start = 8.dp), background = NanColors.Text, tint = NanColors.Background)
            }
            val sub = account?.let { it.handle ?: it.email }
            if (sub != null) Text(sub, fontSize = 12.sp, color = NanColors.TextSecondary)
        }
    }
}

private suspend fun resolveOwnChannel(account: Account): String? {
    val handle = account.handle?.removePrefix("@")?.takeIf { it.isNotBlank() } ?: return null
    return try {
        val json = InnerTube.call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/@$handle"), null)
        findKey(json, "browseEndpoint")?.optString("browseId")?.takeIf { it.startsWith("UC") }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(NanColors.Solid)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = NanColors.OnSolid, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionTitle(text: String, withArrow: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (withArrow) {
            Spacer(Modifier.width(6.dp))
            Icon(Lucide.ChevronRight, null, Modifier.size(20.dp))
        }
    }
}

@Composable
private fun WatchedCard(video: VideoItem, account: Account?, onSaveToPlaylist: (VideoItem) -> Unit, queue: List<VideoItem>, onRemoved: (VideoItem) -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.width(162.dp).clickable { openVideo(context, video, queue) }
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(NanColors.Surface)) {
            AsyncImage(
                model = video.coverThumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.isShort) {
                ShortsBadge()
            } else {
                DurationBadge(video.duration, video.isMusic, video.live)
            }
            WatchProgress(video.watchedProgress())
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(
                video.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 22.dp)
            )
            VideoMoreButton(
                video, account, onSaveToPlaylist,
                Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp),
                onRemoved = onRemoved
            )
        }
        video.channel?.let {
            Text(it, fontSize = 12.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LibraryChip(text: String, selected: Boolean = false, dropdown: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) NanColors.Solid else NanColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, color = if (selected) NanColors.OnSolid else NanColors.Text)
        if (dropdown) {
            Spacer(Modifier.width(4.dp))
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun LibraryRow(item: LibraryItem, coverUrl: String?, onDelete: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(180.dp)) {
            Box(
                Modifier
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                    .background(item.colors.first().copy(alpha = 0.7f))
            )
            ThumbPlaceholder(
                colors = item.colors,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                cornerIcon = item.icon,
                imageUrl = coverUrl
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(item.title, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
            if (item.subtitle != null) {
                Text(item.subtitle, fontSize = 12.sp, lineHeight = 18.sp, color = NanColors.TextSecondary)
            }
        }
        if (item.hasMenu) {
            if (onDelete == null) MoreButton() else {
                var open by remember { mutableStateOf(false) }
                Box {
                    MoreButton { open = true }
                    DropdownMenu(
                        expanded = open,
                        onDismissRequest = { open = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = NanColors.Surface,
                        tonalElevation = 0.dp
                    ) {
                        MenuRow(TrashIcon, tr(TextKey.DeletePlaylist2)) {
                            open = false
                            onDelete()
                        }
                    }
                }
            }
        }
    }
}
