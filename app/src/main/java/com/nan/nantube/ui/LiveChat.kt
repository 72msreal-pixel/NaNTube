package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.data.LanguagePrefs
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.nan.nantube.R
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChatBatch
import com.nan.nantube.data.ChatEmoji
import com.nan.nantube.data.ChatFilter
import com.nan.nantube.data.ChatMessage
import com.nan.nantube.data.ChatPanelEvent
import com.nan.nantube.data.ChatPoll
import com.nan.nantube.data.LiveChatPrefs
import com.nan.nantube.data.ChatPollChoice
import com.nan.nantube.data.DebugLog
import com.nan.nantube.data.PollVotes
import com.nan.nantube.data.ChatRole
import com.nan.nantube.data.ChatRun
import com.nan.nantube.data.ChatSendException
import com.nan.nantube.data.isMemberOnlyRestriction
import com.nan.nantube.data.isSubscriberOnlyRestriction
import com.nan.nantube.data.LiveChatRepo
import com.nan.nantube.data.LoginKind
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.VideoItem
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_MESSAGES = 400
private const val LIVE_TICK_MS = 5_000L
private const val POLL_COLLAPSE_MS = 1_500L
private const val POLL_SLIDE_MS = 450
private const val BAR_SLIDE_MS = 380
private const val BAR_FADE_MS = 200
private val BarEnter = fadeIn(tween(BAR_SLIDE_MS, POLL_SLIDE_MS)) +
    expandVertically(tween(BAR_SLIDE_MS, POLL_SLIDE_MS)) +
    slideInVertically(tween(BAR_SLIDE_MS, POLL_SLIDE_MS)) { it }
private val BarExit = fadeOut(tween(BAR_FADE_MS)) + shrinkVertically(tween(BAR_FADE_MS))
private val MemberGreen = Color(0xFF2BA640)
private val ModeratorBlue = Color(0xFF5E84F1)

private val FALLBACK_EMOJI = listOf(
    "😀", "😂", "😍", "🥰", "😎", "🤔", "😭", "😡", "👍", "👏", "🙏", "🔥", "❤️", "💯", "🎉", "😮", "😴", "🤣", "👀", "💀", "✨"
)

