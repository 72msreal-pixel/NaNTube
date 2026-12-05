package com.nan.nantube.ui

import com.nan.nantube.data.Tick
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.Paged
import com.nan.nantube.data.SearchFilter
import com.nan.nantube.data.SEARCH_FILTERS
import com.nan.nantube.data.SearchHistory
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.data.SearchResult
import com.nan.nantube.data.SearchSuggest
import com.nan.nantube.data.withSpeechLanguage
import com.nan.nantube.ui.incognito.IncognitoSearchBody
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.channel.ChannelViewer
import com.nan.nantube.ui.playlist.COUNT_DIGITS
import com.nan.nantube.ui.playlist.PlaylistThumbnail
import com.nan.nantube.ui.playlist.fullUrl
import com.nan.nantube.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Trạng thái tìm kiếm chỉ sống trong bộ nhớ (cache tạm) của tiến trình, mỗi tài khoản một bản riêng.
 * Xóa thẻ đa nhiệm => mất hết, mở lại chỉ còn thanh tìm kiếm + danh sách từ khóa.
 */
class SearchUi {
    var field by mutableStateOf(TextFieldValue(""))
    var submitted by mutableStateOf<String?>(null)
        private set
    var editing by mutableStateOf(true)
    var filter by mutableStateOf(0)
        private set

    var voiceOpen by mutableStateOf(false)
    var voiceResult by mutableStateOf<String?>(null)

    /** Các lần tìm trước đó (từ khóa, bộ lọc), chỉ giữ trong bộ nhớ. */
    private val trail = mutableStateListOf<Pair<String, Int>>()

    val feed = PagedFeed<SearchResult>(
        first = { account, arg ->
            val chosen = SEARCH_FILTERS.getOrElse(arg.substringBefore('|').toIntOrNull() ?: 0) { SEARCH_FILTERS[0] }
            VideoRepository.searchPage(arg.substringAfter('|'), chosen.params, account).keeping(chosen)
        },
        more = { account, token -> VideoRepository.searchMore(token, account).keeping(SEARCH_FILTERS[filter]) },
        keyOf = { it.key },
        emptyMessage = tr(TextKey.NoResultsFound),
        prepare = { list ->
            val videos = list.filterIsInstance<SearchResult.Video>().map { it.video }
            ChannelAvatars.prefetch(
                videos.map { ChannelAvatars.Request(it.channelId, it.channel, it.panelId, it.panelParams) },
                videos.map { it.avatar } + list.filterIsInstance<SearchResult.Channel>().map { it.avatar }
            )
        }
    )

    private fun Paged<SearchResult>.keeping(filter: SearchFilter) = Paged(items.filter(filter.keep), token)

    fun search(query: String) {
        val now = submitted
        if (now != null && now != query) {
            trail += now to filter
            if (trail.size > MAX_TRAIL) trail.removeAt(0)
        }
        show(query, if (now == query) filter else 0)
    }

    /** Quay về lần tìm trước đó; trả về false nếu không còn. */
    fun back(): Boolean {
        val (query, index) = trail.removeLastOrNull() ?: return false
        show(query, index)
        return true
    }

    fun select(index: Int) {
        show(submitted ?: return, index)
    }

    /** Quay về thanh tìm kiếm mới (trống) với danh sách từ khóa. */
    fun reset() {
        trail.clear()
        submitted = null
        filter = 0
        field = TextFieldValue("")
        editing = true
    }

    fun startNew() {
        field = TextFieldValue("")
        editing = true
    }

    private fun show(query: String, index: Int) {
        submitted = query
        filter = index
        field = TextFieldValue(query, TextRange(query.length))
        editing = false
    }

    companion object {
        private const val MAX_TRAIL = 20
        private val cache = HashMap<String?, SearchUi>()

        @Synchronized
        fun of(account: Account?): SearchUi = cache.getOrPut(account?.id) {
            // Bản cũ từng lưu trạng thái tìm kiếm ra đĩa: xóa đi để mở lại app luôn là thanh tìm kiếm trống
            runCatching { NanStorage.delete("search_state", account) }
            SearchUi()
        }
    }
}

