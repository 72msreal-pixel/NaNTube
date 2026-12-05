package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

data class PollResult(val percent: String?, val ratio: Float?)

data class PollChoice(
    val text: String,
    val action: String?,
    val deselectAction: String? = null,
    val result: PollResult?,
    val ifSelected: PollResult?,
    val ifNotSelected: PollResult?
)

data class PollInfo(val choices: List<PollChoice>, val votes: String?, val selected: Int?) {
    val showResults: Boolean get() = selected != null || choices.any { it.result != null }

    fun select(index: Int) = copy(
        selected = index,
        choices = choices.mapIndexed { i, c -> c.copy(result = (if (i == index) c.ifSelected else c.ifNotSelected) ?: c.result) }
    )

    /** Hủy chọn: chỉ khả dụng khi lựa chọn đang chọn có hành động hủy từ YouTube. */
    fun canDeselect(index: Int) = selected == index && choices.getOrNull(index)?.deselectAction != null

    fun deselect() = copy(selected = null)
}

class PostItem(
    val id: String,
    val author: String,
    val avatar: String?,
    val channelId: String?,
    val published: String?,
    val text: String,
    val images: List<String>,
    val video: VideoItem?,
    val poll: PollInfo?,
    val likes: String?,
    val comments: String?,
    val liked: Boolean,
    val disliked: Boolean,
    val likeAction: String?,
    val unlikeAction: String?,
    val dislikeAction: String?,
    val undislikeAction: String?,
    val detail: JSONObject?
) {
    val url: String get() = "https://www.youtube.com/post/$id"
}

class PostsPage(val items: List<PostItem>, val continuation: String?)