@Composable
internal fun LiveChatCard(account: Account?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NanColors.Popup)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 14.dp)
    ) {
        Text(tr(TextKey.LiveChat), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatAvatar(account, 24)
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(NanColors.Surface)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(chatHint(account), fontSize = 12.sp, lineHeight = 15.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun LiveChatContent(video: VideoItem, account: Account?, channelId: String? = video.channelId, subscribed: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountId = account?.id
    LaunchedEffect(accountId) { LiveChatPrefs.bind(account) }
    val messages = remember(video.id, accountId) { mutableStateListOf<ChatMessage>() }
    var pinned by remember(video.id, accountId) { mutableStateOf<ChatMessage?>(null) }
    var groups by remember(video.id, accountId) { mutableStateOf<List<Pair<String, List<ChatEmoji>>>>(emptyList()) }
    var restricted by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    var poll by remember(video.id, accountId) { mutableStateOf<ChatPoll?>(null) }
    var filters by remember(video.id, accountId) { mutableStateOf<List<ChatFilter>>(emptyList()) }
    var filterIndex by remember(video.id, accountId) { mutableIntStateOf(0) }
    var showFilter by remember { mutableStateOf(false) }
    val pollId = poll?.id
    var pollDismissedId by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    var pollCollapsedId by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    var pollMiniId by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    val closedPolls = remember(video.id, accountId) { mutableSetOf<String>() }
    val pollDismissed = pollId != null && pollDismissedId == pollId
    val pollCollapsed = pollId != null && pollCollapsedId == pollId
    val pollMini = pollId != null && pollMiniId == pollId
    val pollVoted = poll?.voted == true
    var pollMenu by remember(video.id) { mutableStateOf(false) }
    var showBoard by remember(video.id, accountId) { mutableStateOf(false) }
    var board by remember(video.id, accountId) { mutableStateOf<LiveChatRepo.Leaderboard?>(null) }
    var boardFailed by remember(video.id, accountId) { mutableStateOf(false) }
    var trustPanel by remember(video.id, accountId) { mutableStateOf(false) }
    var xp by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    var status by remember(video.id, accountId) { mutableStateOf<String?>(tr(TextKey.LoadingChat)) }
    var reloadKey by remember(video.id) { mutableIntStateOf(0) }
    var serverLocked by remember(video.id, accountId) { mutableStateOf(false) }
    var subscriberMode by remember(video.id, accountId) { mutableStateOf(false) }

    var messageMenu by remember(video.id, accountId) { mutableStateOf<ChatMessage?>(null) }
    var confirmBlock by remember(video.id, accountId) { mutableStateOf<ChatMessage?>(null) }
    var blockedNotice by remember(video.id, accountId) { mutableStateOf<ChatMessage?>(null) }
    val accountKey = accountId ?: ""
    fun isBlocked(m: ChatMessage) = blockKey(accountKey, m) in blockedChatters || "$accountKey|${m.author}" in blockedChatters
    val pollOwner = poll?.let { p -> p.asMessage(messages.lastOrNull { it.author == p.handle }?.channelId) }
    val pollHidden = pollDismissed || !LiveChatPrefs.showPoll
    val showXp = LiveChatPrefs.showXp && (xp != null || !board?.rows.isNullOrEmpty())
    LaunchedEffect(blockedNotice) {
        if (blockedNotice != null) {
            delay(5_000)
            blockedNotice = null
        }
    }

    var sendParams by remember(video.id, accountId) { mutableStateOf<String?>(null) }
    var sending by remember(video.id, accountId) { mutableStateOf(false) }
    var voting by remember(video.id, accountId) { mutableStateOf(false) }
    LaunchedEffect(pollId, pollVoted, voting) {
        if (pollVoted && !voting) {
            delay(POLL_COLLAPSE_MS)
            pollCollapsedId = pollId
        }
    }
    val seen = remember(video.id, accountId) { HashSet<String>() }
    val echoIds = remember(video.id, accountId) { HashSet<String>() }
    fun apply(batch: ChatBatch, showMessages: Boolean = true, closesPoll: Boolean = true) {
        if (batch.removedIds.isNotEmpty()) messages.removeAll { it.id in batch.removedIds }
        if (showMessages) for (m in batch.messages) if (seen.add(m.id)) {
            messages.removeAll { it.id in echoIds && it.author == m.author && it.text == m.text }
            messages.add(m)
        }
        while (messages.size > MAX_MESSAGES) messages.removeAt(0)
        if (batch.unpinned) pinned = null
        batch.pinned?.let { pinned = it }
        batch.xp?.let { xp = it }
        for (e in batch.panelEvents) when (e) {
            is ChatPanelEvent.ShowPoll -> if (e.poll.id !in closedPolls) {
                val next = e.poll.after(poll)
                val saved = account?.let { PollVotes.get(it, next.id) }
                poll = next.restoring(saved)
                if (saved != null && !next.voted) pollCollapsedId = next.id
                DebugLog.poll("event ShowPoll", "incoming ${e.poll.summary()}\nnow ${poll?.summary()} saved=$saved")
            }
            is ChatPanelEvent.ClosePanel -> {
                DebugLog.poll("event ClosePanel", "target=${e.panelId} current=${poll?.summary()}")
                if (closesPoll) poll?.let { p ->
                    if (e.panelId == null || p.panelId == null || p.panelId == e.panelId) {
                        closedPolls += p.id
                        poll = null
                    }
                }
            }
            is ChatPanelEvent.Restricted -> {
                val subOk = account != null && subscribed && (!trustPanel || ChannelSubscriptions.justSubscribed(account, channelId))
                val unlocked = subOk && !serverLocked && !isMemberOnlyRestriction(e.text)
                restricted = if (unlocked) null else e.text
                subscriberMode = unlocked && isSubscriberOnlyRestriction(e.text)
            }
            is ChatPanelEvent.Input -> {
                restricted = null
                subscriberMode = e.subscriberOnly
                if (e.sendParams != null) sendParams = e.sendParams
            }
        }
        if (messages.isNotEmpty()) status = null
    }

    val needsWeb = remember(accountId, AccountStore.accounts.size, reloadKey) {
        account != null && account.kind == LoginKind.CODE && LiveChatRepo.webTwin(account) == null
    }
    LaunchedEffect(video.id, accountId, subscribed, reloadKey, needsWeb, filterIndex) {
        while (true) {
            try {
                val start = LiveChatRepo.startOrPreloaded(video.id, account)
                trustPanel = start.authed && !start.anonymousPanel
                groups = start.emojiGroups
                filters = start.filters
                val picked = start.filters.getOrNull(filterIndex)?.takeIf { !it.selected }
                apply(start.batch, showMessages = picked == null)
                var authed = start.authed
                if (messages.isEmpty() && picked == null) status = tr(TextKey.ThereAreNoMessagesYet)
                var next = picked?.continuation ?: start.batch.continuation
                var immediate = picked != null
                var failures = 0
                while (next != null) {
                    if (!immediate) delay(LIVE_TICK_MS)
                    immediate = false
                    try {
                        val batch = try {
                            LiveChatRepo.poll(next, account, authed, start.pointsKey)
                        } catch (e: com.nan.nantube.data.AuthRejected) {
                            authed = false
                            trustPanel = false
                            LiveChatRepo.poll(next, null, false)
                        }
                        apply(batch)
                        if (messages.isEmpty()) status = tr(TextKey.ThereAreNoMessagesYet)
                        next = batch.continuation
                        failures = 0
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        if (++failures >= 4) break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (messages.isEmpty()) status = e.message ?: tr(TextKey.UnableToLoadChat)
            }
            delay(LIVE_TICK_MS)
        }
    }
    LaunchedEffect(video.id, accountId, LiveChatPrefs.showXp) {
        if (account == null || !LiveChatPrefs.showXp) return@LaunchedEffect
        while (true) {
            delay(LIVE_TICK_MS)
            LiveChatRepo.fetchXp(video.id, account)?.second?.let { xp = it }
        }
    }

    LaunchedEffect(video.id, accountId, LiveChatPrefs.showXp) {
        if (account == null || !LiveChatPrefs.showXp) return@LaunchedEffect
        while (true) {
            val r = LiveChatRepo.leaderboard(video.id, account)
            if (r == null) { if (board == null) boardFailed = true }
            else if (r.rows.isNotEmpty() || board?.rows.isNullOrEmpty()) { board = r; boardFailed = false }
            delay(LIVE_TICK_MS)
        }
    }

    val listState = rememberLazyListState()
    val atBottom by remember { derivedStateOf { val info = listState.layoutInfo; (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 2 } }
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to atBottom }.collect { (scrolling, bottom) ->
            if (scrolling) follow = bottom else if (bottom) follow = true
        }
    }
    LaunchedEffect(messages.size) {
        if (follow && messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    var text by remember { mutableStateOf("") }
    val inputScroll = rememberScrollState()
    LaunchedEffect(text) { inputScroll.scrollTo(inputScroll.maxValue) }
    var field by remember { mutableStateOf(anchored("")) }
    var focused by remember { mutableStateOf(false) }
    var emojiOpen by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    var contentBottom by remember { mutableIntStateOf(0) }
    val overlapPx = if (imeBottom > 0 && contentBottom > 0) (contentBottom - (view.rootView.height - imeBottom)).coerceAtLeast(0) else 0
    val overlapDp = with(density) { overlapPx.toDp() }
    var imeWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(imeBottom > 0) {
        val open = imeBottom > 0
        if (open) emojiOpen = false
        else if (imeWasOpen && !emojiOpen) focusManager.clearFocus()
        imeWasOpen = open
    }
    LaunchedEffect(overlapPx > 0) {
        if (follow && messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun unblock(m: ChatMessage) {
        val me = account
        val key = blockKey(accountKey, m)
        scope.launch {
            try {
                val result = blockResults[key]
                if (me != null && result != null) LiveChatRepo.unblock(me, m.menuParams, result)
                blockedChatters.remove(key)
                blockResults.remove(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: tr(TextKey.YoutubeCannotBeUnblocked))
            }
        }
    }
    val emojiByShortcut = remember(groups) { groups.flatMap { it.second }.associateBy { it.shortcut } }
    LaunchedEffect(restricted != null) {
        if (restricted != null) {
            emojiOpen = false
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    fun trySend() {
        val message = text.trim()
        if (message.isEmpty() || sending) return
        val me = account
        val localParams = channelId?.let { LiveChatRepo.localSendParams(it, video.id) }
        when {
            me == null -> toast(tr(TextKey.SignInToChat))
            sendParams == null && localParams == null -> toast(tr(TextKey.IDonTKnowTheChannelFor))
            else -> {
                sending = true
                scope.launch {
                    try {
                        val sent = LiveChatRepo.send(me, sendParams, localParams, message, emojiByShortcut)
                        apply(sent)
                        if (sent.messages.isEmpty()) {
                            val echo = ChatMessage(
                                id = "local-" + InnerTube.randomId(12), author = me.name, photo = me.photo,
                                runs = splitInput(message, emojiByShortcut).runs, role = ChatRole.NORMAL, verified = false, badgeUrl = null
                            )
                            echoIds += echo.id
                            messages.add(echo)
                        }
                        text = ""
                        follow = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ChatSendException) {
                        if (e.restricted) { serverLocked = true; restricted = e.message }
                        toast(e.message ?: tr(TextKey.UnableToSendMessage))
                    } catch (e: Exception) {
                        toast(e.message ?: tr(TextKey.UnableToSendMessage))
                    } finally {
                        sending = false
                    }
                }
            }
        }
    }
    fun vote(choice: ChatPollChoice) {
        val me = account
        val current = poll ?: return
        val params = choice.voteParams
        when {
            voting || current.voted -> Unit
            me == null -> toast(tr(TextKey.LoginToVote))
            params == null -> toast(tr(TextKey.CanTVoteNeedToLogIn))
            else -> {
                voting = true
                DebugLog.poll("vote tap", "choice=${choice.text} route=${LiveChatRepo.voteRoute} ${current.summary()}")
                poll = current.choosing(params)
                scope.launch {
                    try {
                        apply(LiveChatRepo.vote(me, params, LiveChatRepo.voteRoute), closesPoll = false)
                        PollVotes.save(me, current.id, current.choices.indexOfFirst { it.voteParams == params })
                        DebugLog.poll("vote ok", poll?.summary())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        DebugLog.poll("vote failed", e.toString())
                        if (poll?.id == current.id) poll = current
                        toast(e.message ?: tr(TextKey.CannotVote))
                    } finally {
                        voting = false
                    }
                }
            }
        }
    }
    fun toggleEmoji() {
        if (emojiOpen) {
            emojiOpen = false
            focus.requestFocus()
            keyboard?.show()
        } else {
            emojiOpen = true
            focus.requestFocus()
            keyboard?.hide()
        }
    }

    fun selectFilter(index: Int) {
        showFilter = false
        if (index == filterIndex) return
        if (filters.size <= index) {
            toast(tr(TextKey.ThisChatFrameHasNoFilter))
            return
        }
        messages.clear()
        seen.clear()
        echoIds.clear()
        status = tr(TextKey.LoadingChat)
        follow = true
        filterIndex = index
    }

    val viewers = remember(video.views) { video.views?.let { Regex("^[\\d.,]+(?:\\s(?:N|K|Tr|M))?").find(it)?.value } }

    CompositionLocalProvider(
        LocalTopRanks provides (if (LiveChatPrefs.showXp) board?.rows.orEmpty().filter { it.rank in 1..3 } else emptyList()),
        LocalOpenBoard provides { if (LiveChatPrefs.showXp) showBoard = true }
    ) {
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { c ->
            contentBottom = (c.positionInWindow().y + c.size.height).toInt()
        }
    ) {
    Column(
        Modifier.fillMaxSize().then(
            if (imeBottom > 0) Modifier.padding(bottom = overlapDp) else Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        )
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(TextKey.LiveChat), fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(FILTER_OPTIONS[filterIndex].first, fontSize = 12.sp, color = NanColors.TextSecondary)
                    if (viewers != null) {
                        Spacer(Modifier.width(14.dp))
                        Icon(ChatUserIcon, null, Modifier.size(15.dp), tint = NanColors.TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Text(viewers, fontSize = 12.sp, color = NanColors.TextSecondary)
                    }
                }
            }
            if (account != null && showXp) ChatXpPill(xp ?: "0 XP") { showBoard = true }
            Box(Modifier.size(38.dp).clip(CircleShape).clickable { showFilter = true }, contentAlignment = Alignment.Center) {
                Icon(ChatSlidersIcon, tr(TextKey.ChatSettings), Modifier.size(21.dp), tint = NanColors.Text)
            }
            Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(IconClose, tr(TextKey.Close), Modifier.size(23.dp), tint = NanColors.Text)
            }
        }
        HorizontalDivider(color = NanColors.Divider)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Text(
                    status ?: "", color = NanColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 4.dp)) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { _, m ->
                        ChatRow(m, hidden = isBlocked(m), onLongPress = if (m.id in echoIds) null else ({ messageMenu = m }))
                    }
                }
            }
            val activePoll = poll
            PollSlide(
                visible = activePoll != null && !pollHidden && !pollCollapsed && imeBottom == 0 && !emojiOpen,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().clipToBounds()
            ) {
                poll?.let { shown ->
                    ChatPollCard(
                        shown, onChoose = ::vote, onMore = { pollMenu = true },
                        modifier = Modifier.swipeDownDismiss(shown.id) { pollDismissedId = shown.id }
                    )
                }
            }
            if (!follow && messages.isNotEmpty()) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(38.dp).clip(CircleShape).background(NanColors.Solid)
                        .clickable {
                            follow = true
                            scope.launch { if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex) }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(ChatArrowDownIcon, tr(TextKey.LastDown), Modifier.size(22.dp), tint = NanColors.OnSolidSoft) }
            }
        }
        val pinnedMsg = pinned?.takeIf { LiveChatPrefs.showPinned && !isBlocked(it) && (poll == null || pollHidden || pollCollapsed) }
        var pinnedMenu by remember(video.id) { mutableStateOf(false) }
        var pinnedDismissed by remember(video.id, pinnedMsg?.id) { mutableStateOf(false) }
        var pinnedExpanded by remember(video.id, pinnedMsg?.id) { mutableStateOf(false) }
        AnimatedVisibility(
            visible = pinnedMsg != null && !pinnedDismissed,
            modifier = Modifier.clipToBounds(),
            enter = BarEnter,
            exit = BarExit
        ) {
            if (pinnedMsg == null) return@AnimatedVisibility
            Box(Modifier.fillMaxWidth().clipToBounds()) {
            Row(
                Modifier.swipeDownDismiss(pinnedMsg.id) { pinnedDismissed = true }
                    .fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(if (pinnedExpanded) 18.dp else 24.dp)).background(NanColors.Surface)
                    .clickable { pinnedExpanded = !pinnedExpanded }
                    .animateContentSize()
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = if (pinnedExpanded) Alignment.Top else Alignment.CenterVertically
            ) {
                PersonAvatar(pinnedMsg.photo, pinnedMsg.author, 24)
                Spacer(Modifier.width(8.dp))
                ChatText(pinnedMsg, Modifier.weight(1f), maxLines = if (pinnedExpanded) Int.MAX_VALUE else 1)
                Box(Modifier.size(32.dp).clip(CircleShape).clickable { pinnedMenu = true }, contentAlignment = Alignment.Center) {
                    Icon(ChatMoreHorizontalIcon, tr(TextKey.PinMessageOption), Modifier.size(24.dp), tint = NanColors.Text)
                }
            }
            }
        }
        AnimatedVisibility(
            visible = poll != null && !pollHidden && pollCollapsed && (pinnedMsg == null || pinnedDismissed),
            modifier = Modifier.clipToBounds(),
            enter = BarEnter,
            exit = BarExit
        ) {
            val slotPoll = poll ?: return@AnimatedVisibility
            Box(Modifier.fillMaxWidth().clipToBounds()) {
                if (pollMini) {
                    ChatPollCard(
                        slotPoll, onChoose = {}, onMore = { pollMenu = true }, compact = true,
                        modifier = Modifier.swipeDownDismiss(slotPoll.id) { pollMiniId = null }.clickable { pollMiniId = null }
                    )
                } else {
                    Row(
                        Modifier.swipeDownDismiss(slotPoll.id) { pollDismissedId = slotPoll.id }
                            .fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(24.dp)).background(NanColors.Surface)
                            .clickable { pollMiniId = slotPoll.id }
                            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PersonAvatar(slotPoll.avatar, slotPoll.meta ?: "?", 24)
                        Spacer(Modifier.width(8.dp))
                        val votes = slotPoll.meta?.substringAfterLast(" • ", "")?.takeIf { it.isNotBlank() }
                        Text(
                            listOfNotNull(tr(TextKey.Poll), votes).joinToString(" • ") + " • ",
                            fontSize = 13.5.sp, color = NanColors.TextSecondary, maxLines = 1, softWrap = false
                        )
                        ChatBody(slotPoll.question, slotPoll.emojis, Modifier.weight(1f), fontSize = 13.5.sp, lineHeight = 17.sp, maxLines = 1)
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { pollMenu = true }, contentAlignment = Alignment.Center) {
                            Icon(ChatMoreHorizontalIcon, tr(TextKey.PollOptions), Modifier.size(24.dp), tint = NanColors.Text)
                        }
                    }
                }
            }
        }
        if (showFilter) ChatOptionSheet(tr(TextKey.ChatFilter), FILTER_OPTIONS, filterIndex, ::selectFilter) { showFilter = false }
        if (pollMenu) pollOwner?.let { owner ->
            val blocked = isBlocked(owner)
            PinnedMenuSheet(
                owner, closePinLabel = tr(TextKey.RemovePolls), hidden = blocked, preview = false,
                onBlock = { pollMenu = false; if (blocked) unblock(owner) else confirmBlock = owner },
                onClosePin = { pollMenu = false; pollDismissedId = owner.id },
                onDismiss = { pollMenu = false }
            )
        }
        messageMenu?.let { target ->
            val blocked = isBlocked(target)
            PinnedMenuSheet(
                target, closePinLabel = null, hidden = blocked,
                onBlock = { messageMenu = null; if (blocked) unblock(target) else confirmBlock = target },
                onClosePin = {},
                onDismiss = { messageMenu = null }
            )
        }
        if (pinnedMenu && pinnedMsg != null) {
            PinnedMenuSheet(
                pinnedMsg, closePinLabel = tr(TextKey.CloseThePinnedMessage),
                onBlock = { pinnedMenu = false; confirmBlock = pinnedMsg },
                onClosePin = { pinnedMenu = false; pinnedDismissed = true },
                onDismiss = { pinnedMenu = false }
            )
        }
        confirmBlock?.let { target ->
            ConfirmDialog(
                title = tr(TextKey.BlockThisPerson),
                message = tr(TextKey.TheyWonTBeAbleToMessage),
                confirm = tr(TextKey.Block),
                onCancel = { confirmBlock = null },
                onConfirm = {
                    confirmBlock = null
                    val me = account
                    val params = target.menuParams
                    val pollTarget = target.id == poll?.id
                    if (me == null) {
                        toast(tr(TextKey.SignInToBlock))
                    } else scope.launch {
                        var result: LiveChatRepo.BlockResult? = null
                        var failure: String? = null
                        if (pollTarget) Unit else if (params == null) {
                            failure = tr(TextKey.YoutubeDoesNotSendMenusForThis)
                        } else try {
                            result = LiveChatRepo.block(me, params)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failure = e.message ?: tr(TextKey.YoutubeDoesNotAllowBlocking)
                        }
                        val key = blockKey(me.id, target)
                        if (key !in blockedChatters) blockedChatters.add(key)
                        if (result != null) blockResults[key] = result
                        blockedNotice = target
                        if (failure != null) Toast.makeText(context, tr(TextKey.HiddenInTheAppNotBlockedOn, failure), Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
        HorizontalDivider(color = NanColors.Divider)

        val restrictedText = restricted
        if (needsWeb && account != null) {
            WebLoginNotice(account)
        } else if (restrictedText != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ChatInfoIcon, null, Modifier.size(24.dp), tint = NanColors.TextSecondary)
                Spacer(Modifier.width(14.dp))
                Text(
                    restrictedText, fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            val typing = focused || emojiOpen
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (typing) {
                    ChatAvatar(account, 30)
                    Spacer(Modifier.width(10.dp))
                }
                Box(
                    Modifier.weight(1f).height(35.dp).clip(RoundedCornerShape(50)).background(NanColors.Surface)
                        .padding(start = 16.dp, end = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val input = splitInput(text, emojiByShortcut)
                        LaunchedEffect(input.draft, field.text) {
                            if (field.text != INPUT_ANCHOR + input.draft) field = anchored(input.draft)
                        }
                        Row(Modifier.weight(1f).plainClickable { focus.requestFocus() }, verticalAlignment = Alignment.CenterVertically) {
                            if (input.head.isNotEmpty()) {
                                Row(Modifier.weight(1f, fill = false).horizontalScroll(inputScroll), verticalAlignment = Alignment.CenterVertically) {
                                    input.head.forEach { run ->
                                        when (run) {
                                            is ChatRun.Text -> Text(run.text, fontSize = 14.sp, maxLines = 1, softWrap = false)
                                            is ChatRun.Emoji -> AsyncImage(run.emoji.url, run.emoji.shortcut, Modifier.padding(horizontal = 1.dp).size(20.dp))
                                        }
                                    }
                                }
                            }
                            BasicTextField(
                                value = field,
                                onValueChange = {
                                    field = it
                                    text = typedText(text, input, it.text, emojiByShortcut)
                                },
                                textStyle = TextStyle(color = NanColors.Text, fontSize = 14.sp),
                                cursorBrush = SolidColor(NanColors.Text),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { trySend() }),
                                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused },
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (text.isEmpty()) {
                                            Text(
                                                when {
                                                    !typing -> tr(TextKey.EnterMessage)
                                                    subscriberMode -> tr(TextKey.ChatAsASubscriber)
                                                    else -> tr(TextKey.Chat)
                                                },
                                                fontSize = 14.sp, color = NanColors.TextSecondary, maxLines = 1, softWrap = false
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { toggleEmoji() }, contentAlignment = Alignment.Center) {
                            Icon(ChatSmileIcon, tr(TextKey.Emoticons), Modifier.size(22.dp), tint = NanColors.Text)
                        }
                    }
                }
                if (typing) {
                    Box(Modifier.padding(start = 6.dp).size(42.dp).clip(CircleShape).clickable { trySend() }, contentAlignment = Alignment.Center) {
                        Icon(ChatSendIcon, tr(TextKey.Send), Modifier.size(26.dp), tint = if (text.isBlank() || sending) NanColors.TextSecondary else NanColors.Text)
                    }
                }
            }
            if (emojiOpen) {
                HorizontalDivider(color = NanColors.Divider)
                Column(Modifier.fillMaxWidth().height(290.dp)) {
                    LazyVerticalGrid(GridCells.Fixed(7), Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                        if (groups.isEmpty()) {
                            items(FALLBACK_EMOJI) { e ->
                                Box(Modifier.aspectRatio(1f).clip(CircleShape).clickable { text += e }, contentAlignment = Alignment.Center) {
                                    Text(e, fontSize = 26.sp)
                                }
                            }
                        } else {
                            groups.forEach { (title, list) ->
                                if (title.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                                    Text(title, fontSize = 13.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp))
                                }
                                items(list) { e ->
                                    Box(
                                        Modifier.height(EMOJI_CELL_HEIGHT).clip(CircleShape).clickable { text += e.shortcut + " " },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(e.url, e.shortcut, Modifier.size(EMOJI_ICON_SIZE), contentScale = ContentScale.Fit)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = NanColors.Divider)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).clickable { toggleEmoji() }, contentAlignment = Alignment.Center) {
                            Icon(ChatKeyboardIcon, tr(TextKey.Keyboard), Modifier.size(28.dp), tint = NanColors.Text)
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).clickable { text = deleteLast(text, emojiByShortcut) },
                            contentAlignment = Alignment.Center
                        ) { Icon(ChatBackspaceIcon, tr(TextKey.Delete), Modifier.size(28.dp), tint = NanColors.Text) }
                    }
                }
            }
        }
    }
    if (showBoard && account != null) LeaderboardPanel(account, xp ?: "0 XP", board, boardFailed) { showBoard = false }
    blockedNotice?.let { n ->
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1F1F1))
                .padding(horizontal = 24.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr(TextKey.Text0HasBeenBlocked, n.author), fontSize = 14.sp, color = Color(0xFF0F0F0F), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(
                tr(TextKey.Unblock), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF065FD4),
                modifier = Modifier.clickable {
                    blockedNotice = null
                    unblock(n)
                }
            )
        }
    }
    }
    }
}