@Composable
fun SearchScreen(ui: SearchUi, account: Account?, onBack: () -> Unit, onSaveToPlaylist: (VideoItem) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val owner = account?.id
    var localHistory by remember(ui.editing, owner) { mutableStateOf(SearchHistory.load(context, owner)) }
    var hiddenHistory by remember(owner) { mutableStateOf(SearchHistory.hidden(context, owner)) }
    var accountHistory by remember(owner) { mutableStateOf<List<String>>(emptyList()) }
    val history = (localHistory + accountHistory).filter { it.lowercase() !in hiddenHistory }.distinctBy { it.lowercase() }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var removing by remember { mutableStateOf<String?>(null) }
    var fieldEpoch by remember { mutableStateOf(0) }

    fun submit(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        SearchHistory.add(context, q, owner)
        SearchHistory.unhide(context, q, owner)
        hiddenHistory = SearchHistory.hidden(context, owner)
        localHistory = SearchHistory.load(context, owner)
        ui.search(q)
        fieldEpoch++
        focus.clearFocus()
    }

    fun fill(text: String) {
        ui.field = TextFieldValue(text, TextRange(text.length))
        fieldEpoch++
        ui.editing = true
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val said = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!said.isNullOrBlank()) submit(said)
        }
    }

    fun startVoice() {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            focus.clearFocus()
            ui.voiceOpen = true
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr(TextKey.SpeakToSearch))
            .withSpeechLanguage()
        try {
            voice.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, tr(TextKey.TheDeviceDoesNotSupportVoiceSearch), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(ui.voiceResult) {
        ui.voiceResult?.let {
            ui.voiceResult = null
            submit(it)
        }
    }

    LaunchedEffect(account?.id, ui.filter, ui.submitted) {
        ui.submitted?.let { ui.feed.load(account, "${ui.filter}|$it") }
    }

    LaunchedEffect(ui.feed.items.size, account?.id) {
        ShortDetector.account = account
        MusicDetector.classify({ ui.feed.items.filterIsInstance<SearchResult.Video>().map { it.video } }) { ids ->
            ui.feed.update { list ->
                list.map { r -> if (r is SearchResult.Video && r.video.id in ids) SearchResult.Video(r.video.copy(music = true)) else r }
            }
        }
    }

    LaunchedEffect(ui.submitted, ui.editing, ui.field.text) {
        val s = ui.submitted
        if (s != null && !ui.editing && ui.field.text != s) ui.field = TextFieldValue(s, TextRange(s.length))
    }

    val typed = ui.field.text
    LaunchedEffect(typed, ui.editing, account?.id) {
        val q = typed.trim()
        if (!ui.editing || q.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150)
        suggestions = SearchSuggest.suggestions(q, account)
    }

    LaunchedEffect(owner, ui.editing) {
        if (ui.editing && !PrivacyPrefs.incognito) accountHistory = SearchSuggest.history(account)
    }

    LaunchedEffect(ui.editing, fieldEpoch) {
        if (ui.editing) {
            delay(60)
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    fun back() {
        when {
            ui.editing && ui.submitted != null -> {
                ui.editing = false
                focus.clearFocus()
            }
            ui.submitted != null -> {
                if (!ui.back()) ui.reset()
                focus.clearFocus()
            }
            else -> onBack()
        }
    }

    BackHandler(enabled = ui.submitted != null, onBack = ::back)

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(IconArrowLeft, tr(TextKey.ComeBack), background = null, onClick = ::back)
            Row(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(NanColors.Surface)
                    .padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) Text(tr(TextKey.SearchOnNantube), fontSize = 15.sp, color = NanColors.TextSecondary)
                    key(fieldEpoch) {
                        BasicTextField(
                            value = ui.field,
                            onValueChange = { if (ui.editing || it.text == ui.field.text) ui.field = it },
                            singleLine = true,
                            textStyle = TextStyle(color = NanColors.Text, fontSize = 15.sp),
                            cursorBrush = SolidColor(NanColors.Text),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit(ui.field.text) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { if (it.isFocused && !ui.editing) ui.editing = true }
                        )
                    }
                }
                if (typed.isNotEmpty()) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).clickable {
                            ui.field = TextFieldValue("")
                            ui.editing = true
                            try {
                                focusRequester.requestFocus()
                            } catch (_: Exception) {
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(IconClose, tr(TextKey.DeleteText), Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            RoundIconButton(IconMic, tr(TextKey.SearchByVoice), background = NanColors.Surface, size = 36.dp, iconSize = 20.dp) { startVoice() }
        }

        if (ui.editing || ui.submitted == null) {
            if (PrivacyPrefs.incognito && typed.isBlank()) {
                IncognitoSearchBody(onVoice = ::startVoice)
            } else {
                SuggestionList(
                    query = typed,
                    history = if (PrivacyPrefs.incognito) emptyList() else history,
                    suggestions = suggestions,
                    onPick = { submit(it) },
                    onFill = { fill(it) },
                    onAskRemove = { removing = it }
                )
            }
        } else {
            ChipRow(SEARCH_FILTERS.map { it.label }, ui.filter, ui::select)
            PagedBody(ui.feed, onRetry = {
                ui.feed.load(account, "${ui.filter}|${ui.submitted.orEmpty()}", force = true)
            }) {
                LoadMoreEffect(ui.feed.listState, ui.feed.items.size) { ui.feed.loadMore(account) }
                YtPullRefresh(ui.feed.loading, onRefresh = {
                    ui.feed.load(account, "${ui.filter}|${ui.submitted.orEmpty()}", force = true, keep = true)
                }) {
                    LazyColumn(Modifier.fillMaxSize(), state = ui.feed.listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                        if (SEARCH_FILTERS[ui.filter].grid) {
                            shortRows(ui.feed.items.filterIsInstance<SearchResult.Video>().map { it.video }, account, onSaveToPlaylist)
                        } else {
                            val rows = groupShorts(ui.feed.items)
                            items(rows, key = { it.key }) { row ->
                                when (row) {
                                    is ResultRow.Shorts -> Row(
                                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        row.videos.forEach { ShortCard(it, account, onSaveToPlaylist, Modifier.weight(1f)) }
                                    }
                                    is ResultRow.Single -> when (val r = row.result) {
                                        is SearchResult.Video -> VideoCard(r.video, account, onSaveToPlaylist)
                                        is SearchResult.Channel -> ChannelCard(r, account)
                                        is SearchResult.Playlist -> PlaylistCard(r, account)
                                    }
                                }
                            }
                        }
                        if (ui.feed.loadingMore) item { LoadingFooter() }
                    }
                }
            }
        }
    }
    }

    removing?.let { text ->
        ConfirmDialog(
            title = text,
            message = tr(TextKey.DeleteFromSearchLog),
            confirmLabel = tr(TextKey.Erase),
            onCancel = { removing = null },
            onConfirm = {
                removing = null
                SearchHistory.remove(context, text, owner)
                localHistory = SearchHistory.load(context, owner)
                if (account != null) {
                    scope.launch {
                        val fresh = try {
                            SearchHistory.removeFromAccount(account, text)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        if (fresh != null) {
                            accountHistory = accountHistory.filter { !it.equals(text, ignoreCase = true) }
                            SearchHistory.unhide(context, text, owner)
                            hiddenHistory = SearchHistory.hidden(context, owner)
                        } else {
                            Toast.makeText(context, tr(TextKey.UnknownError), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, message: String, confirmLabel: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = NanColors.Popup,
        shape = RoundedCornerShape(4.dp),
        title = { Text(title, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = { Text(message, fontSize = 18.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, fontSize = 16.sp, fontWeight = FontWeight.Medium) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr(TextKey.Cancel), fontSize = 16.sp, fontWeight = FontWeight.Medium) } }
    )
}

@Composable
private fun RoundIconButton(
    icon: ImageVector,
    description: String,
    background: Color?,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(iconSize))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionList(
    query: String,
    history: List<String>,
    suggestions: List<String>,
    onPick: (String) -> Unit,
    onFill: (String) -> Unit,
    onAskRemove: (String) -> Unit
) {
    val q = query.trim()
    val rows = if (q.isEmpty()) history.map { it to true } else suggestions.map { it to false }
    LazyColumn(Modifier.fillMaxSize().imePadding()) {
        items(rows.take(SearchSuggest.MAX), key = { (text, isHistory) -> "$isHistory:$text" }) { (text, isHistory) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .combinedClickable(onClick = { onPick(text) }, onLongClick = if (isHistory) ({ onAskRemove(text) }) else null)
                    .padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (isHistory) IconHistory else Lucide.Search, null, Modifier.size(22.dp), tint = NanColors.TextSoft)
                Spacer(Modifier.width(16.dp))
                val styled = buildAnnotatedString {
                    if (q.isNotEmpty() && text.startsWith(q, ignoreCase = true)) {
                        append(text.substring(0, q.length))
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(q.length)) }
                    } else {
                        append(text)
                    }
                }
                Text(styled, Modifier.weight(1f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size(52.dp).clickable { onFill(text) }, contentAlignment = Alignment.Center) {
                    Icon(IconFillQuery, tr(TextKey.CopyIntoTheSearchBox), Modifier.size(22.dp), tint = NanColors.TextSoft)
                }
            }
        }
    }
}

private sealed interface ResultRow {
    val key: String

    class Single(val result: SearchResult) : ResultRow {
        override val key get() = result.key
    }

    class Shorts(val videos: List<VideoItem>) : ResultRow {
        override val key get() = "s:" + videos.first().id
    }
}

private fun groupShorts(items: List<SearchResult>): List<ResultRow> {
    val out = ArrayList<ResultRow>()
    val run = ArrayList<VideoItem>()
    fun flush() {
        run.shortPairs().forEach { out.add(ResultRow.Shorts(it)) }
        val odd = run.takeIf { it.size % 2 == 1 }?.last()
        run.clear()
        odd?.let { run.add(it) }
    }
    for (r in items) {
        if (r is SearchResult.Video && r.video.isShort) {
            run.add(r.video)
        } else {
            flush()
            out.add(ResultRow.Single(r))
        }
    }
    flush()
    return out
}

private fun normName(s: String?) = s.orEmpty().trim().removePrefix("@").lowercase()

internal fun isOwnChannel(account: Account?, ch: SearchResult.Channel): Boolean {
    if (account == null) return false
    val h1 = normName(account.handle)
    val h2 = normName(ch.handle)
    if (h1.isNotEmpty() && h2.isNotEmpty()) return h1 == h2
    val n1 = normName(account.name)
    return n1.isNotEmpty() && (n1 == normName(ch.title) || (h1.isNotEmpty() && h1 == normName(ch.title)))
}

@Composable
private fun ChannelCard(ch: SearchResult.Channel, account: Account?) {
    var showNotify by remember { mutableStateOf(false) }
    val subEffect = rememberTapEffect()
    val subscriber = rememberSubscriber(account, subEffect)
    val subscribed = ChannelSubscriptions.isSubscribed(account, ch)
    val notifyOn = ChannelNotify.isOn(account, ch.id, ch.title)
    val tick = rememberTick(ch.id, Tick.NONE, ch.id)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(NanColors.Surface)
            .clickable { ChannelViewer.open(ch.id) }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(ch.title, 68.dp, directUrl = ch.avatar, channelId = ch.id)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (tick != Tick.NONE) VerifiedBadge(tick, 15.dp, Modifier.padding(start = 6.dp), background = NanColors.Text, tint = NanColors.Background)
                }
                ch.handle?.let { Text(it, fontSize = 14.sp, color = NanColors.TextSecondary, maxLines = 1) }
                ch.info?.let { Text(it, fontSize = 14.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ch.subscribed != null && !isOwnChannel(account, ch)) {
                CardButton(
                    Modifier.weight(1f).tapEffect(subEffect),
                    if (subscribed) tr(TextKey.Registered) else tr(TextKey.Register),
                    filled = if (subscribed) NanColors.Text.copy(alpha = 51f / 255f) else NanColors.Solid,
                    textColor = if (subscribed) NanColors.Text else NanColors.OnSolid,
                    enabled = !subscriber.busy,
                    leading = if (subscribed) (if (notifyOn) BellRingIcon else BellOffIcon) else null,
                    trailing = if (subscribed) Lucide.ChevronDown else null
                ) { if (subscribed) showNotify = true else subscriber.set(ch, true) }
            }
            CardButton(Modifier.weight(1f), tr(TextKey.WatchChannel), outlined = true) { ChannelViewer.open(ch.id) }
        }
    }

    if (showNotify) {
        NotificationSheet(
            ch = ch,
            account = account,
            onDismiss = { showNotify = false },
            onUnsubscribe = { showNotify = false; subscriber.set(ch, false) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationSheet(ch: SearchResult.Channel, account: Account?, onDismiss: () -> Unit, onUnsubscribe: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val on = ChannelNotify.isOn(account, ch.id, ch.title)

    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NanColors.Popup,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(tr(TextKey.Notification), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                tr(TextKey.GetNotifiedWhenThisChannelUploadsNew),
                fontSize = 15.sp,
                color = NanColors.TextSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp)
            )
            SheetOptionRow(BellRingIcon, tr(TextKey.ReceiveNotifications), selected = on, enabled = true) {
                ChannelNotify.set(account, ch.id, ch.title, true)
                onDismiss()
            }
            SheetOptionRow(BellOffIcon, tr(TextKey.NotReceivingNotifications), selected = !on, enabled = true) {
                ChannelNotify.set(account, ch.id, ch.title, false)
                onDismiss()
            }
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(NanColors.Divider))
            SheetOptionRow(UserXIcon, tr(TextKey.Unsubscribe), selected = false, enabled = true, onClick = onUnsubscribe)
        }
    }
}

@Composable
private fun SheetOptionRow(icon: ImageVector, label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(26.dp))
        Spacer(Modifier.width(20.dp))
        Text(label, fontSize = 18.sp, modifier = Modifier.weight(1f))
        if (selected) Icon(Lucide.Check, tr(TextKey.Selecting2), Modifier.size(26.dp))
    }
}

