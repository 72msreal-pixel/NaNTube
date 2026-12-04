package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class ChatSendException(message: String, val restricted: Boolean) : Exception(message)

private val RESTRICTION_TEXT = Regex("(?i)subscriber|member|đăng ký|thành viên")
private val NO_WEB_SESSION: String
    get() = tr(TextKey.TheAccountLoggedInWithTheCode)
private val SUBSCRIBER_ONLY_EN = Regex("(?i)subscribers?[- ]?only")
private val MEMBER_ONLY_EN = Regex("(?i)members?[- ]?only")
private val MEMBER_TEXT = Regex("(?i)member|thành viên")
private val SUBSCRIBER_TEXT = Regex("(?i)subscriber|đăng ký")

internal fun localizeRestriction(text: String): String = when {
    SUBSCRIBER_ONLY_EN.containsMatchIn(text) -> tr(TextKey.SubscriberOnlyMode)
    MEMBER_ONLY_EN.containsMatchIn(text) -> tr(TextKey.ModeForMembersOnly)
    else -> text
}

internal fun isMemberOnlyRestriction(text: String): Boolean = MEMBER_TEXT.containsMatchIn(text)

internal fun isSubscriberOnlyRestriction(text: String): Boolean = SUBSCRIBER_TEXT.containsMatchIn(text) && !isMemberOnlyRestriction(text)

data class ChatEmoji(val id: String, val shortcut: String, val url: String, val custom: Boolean)

sealed class ChatRun {
    data class Text(val text: String) : ChatRun()
    data class Emoji(val emoji: ChatEmoji) : ChatRun()
}

enum class ChatRole { NORMAL, MEMBER, MODERATOR, OWNER }

class ChatMessage(
    val id: String,
    val author: String,
    val photo: String?,
    val runs: List<ChatRun>,
    val role: ChatRole,
    val verified: Boolean,
    val badgeUrl: String?,
    val amount: String? = null,
    val channelId: String? = null,
    val menuParams: String? = null
) {
    val text: String get() = runs.joinToString("") { if (it is ChatRun.Text) it.text else (it as ChatRun.Emoji).emoji.shortcut }

    fun withMenuParams(params: String?) = ChatMessage(id, author, photo, runs, role, verified, badgeUrl, amount, channelId, params)
}

private val MENU_CHANNEL = Regex("\u0018(UC[\\w-]{22})")

private fun unwrapMenuParams(s: String): String? = runCatching {
    val raw = java.net.URLDecoder.decode(s, "UTF-8").replace('-', '+').replace('_', '/')
    String(Base64.decode(raw + "=".repeat((4 - raw.length % 4) % 4), Base64.DEFAULT), Charsets.ISO_8859_1)
}.getOrNull()

private fun menuChannelId(menuParams: String?): String? =
    menuParams?.let { unwrapMenuParams(it) }?.let { unwrapMenuParams(it) }?.let { MENU_CHANNEL.find(it)?.groupValues?.get(1) }

data class PollTally(val percent: String?, val ratio: Float)

data class ChatPollChoice(
    val text: String,
    val percent: String?,
    val ratio: Float,
    val selected: Boolean,
    val voteParams: String? = null,
    val ifSelected: PollTally? = null,
    val ifNotSelected: PollTally? = null
) {
    fun mark(chosen: Boolean): ChatPollChoice {
        val tally = (if (chosen) ifSelected else ifNotSelected) ?: return copy(selected = chosen)
        return copy(selected = chosen, percent = tally.percent, ratio = tally.ratio)
    }
}

data class ChatPoll(
    val id: String,
    val panelId: String?,
    val question: String,
    val meta: String?,
    val avatar: String?,
    val choices: List<ChatPollChoice>,
    val emojis: Map<String, String> = emptyMap(),
    val menuParams: String? = null
) {
    val voted get() = choices.any { it.selected }

    val handle get() = meta?.substringBefore(" • ")?.trim().orEmpty()

    fun asMessage(sameAuthorChannel: String?) =
        ChatMessage(id, handle.ifBlank { "?" }, avatar, listOf(ChatRun.Text(question)), ChatRole.OWNER, false, null, null, menuChannelId(menuParams) ?: sameAuthorChannel, null)

    fun summary() = "id=$id panel=$panelId voted=$voted " + choices.joinToString { "${it.text}:sel=${it.selected}:${it.percent}" }

    fun restoring(index: Int?) =
        if (index == null || voted) this else copy(choices = choices.mapIndexed { i, c -> c.mark(i == index) })

    fun choosing(params: String) = copy(choices = choices.map { it.mark(it.voteParams == params) })

    fun after(old: ChatPoll?): ChatPoll {
        if (old == null) return this
        val sameShape = old.question == question && old.choices.map { it.text } == choices.map { it.text }
        if (old.id != id && !sameShape) return this
        return copy(
            id = old.id,
            panelId = panelId ?: old.panelId,
            avatar = avatar ?: old.avatar,
            menuParams = menuParams ?: old.menuParams,
            choices = choices.mapIndexed { i, c ->
                val prev = old.choices.getOrNull(i)?.takeIf { it.text == c.text } ?: return@mapIndexed c
                val chosen = c.selected || prev.selected
                (if (chosen == c.selected) c else c.mark(chosen)).copy(voteParams = c.voteParams ?: prev.voteParams)
            }
        )
    }
}