private val blockedChatters = mutableStateListOf<String>()

private val blockResults = HashMap<String, LiveChatRepo.BlockResult>()

private fun chatterKey(m: ChatMessage) = m.channelId ?: m.author

private fun blockKey(accountId: String, m: ChatMessage) = "$accountId|${chatterKey(m)}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinnedMenuSheet(m: ChatMessage, closePinLabel: String?, hidden: Boolean = false, preview: Boolean = true, onBlock: () -> Unit, onClosePin: () -> Unit, onDismiss: () -> Unit) {
    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = NanColors.Popup,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            if (preview) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
                    PersonAvatar(m.photo, m.author, 24)
                    Spacer(Modifier.width(10.dp))
                    ChatText(m, Modifier.weight(1f), hidden = hidden, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = NanColors.Divider)
            }
            Text(tr(TextKey.ThePersonWhoComposedTheMessage), fontSize = 15.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
            PinnedMenuRow(ChatBlockIcon, if (hidden) tr(TextKey.Unblock) else tr(TextKey.Block), onBlock)
            if (closePinLabel != null) {
                HorizontalDivider(color = NanColors.Divider, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(8.dp))
                PinnedMenuRow(IconClose, closePinLabel, onClosePin)
            }
        }
    }
}

private val FILTER_OPTIONS get() = listOf(
    tr(TextKey.TopMessages) to tr(TextKey.ShowsMostMessagesExcludingThoseThatMay),
    tr(TextKey.AllMessages) to tr(TextKey.ShowAllMessagesIncludingThoseThatMay)
)