@Composable
private fun CardButton(
    modifier: Modifier,
    label: String,
    filled: Color? = null,
    textColor: Color = NanColors.Text,
    outlined: Boolean = false,
    enabled: Boolean = true,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
    onClick: () -> Unit
) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier
            .height(40.dp)
            .clip(pill)
            .then(if (filled != null) Modifier.background(filled) else Modifier)
            .then(if (outlined) Modifier.border(1.dp, NanColors.Text.copy(alpha = 102f / 255f), pill) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading?.let { Icon(it, null, Modifier.size(20.dp), tint = textColor); Spacer(Modifier.width(6.dp)) }
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = textColor)
        trailing?.let { Spacer(Modifier.width(4.dp)); Icon(it, null, Modifier.size(18.dp), tint = textColor) }
    }
}

@Composable
internal fun PlaylistCard(pl: SearchResult.Playlist, account: Account?) {
    val context = LocalContext.current
    var open by remember(pl.id) { mutableStateOf(true) }
    var videos by remember(pl.id) { mutableStateOf<List<VideoItem>>(emptyList()) }
    val album = pl.kind?.let { it.equals("Đĩa nhạc", true) || it.equals("Album", true) || it.equals("Đĩa đơn", true) } == true
    LaunchedEffect(pl.id, account?.id) {
        videos = VideoRepository.playlistPreview(account, pl.id).map { if (album) it.copy(music = true) else it }
    }
    val total = pl.count?.let { COUNT_DIGITS.find(it)?.value } ?: videos.size.takeIf { it > 0 }?.toString()
    val play: () -> Unit = { PlaylistViewer.open = OpenList.of(pl.id, pl.title, pl.channel) }

    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp)) {
        PlaylistThumbnail(
            pl.thumbnail,
            pl.count ?: total?.let { "$it video" } ?: tr(TextKey.List),
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().clickable(onClick = play)
        )
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth()) {
            val head = videos.firstOrNull()
            if (head != null) ChannelAvatar(head, 36.dp)
            else ChannelAvatar(pl.channel, 36.dp, fallbackLetter = pl.title, lastResortUrl = fullUrl(pl.thumbnail))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(pl.title, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable(onClick = play))
                Text(
                    listOfNotNull(pl.channel, tr(TextKey.Playlist2)).joinToString(" · "),
                    fontSize = 13.sp,
                    color = NanColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (videos.isNotEmpty()) {
            Column(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NanColors.Popup)
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr(TextKey.Text0VideosInPlaylist, total ?: videos.size), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, if (open) tr(TextKey.Collapse) else tr(TextKey.Extend), Modifier.size(24.dp))
                }
                if (open) {
                    LazyRow(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(videos, key = { it.id }) { PlaylistVideoTile(it, videos) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistVideoTile(video: VideoItem, queue: List<VideoItem>) {
    val context = LocalContext.current
    val v = MusicDetector.applyCached(video)
    Column(Modifier.width(168.dp).clickable { openVideo(context, v, queue) }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(NanColors.Surface)
        ) {
            AsyncImage(model = v.coverThumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (v.isShort) ShortsBadge() else DurationBadge(v.duration, v.isMusic, v.live)
        }
        Text(
            v.title,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        listOfNotNull(v.channel, v.views).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
            Text(it, fontSize = 11.sp, color = NanColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
