package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class CommentItem(
    val id: String,
    val author: String,
    val avatar: String?,
    val text: String,
    val emojis: Map<String, String> = emptyMap(),
    val published: String?,
    val likes: String?,
    val likesLiked: String?,
    val liked: Boolean = false,
    val disliked: Boolean = false,
    val heartedBy: String? = null,
    val hearted: Boolean = false,
    val pinned: String? = null,
    val creator: Boolean = false,
    val authorChannelId: String? = null,
    val tick: Tick = Tick.NONE,
    val replies: String?,
    val repliesToken: String?,
    val level: Int = 0,
    val likeAction: String? = null,
    val unlikeAction: String? = null,
    val dislikeAction: String? = null,
    val undislikeAction: String? = null,
    val heartAction: String? = null,
    val unheartAction: String? = null,
    val detailToken: String? = null,
    val editCommand: CommentEditCommand? = null,
    val deleteAction: String? = null,
    val own: Boolean = false,
    val fromTv: Boolean = false
) {
    val canHeart get() = heartAction != null || unheartAction != null

    fun isOwnedBy(account: Account?): Boolean {
        if (account == null || id.startsWith("local-")) return false
        val handle = account.handle?.trim()?.trimStart('@').orEmpty()
        return own || (handle.isNotEmpty() && author.startsWith('@') && author.drop(1).equals(handle, ignoreCase = true))
    }
}

class OwnerRef(val id: String?, val handles: Set<String>) {
    fun matches(c: CommentItem): Boolean =
        (id != null && c.authorChannelId == id) || (c.author.startsWith("@") && c.author in handles)
}

object VideoOwner {
    class Found(val id: String?, val handle: String?)
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Found>()