@Composable
private fun Modifier.swipeDownDismiss(key: Any?, onDismiss: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val shift = remember { Animatable(0f) }
    LaunchedEffect(key) { shift.snapTo(0f) }
    val dismissPx = with(density) { 36.dp.toPx() }
    val flyPx = with(density) { 120.dp.toPx() }
    val drag = rememberDraggableState { d -> scope.launch { shift.snapTo((shift.value + d).coerceAtLeast(0f)) } }
    val dismiss by rememberUpdatedState(onDismiss)
    return offset { IntOffset(0, shift.value.roundToInt()) }.draggable(
        state = drag, orientation = Orientation.Vertical,
        onDragStopped = { v ->
            if (shift.value > dismissPx || v > 1800f) {
                shift.animateTo(shift.value + flyPx)
                dismiss()
            } else shift.animateTo(0f)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatOptionSheet(title: String, options: List<Pair<String, String>>, selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    DismissOnPopup(onDismiss)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = NanColors.Popup,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 12.dp))
            options.forEachIndexed { i, (name, sub) ->
                Row(Modifier.fillMaxWidth().clickable { onSelect(i) }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = i == selected, onClick = { onSelect(i) },
                        colors = RadioButtonDefaults.colors(selectedColor = NanColors.Text, unselectedColor = NanColors.Text)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontSize = 16.sp, lineHeight = 22.sp)
                        Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = NanColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedMenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = NanColors.Text)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp)
    }
}