sealed class ChatPanelEvent {
    class ShowPoll(val poll: ChatPoll) : ChatPanelEvent()
    class ClosePanel(val panelId: String?) : ChatPanelEvent()
    class Restricted(val text: String) : ChatPanelEvent()
    class Input(val sendParams: String?, val subscriberOnly: Boolean = false) : ChatPanelEvent()
}

class ChatBatch(
    val messages: List<ChatMessage>,
    val removedIds: Set<String>,
    val pinned: ChatMessage?,
    val continuation: String?,
    val waitMs: Long,
    val panelEvents: List<ChatPanelEvent> = emptyList()
) {
    var xp: String? = null

    var unpinned: Boolean = false
}

private val POINT_KEY = Regex("(?i)point|xp|score")

private fun pointsNumber(node: Any?, key: String? = null): Long? {
    when (node) {
        is Number -> if (key != null && POINT_KEY.containsMatchIn(key)) return node.toLong()
        is String -> if (key != null && POINT_KEY.containsMatchIn(key)) node.trim().replace(Regex("[.,\\s]"), "").toLongOrNull()?.let { return it }
        is JSONObject -> {
            val keys = node.keys()
            while (keys.hasNext()) { val k = keys.next(); pointsNumber(node.opt(k), k)?.let { return it } }
        }
        is JSONArray -> for (i in 0 until node.length()) pointsNumber(node.opt(i), key)?.let { return it }
    }
    return null
}

private fun findString(node: Any?, name: String): String? {
    when (node) {
        is JSONObject -> {
            (node.opt(name) as? String)?.let { return it }
            val keys = node.keys()
            while (keys.hasNext()) findString(node.opt(keys.next()), name)?.let { return it }
        }
        is JSONArray -> for (i in 0 until node.length()) findString(node.opt(i), name)?.let { return it }
    }
    return null
}

private fun xpFromEntities(updates: JSONObject?, pointsKey: String?): String? {
    pointsKey ?: return null
    val muts = updates?.optJSONObject("entityBatchUpdate")?.optJSONArray("mutations") ?: return null
    fun dec(s: String) = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
    val wanted = setOf(pointsKey, dec(pointsKey))
    for (i in 0 until muts.length()) {
        val m = muts.optJSONObject(i) ?: continue
        val ek = m.optString("entityKey")
        if (ek !in wanted && dec(ek) !in wanted) continue
        pointsNumber(m.opt("payload"))?.let { return "$it XP" }
    }
    return null
}

class ChatFilter(val continuation: String, val selected: Boolean)

data class ChatStart(
    val batch: ChatBatch,
    val emojiGroups: List<Pair<String, List<ChatEmoji>>>,
    val authed: Boolean = false,
    val anonymousPanel: Boolean = false,
    val pointsKey: String? = null,
    val filters: List<ChatFilter> = emptyList()
)

object LiveChatRepo {
    private const val WEB_VERSION = "2.20260708.00.00"
    private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36"
    private val DATA_START = Regex("(?:window\\[\"ytInitialData\"]|var ytInitialData)\\s*=\\s*(?=\\{)")

    private class Preload(val at: Long, val result: CompletableDeferred<ChatStart> = CompletableDeferred())

    private const val PRELOAD_TTL_MS = 30_000L

    private val preloads = ConcurrentHashMap<String, Preload>()

    private fun preloadKey(videoId: String, account: Account?) = "$videoId|${account?.id}"

    suspend fun preload(videoId: String, account: Account?) {
        val now = System.currentTimeMillis()
        preloads.values.removeAll { now - it.at > PRELOAD_TTL_MS }
        val key = preloadKey(videoId, account)
        val p = Preload(now).also { preloads[key] = it }
        try {
            p.result.complete(start(videoId, account))
        } catch (e: kotlinx.coroutines.CancellationException) {
            preloads.remove(key, p)
            p.result.cancel()
            throw e
        } catch (e: Exception) {
            preloads.remove(key, p)
            p.result.completeExceptionally(e)
        }
    }

    suspend fun startOrPreloaded(videoId: String, account: Account?): ChatStart {
        val p = preloads.remove(preloadKey(videoId, account))?.takeIf { System.currentTimeMillis() - it.at < PRELOAD_TTL_MS }
        if (p != null) try {
            return p.result.await()
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
        }
        return start(videoId, account)
    }