    suspend fun find(videoId: String, account: Account?): Found? {
        cache[videoId]?.let { return it }
        return try {
            val json = InnerTube.callAny("next", JSONObject().put("videoId", videoId), account)
            val owner = findKey(json, "videoOwnerRenderer")
            val endpoint = owner.dig("navigationEndpoint", "browseEndpoint") as? JSONObject
                ?: owner.dig("title", "runs", 0, "navigationEndpoint", "browseEndpoint") as? JSONObject
            val id = endpoint?.optString("browseId")?.takeIf { it.startsWith("UC") }
            val handle = endpoint?.optString("canonicalBaseUrl")?.trimStart('/')?.takeIf { it.startsWith("@") }
            if (id == null && handle == null) null else Found(id, handle).also { cache[videoId] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

fun pinnedHandle(label: String?): String? = label?.let { Regex("@[\\p{L}\\p{N}._-]+").find(it)?.value }

data class CommentEditCommand(val path: String, val payload: String, val textField: String)

data class CommentVoteResult(val liked: Boolean, val disliked: Boolean, val count: String?)

data class CommentSort(val label: String, val token: String, val selected: Boolean)

data class CommentPage(
    val items: List<CommentItem>,
    val token: String?,
    val total: String?,
    val sorts: List<CommentSort> = emptyList(),
    val fromTv: Boolean = false,
    val createParams: String? = null
)

data class FocusedComments(val page: CommentPage, val commentId: String)

object CommentsRepository {
    private const val SUCCEEDED = "STATUS_SUCCEEDED"
    private val FAILED = Regex("FAIL|ERROR|DENIED|REJECT", RegexOption.IGNORE_CASE)

    private data class Read(val root: JSONObject, val tv: Boolean = false, val signed: Boolean = false)
    private data class Manage(val edit: CommentEditCommand?, val delete: String?)
    private fun JSONObject?.field(name: String): String? = (this?.opt(name) as? String)?.takeIf { it.isNotBlank() }

    suspend fun first(videoId: String, account: Account? = null): CommentPage {
        val body = JSONObject().put("videoId", videoId)
        suspend fun start(read: Read): CommentPage? {
            val token = commentsToken(read.root) ?: return null
            val page = more(token, account, read.tv)
            val total = ytText(findKey(read.root, "commentsEntryPointHeaderRenderer")?.opt("commentCount"))
                ?: ytText(findKey(read.root, "engagementPanelTitleHeaderRenderer")?.opt("contextualInfo"))
            return page.copy(
                total = page.total ?: total,
                sorts = sorts(read.root).ifEmpty { page.sorts }
            )
        }
        if (account?.kind == LoginKind.CODE) {
            tryRead(body, account, tv = true)?.takeIf { it.signed }?.let { read ->
                val page = try { start(read) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (page != null && page.items.isNotEmpty()) {
                    resetHeartCrawl(videoId, page)
                    return enrichHearts(page, videoId, null)
                }
            }
        }
        val page = start(next(body, account, tv = false))
            ?: throw IllegalStateException(tr(TextKey.ThisVideoHasCommentsTurnedOffOr))
        // Tài khoản web (đặc biệt là chủ video) cũng có thể nhận về bình luận không kèm trạng thái tim => bù bằng bản công khai.
        if (account != null && page.items.any { it.canHeart }) {
            resetHeartCrawl(videoId, page)
            return enrichHearts(page, videoId, null)
        }
        return page
    }

    private fun resetHeartCrawl(videoId: String, page: CommentPage) {
        webStates.keys.removeAll { it.startsWith("$videoId#") }
        activeSort[videoId] = 0
        page.sorts.forEachIndexed { i, sort ->
            if (sortIndexByToken.size > 300) sortIndexByToken.clear()
            sortIndexByToken[sort.token] = i
        }
    }

    suspend fun focused(videoId: String, commentId: String, account: Account?): FocusedComments? {
        val modes = if (account?.kind == LoginKind.CODE) listOf(true, false) else listOf(false)
        for (id in listOf(commentId, commentId.substringBefore('.')).distinct()) {
            for (tv in modes) {
                val body = JSONObject().put("continuation", focusedCommentParams(videoId, id))
                val page = try {
                    parse(next(body, account, tv))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
                val hit = page.items.firstOrNull { sameId(it.id, id) } ?: continue
                return FocusedComments(page.copy(items = listOf(hit) + page.items.filter { it !== hit }), hit.id)
            }
        }
        return null
    }

    private class WebState {
        val hearts = HashMap<String, String>()
        val seen = HashSet<String>()
        var started = false
        var cursor: String? = null
        var exhausted = false
        val replyTokens = HashMap<String, String>()
        val replyCursor = HashMap<String, String?>()
        val replyStarted = HashSet<String>()
    }

    private val webStates = java.util.concurrent.ConcurrentHashMap<String, WebState>()
    private val activeSort = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val sortIndexByToken = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val heartLock = kotlinx.coroutines.sync.Mutex()
    private const val WEB_PAGES_PER_CALL = 6

    private val webHearts = androidx.compose.runtime.mutableStateMapOf<String, String>()
    private val heartScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    fun heartOf(id: String): String? = webHearts[id] ?: webHearts[id.substringAfterLast('.')]

    fun heartUrl(c: CommentItem, account: Account?): String? =
        c.heartedBy ?: heartOf(c.id) ?: account?.photo.orEmpty().takeIf { c.canHeart && c.hearted }

    fun setHeart(id: String, url: String?) {
        if (url != null) return publishHeart(id, url)
        webHearts.remove(id)
        webHearts.remove(id.substringAfterLast('.'))
    }

    private fun publishHeart(id: String, url: String) {
        if (webHearts.size > 20_000) webHearts.clear()
        webHearts[id] = url
        webHearts[id.substringAfterLast('.')] = url
    }

    private fun absorb(state: WebState, items: List<CommentItem>) {
        for (c in items) {
            state.seen.add(c.id)
            c.heartedBy?.let { state.hearts[c.id] = it; publishHeart(c.id, it) }
            if (c.level == 0 && c.repliesToken != null) state.replyTokens[c.id] = c.repliesToken
        }
    }

    private fun heartFor(state: WebState, id: String): String? =
        state.hearts[id] ?: state.hearts.entries.firstOrNull { sameId(it.key, id) }?.value

    private fun seenOnWeb(state: WebState, id: String) = id in state.seen || state.seen.any { sameId(it, id) }

    private suspend fun crawlTop(videoId: String, state: WebState, wanted: List<String>, sortIndex: Int) {
        var pages = 0
        if (!state.started) {
            state.started = true
            val read = Read(InnerTube.call("next", JSONObject().put("videoId", videoId), null))
            val token = if (sortIndex == 0) commentsToken(read.root) else sorts(read.root).getOrNull(sortIndex)?.token
            if (token == null) {
                state.exhausted = true
                return
            }
            val first = more(token, null, false)
            absorb(state, first.items)
            state.cursor = first.token?.takeIf { first.items.isNotEmpty() }
            if (state.cursor == null) state.exhausted = true
            pages++
        }
        while (!state.exhausted && pages < WEB_PAGES_PER_CALL && !wanted.all { seenOnWeb(state, it) }) {
            val t = state.cursor ?: break
            val p = more(t, null, false)
            absorb(state, p.items)
            state.cursor = p.token?.takeIf { p.items.isNotEmpty() }
            if (state.cursor == null) state.exhausted = true
            pages++
        }
    }

    private suspend fun crawlReplies(state: WebState, rootId: String, wanted: List<String>) {
        var pages = 0
        if (rootId !in state.replyStarted) {
            val token = state.replyTokens[rootId] ?: return
            state.replyStarted.add(rootId)
            state.replyCursor[rootId] = token
        }
        while (pages < WEB_PAGES_PER_CALL && !wanted.all { seenOnWeb(state, it) }) {
            val t = state.replyCursor[rootId] ?: break
            val p = more(t, null, false)
            absorb(state, p.items)
            state.replyCursor[rootId] = p.token?.takeIf { p.items.isNotEmpty() }
            pages++
        }
    }

    private fun enrichHearts(page: CommentPage, videoId: String, rootId: String?): CommentPage {
        if (page.items.isEmpty() || page.items.all { it.heartedBy != null }) return page
        val wanted = page.items.filter { it.heartedBy == null }.map { it.id }
        heartScope.launch {
            try {
                heartLock.withLock {
                    if (webStates.size > 30) webStates.clear()
                    val sortIndex = activeSort[videoId] ?: 0
                    val state = webStates.getOrPut("$videoId#$sortIndex") { WebState() }
                    if (rootId == null) {
                        crawlTop(videoId, state, wanted, sortIndex)
                    } else {
                        if (rootId !in state.replyTokens) crawlTop(videoId, state, listOf(rootId), sortIndex)
                        crawlReplies(state, rootId, wanted)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return page
    }

    suspend fun more(
        token: String, account: Account? = null, tv: Boolean = false,
        videoId: String? = null, rootId: String? = null
    ): CommentPage {
        if (token in browseTokens) return browseMore(token, account)
        val read = try {
            next(JSONObject().put("continuation", token), account, tv)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Token của bài đăng/kênh là loại BROWSE: gửi vào endpoint "next" sẽ bị HTTP 400 => thử lại bằng "browse"
            val viaBrowse = try {
                browseMore(token, account)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                null
            }
            if (viaBrowse != null && (viaBrowse.items.isNotEmpty() || viaBrowse.token != null)) {
                browseTokens.add(token)
                return viaBrowse
            }
            throw e
        }
        val page = parse(read)
        if (page.items.isEmpty() && page.token == null && page.sorts.isEmpty()) {
            val viaBrowse = try {
                browseMore(token, account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (viaBrowse != null && viaBrowse.items.isNotEmpty()) {
                browseTokens.add(token)
                return viaBrowse
            }
        }
        val wantHearts = videoId != null && (tv || (account != null && page.items.any { it.canHeart }))
        if (wantHearts && rootId == null) sortIndexByToken[token]?.let { activeSort[videoId!!] = it }
        return if (wantHearts) enrichHearts(page, videoId!!, rootId) else page
    }

    private suspend fun browseMore(token: String, account: Account?): CommentPage {
        var failure: Exception? = null
        var best: CommentPage? = null
        for (route in listOfNotNull(if (account != null) 3 else null, 4)) {
            try {
                val page = probe(token, account, route).page
                if (page.items.isNotEmpty() || page.token != null) return page
                if (best == null) best = page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }
        return best ?: throw (failure ?: IllegalStateException(tr(TextKey.UnableToLoadComments)))
    }

    internal class Probe(val raw: JSONObject, val page: CommentPage)

    internal suspend fun probe(token: String, account: Account?, route: Int): Probe {
        val body = JSONObject().put("continuation", token)
        val read = when (route) {
            -1 -> next(body, account, false)
            0 -> Read(InnerTube.call("next", body, null))
            1 -> tryWebRead(body, requireNotNull(account))
                ?: throw IllegalStateException("WEB + tài khoản không đọc được")
            2 -> {
                require(account?.kind == LoginKind.CODE)
                next(body, account, true)
            }
            3 -> {
                val root = InnerTube.call("browse", body, account, asWeb = true)
                Read(root, signed = root.dig("responseContext", "mainAppWebResponseContext", "loggedOut") != true)
            }
            else -> Read(InnerTube.call("browse", body, null))
        }
        return Probe(read.root, parse(read))
    }

    internal fun tokenCandidates(root: JSONObject): List<String> {
        val out = LinkedHashSet<String>()
        commentsToken(root)?.let(out::add)
        for (s in findAllKeys(root, "itemSectionRenderer")) continuationToken(s)?.let(out::add)
        for (p in findAllKeys(root, "engagementPanelSectionListRenderer")) continuationToken(p)?.let(out::add)
        for (c in findAllKeys(root, "continuationCommand")) c.field("token")?.let(out::add)
        return out.toList().take(6)
    }

    suspend fun vote(account: Account, videoId: String, item: CommentItem, rootId: String, liked: Boolean, disliked: Boolean, currentCount: String?, like: Boolean): CommentVoteResult {
        val turnOn = if (like) !liked else !disliked
        fun action(c: CommentItem) = when {
            like && turnOn -> c.likeAction
            like -> c.unlikeAction
            turnOn -> c.dislikeAction
            else -> c.undislikeAction
        }
        val (source, key) = actionOf(account, videoId, item, rootId, ::action)
        val answer = perform(account, key, source.fromTv)
        checkResult(answer, tr(TextKey.YoutubeRefusesToManipulateReviews))
        val newLiked = like && turnOn
        val newDisliked = !like && turnOn
        val sourceLiked = if (source === item) liked else source.liked
        val originalCount = if (source === item) currentCount
            else if (source.liked) source.likesLiked ?: source.likes else source.likes
        val count = when {
            newLiked && source.likesLiked != null -> source.likesLiked.takeUnless { it == "0" }
            !newLiked && source.likesLiked != null -> source.likes
            newLiked == sourceLiked -> originalCount
            originalCount == null || originalCount.toIntOrNull() != null ->
                ((originalCount?.toIntOrNull() ?: 0) + if (newLiked) 1 else -1).takeIf { it > 0 }?.toString()
            else -> originalCount
        }
        return CommentVoteResult(newLiked, newDisliked, count)
    }

    suspend fun heart(account: Account, videoId: String, item: CommentItem, rootId: String, hearted: Boolean) {
        val (source, key) = actionOf(account, videoId, item, rootId) { if (hearted) it.unheartAction else it.heartAction }
        checkResult(perform(account, key, source.fromTv), tr(TextKey.YoutubeRefusesToManipulateReviews))
    }

    private suspend fun actionOf(account: Account, videoId: String, item: CommentItem, rootId: String, pick: (CommentItem) -> String?): Pair<CommentItem, String> {
        pick(item)?.let { return item to it }
        val source = resolve(account, videoId, item, rootId) { pick(it) != null }
            ?: throw IllegalStateException(tr(TextKey.YoutubeHasNotYetGrantedThisAction))
        return source to requireNotNull(pick(source))
    }

    suspend fun edit(account: Account, videoId: String, item: CommentItem, rootId: String, text: String): String {
        require(item.isOwnedBy(account))
        val source = if (item.editCommand != null) item else resolve(account, videoId, item, rootId, webFirst = true) {
            it.editCommand != null
        } ?: throw IllegalStateException(tr(TextKey.YoutubeDoesNotIssueEditOrdersFor))
        val command = requireNotNull(source.editCommand)
        val body = JSONObject(command.payload).put(command.textField, text)
        val answer = InnerTube.commentRequest(command.path, body, account, source.fromTv)
        val status = checkResult(answer, tr(TextKey.YoutubeRefusesToEditComments))
        val updated = parse(Read(answer, source.fromTv, true)).items.firstOrNull { sameId(it.id, item.id) }
            ?: findAllKeys(answer, "commentRenderer").mapNotNull { fromRenderer(it, null, Read(answer, source.fromTv, true)) }
                .firstOrNull { sameId(it.id, item.id) }
        if (status != SUCCEEDED && updated == null) {
            val reread = resolve(account, videoId, item, rootId, webFirst = !source.fromTv) { it.text == text }
            if (reread == null) throw IllegalStateException(tr(TextKey.TheChangeHasNotBeenConfirmedOn))
        }
        return updated?.text?.takeIf { it.isNotBlank() } ?: text
    }

    suspend fun delete(account: Account, videoId: String, item: CommentItem, rootId: String) {
        require(item.isOwnedBy(account))
        val tv = if (item.deleteAction != null) item.fromTv else account.kind == LoginKind.CODE
        val commentId = if (item.id == rootId || '.' in item.id) item.id else "$rootId.${item.id}"
        val key = item.deleteAction ?: encode(Proto().varint(1, 6).varint(2, 2).string(3, commentId).string(5, videoId))
        val answer = perform(account, key, tv)
        val remove = findKey(answer, "removeCommentAction")
        val result = remove?.optJSONObject("actionResult") ?: findKey(answer, "actionResult")
        if (checkResult(answer, tr(TextKey.YoutubeRefusesToDeleteComments), result) != SUCCEEDED) {
            throw IllegalStateException(tr(TextKey.YoutubeHasNotConfirmedThatCommentsHave))
        }
        val removedId = remove.field("commentId")
        if (removedId != null && !sameId(removedId, commentId)) throw IllegalStateException(tr(TextKey.YoutubeReturnsAnotherComment))
    }

    private suspend fun perform(account: Account, action: String, tv: Boolean): JSONObject {
        val data = JSONObject().put("actions", JSONArray().put(action))
        if (tv || account.kind != LoginKind.CODE) return InnerTube.commentRequest("comment/perform_comment_action", data, account, tv)
        var failure: Exception? = null
        for (route in 0..2) {
            try {
                val answer = when (route) {
                    0 -> InnerTube.commentRequest("comment/perform_comment_action", data, account, tv = false)
                    1 -> InnerTube.call("comment/perform_comment_action", data, account, asWeb = true, allowEmpty = true)
                    else -> InnerTube.commentRequest("comment/perform_comment_action", data, account, tv = true)
                }
                checkResult(answer, tr(TextKey.YoutubeRefusesToManipulateReviews))
                return answer
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }
        throw failure ?: IllegalStateException(tr(TextKey.YoutubeRefusesToManipulateReviews))
    }

    internal suspend fun performPostAction(account: Account, action: String) {
        checkResult(perform(account, action, tv = false), tr(TextKey.YoutubeRefusesToManipulateReviews))
    }

    suspend fun post(account: Account, videoId: String, text: String, params: String? = null): CommentItem {
        val data = JSONObject().put("createCommentParams", params ?: createCommentParams(videoId)).put("commentText", text)
        val tv = account.kind == LoginKind.CODE
        return written(InnerTube.commentRequest("comment/create_comment", data, account, tv), account, text, 0, tv)
    }

    suspend fun reply(account: Account, videoId: String, parentId: String, text: String, level: Int): CommentItem {
        val data = JSONObject().put("createReplyParams", createReplyParams(videoId, parentId)).put("commentText", text)
        val tv = account.kind == LoginKind.CODE
        return written(InnerTube.commentRequest("comment/create_comment_reply", data, account, tv), account, text, level, tv)
    }

    private suspend fun tryRead(body: JSONObject, account: Account, tv: Boolean): Read? = try {
        val root = InnerTube.commentRequest("next", body, account, tv)
        val signed = root.dig("responseContext", "mainAppWebResponseContext", "loggedOut") != true
        Read(root, tv, signed)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun next(body: JSONObject, account: Account?, tv: Boolean): Read {
        if (tv && account != null) {
            val root = InnerTube.commentRequest("next", body, account, tv = true)
            return Read(root, tv = true, signed = root.dig("responseContext", "mainAppWebResponseContext", "loggedOut") != true)
        }
        if (account == null) return Read(InnerTube.call("next", body, null))
        val legacy = tryRead(body, account, tv = false)
        if (legacy?.signed == true || account.kind != LoginKind.CODE) return legacy ?: Read(InnerTube.call("next", body, null))
        val web = tryWebRead(body, account)
        return web?.takeIf { it.signed } ?: legacy ?: web ?: Read(InnerTube.call("next", body, null))
    }

    private suspend fun tryWebRead(body: JSONObject, account: Account): Read? = try {
        val root = InnerTube.call("next", body, account, asWeb = true)
        Read(root, tv = false, signed = root.dig("responseContext", "mainAppWebResponseContext", "loggedOut") != true)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun sameId(a: String, b: String): Boolean = a == b ||
        (('.' in a) != ('.' in b) && a.substringAfterLast('.') == b.substringAfterLast('.'))

    private suspend fun resolve(account: Account, videoId: String, item: CommentItem, rootId: String, webFirst: Boolean = false, usable: (CommentItem) -> Boolean): CommentItem? {
        if (item.id.startsWith("local-")) return null
        suspend fun lookup(token: String, tv: Boolean): List<CommentItem> {
            val body = JSONObject().put("continuation", token)
            return tryRead(body, account, tv)?.takeIf { it.signed }?.let { parse(it).items }.orEmpty()
        }
        fun match(items: List<CommentItem>) = items.firstOrNull { sameId(it.id, item.id) && usable(it) }
        if (!webFirst && item.detailToken != null) match(lookup(item.detailToken, item.fromTv))?.let { return it }
        val modes = if (account.kind != LoginKind.CODE) listOf(false)
            else if (webFirst) listOf(false, true) else listOf(item.fromTv, !item.fromTv)
        for (tv in modes) {
            val page = lookup(focusedCommentParams(videoId, item.id), tv)
            match(page)?.let { return it }
            if (item.id != rootId && page.none { sameId(it.id, item.id) }) {
                if ('.' !in item.id) match(lookup(focusedCommentParams(videoId, "$rootId.${item.id}"), tv))?.let { return it }
                val parent = page.firstOrNull { it.id == rootId }
                    ?: lookup(focusedCommentParams(videoId, rootId), tv).firstOrNull { it.id == rootId }
                parent?.repliesToken?.let { token -> match(lookup(token, tv))?.let { return it } }
            }
        }
        if (webFirst && item.detailToken != null) return match(lookup(item.detailToken, item.fromTv))
        return null
    }

    internal fun commentsToken(root: JSONObject): String? {
        val panels = findAllKeys(root, "engagementPanelSectionListRenderer").filter {
            it.optString("targetId").contains("comments") || it.optString("panelIdentifier") == "comment-item-section"
        }
        for (panel in panels) {
            val firstSort = panel.dig("header", "engagementPanelTitleHeaderRenderer", "menu", "sortFilterSubMenuRenderer", "subMenuItems", 0) as? JSONObject
            continuationToken(firstSort)?.let { return it }
        }
        val sections = findAllKeys(root, "itemSectionRenderer").filter { it.optString("sectionIdentifier") == "comment-item-section" }
        return (sections + panels).firstNotNullOfOrNull(::continuationToken)
    }

    private val browseTokens: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun rememberBrowseTokens(root: JSONObject) {
        if (browseTokens.size > 5_000) browseTokens.clear()
        for (c in findAllKeys(root, "continuationCommand")) {
            if (c.optString("request").endsWith("_BROWSE")) c.field("token")?.let(browseTokens::add)
        }
    }

    private fun parse(read: Read): CommentPage {
        val root = read.root
        rememberBrowseTokens(root)
        val entities = entities(root)
        val items = ArrayList<CommentItem>()
        val legacy = root.dig("continuationContents", "itemSectionContinuation") as? JSONObject
        var token = continuationToken(legacy?.opt("continuations"))
        val legacyItems = legacy?.optJSONArray("contents")
        val entries = if (legacyItems == null) continuationItems(root) else
            (0 until legacyItems.length()).mapNotNull { legacyItems.optJSONObject(it) }
        for (el in entries) {
            val more = el.optJSONObject("continuationItemRenderer")
            if (more != null) token = continuationToken(more) ?: token
            else item(el, entities, read)?.let { items.add(it) }
        }
        if (items.isEmpty()) {
            for (vm in findAllKeys(root, "commentViewModel")) {
                entities[vm.optString("commentKey")]?.let { p -> fromPayload(p, vm, null, entities, read)?.let(items::add) }
            }
            findAllKeys(root, "commentRenderer").mapNotNullTo(items) { fromRenderer(it, null, read) }
            if (items.isEmpty()) entities.values.mapNotNullTo(items) { fromPayload(it, null, null, entities, read) }
        }
        val total = ytText(findKey(root, "commentsHeaderRenderer")?.opt("countText"))
        val createParams = findKey(root, "createCommentEndpoint").field("createCommentParams")
        val unique = items.distinctBy { it.id }
        HeartDebug.page(unique, read.tv, read.signed)
        return CommentPage(unique, token, total, sorts(root), read.tv, createParams)
    }

    private fun continuationItems(node: Any?, out: MutableList<JSONObject> = mutableListOf()): List<JSONObject> {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (k == "continuationItems" && v is JSONArray) {
                        for (i in 0 until v.length()) v.optJSONObject(i)?.let { out.add(it) }
                    } else {
                        continuationItems(v, out)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) continuationItems(node.opt(i), out)
        }
        return out
    }

    private fun continuationToken(node: Any?): String? =
        findKey(node, "continuationCommand").field("token")
            ?: findKey(node, "nextContinuationData").field("continuation")
            ?: findKey(node, "reloadContinuationData").field("continuation")

    private fun entities(root: JSONObject): Map<String, JSONObject> {
        val out = LinkedHashMap<String, JSONObject>()
        val mutations = root.dig("frameworkUpdates", "entityBatchUpdate", "mutations") as? JSONArray ?: return out
        for (i in 0 until mutations.length()) {
            val m = mutations.optJSONObject(i) ?: continue
            val payload = m.optJSONObject("payload") ?: continue
            val body = payload.keys().asSequence().firstNotNullOfOrNull { payload.optJSONObject(it) } ?: continue
            val key = body.optString("key").ifBlank { m.optString("entityKey") }
            if (key.isNotBlank()) out[key] = body
        }
        return out
    }

    val rawOf = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun item(el: JSONObject, entities: Map<String, JSONObject>, read: Read): CommentItem? {
        val thread = el.optJSONObject("commentThreadRenderer")
        val base = thread ?: el
        val repliesToken = continuationToken(thread?.optJSONObject("replies"))
        val outer = base.optJSONObject("commentViewModel")
        val vm = outer?.optJSONObject("commentViewModel") ?: outer
        val payload = vm?.let { entities[it.optString("commentKey")] }
        val renderer = base.dig("comment", "commentRenderer") as? JSONObject ?: base.optJSONObject("commentRenderer")
        val parsed = if (payload != null) fromPayload(payload, vm, repliesToken, entities, read) else renderer?.let { fromRenderer(it, repliesToken, read) }
        if (parsed != null) {
            if (rawOf.size > 300) rawOf.clear()
            val linked = JSONObject()
            listOfNotNull("commentKey", "sharedKey", "toolbarStateKey", "toolbarSurfaceKey", "commentSurfaceKey", "sharedSurfaceKey", "inlineRepliesKey")
                .mapNotNull { vm.field(it) }
                .plus(listOfNotNull(payload?.optJSONObject("properties")?.optString("translateButtonEntityKey")?.ifBlank { null }))
                .forEach { key -> entities[key]?.let { linked.put(key, it) } }
            rawOf[parsed.id] = JSONObject().put("element", el).put("entities", linked).toString(2)
        }
        return parsed
    }

    private fun manage(surfaces: List<JSONObject>, signed: Boolean): Manage {
        if (!signed) return Manage(null, null)
        var edit: CommentEditCommand? = null
        val updateFields = listOf(
            Triple("updateCommentEndpoint", "comment/update_comment", "commentText"),
            Triple("updateCommentReplyEndpoint", "comment/update_comment_reply", "replyText")
        )
        for (surface in surfaces) for ((name, path, field) in updateFields) {
            val command = findKey(surface, name) ?: continue
            if (command.length() != 0 && edit == null) edit = CommentEditCommand(path, command.toString(), field)
        }
        val delete = surfaces.firstNotNullOfOrNull { surface ->
            listOf("deleteCommentCommand", "deleteCommand", "removeCommentCommand").firstNotNullOfOrNull { name ->
                findKey(findKey(surface, name), "performCommentActionEndpoint").field("action")
            }
        }
        return Manage(edit, delete)
    }

    private fun fromPayload(p: JSONObject, vm: JSONObject?, repliesToken: String?, entities: Map<String, JSONObject>, read: Read): CommentItem? {
        val props = p.optJSONObject("properties") ?: return null
        val id = props.field("commentId") ?: vm.field("commentId") ?: return null
        val author = p.optJSONObject("author")
        val toolbar = p.optJSONObject("toolbar")
        val state = vm.field("toolbarStateKey")?.let { entities[it] }
        val keys = listOf("toolbarSurfaceKey", "commentSurfaceKey", "sharedKey")
        val surfaces = keys.mapNotNull { vm.field(it)?.let(entities::get) } + listOfNotNull(vm, toolbar, p)
        fun action(name: String) = if (!read.signed) null else surfaces.firstNotNullOfOrNull {
            findKey(findKey(it, name), "performCommentActionEndpoint").field("action")
        }
        val controls = manage(surfaces, read.signed)
        val body = ytRichText(props.optJSONObject("content"))
        val heartAct = if (read.signed) heartAction(surfaces, HEART_KEYS) else null
        val unheartAct = if (read.signed) heartAction(surfaces, UNHEART_KEYS) else null
        val heartState = state.field("heartState")
        val thumb = toolbar.field("creatorThumbnailUrl")
        val tooltip = toolbar.field("heartActiveTooltip")
        // Có entity trạng thái => tin nó. Không có (chủ video / phản hồi rút gọn) và người xem không thể tự thả tim
        // => dựa vào tooltip "❤ bởi ..." + ảnh kênh, vì YouTube chỉ gửi tooltip này cho bình luận đã được thả tim.
        val isHearted = if (heartState != null) isHeartedState(heartState)
            else thumb != null && tooltip != null && heartAct == null && unheartAct == null
        val heartedBy = thumb.takeIf { isHearted } ?: surfaces.firstNotNullOfOrNull { heartFromRenderer(it) }
        return CommentItem(
            id = id,
            author = author.field("displayName") ?: tr(TextKey.User),
            avatar = author.field("avatarThumbnailUrl"),
            text = body.text,
            emojis = body.emojis,
            published = props.field("publishedTime"),
            likes = toolbar.field("likeCountNotliked")?.takeUnless { it == "0" },
            likesLiked = toolbar.field("likeCountLiked"),
            liked = state.field("likeState") == "TOOLBAR_LIKE_STATE_LIKED",
            disliked = state.field("likeState") == "TOOLBAR_LIKE_STATE_DISLIKED",
            heartedBy = heartedBy,
            hearted = isHearted || heartedBy != null,
            pinned = ytText(vm?.opt("pinnedText")),
            creator = author?.optBoolean("isCreator") == true,
            tick = when {
                author?.optBoolean("isArtist") == true -> Tick.ARTIST
                author?.optBoolean("isVerified") == true -> Tick.CHECK
                else -> Tick.NONE
            },
            authorChannelId = author.field("channelId")?.takeIf { it.startsWith("UC") }
                ?: listOf(author, vm).firstNotNullOfOrNull { node ->
                    findAllKeys(node, "browseEndpoint").firstNotNullOfOrNull { it.optString("browseId").takeIf { id -> id.startsWith("UC") } }
                },
            replies = toolbar.field("replyCount")?.takeIf { repliesToken != null && it != "0" },
            repliesToken = repliesToken,
            level = props.optInt("replyLevel"),
            likeAction = action("likeCommand"),
            unlikeAction = action("unlikeCommand"),
            dislikeAction = action("dislikeCommand"),
            undislikeAction = action("undislikeCommand"),
            heartAction = heartAct,
            unheartAction = unheartAct,
            editCommand = controls.edit,
            deleteAction = controls.delete,
            own = read.signed && (controls.edit != null || author?.optBoolean("isCurrentUser") == true),
            fromTv = read.tv
        )
    }

    /** "TOOLBAR_HEART_STATE_HEARTED" là đã thả tim; "..._UNHEARTED" thì không (chuỗi con "HEARTED" có trong cả hai). */
    private fun isHeartedState(state: String) = state.endsWith("HEARTED", true) && !state.contains("UNHEART", true)

    private val HEART_KEYS = listOf("heartCommand", "heartedEndpoint", "heartEndpoint")
    private val UNHEART_KEYS = listOf("unheartCommand", "unheartedEndpoint", "unheartEndpoint")

    private fun heartAction(nodes: List<JSONObject>, keys: List<String>): String? = nodes.firstNotNullOfOrNull { node ->
        keys.firstNotNullOfOrNull { findKey(findKey(node, it), "performCommentActionEndpoint").field("action") }
    }

    private fun heartFromRenderer(r: JSONObject): String? {
        val heart = findKey(r.optJSONObject("actionButtons") ?: r, "creatorHeartRenderer") ?: return null
        // Người xem thường: renderer chỉ xuất hiện khi đã có tim nên thiếu isHearted nghĩa là đã tim.
        // Chủ video: renderer có mặt ở MỌI bình luận (kèm lệnh thả tim) nên thiếu isHearted nghĩa là chưa tim.
        val canToggle = heart.optBoolean("isEnabled") || heart.has("heartedEndpoint") || heart.has("unheartedEndpoint")
        val hearted = if (heart.has("isHearted")) heart.optBoolean("isHearted") else !canToggle
        if (!hearted) return null
        val thumbs = heart.dig("creatorThumbnail", "thumbnails") as? JSONArray ?: return null
        if (thumbs.length() == 0) return null
        val url = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http") -> url
            else -> null
        }
    }

    private fun fromRenderer(r: JSONObject, repliesToken: String?, read: Read): CommentItem? {
        val id = r.field("commentId") ?: return null
        val buttons = r.dig("actionButtons", "commentActionButtonsRenderer") as? JSONObject
        fun toggle(button: String, key: String): String? {
            if (!read.signed) return null
            val endpoint = buttons.dig(button, "toggleButtonRenderer", key) as? JSONObject
            val authenticated = endpoint?.dig("authDeterminedCommand", "authenticatedCommand") ?: endpoint
            return findKey(authenticated, "performCommentActionEndpoint").field("action")
        }
        val detailToken = continuationToken(r.optJSONObject("detailViewEndpoint"))
        val controls = manage(listOf(r), read.signed)
        val body = ytRichText(r.opt("contentText"))
        val heartedBy = heartFromRenderer(r)
        val voteStatus = r.field("voteStatus")
        val disliked = voteStatus in setOf("DISLIKE", "DISLIKED") || r.optBoolean("isDisliked") ||
            buttons.dig("dislikeButton", "toggleButtonRenderer", "isToggled") == true
        val liked = !disliked && (voteStatus in setOf("LIKE", "LIKED") || r.optBoolean("isLiked") ||
            buttons.dig("likeButton", "toggleButtonRenderer", "isToggled") == true)
        return CommentItem(
            id = id,
            author = ytText(r.opt("authorText")) ?: tr(TextKey.User),
            avatar = r.dig("authorThumbnail", "thumbnails", 0, "url") as? String,
            text = body.text,
            emojis = body.emojis,
            published = ytText(r.opt("publishedTimeText")),
            likes = ytText(r.opt("voteCount"))?.takeUnless { it == "0" },
            likesLiked = null,
            liked = liked,
            disliked = disliked,
            heartedBy = heartedBy,
            hearted = heartedBy != null || findKey(r, "creatorHeartRenderer")?.optBoolean("isHearted") == true,
            pinned = ytText(r.dig("pinnedCommentBadge", "pinnedCommentBadgeRenderer", "label")),
            creator = r.optBoolean("authorIsChannelOwner") || r.optBoolean("isCreator"),
            tick = (r.dig("authorCommentBadge", "authorCommentBadgeRenderer", "icon", "iconType") as? String).let {
                when {
                    it == null -> Tick.NONE
                    it.contains("ARTIST") || it.contains("AUDIO") -> Tick.ARTIST
                    it.startsWith("CHECK") -> Tick.CHECK
                    else -> Tick.NONE
                }
            },
            authorChannelId = (r.dig("authorEndpoint", "browseEndpoint", "browseId") as? String)?.takeIf { it.startsWith("UC") },
            replies = if (repliesToken != null || detailToken != null) r.field("replyCount")
                ?: ytText(r.opt("repliesCount")) ?: findKey(r.opt("repliesCount"), "accessibilityData").field("label") else null,
            repliesToken = repliesToken ?: detailToken.takeIf { r.has("repliesCount") || r.optInt("replyCount") > 0 },
            likeAction = toggle("likeButton", "defaultServiceEndpoint"),
            unlikeAction = toggle("likeButton", "toggledServiceEndpoint"),
            dislikeAction = toggle("dislikeButton", "defaultServiceEndpoint"),
            undislikeAction = toggle("dislikeButton", "toggledServiceEndpoint"),
            heartAction = if (read.signed) heartAction(listOfNotNull(findKey(r, "creatorHeartRenderer")), HEART_KEYS) else null,
            unheartAction = if (read.signed) heartAction(listOfNotNull(findKey(r, "creatorHeartRenderer")), UNHEART_KEYS) else null,
            detailToken = detailToken,
            editCommand = controls.edit,
            deleteAction = controls.delete,
            own = read.signed && (controls.edit != null || r.optBoolean("isCurrentUser")),
            fromTv = read.tv
        )
    }

    private fun sorts(root: JSONObject): List<CommentSort> {
        val menu = findKey(root, "sortFilterSubMenuRenderer")?.optJSONArray("subMenuItems") ?: return emptyList()
        return (0 until menu.length()).mapNotNull { i ->
            val m = menu.optJSONObject(i) ?: return@mapNotNull null
            val token = continuationToken(m.optJSONObject("continuation")) ?: continuationToken(m) ?: return@mapNotNull null
            val label = ytText(m.opt("title")) ?: return@mapNotNull null
            CommentSort(label, token, i == 0)
        }
    }

    private fun checkResult(answer: JSONObject, failure: String, result: JSONObject? = findKey(answer, "actionResult")): String? {
        val status = result.field("status")
        val error = findKey(answer, "showErrorAction") ?: findKey(answer, "errorMessage") ?: answer.optJSONObject("error")
        if (error != null || (status != null && status != SUCCEEDED)) {
            throw IllegalStateException(ytText(result?.opt("feedbackText"))
                ?: ytText(findKey(error, "messageRenderer")?.opt("text")) ?: ytText(error?.opt("errorText"))
                ?: error.field("message") ?: failure)
        }
        if (answer.dig("responseContext", "mainAppWebResponseContext", "loggedOut") == true) throw AuthRejected()
        return status
    }

    private fun written(answer: JSONObject, account: Account, text: String, level: Int, tv: Boolean): CommentItem {
        if (answer.dig("responseContext", "mainAppWebResponseContext", "loggedOut") == true) throw AuthRejected()
        val posted = parse(Read(answer, tv, true)).items.firstOrNull { it.text == text }
        if (posted != null) return posted.copy(level = level, own = true)
        val id = findAllKeys(answer, "commentRenderer").firstNotNullOfOrNull { it.field("commentId") }
            ?: findAllKeys(answer, "commentEntityPayload").firstNotNullOfOrNull { it.optJSONObject("properties").field("commentId") }
        val result = findKey(answer, "actionResult")
        val status = result.field("status")
        val accepted = id != null || status == SUCCEEDED || (findKey(answer, "showErrorAction") == null
            && (status == null || !FAILED.containsMatchIn(status)) && ytText(result?.opt("feedbackText")) != null)
        if (!accepted) {
            checkResult(answer, tr(TextKey.YoutubeDoesNotAllowThisCommentTo))
            throw IllegalStateException(tr(TextKey.YoutubeHasNotConfirmedPostingTheComment))
        }
        return CommentItem(
            id = id ?: "local-" + System.nanoTime(),
            author = account.handle ?: account.name, avatar = account.photo, text = text,
            published = tr(TextKey.JustFinished), likes = null, likesLiked = null,
            replies = null, repliesToken = null, level = level, own = true, fromTv = tv
        )
    }

    private fun focusedCommentParams(videoId: String, commentId: String): String = encode(
        Proto().message(2, Proto().string(2, videoId)).varint(3, 6).message(6,
            Proto().message(4, Proto().string(4, videoId).varint(15, 2).string(16, commentId)).string(8, "comments-section"))
    )

    private fun createCommentParams(videoId: String): String =
        encode(Proto().string(2, videoId).message(5, Proto()).varint(10, 7))

    private fun createReplyParams(videoId: String, parentId: String): String =
        encode(Proto().string(2, videoId).string(4, parentId).message(5, Proto().varint(1, 0)).varint(10, 7))

    internal fun encode(proto: Proto): String =
        URLEncoder.encode(Base64.encodeToString(proto.bytes.toByteArray(), Base64.NO_WRAP), "UTF-8")

    internal class Proto {
        val bytes = ByteArrayOutputStream()

        fun varint(field: Int, value: Int): Proto = apply { tag(field, 0); writeVarint(value.toLong()) }

        fun string(field: Int, value: String): Proto = apply {
            val utf8 = value.toByteArray(Charsets.UTF_8)
            tag(field, 2)
            writeVarint(utf8.size.toLong())
            bytes.write(utf8)
        }

        fun message(field: Int, value: Proto): Proto = apply {
            tag(field, 2)
            writeVarint(value.bytes.size().toLong())
            bytes.write(value.bytes.toByteArray())
        }

        private fun tag(field: Int, wireType: Int) = writeVarint(((field shl 3) or wireType).toLong())

        private fun writeVarint(value: Long) {
            var v = value
            while (v and 0x7F.inv().toLong() != 0L) {
                bytes.write(((v and 0x7F) or 0x80).toInt())
                v = v ushr 7
            }
            bytes.write(v.toInt())
        }
    }
}