private val EMOJI_CELL_HEIGHT = 44.dp
private val EMOJI_ICON_SIZE = 28.dp

private const val INPUT_ANCHOR = "\u200B"

private fun anchored(draft: String) = TextFieldValue(INPUT_ANCHOR + draft, TextRange(INPUT_ANCHOR.length + draft.length))

private val EMOJI_TOKEN = Regex(":[^:\\s]+: ?")

private class InputSplit(val head: List<ChatRun>, val draft: String, val lastToken: IntRange?) {
    val runs: List<ChatRun> get() = if (draft.isEmpty()) head else head + ChatRun.Text(draft)
}

private fun splitInput(text: String, emojis: Map<String, ChatEmoji>): InputSplit {
    val head = ArrayList<ChatRun>()
    var cursor = 0
    var lastToken: IntRange? = null
    for (match in EMOJI_TOKEN.findAll(text)) {
        val emoji = emojis[match.value.trim()] ?: continue
        if (match.range.first > cursor) head.add(ChatRun.Text(text.substring(cursor, match.range.first)))
        head.add(ChatRun.Emoji(emoji))
        cursor = match.range.last + 1
        lastToken = match.range
    }
    return InputSplit(head, text.substring(cursor), lastToken)
}

private fun deleteLast(text: String, emojis: Map<String, ChatEmoji>): String {
    val input = splitInput(text, emojis)
    val token = input.lastToken
    return if (input.draft.isEmpty() && token != null) text.removeRange(token) else text.dropLast(1)
}

private fun typedText(text: String, input: InputSplit, typed: String, emojis: Map<String, ChatEmoji>): String = when {
    INPUT_ANCHOR in typed -> text.removeSuffix(input.draft) + typed.replace(INPUT_ANCHOR, "")
    input.draft.isEmpty() -> deleteLast(text, emojis)
    else -> text
}

private val PollCardColor @Composable @ReadOnlyComposable get() = NanColors.adaptive(Color(0xFF282828), Color(0xFFF2F2F2))
private val PollChoiceColor @Composable @ReadOnlyComposable get() = NanColors.adaptive(Color(0xFF3E3E3E), Color(0xFFE5E5E5))