object PostsRepository {
    private const val FALLBACK_PARAMS = "EgVwb3N0c_IBBAoCSgA="
    private val gate = Semaphore(2)
    private val firstComments = object : LinkedHashMap<String, CommentPage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CommentPage>?) = size > 40
    }

    private val fresh = object : LinkedHashMap<String, PostItem>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PostItem>?) = size > 60
    }

    private fun cacheKey(post: PostItem, account: Account?) = post.id + "|" + (account?.id ?: "")

    private const val GUEST_PREFIX = "guest:"

    private val spares = object : LinkedHashMap<String, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 40
    }

    suspend fun page(channel: ChannelPage, token: String?, account: Account?): PostsPage {
        if (token == null) return parse(channel, browse(firstBody(channel), account))
        val guest = token.startsWith(GUEST_PREFIX)
        val raw = token.removePrefix(GUEST_PREFIX)
        val user = if (guest) null else account

        val json = browse(JSONObject().put("continuation", raw), user)
        val page = parse(channel, json)
        if (page.items.isNotEmpty() || page.continuation != null) return if (guest) page.asGuest() else page

        val others = synchronized(spares) { spares[raw] }.orEmpty()
        val retries = others.map { it to user } + if (user != null) (listOf(raw) + others).map { it to null } else emptyList()
        for ((next, who) in retries) {
            val retry = try {
                parse(channel, browse(JSONObject().put("continuation", next), who))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            if (retry.items.isNotEmpty()) return if (who == null) retry.asGuest() else retry
        }
        if (guest) return page
        return parse(channel, browse(firstBody(channel), null)).asGuest()
    }

    suspend fun home(token: String?, account: Account?): PostsPage {
        val body = if (token == null) JSONObject().put("browseId", "FEwhat_to_watch")
        else JSONObject().put("continuation", token)
        val json = browse(body, account)
        val items = (findAllKeys(json, "backstagePostRenderer") + findAllKeys(json, "postRenderer"))
            .mapNotNull { parsePost(it, "", null, null) }
            .distinctBy { it.id }
        val next = findAllKeys(json, "continuationItemRenderer").asReversed().firstNotNullOfOrNull(::continuationToken)
        return PostsPage(items, next)
    }

    private fun firstBody(channel: ChannelPage) =
        JSONObject().put("browseId", channel.id).put("params", channel.postsParams ?: FALLBACK_PARAMS)

    private fun PostsPage.asGuest() = PostsPage(items, continuation?.let { GUEST_PREFIX + it })

    private fun continuationToken(item: JSONObject): String? =
        findKey(item, "continuationCommand")?.optString("token")?.ifBlank { null }

    private fun siblingTokens(node: Any?, out: MutableList<String>) {
        if (node is JSONObject) {
            for (key in node.keys()) siblingTokens(node.opt(key), out)
        } else if (node is JSONArray) {
            val entries = (0 until node.length()).mapNotNull(node::optJSONObject)
            if (entries.any { it.has("backstagePostThreadRenderer") || it.has("backstagePostRenderer") }) {
                entries.mapNotNull { it.optJSONObject("continuationItemRenderer") }
                    .mapNotNullTo(out, ::continuationToken)
            }
            for (i in 0 until node.length()) siblingTokens(node.opt(i), out)
        }
    }

    private suspend fun browse(body: JSONObject, account: Account?): JSONObject {
        if (account == null) return InnerTube.call("browse", body, null)
        return try {
            InnerTube.call("browse", body, account, asWeb = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            InnerTube.call("browse", body, null)
        }
    }

    private fun parse(channel: ChannelPage, json: JSONObject): PostsPage {
        val posts = ArrayList<JSONObject>()
        for (thread in findAllKeys(json, "backstagePostThreadRenderer")) {
            thread.optJSONObject("post")?.optJSONObject("backstagePostRenderer")?.let(posts::add)
        }
        if (posts.isEmpty()) posts.addAll(findAllKeys(json, "backstagePostRenderer"))
        val items = posts.mapNotNull { parsePost(it, channel.name, channel.id, channel.avatar) }.distinctBy { it.id }
        val renderers = findAllKeys(json, "continuationItemRenderer")
        val siblings = ArrayList<String>().also { siblingTokens(json, it) }
        val candidates = (siblings.asReversed() + renderers.asReversed().mapNotNull(::continuationToken)).distinct()
        val token = candidates.firstOrNull()
        if (token != null) synchronized(spares) { spares[token] = candidates.drop(1) }
        return PostsPage(items, token)
    }

    private fun uncropped(url: String): String {
        if (!url.contains("ggpht.com") && !url.contains("googleusercontent.com")) return url
        val i = url.indexOf('=')
        return if (i > 0) url.substring(0, i) + "=s1600" else url
    }

    private fun pollResult(choice: JSONObject, suffix: String): PollResult? {
        val percent = ytText(choice.opt("votePercentage$suffix"))
        val ratio = choice.optDouble("voteRatio$suffix", Double.NaN).takeUnless { it.isNaN() }?.toFloat()
        return if (percent == null && ratio == null) null else PollResult(percent, ratio)
    }

    private fun parsePoll(poll: JSONObject): PollInfo {
        val raw = poll.optJSONArray("choices")?.let { arr -> (0 until arr.length()).mapNotNull(arr::optJSONObject) }.orEmpty()
        val choices = raw.map { c ->
            PollChoice(
                text = ytText(c.opt("text")).orEmpty(),
                action = findKey(c.opt("selectServiceEndpoint"), "performCommentActionEndpoint")?.optString("action")?.ifBlank { null },
                deselectAction = findKey(c.opt("deselectServiceEndpoint"), "performCommentActionEndpoint")?.optString("action")?.ifBlank { null },
                result = pollResult(c, ""),
                ifSelected = pollResult(c, "IfSelected"),
                ifNotSelected = pollResult(c, "IfNotSelected")
            )
        }
        val selected = raw.indexOfFirst { it.optBoolean("selected") || it.optBoolean("isSelected") }.takeIf { it >= 0 }
        return PollInfo(choices, ytText(poll.opt("totalVotes")), selected)
    }

    private fun parsePost(p: JSONObject, fallbackName: String, fallbackId: String?, fallbackAvatar: String?): PostItem? {
        val id = p.optString("postId").ifBlank { return null }
        val buttons = p.dig("actionButtons", "commentActionButtonsRenderer") as? JSONObject
        fun toggle(button: String, key: String): String? {
            val endpoint = buttons.dig(button, "toggleButtonRenderer", key) as? JSONObject
            val authenticated = endpoint?.dig("authDeterminedCommand", "authenticatedCommand") ?: endpoint
            return findKey(authenticated, "performCommentActionEndpoint")?.optString("action")?.ifBlank { null }
        }
        val voteStatus = p.optString("voteStatus")
        val disliked = voteStatus == "DISLIKE" || voteStatus == "DISLIKED" ||
            buttons.dig("dislikeButton", "toggleButtonRenderer", "isToggled") == true
        val liked = !disliked && (voteStatus == "LIKE" || voteStatus == "LIKED" ||
            buttons.dig("likeButton", "toggleButtonRenderer", "isToggled") == true)

        val author = ytText(p.opt("authorText")) ?: fallbackName
        val authorId = (p.dig("authorEndpoint", "browseEndpoint", "browseId") as? String)?.takeIf { it.startsWith("UC") } ?: fallbackId
        val avatar = lastThumbnailUrl(p.dig("authorThumbnail", "thumbnails")) ?: fallbackAvatar

        val attachment = p.optJSONObject("backstageAttachment")
        val images = ArrayList<String>()
        fun image(renderer: JSONObject?) {
            lastThumbnailUrl(renderer.dig("image", "thumbnails"))?.let { images.add(uncropped(it)) }
        }
        image(attachment?.optJSONObject("backstageImageRenderer"))
        attachment?.optJSONObject("postMultiImageRenderer")?.optJSONArray("images")?.let { arr ->
            for (i in 0 until arr.length()) image(arr.optJSONObject(i)?.optJSONObject("backstageImageRenderer"))
        }
        val video = attachment?.optJSONObject("videoRenderer")?.let { v ->
            val vid = v.optString("videoId").ifBlank { null } ?: return@let null
            VideoItem(
                id = vid,
                title = ytText(v.opt("title")) ?: "",
                channel = author,
                duration = ytText(v.opt("lengthText")),
                views = ytText(v.opt("viewCountText")),
                isShort = false,
                channelId = authorId,
                avatar = avatar,
                published = ytText(v.opt("publishedTimeText"))
            )
        }
        val poll = attachment?.optJSONObject("pollRenderer")?.let(::parsePoll)?.takeIf { it.choices.isNotEmpty() }

        val reply = buttons.dig("replyButton", "buttonRenderer") as? JSONObject
        val browse = findKey(reply?.opt("navigationEndpoint"), "browseEndpoint")
        val detail = browse?.optString("browseId")?.ifBlank { null }?.let { browseId ->
            JSONObject().put("browseId", browseId).also { body ->
                browse.optString("params").ifBlank { null }?.let { body.put("params", it) }
            }
        }

        return PostItem(
            id = id,
            author = author,
            avatar = avatar,
            channelId = authorId,
            published = ytText(p.opt("publishedTimeText")),
            text = ytText(p.opt("contentText")).orEmpty(),
            images = images,
            video = video,
            poll = poll,
            likes = ytText(p.opt("voteCount"))?.takeUnless { it == "0" },
            comments = ytText(reply?.opt("text"))?.takeUnless { it == "0" },
            liked = liked,
            disliked = disliked,
            likeAction = toggle("likeButton", "defaultServiceEndpoint"),
            unlikeAction = toggle("likeButton", "toggledServiceEndpoint"),
            dislikeAction = toggle("dislikeButton", "defaultServiceEndpoint"),
            undislikeAction = toggle("dislikeButton", "toggledServiceEndpoint"),
            detail = detail
        )
    }

    suspend fun comments(post: PostItem, account: Account?): CommentPage {
        val key = cacheKey(post, account)
        synchronized(firstComments) { firstComments[key] }?.let { return it }
        val page = gate.withPermit { loadComments(post, account) }
        synchronized(firstComments) { firstComments[key] = page }
        return page
    }

    private suspend fun loadComments(post: PostItem, account: Account?): CommentPage {
        if (account == null) return readComments(post, null)
        val signed = try {
            readComments(post, account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            try {
                return readComments(post, null)
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                throw e
            }
        }
        if (signed.items.isNotEmpty()) return signed
        return try {
            readComments(post, null).takeIf { it.items.isNotEmpty() } ?: signed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            signed
        }
    }

    private suspend fun readComments(post: PostItem, account: Account?): CommentPage {
        val detail = post.detail ?: resolve(post.id)
            ?: throw IllegalStateException(tr(TextKey.UnableToLoadComments))
        val json = browse(detail, account)
        if (account != null) rememberFresh(post, json)
        val candidates = CommentsRepository.tokenCandidates(json)
        if (candidates.isEmpty()) throw IllegalStateException(tr(TextKey.ThereAreNoCommentsYet))
        var best: CommentPage? = null
        for (token in candidates) {
            val page = try {
                walk(token, account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            if (page.items.isNotEmpty()) return if (page.total != null) page else page.copy(total = post.comments)
            if (best == null) best = page
        }
        val page = best ?: throw IllegalStateException(tr(TextKey.ThereAreNoCommentsYet))
        return if (page.total != null) page else page.copy(total = post.comments)
    }

    private suspend fun walk(first: String, account: Account?): CommentPage {
        var page = fetch(first, account)
        val tried = hashSetOf(first)
        var hops = 0
        while (page.items.isEmpty() && hops < 4) {
            val next = (listOfNotNull(page.token) + page.sorts.map { it.token }).firstOrNull { it !in tried } ?: break
            tried.add(next)
            hops++
            val following = try {
                fetch(next, account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            page = following.copy(
                total = following.total ?: page.total,
                sorts = following.sorts.ifEmpty { page.sorts },
                createParams = following.createParams ?: page.createParams
            )
        }
        return page
    }

    private suspend fun fetch(token: String, account: Account?): CommentPage {
        val routes = buildList {
            if (account != null) add(3)
            add(4)
            add(-1)
            add(0)
            if (account != null) add(1)
            if (account?.kind == LoginKind.CODE) add(2)
        }
        var best: CommentPage? = null
        var failure: Exception? = null
        for (route in routes) {
            try {
                val page = CommentsRepository.probe(token, account, route).page
                if (page.items.isNotEmpty()) return page
                if (best == null) best = page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }
        return best ?: throw (failure ?: IllegalStateException(tr(TextKey.UnableToLoadComments)))
    }

    private fun rememberFresh(post: PostItem, json: JSONObject): PostItem? {
        val renderer = findAllKeys(json, "backstagePostRenderer").firstOrNull { it.optString("postId") == post.id } ?: return null
        val item = parsePost(renderer, post.author, post.channelId, post.avatar) ?: return null
        synchronized(fresh) { fresh[post.id] = item }
        return item
    }

    private suspend fun detailPost(post: PostItem, account: Account): PostItem? {
        val detail = post.detail ?: resolve(post.id) ?: return null
        return rememberFresh(post, browse(detail, account))
    }

    suspend fun poll(post: PostItem, account: Account): PollInfo? = detailPost(post, account)?.poll

    suspend fun votePoll(account: Account, post: PostItem, current: PollInfo, index: Int): PollInfo? {
        val action = current.choices[index].action
            ?: poll(post, account)?.choices?.getOrNull(index)?.action
            ?: throw IllegalStateException(tr(TextKey.YoutubeHasNotYetGrantedThisAction))
        CommentsRepository.performPostAction(account, action)
        return poll(post, account)
    }

    suspend fun unvotePoll(account: Account, post: PostItem, current: PollInfo, index: Int): PollInfo? {
        val action = current.choices.getOrNull(index)?.deselectAction
            ?: poll(post, account)?.choices?.getOrNull(index)?.deselectAction
            ?: throw IllegalStateException(tr(TextKey.YoutubeHasNotYetGrantedThisAction))
        CommentsRepository.performPostAction(account, action)
        return poll(post, account)
    }

    private suspend fun resolve(postId: String): JSONObject? {
        val json = InnerTube.call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/post/$postId"), null)
        val endpoint = findKey(json, "browseEndpoint") ?: return null
        val browseId = endpoint.optString("browseId").ifBlank { return null }
        return JSONObject().put("browseId", browseId).also { body ->
            endpoint.optString("params").ifBlank { null }?.let { body.put("params", it) }
        }
    }

    fun forget(postId: String) {
        synchronized(firstComments) { firstComments.keys.removeAll { it.startsWith("$postId|") } }
    }

    private fun voteKey(post: PostItem, like: Boolean, turnOn: Boolean): String? = when {
        like && turnOn -> post.likeAction
        like -> post.unlikeAction
        turnOn -> post.dislikeAction
        else -> post.undislikeAction
    }

    suspend fun vote(account: Account, post: PostItem, like: Boolean, turnOn: Boolean) {
        var key = voteKey(post, like, turnOn)
        if (key == null) key = synchronized(fresh) { fresh[post.id] }?.let { voteKey(it, like, turnOn) }
        if (key == null) key = detailPost(post, account)?.let { voteKey(it, like, turnOn) }
        CommentsRepository.performPostAction(account, key ?: throw IllegalStateException(tr(TextKey.YoutubeHasNotYetGrantedThisAction)))
    }
}