    suspend fun start(videoId: String, requested: Account? = null): ChatStart {
        val account = requested?.let { webTwin(it) ?: it }
        if (account != null) {
            try {
                val start = startFrom(authedChat(videoId, account), authed = true)
                return if (account.kind == LoginKind.CODE) withXp(withAccountPanel(start, videoId, account), videoId, account) else start
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return startFrom(anonymousChat(videoId), authed = false)
    }

    internal fun webTwin(account: Account): Account? {
        if (account.kind != LoginKind.CODE || !InnerTube.hasWebSession()) return null
        fun same(a: String?, b: String?) = !a.isNullOrBlank() && !b.isNullOrBlank() && a.trim().equals(b.trim(), ignoreCase = true)
        val web = AccountStore.accounts.filter { it.kind == LoginKind.WEB }
        return web.firstOrNull { same(it.email, account.email) }
            ?: web.firstOrNull { same(it.handle, account.handle) }
            ?: web.firstOrNull { same(it.name, account.name) }
    }

    private suspend fun withAccountPanel(start: ChatStart, videoId: String, account: Account): ChatStart {
        val b = start.batch
        suspend fun <T> attempt(block: suspend () -> T?): T? = try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val anon = attempt { anonymousChat(videoId) }
        val groups = if (start.emojiGroups.isEmpty() && anon != null) emojiGroups(anon, parseEmojis(anon)) else start.emojiGroups
        fun result(ev: ChatPanelEvent?, anonymous: Boolean) = start.copy(
            batch = ChatBatch(
                b.messages, b.removedIds, b.pinned, b.continuation, b.waitMs,
                if (ev == null) b.panelEvents else b.panelEvents.filterNot { it is ChatPanelEvent.Restricted || it is ChatPanelEvent.Input } + ev
            ).also { it.xp = b.xp },
            emojiGroups = groups, anonymousPanel = anonymous
        )
        val anonRestricted = anon?.let { parseBatch(null, null, it.optJSONObject("actionPanel")).panelEvents.filterIsInstance<ChatPanelEvent.Restricted>().firstOrNull() }
        if (anonRestricted != null) return result(anonRestricted, true)
        if (b.panelEvents.any { it is ChatPanelEvent.Restricted || it is ChatPanelEvent.Input }) return result(null, false)
        attempt {
            val root = InnerTube.commentRequest("next", JSONObject().put("videoId", videoId), account, tv = false)
            panelEvent(findKey(root, "liveChatRenderer")?.optJSONObject("actionPanel"))
        }?.let { return result(it, false) }
        b.continuation?.let { cont ->
            attempt {
                val json = accountCall("live_chat/get_live_chat", JSONObject().put("continuation", cont), account)
                panelEvent((json.dig("continuationContents", "liveChatContinuation") as? JSONObject)?.optJSONObject("actionPanel"))
            }?.let { return result(it, false) }
        }
        return result(null, false)
    }

    private fun xpOf(chat: JSONObject): Pair<String?, String?> {
        val key = findString(chat.optJSONObject("header"), "pointsEntityKey")
        return key to xpFromEntities(chat.optJSONObject("frameworkUpdates"), key)
    }

    private suspend fun withXp(start: ChatStart, videoId: String, account: Account): ChatStart {
        if (start.batch.xp != null) return start
        val got = fetchXp(videoId, account) ?: return start
        start.batch.xp = got.second
        return if (got.first != null && start.pointsKey == null) start.copy(pointsKey = got.first) else start
    }

    suspend fun fetchXp(videoId: String, requested: Account): Pair<String?, String?>? = readChat(videoId, requested)?.let { xpOf(it) }

    private suspend fun readChat(videoId: String, requested: Account): JSONObject? {
        val account = webTwin(requested) ?: requested
        return try {
            if (account.kind == LoginKind.WEB) {
                authedChat(videoId, account)
            } else {
                val root = InnerTube.commentRequest("next", JSONObject().put("videoId", videoId), account, tv = false)
                val chat = findKey(root, "liveChatRenderer") ?: return null
                root.optJSONObject("frameworkUpdates")?.let { chat.put("frameworkUpdates", it) }
                chat
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    class LeaderboardEntry(val rank: Int, val name: String, val photo: String?, val xp: String, val channelId: String? = null, val handle: String? = null)

    class Leaderboard(val rows: List<LeaderboardEntry>, val raw: String)

    private const val LEADERBOARD_TAG = "PAlive_viewer_leaderboard"

    private fun findObject(node: Any?, match: (JSONObject) -> Boolean): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (match(node)) return node
                val keys = node.keys()
                while (keys.hasNext()) findObject(node.opt(keys.next()), match)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findObject(node.opt(i), match)?.let { return it }
        }
        return null
    }

    private fun leaderboardRows(node: Any?, out: MutableList<LeaderboardEntry> = mutableListOf()): List<LeaderboardEntry> {
        when (node) {
            is JSONObject -> {
                val item = node.optJSONObject("liveLeaderboardItemViewModel")
                if (item != null) {
                    val name = ytText(item.dig("content", "liveLeaderboardItemChannelContentViewModel", "displayName"))
                    if (name != null) {
                        val rank = ytText(item.opt("rank"))?.toIntOrNull() ?: (out.size + 1)
                        val channelId = findString(item, "browseId")?.takeIf { it.startsWith("UC") }
                        val handle = findString(item, "canonicalBaseUrl")?.substringAfterLast('/')?.takeIf { it.startsWith("@") } ?: name.trim().takeIf { it.startsWith("@") }
                        out.add(LeaderboardEntry(rank, name, lastThumbnailUrl(item.dig("avatar", "avatarViewModel", "image", "sources") as? JSONArray), ytText(item.opt("points")).orEmpty(), channelId, handle))
                    }
                } else {
                    val keys = node.keys()
                    while (keys.hasNext()) leaderboardRows(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) leaderboardRows(node.opt(i), out)
        }
        return out
    }

    private val leaderboardParams = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun leaderboard(videoId: String, requested: Account): Leaderboard? {
        val key = "$videoId|${requested.id}"
        val params = leaderboardParams[key] ?: run {
            val chat = readChat(videoId, requested) ?: return null
            (findObject(chat) { it.optJSONObject("identifier")?.optString("tag") == LEADERBOARD_TAG && it.has("globalConfiguration") }
                ?.dig("globalConfiguration", "params") as? String)?.also { leaderboardParams[key] = it }
                ?: return Leaderboard(emptyList(), tr(TextKey.CanTSeeChartPanelParamsChannel))
        }
        return try {
            val res = chatWrite("get_panel", JSONObject().put("panelId", LEADERBOARD_TAG).put("params", params), webTwin(requested) ?: requested)
            val rows = leaderboardRows(res)
            if (rows.isEmpty()) leaderboardParams.remove(key)
            Leaderboard(rows, if (rows.isEmpty()) res.toString().take(6000) else "")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            leaderboardParams.remove(key)
            Leaderboard(emptyList(), tr(TextKey.GetPanelError0, e.message))
        }
    }

    private suspend fun authedChat(videoId: String, account: Account): JSONObject {
        if (account.kind == LoginKind.WEB) {
            val cookies = InnerTube.webCookieHeader() ?: throw AuthRejected()
            val headers = mutableMapOf(
                "User-Agent" to DESKTOP_UA, "Referer" to "https://www.youtube.com/watch?v=$videoId",
                "Cookie" to cookies, "Accept-Language" to LanguagePrefs.acceptHeader
            )
            headers["X-Goog-AuthUser"] = account.authUser.toString()
            val authUser = "&authuser=${account.authUser}"
            val res = Http.get("https://www.youtube.com/live_chat?is_popout=1&v=$videoId$authUser&hl=${LanguagePrefs.hl}&gl=${LanguagePrefs.gl}", headers, timeoutMs = 12_000)
            if (res.code !in 200..299) throw Exception(tr(TextKey.CannotOpenChatFrameHttp0, res.code))
            return chatFromPage(res.body)
        }
        val root = InnerTube.call("next", JSONObject().put("videoId", videoId), account)
        val chat = findKey(root, "liveChatRenderer") ?: throw Exception(tr(TextKey.ThisVideoDoesNotHaveLiveChat))
        root.optJSONObject("frameworkUpdates")?.let { chat.put("frameworkUpdates", it) }
        return chat
    }

    private suspend fun anonymousChat(videoId: String): JSONObject {
        val res = Http.get(
            "https://www.youtube.com/live_chat?is_popout=1&v=$videoId&hl=${LanguagePrefs.hl}&gl=${LanguagePrefs.gl}",
            mapOf("User-Agent" to DESKTOP_UA, "Referer" to "https://www.youtube.com/watch?v=$videoId", "Accept-Language" to LanguagePrefs.acceptHeader),
            timeoutMs = 12_000
        )
        if (res.code !in 200..299) throw Exception(tr(TextKey.CannotOpenChatFrameHttp0, res.code))
        return chatFromPage(res.body)
    }

    private fun chatFromPage(html: String): JSONObject {
        val match = DATA_START.find(html) ?: throw Exception(tr(TextKey.ThisVideoDoesNotHaveLiveChat))
        val data = try {
            JSONTokener(html.substring(match.range.last + 1)).nextValue() as? JSONObject
        } catch (_: Exception) {
            null
        } ?: throw Exception(tr(TextKey.CannotReadChatData))
        val chat = data.dig("contents", "liveChatRenderer") as? JSONObject
            ?: throw Exception(tr(TextKey.ThisVideoDoesNotHaveLiveChat))
        data.optJSONObject("frameworkUpdates")?.let { chat.put("frameworkUpdates", it) }
        return chat
    }

    private fun startFrom(chat: JSONObject, authed: Boolean): ChatStart {
        val emojis = parseEmojis(chat)
        val batch = parseBatch(chat.optJSONArray("actions"), chat.optJSONArray("continuations"), chat.optJSONObject("actionPanel"))
        var key: String? = null
        if (authed) {
            val (k, xp) = xpOf(chat)
            key = k
            batch.xp = xp
        }
        return ChatStart(batch, emojiGroups(chat, emojis), authed, pointsKey = key, filters = parseFilters(chat))
    }

    private suspend fun accountCall(endpoint: String, data: JSONObject, account: Account): JSONObject {
        if (account.kind != LoginKind.CODE) return InnerTube.commentRequest(endpoint, data, account, tv = false)
        return try {
            InnerTube.commentRequest(endpoint, data, account, tv = false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (first: Exception) {
            try {
                InnerTube.commentRequest(endpoint, data, account, tv = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                throw first
            }
        }
    }

    suspend fun poll(continuation: String, requested: Account? = null, authed: Boolean = false, pointsKey: String? = null): ChatBatch {
        val account = requested?.let { webTwin(it) ?: it }
        val json = if (authed && account != null) {
            accountCall("live_chat/get_live_chat", JSONObject().put("continuation", continuation), account)
        } else {
            val client = JSONObject().put("clientName", "WEB").put("clientVersion", WEB_VERSION).localized()
                .acceptLocale()
                .put("utcOffsetMinutes", InnerTube.utcOffsetMinutes().toString())
            val body = JSONObject().put("context", JSONObject().put("client", client).put("user", InnerTube.safetyUser()))
                .put("continuation", continuation)
            Http.postJson(
                InnerTube.BASE + "live_chat/get_live_chat?prettyPrint=false", body,
                mapOf("Origin" to InnerTube.ORIGIN, "User-Agent" to DESKTOP_UA, "X-Youtube-Client-Name" to "1", "X-Youtube-Client-Version" to WEB_VERSION)
            ).requireJson()
        }
        val c = json.dig("continuationContents", "liveChatContinuation") as? JSONObject
            ?: return ChatBatch(emptyList(), emptySet(), null, null, 5_000)
        return parseBatch(c.optJSONArray("actions"), c.optJSONArray("continuations"), c.optJSONObject("actionPanel"))
            .also { if (authed) it.xp = xpFromEntities(json.optJSONObject("frameworkUpdates") ?: c.optJSONObject("frameworkUpdates"), pointsKey) }
    }

    suspend fun send(requested: Account, sendParams: String?, fallbackParams: String?, text: String, emojis: Map<String, ChatEmoji>): ChatBatch {
        val account = webTwin(requested) ?: requested
        if (account.kind == LoginKind.CODE) throw Exception(NO_WEB_SESSION)
        if (text.isBlank() || text.length > 200) throw Exception(tr(TextKey.TheMessageIsEmptyOrLongerThan))
        val segments = JSONArray()
        var last = 0
        for (m in Regex(":[^:\\s]+:").findAll(text)) {
            val e = emojis[m.value] ?: continue
            if (m.range.first > last) segments.put(JSONObject().put("text", text.substring(last, m.range.first)))
            segments.put(JSONObject().put("emojiId", e.id))
            last = m.range.last + 1
        }
        if (last < text.length) segments.put(JSONObject().put("text", text.substring(last)))
        val candidates = listOfNotNull(sendParams, fallbackParams).distinct()
        if (candidates.isEmpty()) throw Exception(tr(TextKey.IDonTKnowTheChannelFor))
        var failure: Exception? = null
        for (params in candidates) {
            val body = JSONObject().put("params", params)
                .put("clientMessageId", java.util.UUID.randomUUID().toString())
                .put("richMessage", JSONObject().put("textSegments", segments))
            try {
                val json = chatWrite("live_chat/send_message", body, account)
                actionError(json)?.let { throw ChatSendException(localizeRestriction(it), RESTRICTION_TEXT.containsMatchIn(it)) }
                if (json.has("error")) throw Exception(tr(TextKey.YoutubeDoesNotReceiveThisMessage))
                val batch = parseBatch(json.optJSONArray("actions"), null)
                if (batch.messages.isNotEmpty()) return batch
                val echoed = findKey(json, "liveChatTextMessageRenderer")?.let { parseItem(JSONObject().put("liveChatTextMessageRenderer", it)) }
                return if (echoed != null) ChatBatch(listOf(echoed), emptySet(), null, null, 5_000L) else batch
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ChatSendException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
        }
        throw failure ?: Exception(tr(TextKey.UnableToSendMessage))
    }

    private suspend fun chatWrite(endpoint: String, body: JSONObject, account: Account, clickTracking: String? = null): JSONObject {
        var first: Exception? = null
        if (account.kind == LoginKind.WEB) {
            try {
                return InnerTube.chatWebPost(endpoint, body, account.authUser, clickTracking)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                first = e
            }
        }
        try {
            return accountCall(endpoint, body, account)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val cause = first ?: e
            if (account.kind == LoginKind.CODE && first == null) {
                throw Exception(tr(TextKey.TheAccountLoggedInWithTheCode2, cause.message))
            }
            throw cause
        }
    }

    fun localSendParams(channelId: String, videoId: String): String {
        val ids = CommentsRepository.Proto().string(1, channelId).string(2, videoId)
        val inner = CommentsRepository.encode(CommentsRepository.Proto().message(1, CommentsRepository.Proto().message(5, ids)).varint(2, 1).varint(3, 4))
        return Base64.encodeToString(inner.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun actionError(json: JSONObject): String? =
        (findKey(json, "liveChatActionErrorRenderer") ?: findKey(json, "showLiveChatActionErrorAction"))
            ?.let { ytText(it.opt("errorText")) ?: tr(TextKey.YoutubeDoesNotAcceptThisRequest) }

    enum class VoteRoute { AUTO, WEB, API }

    var voteRoute: VoteRoute
        get() = AccountStore.libraryPrefs()?.getString("vote_route", null)?.let { n -> VoteRoute.entries.firstOrNull { it.name == n } } ?: VoteRoute.AUTO
        set(v) { AccountStore.libraryPrefs()?.edit()?.putString("vote_route", v.name)?.apply() }

    suspend fun vote(requested: Account, voteParams: String, route: VoteRoute = VoteRoute.AUTO): ChatBatch {
        val account = webTwin(requested) ?: requested
        val endpoint = "live_chat/send_live_chat_vote"
        val body = JSONObject().put("params", voteParams)
        DebugLog.poll("vote request route=$route kind=${account.kind}", "endpoint=$endpoint params=$voteParams")
        val json = when (route) {
            VoteRoute.AUTO -> {
                if (account.kind == LoginKind.CODE) throw Exception(NO_WEB_SESSION)
                chatWrite(endpoint, body, account)
            }
            VoteRoute.WEB -> {
                if (account.kind != LoginKind.WEB) throw Exception(NO_WEB_SESSION)
                InnerTube.chatWebPost(endpoint, body, account.authUser, null)
            }
            VoteRoute.API -> accountCall(endpoint, body, requested)
        }
        DebugLog.poll("vote response", json)
        actionError(json)?.let { throw Exception(it) }
        val actions = json.optJSONArray("actions")
            ?: (json.dig("continuationContents", "liveChatContinuation") as? JSONObject)?.optJSONArray("actions")
        return parseBatch(actions, null)
    }

    class BlockResult(val undoParams: String?, val undoTracking: String?)

    private val BLOCK_ICONS = setOf("BLOCK", "BLOCK_USER")
    private val BLOCK_LABEL = Regex("(?i)^\\s*(block|chặn)\\b")
    private val UNBLOCK_LABEL = Regex("(?i)^\\s*(unblock|bỏ chặn|gỡ chặn)")

    private fun findMenuItem(node: Any?, icons: Set<String>, label: Regex? = null, exclude: Regex? = null): JSONObject? {
        when (node) {
            is JSONObject -> {
                val iconHit = (node.dig("icon", "iconType") as? String) in icons
                val text = ytText(node.opt("text"))
                val labelHit = label != null && text != null && label.containsMatchIn(text) && (exclude == null || !exclude.containsMatchIn(text))
                if ((iconHit || labelHit) && endpointOf(node, "moderateLiveChatEndpoint") != null) return node
                val keys = node.keys()
                while (keys.hasNext()) findMenuItem(node.opt(keys.next()), icons, label, exclude)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) findMenuItem(node.opt(i), icons, label, exclude)?.let { return it }
        }
        return null
    }

    private fun endpointOf(node: Any?, name: String): Pair<String, String?>? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(name)?.optString("params")?.ifBlank { null }?.let { return it to node.optString("clickTrackingParams").ifBlank { null } }
                val keys = node.keys()
                while (keys.hasNext()) endpointOf(node.opt(keys.next()), name)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) endpointOf(node.opt(i), name)?.let { return it }
        }
        return null
    }

    suspend fun block(requested: Account, menuParams: String): BlockResult {
        val account = webTwin(requested) ?: requested
        val menu = chatWrite("live_chat/get_item_context_menu", JSONObject().put("params", menuParams), account)
        actionError(menu)?.let { throw Exception(it) }
        val item = findMenuItem(menu, BLOCK_ICONS, BLOCK_LABEL, UNBLOCK_LABEL) ?: throw Exception(tr(TextKey.YoutubeDoesNotAllowThisPersonTo))
        val (params, tracking) = endpointOf(item, "moderateLiveChatEndpoint") ?: throw Exception(tr(TextKey.YoutubeDidNotPayThisPersonS))
        val res = chatWrite("live_chat/moderate", JSONObject().put("params", params), account, tracking)
        actionError(res)?.let { throw Exception(it) }
        val undo = endpointOf(res, "moderateLiveChatEndpoint")
        return BlockResult(undo?.first, undo?.second)
    }

    suspend fun unblock(requested: Account, menuParams: String?, undo: BlockResult?) {
        val account = webTwin(requested) ?: requested
        if (undo?.undoParams != null) {
            actionError(chatWrite("live_chat/moderate", JSONObject().put("params", undo.undoParams), account, undo.undoTracking))?.let { throw Exception(it) }
            return
        }
        if (menuParams == null) throw Exception(tr(TextKey.UnblockedOnYoutube))
        val menu = chatWrite("live_chat/get_item_context_menu", JSONObject().put("params", menuParams), account)
        val item = findMenuItem(menu, BLOCK_ICONS + "UNBLOCK", Regex("(?i)^\\s*(unblock|bỏ chặn|gỡ chặn|block|chặn)")) ?: throw Exception("Chưa gỡ chặn được trên YouTube")
        val (params, tracking) = endpointOf(item, "moderateLiveChatEndpoint") ?: throw Exception(tr(TextKey.UnblockedOnYoutube))
        actionError(chatWrite("live_chat/moderate", JSONObject().put("params", params), account, tracking))?.let { throw Exception(it) }
    }

    private fun panelEvent(panel: JSONObject?): ChatPanelEvent? {
        panel ?: return null
        findKey(panel, "pollRenderer")?.let { r ->
            val panelId = (findKey(panel, "liveChatActionPanelRenderer")?.optString("id") ?: panel.optString("id")).ifBlank { null }
            return parsePoll(r, panelId)?.let { ChatPanelEvent.ShowPoll(it) }
        }
        findKey(panel, "liveChatRestrictedParticipationRenderer")?.let { r ->
            return ChatPanelEvent.Restricted(localizeRestriction(ytText(r.opt("message")) ?: tr(TextKey.YouCannotChatAtThisTime)))
        }
        if (findKey(panel, "liveChatMessageInputRenderer") != null) {
            val hint = findKey(panel, "liveChatTextInputFieldRenderer")?.opt("placeholder")?.let { ytText(it) }
            return ChatPanelEvent.Input(
                findKey(panel, "sendLiveChatMessageEndpoint")?.optString("params")?.ifBlank { null },
                subscriberOnly = hint != null && isSubscriberOnlyRestriction(hint)
            )
        }
        return null
    }

    private fun pollTally(choice: JSONObject, suffix: String): PollTally? {
        val percent = ytText(choice.opt("votePercentage$suffix"))?.ifBlank { null }
        val ratio = choice.optDouble("voteRatio$suffix", -1.0).toFloat()
        return if (percent == null && ratio < 0f) null else PollTally(percent, ratio)
    }

    private val POLL_ACTION = Regex("(?i)poll|panel|banner")

    private fun parsePoll(r: JSONObject, panelId: String?): ChatPoll? {
        DebugLog.poll("poll renderer panelId=$panelId", r)
        val header = r.optJSONObject("header")?.optJSONObject("pollHeaderRenderer")
        val emojis = LinkedHashMap<String, String>()
        fun rich(node: Any?) = ytRichText(node).also { emojis += it.emojis }.text.ifBlank { null }
        val question = header?.let { rich(it.opt("pollQuestion")) } ?: return null
        val list = r.optJSONArray("choices")
        val choices = (0 until (list?.length() ?: 0)).mapNotNull { i ->
            val c = list?.optJSONObject(i) ?: return@mapNotNull null
            val text = rich(c.opt("text")) ?: return@mapNotNull null
            val selected = c.optBoolean("selected")
            val now = pollTally(c, "") ?: pollTally(c, if (selected) "IfSelected" else "IfNotSelected")
            ChatPollChoice(
                text = text,
                percent = now?.percent,
                ratio = now?.ratio ?: -1f,
                selected = selected,
                voteParams = findKey(c.optJSONObject("selectServiceEndpoint") ?: c, "sendLiveChatVoteEndpoint")?.optString("params")?.ifBlank { null },
                ifSelected = pollTally(c, "IfSelected"),
                ifNotSelected = pollTally(c, "IfNotSelected")
            )
        }
        if (choices.isEmpty()) return null
        return ChatPoll(
            id = r.optString("liveChatPollId").ifBlank { question },
            panelId = panelId,
            question = question,
            meta = header?.let { ytText(it.opt("metadataText")) }?.ifBlank { null },
            avatar = lastThumbnailUrl(header?.dig("thumbnail", "thumbnails") as? JSONArray),
            choices = choices,
            emojis = emojis,
            menuParams = findKey(r, "liveChatItemContextMenuEndpoint")?.optString("params")?.ifBlank { null }
        )
    }

    private fun parseBatch(actions: JSONArray?, continuations: JSONArray?, actionPanel: JSONObject? = null): ChatBatch {
        val panelEvents = ArrayList<ChatPanelEvent>()
        panelEvent(actionPanel)?.let { panelEvents += it }
        val messages = ArrayList<ChatMessage>()
        val removed = HashSet<String>()
        var pinned: ChatMessage? = null
        var unpinned = false
        for (i in 0 until (actions?.length() ?: 0)) {
            val a = actions?.optJSONObject(i) ?: continue
            if (POLL_ACTION.containsMatchIn(a.keys().asSequence().joinToString(","))) DebugLog.poll("action", a)
            a.dig("addChatItemAction", "item")?.let { item -> parseItem(item as? JSONObject)?.let { messages += it } }
            (a.dig("removeChatItemAction", "targetItemId") as? String)?.let { removed += it }
            (a.dig("showLiveChatActionPanelAction", "panelToShow") as? JSONObject)?.let { p -> panelEvent(p)?.let { panelEvents += it } }
            (a.dig("replaceLiveChatRendererAction", "replacement") as? JSONObject)?.let { p -> panelEvent(p)?.let { panelEvents += it } }
            (a.dig("updateLiveChatPollAction", "pollToUpdate", "pollRenderer") as? JSONObject)?.let { r ->
                parsePoll(r, null)?.let { panelEvents += ChatPanelEvent.ShowPoll(it) }
            }
            a.optJSONObject("closeLiveChatActionPanelAction")?.let { panelEvents += ChatPanelEvent.ClosePanel(it.optString("targetPanelId").ifBlank { null }) }
            (a.dig("addBannerToLiveChatCommand", "bannerRenderer", "liveChatBannerRenderer") as? JSONObject)?.let { banner ->
                (banner.opt("contents") as? JSONObject)?.let { parseItem(it) }?.let { msg ->
                    val menu = msg.menuParams ?: findKey(banner, "liveChatItemContextMenuEndpoint")?.optString("params")?.ifBlank { null }
                    pinned = if (menu != msg.menuParams) msg.withMenuParams(menu) else msg
                    unpinned = false
                }
            }
            if (a.has("removeBannerForLiveChatCommand")) {
                pinned = null
                unpinned = true
            }
        }
        var next: String? = null
        var wait = 5_000L
        for (i in 0 until (continuations?.length() ?: 0)) {
            val c = continuations?.optJSONObject(i) ?: continue
            val d = c.optJSONObject("invalidationContinuationData") ?: c.optJSONObject("timedContinuationData")
                ?: c.optJSONObject("reloadContinuationData") ?: continue
            next = d.optString("continuation").ifBlank { null } ?: continue
            wait = d.optLong("timeoutMs", 5_000L)
            break
        }
        return ChatBatch(messages, removed, pinned, next, wait.coerceIn(5_000L, 5_000L), panelEvents).also { it.unpinned = unpinned }
    }

    private fun parseItem(item: JSONObject?): ChatMessage? {
        item ?: return null
        val r = item.optJSONObject("liveChatTextMessageRenderer") ?: item.optJSONObject("liveChatPaidMessageRenderer") ?: return null
        val id = r.optString("id").ifBlank { return null }
        val author = ytText(r.opt("authorName")) ?: return null
        var role = ChatRole.NORMAL
        var verified = false
        var badge: String? = null
        val badges = r.optJSONArray("authorBadges")
        for (i in 0 until (badges?.length() ?: 0)) {
            val b = badges?.optJSONObject(i)?.optJSONObject("liveChatAuthorBadgeRenderer") ?: continue
            when (b.dig("icon", "iconType") as? String) {
                "OWNER" -> role = ChatRole.OWNER
                "MODERATOR" -> if (role != ChatRole.OWNER) role = ChatRole.MODERATOR
                "VERIFIED" -> verified = true
                else -> b.dig("customThumbnail", "thumbnails")?.let { t ->
                    badge = lastThumbnailUrl(t as? JSONArray)
                    if (role == ChatRole.NORMAL) role = ChatRole.MEMBER
                }
            }
        }
        val runs = ArrayList<ChatRun>()
        val parts = r.optJSONObject("message")?.optJSONArray("runs")
        for (i in 0 until (parts?.length() ?: 0)) {
            val p = parts?.optJSONObject(i) ?: continue
            val e = p.optJSONObject("emoji")
            if (e != null) {
                val emoji = toEmoji(e)
                runs.add(if (emoji != null) ChatRun.Emoji(emoji) else ChatRun.Text(e.dig("shortcuts", 0) as? String ?: ""))
            } else {
                runs.add(ChatRun.Text(p.optString("text")))
            }
        }
        return ChatMessage(
            id, author, lastThumbnailUrl(r.dig("authorPhoto", "thumbnails") as? JSONArray), runs, role, verified, badge,
            amount = ytText(r.opt("purchaseAmountText")),
            channelId = r.optString("authorExternalChannelId").ifBlank { null },
            menuParams = r.dig("contextMenuEndpoint", "liveChatItemContextMenuEndpoint", "params")?.toString()?.ifBlank { null }
        )
    }

    private fun toEmoji(e: JSONObject): ChatEmoji? {
        val url = lastThumbnailUrl(e.dig("image", "thumbnails") as? JSONArray) ?: return null
        val id = e.optString("emojiId").ifBlank { url }
        val shortcut = e.dig("shortcuts", 0) as? String ?: id
        return ChatEmoji(id, shortcut, url, e.optBoolean("isCustomEmoji"))
    }

    private fun parseFilters(chat: JSONObject): List<ChatFilter> {
        val items = chat.dig("header", "liveChatHeaderRenderer", "viewSelector", "sortFilterSubMenuRenderer", "subMenuItems") as? JSONArray ?: return emptyList()
        return (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val token = item.dig("continuation", "reloadContinuationData", "continuation") as? String ?: return@mapNotNull null
            ChatFilter(token, item.optBoolean("selected"))
        }
    }

    private fun parseEmojis(chat: JSONObject): Map<String, ChatEmoji> {
        val out = LinkedHashMap<String, ChatEmoji>()
        val list = chat.optJSONArray("emojis")
        for (i in 0 until (list?.length() ?: 0)) list?.optJSONObject(i)?.let { e -> toEmoji(e)?.let { out[it.id] = it } }
        return out
    }

    private fun emojiGroups(chat: JSONObject, emojis: Map<String, ChatEmoji>): List<Pair<String, List<ChatEmoji>>> {
        if (emojis.isEmpty()) return emptyList()
        val picker = findKey(chat.dig("actionPanel", "liveChatMessageInputRenderer"), "emojiPickerRenderer")
        val cats = picker?.optJSONArray("categories")
        val groups = ArrayList<Pair<String, List<ChatEmoji>>>()
        for (i in 0 until (cats?.length() ?: 0)) {
            val c = cats?.optJSONObject(i)?.optJSONObject("emojiPickerCategoryRenderer") ?: continue
            val ids = c.optJSONArray("emojiIds") ?: continue
            val items = (0 until ids.length()).mapNotNull { emojis[ids.optString(it)] }
            if (items.isNotEmpty()) groups += (ytText(c.opt("title")) ?: "") to items
        }
        return groups.ifEmpty { listOf("" to emojis.values.toList()) }
    }
}