@Composable
private fun PollSlide(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(POLL_SLIDE_MS)) { it } + fadeIn(tween(POLL_SLIDE_MS)),
        exit = slideOutVertically(tween(POLL_SLIDE_MS)) { it } + fadeOut(tween(POLL_SLIDE_MS))
    ) { content() }
}

@Composable
private fun ChatPollCard(poll: ChatPoll, onChoose: (ChatPollChoice) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp)).background(PollCardColor)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(poll.avatar, poll.meta ?: "?", 24)
            Spacer(Modifier.width(8.dp))
            Text(poll.meta ?: "", fontSize = ChatMetaSize, lineHeight = ChatMetaLine, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onMore), contentAlignment = Alignment.Center) {
                Icon(ChatPollMoreIcon, tr(TextKey.PollOptions), Modifier.size(24.dp), tint = NanColors.Text)
            }
        }
        ChatBody(
            poll.question, poll.emojis, Modifier.padding(top = if (compact) 12.dp else 8.dp, bottom = if (compact) 10.dp else 12.dp),
            fontSize = if (compact) 14.sp else 13.2.sp,
            lineHeight = if (compact) 17.sp else ChatBodyLine
        )
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
            poll.choices.forEach { c -> PollChoice(c, poll.emojis, poll.voted, compact, onClick = if (compact) null else ({ onChoose(c) })) }
        }
    }
}

@Composable
private fun PollChoice(c: ChatPollChoice, emojis: Map<String, String>, voted: Boolean, compact: Boolean, onClick: (() -> Unit)?) {
    val showResult = voted && c.percent != null && c.ratio >= 0f
    val shape = RoundedCornerShape(50)
    val picked = showResult && c.selected && !compact
    Box(
        Modifier.fillMaxWidth().height(if (compact) 24.dp else 40.dp).clip(shape)
            .background(if (!showResult || picked) PollChoiceColor else Color.Transparent)
            .then(if (showResult && !compact && !c.selected) Modifier.border(BorderStroke(1.5.dp, PollChoiceColor), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        if (showResult) Box(
            Modifier.fillMaxHeight().fillMaxWidth(c.ratio.coerceIn(0.02f, 1f)).background(if (picked) NanColors.Solid else PollChoiceColor)
        )
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatBody(
                c.text, emojis, Modifier.weight(1f), fontSize = if (compact) 12.sp else 14.sp, lineHeight = if (compact) 16.sp else ChatBodyLine,
                fontWeight = FontWeight.Medium, maxLines = 1, color = if (picked) NanColors.OnSolidSoft else if (showResult) NanColors.TextSecondary else Color.Unspecified
            )
            if (showResult) Text(c.percent ?: "", fontSize = if (compact) 12.sp else 13.sp, fontWeight = FontWeight.Medium, color = NanColors.TextSecondary)
            else if (c.selected) Box(Modifier.size(20.dp).clip(CircleShape).background(NanColors.Blue), contentAlignment = Alignment.Center) {
                Icon(Lucide.Check, null, Modifier.size(14.dp), tint = NanColors.OnSolid)
            } else Box(Modifier.size(20.dp).border(BorderStroke(1.5.dp, NanColors.TextSecondary), CircleShape))
        }
    }
}

@Composable
private fun LeaderboardPanel(account: Account, myXp: String, board: LiveChatRepo.Leaderboard?, failed: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var help by remember { mutableStateOf(false) }
    val rows = board?.rows
    val mine = rows?.firstOrNull { it.name.trimStart('@').equals(account.handle?.trimStart('@') ?: account.name, true) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(NanColors.Background).blockTouchThrough()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(TextKey.TopFans), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { help = true }, contentAlignment = Alignment.Center) {
                Icon(ChatHelpIcon, tr(TextKey.Explain), Modifier.size(25.dp), tint = NanColors.Text)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(IconClose, tr(TextKey.Close), Modifier.size(22.dp), tint = NanColors.Text)
            }
        }
        HorizontalDivider(color = NanColors.Divider)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (rows.isNullOrEmpty()) {
                Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        if (failed) tr(TextKey.CannotReadChatFrame) else if (board == null) tr(TextKey.Loading) else tr(TextKey.NoRankingsYet),
                        color = NanColors.TextSecondary, fontSize = 14.sp
                    )
                    board?.raw?.takeIf { it.isNotBlank() }?.let {
                        androidx.compose.foundation.text.selection.SelectionContainer { Text(it, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 12.dp)) }
                    }
                }
            } else LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(rows) { _, e ->
                    LeaderboardRow(e.rank.toString(), e.photo, e.name, e.xp) {
                        Text(e.name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (e.rank <= 3) {
                            Spacer(Modifier.width(5.dp))
                            Box(Modifier.size(((RANK_BASE_DP + RANK_DIGIT_DP * e.rank.toString().length) * BOARD_RANK_WIDTH_SCALE).dp, BOARD_RANK_HEIGHT_DP.dp)) {
                                RankBadge(e.rank, BOARD_RANK_ICON_DP, BOARD_RANK_TEXT_SP, BOARD_RANK_GAP_DP)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(NanColors.adaptive(Color.Black, NanColors.Background))) {
            HorizontalDivider(thickness = 1.dp, color = Color(0xFF4D4D4D))
            Box(Modifier.fillMaxWidth().background(NanColors.Popup)) {
                LeaderboardRow(mine?.rank?.toString() ?: "50+", account.photo, account.name, myXp) {
                    Column {
                        Text(
                            if (mine == null) tr(TextKey.YouCanDoItPleaseContinueTo) else account.name,
                            fontSize = if (mine == null) 11.sp else 14.sp, lineHeight = if (mine == null) 16.sp else 20.sp,
                            maxLines = if (mine == null) 1 else 2, overflow = TextOverflow.Ellipsis,
                            color = if (mine == null) NanColors.TextSecondary else NanColors.Text
                        )
                        if (mine == null) {
                            Box(
                                Modifier.padding(top = 2.dp).height(24.dp).clip(RoundedCornerShape(50)).background(NanColors.Solid)
                                    .clickable { Toast.makeText(context, tr(TextKey.GiftGivingIsNotSupportedInThe), Toast.LENGTH_SHORT).show() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(tr(TextKey.GiveAGift), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = NanColors.OnSolid) }
                        }
                    }
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    androidx.activity.compose.BackHandler(enabled = help) { help = false }
    AnimatedVisibility(
        visible = help,
        enter = slideInHorizontally(tween(260)) { it },
        exit = slideOutHorizontally(tween(220)) { it }
    ) { LeaderboardHelpScreen(onBack = { help = false }, onClose = onClose) }
    }
}

private const val BOARD_RANK_WIDTH_SCALE = 1.44f
private const val BOARD_RANK_HEIGHT_DP = 22
private const val BOARD_RANK_ICON_DP = 12f
private const val BOARD_RANK_TEXT_SP = 13f
private const val BOARD_RANK_GAP_DP = 3f

@Composable
private fun LeaderboardRow(rank: String, photo: String?, name: String, xp: String, center: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(rank, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(46.dp))
        Spacer(Modifier.width(6.dp))
        PersonAvatar(photo, name, 48)
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = center)
        Spacer(Modifier.width(8.dp))
        Text(xp, fontSize = 11.sp, color = NanColors.TextSecondary, maxLines = 1)
    }
}

@Composable
private fun LeaderboardHelpScreen(onBack: () -> Unit, onClose: () -> Unit) {
    val gray = NanColors.TextSecondary
    val blue = NanColors.Blue
    Column(Modifier.fillMaxSize().background(NanColors.adaptive(Color.Black, NanColors.Background)).blockTouchThrough()) {
        Column(Modifier.weight(1f).fillMaxWidth().background(NanColors.Background)) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(IconArrowLeft, tr(TextKey.ComeBack), Modifier.size(25.dp), tint = NanColors.Text)
                }
                Text(
                    tr(TextKey.LiveStreamEventRankings), fontSize = 20.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(IconClose, tr(TextKey.Close), Modifier.size(22.dp), tint = NanColors.Text)
                }
            }
            HorizontalDivider(color = NanColors.Divider)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(tr(TextKey.TopFans), fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                Text(
                    tr(TextKey.StandOutInTheCommunityByEarning),
                    fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-0.02).em, modifier = Modifier.padding(top = 3.dp)
                )
                Text(tr(TextKey.HowToGetXp), fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 5.dp))
                HelpXpRow(R.drawable.ic_xp_chat, tr(TextKey.LiveChat), tr(TextKey.TheNumberOfConversationsIsLimitedPer), gray)
                HelpXpRow(R.drawable.ic_xp_super_chat, "Super Chat", null, gray)
                HelpXpRow(R.drawable.ic_xp_super_sticker, "Super Stickers", null, gray)
                Text(tr(TextKey.ParticipationManagement), fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text(
                    buildAnnotatedString {
                        append(tr(TextKey.YouCanChooseToJoinTheLeaderboard))
                        withLink(LinkAnnotation.Url("https://support.google.com/youtube/answer/16132193?hl=${LanguagePrefs.hl}", TextLinkStyles(SpanStyle(color = blue)))) { append(tr(TextKey.LearnMore)) }
                    },
                    fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-0.02).em, modifier = Modifier.padding(top = 3.dp, bottom = 24.dp)
                )
            }
        }
        Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun HelpXpRow(icon: Int, title: String, sub: String?, subColor: Color) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = NanColors.Text)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em)
            sub?.let { Text(it, fontSize = 12.sp, lineHeight = 20.sp, letterSpacing = (-0.03).em, color = subColor) }
        }
    }
}

@Composable
private fun ChatRow(m: ChatMessage, hidden: Boolean = false, onLongPress: (() -> Unit)? = null) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onLongPress == null) Modifier else Modifier.pointerInput(m.id) {
                    detectTapGestures(onLongPress = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onLongPress()
                    })
                }
            )
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        PersonAvatar(m.photo, m.author, 24)
        Spacer(Modifier.width(8.dp))
        ChatText(m, Modifier.weight(1f), hidden = hidden)
    }
}

@Composable
private fun ChatText(m: ChatMessage, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, hidden: Boolean = false, fontSize: androidx.compose.ui.unit.TextUnit = 13.5.sp) {
    val author = m.author
    val emojiSize = (fontSize.value * 1.4f).sp
    val byOwner = m.role == ChatRole.OWNER
    val verified = rememberVerified(m.id, m.verified, m.channelId)
    val nameColor = when (m.role) {
        ChatRole.MODERATOR -> ModeratorBlue
        ChatRole.MEMBER -> MemberGreen
        else -> NanColors.TextSecondary
    }
    val tagSize = fontSize
    val tagLine = (fontSize.value * 1.07f).sp
    val density = LocalDensity.current
    val baseStyle = LocalTextStyle.current
    val measurer = rememberTextMeasurer()
    val rank = LocalTopRanks.current.rankOf(m)
    val openBoard by rememberUpdatedState(LocalOpenBoard.current)
    val colors = NanColors
    val built = remember(m.id, verified, rank, hidden, colors) {
        val inlines = HashMap<String, InlineTextContent>()
        val nameStyle = TextStyle(fontSize = tagSize, lineHeight = tagLine, fontWeight = FontWeight.Medium)
        val nameWidthPx = measurer.measure(author, baseStyle.merge(nameStyle), maxLines = 1).size.width
        val extraDp = (if (byOwner) 9 else 0) + (if (verified) 16 else 0) + 3
        val width = with(density) { (nameWidthPx + (extraDp + 1).dp.toPx()).toSp() }
        val height = if (byOwner) with(density) { 17.dp.toSp() } else tagLine
        inlines["tag"] = InlineTextContent(Placeholder(width, height, PlaceholderVerticalAlign.Center)) {
            ChatNameTag(author, byOwner, verified, color = nameColor, fontSize = tagSize, lineHeight = tagLine, fontWeight = FontWeight.Medium, overflow = TextOverflow.Visible)
        }
        val line = buildAnnotatedString {
            appendInlineContent("tag", author)
            if (m.role == ChatRole.MODERATOR) {
                append(" ")
                inlines["mod"] = badge { Icon(ChatShieldIcon, null, Modifier.fillMaxSize(), tint = ModeratorBlue) }
                appendInlineContent("mod", "🛡")
            }
            m.badgeUrl?.let { url ->
                append(" ")
                inlines["member"] = badge { AsyncImage(url, null, Modifier.fillMaxSize()) }
                appendInlineContent("member", "★")
            }
            rank?.let { place ->
                append(" ")
                val rankWidth = with(density) { (CHAT_RANK_BASE_DP + RANK_DIGIT_DP * place.toString().length).dp.toSp() }
                inlines["rank"] = InlineTextContent(Placeholder(rankWidth, RANK_HEIGHT_DP.sp, PlaceholderVerticalAlign.TextCenter)) {
                    RankBadge(place, gapDp = 3f, onClick = { openBoard() })
                }
                appendInlineContent("rank", "#$place")
            }
            append("  ")
            if (hidden) {
                withStyle(SpanStyle(color = colors.TextSecondary, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(tr(TextKey.HiddenMessage)) }
            } else {
                m.amount?.let { withStyle(SpanStyle(color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold)) { append("$it  ") } }
                m.runs.forEachIndexed { i, run ->
                    when (run) {
                        is ChatRun.Text -> {
                            var last = 0
                            for (mt in UrlRegex.findAll(run.text)) {
                                append(run.text.substring(last, mt.range.first))
                                val u = mt.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
                                val style = SpanStyle(color = colors.Blue, textDecoration = TextDecoration.Underline)
                                withLink(LinkAnnotation.Url(u, TextLinkStyles(style))) {
                                    append(if (u.length > 38) u.take(37) + "…" else u)
                                }
                                last = mt.range.first + u.length
                            }
                            append(run.text.substring(last))
                        }
                        is ChatRun.Emoji -> {
                            inlines["e$i"] = InlineTextContent(Placeholder(emojiSize, emojiSize, PlaceholderVerticalAlign.TextCenter)) {
                                AsyncImage(run.emoji.url, run.emoji.shortcut, Modifier.fillMaxSize())
                            }
                            appendInlineContent("e$i", run.emoji.shortcut)
                        }
                    }
                }
            }
        }
        line to inlines
    }
    Text(built.first, modifier, fontSize = fontSize, lineHeight = (fontSize.value * 1.3f).sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis, inlineContent = built.second)
}

private val UrlRegex = Regex("https?://\\S+")

private val LocalTopRanks = compositionLocalOf<List<LiveChatRepo.LeaderboardEntry>> { emptyList() }

private val LocalOpenBoard = compositionLocalOf<() -> Unit> { {} }

private fun List<LiveChatRepo.LeaderboardEntry>.rankOf(m: ChatMessage): Int? {
    val handle = m.author.trim().takeIf { it.startsWith("@") }
    return firstOrNull { e ->
        if (e.channelId != null && m.channelId != null) e.channelId == m.channelId
        else handle != null && e.handle == handle
    }?.rank
}

private const val RANK_BASE_DP = 26
private const val CHAT_RANK_BASE_DP = 35
private const val RANK_DIGIT_DP = 8
private const val RANK_HEIGHT_DP = 18

@Composable
private fun RankBadge(rank: Int, iconDp: Float = 11f, textSp: Float = 11f, gapDp: Float = 2f, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxSize().clip(RoundedCornerShape(50)).background(Color(0xFFFF1F3D)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_crown), null, Modifier.size(iconDp.dp), tint = Color.White)
        Spacer(Modifier.width(gapDp.dp))
        Text("#$rank", fontSize = textSp.sp, lineHeight = textSp.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

private fun badge(content: @Composable () -> Unit) =
    InlineTextContent(Placeholder(15.sp, 15.sp, PlaceholderVerticalAlign.TextCenter)) { content() }

@Composable
private fun PersonAvatar(url: String?, name: String, sizeDp: Int) {
    val palette = listOf(0xFFD84315, 0xFF2E7D32, 0xFF1565C0, 0xFF6A1B9A, 0xFFAD1457, 0xFF00838F)
    val tint = Color(palette[(name.hashCode() and 0x7fffffff) % palette.size])
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
        Text(name.trimStart('@').take(1).uppercase(), fontSize = (sizeDp / 2).sp, fontWeight = FontWeight.Medium, color = Color.White)
        url?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun chatHint(account: Account?): String =
    if (account == null) tr(TextKey.SignInToChat2) else tr(TextKey.ChatPubliclyUsingTheName0, account.name)

@Composable
private fun ChatAvatar(account: Account?, sizeDp: Int) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape).background(Color(0xFF8E2A5B)),
        contentAlignment = Alignment.Center
    ) {
        Text((account?.name ?: "?").trimStart('@').take(1).uppercase(), fontSize = (sizeDp / 2).sp, fontWeight = FontWeight.Medium)
        account?.photo?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

private fun chatIcon(name: String, filled: Boolean, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            if (filled) addPath(pathData = PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
            else addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()

private val ChatBlockIcon by lazy { chatIcon("ChatBlock", false, "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z", "m5.6 5.6 12.8 12.8") }
@Composable
private fun ChatXpPill(xp: String, onClick: () -> Unit) {
    Row(
        Modifier.padding(end = 4.dp).height(24.dp).clip(RoundedCornerShape(50)).background(NanColors.Surface).clickable(onClick = onClick)
            .padding(start = 7.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_crown), null, Modifier.size(11.dp), tint = Color.White)
        Spacer(Modifier.width(3.dp))
        Text(xp, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1)
    }
}

private val ChatSlidersIcon by lazy {
    chatIcon("ChatSliders", false, "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3", "M14 2v4", "M8 10v4", "M16 18v4")
}
private val ChatUserIcon by lazy { chatIcon("ChatUser", true, "M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9z", "M3 21v-1.5C3 16.5 7 15 12 15s9 1.5 9 4.5V21z") }
private val ChatSmileIcon by lazy {
    chatIcon("ChatSmile", false, "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0", "M8 14s1.5 2 4 2 4-2 4-2", "M9 9h.01", "M15 9h.01")
}
private val ChatSendIcon by lazy {
    chatIcon("ChatSend", false, "M14.536 21.686a.5.5 0 0 0 .937-.024l6.5-19a.496.496 0 0 0-.635-.635l-19 6.5a.5.5 0 0 0-.024.937l7.93 3.18a2 2 0 0 1 1.112 1.11z", "m21.854 2.147-10.94 10.939")
}
private val ChatArrowDownIcon by lazy { chatIcon("ChatArrowDown", false, "M12 5v14", "m19 12-7 7-7-7") }
private val ChatHelpIcon by lazy { chatIcon("ChatHelp", false, "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0", "M9.1 9a3 3 0 0 1 5.8 1c0 2-3 3-3 3", "M12 17h.01") }
internal val ChatInfoIcon by lazy { chatIcon("ChatInfo", false, "M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0", "M12 16v-4", "M12 8h.01") }
private val ChatBanknoteIcon by lazy {
    chatIcon("ChatBanknote", false, "M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z", "M14 12a2 2 0 1 1-4 0 2 2 0 0 1 4 0", "M6 12h.01", "M18 12h.01")
}
private val ChatKeyboardIcon by lazy {
    chatIcon(
        "ChatKeyboard", false, "M2 6a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2z",
        "M6 8h.01", "M10 8h.01", "M14 8h.01", "M18 8h.01", "M8 12h.01", "M12 12h.01", "M16 12h.01", "M7 16h10"
    )
}
private val ChatBackspaceIcon by lazy {
    chatIcon("ChatBackspace", false, "M10 5a2 2 0 0 0-1.344.519l-6.328 5.74a1 1 0 0 0 0 1.481l6.328 5.741A2 2 0 0 0 10 19h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2z", "m12 9 6 6", "m18 9-6 6")
}
private val ChatMoreHorizontalIcon by lazy { chatIcon("ChatMoreHorizontal", true, "M5 9.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8z", "M12 9.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8z", "M19 9.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8z") }
private val ChatPollMoreIcon by lazy { chatIcon("ChatPollMore", true, "M12 4.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z", "M12 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z", "M12 16.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z") }
private val ChatShieldIcon by lazy {
    chatIcon("ChatShield", true, "M12 2 4 5v6c0 5 3.4 9.4 8 11 4.6-1.6 8-6 8-11V5l-8-3z")
}
