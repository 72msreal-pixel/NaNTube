package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener

private const val SAFARI_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
    "(KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)"
private const val TIZEN_UA = "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 " +
    "(KHTML, like Gecko) Version/2.4.0 TV Safari/538.1"
private const val VISION_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
    "(KHTML, like Gecko) Version/26.0 Safari/605.1.15"
private const val VR_UA = "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
    "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

private const val WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36"
private const val MWEB_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Mobile Safari/537.36"

private const val IOS_UA = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
private const val ANDROID_UA = "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip"
private const val REEL_URL = "https://youtubei.googleapis.com/youtubei/v1/reel/reel_item_watch?prettyPrint=false"

private const val EMBED_REFERER = "https://www.reddit.com/"
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val CONFIG_START = Regex("ytcfg\\.set\\(\\s*(?=\\{)")

private class EmbedIdentity(val visitor: String, val flags: String)

private const val CIPHER_ERROR = "nanCipherError"
private const val CIPHER_BUDGET_MS = 45_000L

internal class PlaybackAnswer(val source: PlaybackSource, val json: JSONObject) {
    val streamingData: JSONObject get() = json.getJSONObject("streamingData")

    fun missingReason(fallback: String): String = json.optString(CIPHER_ERROR).ifBlank { fallback }
}

internal class PlaybackRefusals {
    private val reasons = mutableListOf<String>()

    fun add(source: PlaybackSource, why: String) {
        reasons += "${source.name}: $why"
    }

    fun note(why: String) {
        reasons += why
    }

    override fun toString() = reasons.joinToString("; ").ifBlank { tr(TextKey.NoBroadcastData) }

    fun failure(action: String) = IOException(tr(TextKey.YoutubeDoesNotAllowThisVideo0, action, this))
}

internal enum class PlaybackSource(
    private val clientName: String,
    private val clientId: String,
    private val clientVersion: String,
    private val userAgent: String,
    private val browser: Pair<String, String>?,
    private val device: List<Pair<String, String>>,
    private val supportXhr: Boolean,
    private val cipher: Boolean,
    private val budgetMs: Long,
    internal val identityBound: Boolean = false,
    internal val token: Boolean = false,
    private val reel: Boolean = false
) {
    VISIONOS(
        "VISIONOS", "101", "1.02", VISION_UA, "Safari" to "605.1.15",
        listOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice17,1", "osName" to "visionOS", "osVersion" to "26.5.23O471"),
        supportXhr = true, cipher = false, budgetMs = 7_000, identityBound = true
    ),
    TV_TIZEN(
        "TVHTML5", "7", "5.20260707", TIZEN_UA, "Safari" to "538.1",
        listOf("deviceMake" to "Samsung", "deviceModel" to "SmartTV", "osName" to "Tizen", "osVersion" to "2.4.0"),
        supportXhr = false, cipher = true, budgetMs = CIPHER_BUDGET_MS
    ),
    WEB_EMBED(
        "WEB_EMBEDDED_PLAYER", "56", "2.20260708.00.00", SAFARI_UA, "Safari" to "605.1.15",
        emptyList(), supportXhr = false, cipher = true, budgetMs = CIPHER_BUDGET_MS
    ),
    ANDROID_VR(
        "ANDROID_VR", "28", "1.65.10", VR_UA, null,
        listOf("androidSdkVersion" to "32", "osName" to "Android", "osVersion" to "12L", "deviceModel" to "Quest 3", "deviceMake" to "Oculus"),
        supportXhr = true, cipher = false, budgetMs = 7_000, identityBound = true
    ),
    IOS(
        "iOS", "5", "21.26.4", IOS_UA, null,
        listOf("deviceModel" to "iPhone16,2", "osVersion" to "18.3.2.22D82"),
        supportXhr = true, cipher = false, budgetMs = 7_000
    ),
    ANDROID_REEL(
        "ANDROID", "3", "21.26.364", ANDROID_UA, null,
        listOf("androidSdkVersion" to "30", "osName" to "Android", "osVersion" to "11"),
        supportXhr = true, cipher = false, budgetMs = 7_000, reel = true
    ),
    MWEB(
        "MWEB", "2", "2.20260708.05.00", MWEB_UA, "Chrome" to "147.0.0.0",
        emptyList(), supportXhr = true, cipher = true, budgetMs = CIPHER_BUDGET_MS, identityBound = true, token = true
    ),
    WEB(
        "WEB", "1", "2.20260708.00.00", WEB_UA, "Chrome" to "147.0.0.0",
        emptyList(), supportXhr = true, cipher = true, budgetMs = CIPHER_BUDGET_MS, identityBound = true, token = true
    ),
    WEB_SAFARI(
        "WEB", "1", "2.20260708.00.00", SAFARI_UA, "Safari" to "605.1.15",
        emptyList(), supportXhr = true, cipher = true, budgetMs = CIPHER_BUDGET_MS, identityBound = true, token = true
    );

    internal val sabrClient: Array<String?>
        get() = arrayOf(clientName, clientVersion, device.firstOrNull { it.first == "osName" }?.second, device.firstOrNull { it.first == "osVersion" }?.second)

    private val usable get() = (!cipher || PlayerJs.supported()) && (!token || PoToken.usable())

    private fun unusableReason(): String =
        if (cipher && !PlayerJs.supported()) tr(TextKey.TheDeviceDoesNotHaveJavascriptsandboxTo) else PoToken.unusableReason()

    private suspend fun load(context: Context, carrier: Account?, videoId: String): JSONObject {
        require(VIDEO_ID.matches(videoId)) { tr(TextKey.InvalidVideoId) }
        val embed = if (this == WEB_EMBED) embedIdentity(videoId) else null
        val player = if (cipher) PlayerJs.get() else null
        val visitor = embed?.visitor ?: if (identityBound) PlaybackIdentity.visitor() else InnerTube.visitorData()
        val sts = player?.sts ?: PlayerJs.cachedSts()
        val pot = if (token) {
            if (visitor.isNullOrEmpty()) throw IOException(tr(TextKey.ThereIsNoVisitordataToAttachThe))
            PoToken.forVideo(context, visitor, videoId)
        } else null

        val headers = mutableMapOf(
            "User-Agent" to userAgent,
            "X-Youtube-Client-Name" to clientId, "X-Youtube-Client-Version" to clientVersion
        )
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
        if (!reel) headers["Origin"] = InnerTube.ORIGIN
        val account = carrier?.takeIf { this == TV_TIZEN }
        headers += InnerTube.authHeaders(account)

        val url = if (reel) REEL_URL else InnerTube.BASE + "player?prettyPrint=false"
        val request = body(videoId, visitor, sts, embed, pot)
        var response = Http.postJson(url, request, headers)
        if (response.code == 401 && account != null) {
            headers += InnerTube.authHeaders(account.copy(expiresAt = 0L))
            response = Http.postJson(url, request, headers)
        }
        val answer = response.requireJson()
        val json = if (reel) answer.optJSONObject("playerResponse") ?: throw IOException(tr(TextKey.NoPlayerresponse)) else answer
        val status = json.dig("playabilityStatus", "status")
        if (player != null && status == "OK") {
            json.optJSONObject("streamingData")?.let { data ->
                PlayerJs.normalize(context, player, data)?.let { json.put(CIPHER_ERROR, it) }
                if (pot != null) {
                    val manifestPot = try {
                        PoToken.forSession(context, visitor!!)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    PoToken.apply(data, pot, manifestPot)
                }
            }
        } else if (token && status == "LOGIN_REQUIRED") {
            PoToken.invalidate()
        }
        return json
    }

    private fun body(videoId: String, visitor: String?, sts: Int?, embed: EmbedIdentity?, pot: String?): JSONObject {
        val client = JSONObject()
            .put("clientName", clientName).put("clientVersion", clientVersion)
            .put("clientScreen", "WATCH").put("userAgent", userAgent)
        browser?.let { client.put("browserName", it.first).put("browserVersion", it.second) }
        device.forEach { client.put(it.first, it.second) }
        client.acceptLocale()
            .put("utcOffsetMinutes", InnerTube.utcOffsetMinutes().toString())
        if (!visitor.isNullOrEmpty()) client.put("visitorData", visitor)

        val context = JSONObject().put("client", client).put("user", InnerTube.safetyUser())
        if (this == WEB_EMBED) context.put("thirdParty", JSONObject().put("embedUrl", EMBED_REFERER))

        val body = JSONObject().put("context", context)
        if (sts != null) {
            val content = JSONObject()
                .put("html5Preference", "HTML5_PREF_WANTS").put("lactMilliseconds", 60000)
                .put("isInlinePlaybackNoAd", true).put("signatureTimestamp", sts)
            embed?.let { content.put("encryptedHostFlags", it.flags) }
            body.put("playbackContext", JSONObject().put("contentPlaybackContext", content)
                .put("devicePlaybackCapabilities", JSONObject().put("supportsVp9Encoding", true).put("supportXhr", supportXhr)))
        }
        if (pot != null) body.put("serviceIntegrityDimensions", JSONObject().put("poToken", pot))
        val video = if (reel) JSONObject().also { body.put("playerRequest", it) } else body
        video.put("racyCheckOk", true).put("contentCheckOk", true)
            .put("videoId", videoId).put("cpn", InnerTube.randomId(16))
        return body
    }

    private suspend fun embedIdentity(videoId: String): EmbedIdentity {
        val res = Http.get("${InnerTube.ORIGIN}/embed/$videoId?html5=1", mapOf("User-Agent" to userAgent, "Referer" to EMBED_REFERER))
        if (res.code !in 200..299) throw IOException(tr(TextKey.EmbeddedPageHttp0, res.code))
        val config = JSONObject()
        for (match in CONFIG_START.findAll(res.body)) {
            val value = try {
                JSONTokener(res.body.substring(match.range.last + 1)).nextValue() as? JSONObject
            } catch (_: org.json.JSONException) {
                null
            }
            if (value != null) for (key in value.keys()) config.put(key, value.opt(key))
        }
        val visitor = (config.opt("VISITOR_DATA") as? String)
            ?: (config.dig("INNERTUBE_CONTEXT", "client", "visitorData") as? String)
        val flags = config.dig("WEB_PLAYER_CONTEXT_CONFIGS", "WEB_PLAYER_CONTEXT_CONFIG_ID_EMBEDDED_PLAYER", "encryptedHostFlags") as? String
        if (visitor.isNullOrBlank() || flags.isNullOrBlank()) throw IOException(tr(TextKey.TheEmbeddedPageIsMissingPlaybackConfiguration))
        return EmbedIdentity(visitor, flags)
    }

    private suspend fun ask(context: Context, carrier: Account?, videoId: String, refusals: PlaybackRefusals): JSONObject? {
        val json = try {
            withTimeoutOrNull(budgetMs) { load(context, carrier, videoId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            refusals.add(this, e.message ?: tr(TextKey.CannotConnect))
            return null
        }
        if (json == null) refusals.add(this, tr(TextKey.MoreThan0SecondsWithoutReply, budgetMs / 1000))
        return json
    }

    companion object {
        private const val WINNER_HINT_MS = 30L * 60 * 1000
        @Volatile private var walledWinner: PlaybackSource? = null
        @Volatile private var walledWinnerAt = 0L

        private fun order(signedIn: Boolean, last: Set<String>, webLast: Boolean): List<PlaybackSource> =
            (if (signedIn) entries else listOf(VISIONOS, WEB_EMBED, TV_TIZEN) + entries.drop(3))
                .filter { it.usable }.sortedBy { it.name in last }
                .let { ordered ->
                    val hint = walledWinner?.takeIf { System.currentTimeMillis() - walledWinnerAt < WINNER_HINT_MS && it.name !in last }
                    if (hint == null || hint !in ordered) ordered else listOf(hint) + ordered.filter { it != hint }
                }
                .let { ordered -> if (webLast) ordered.sortedBy { it.token } else ordered }

        suspend fun <T : Any> walk(
            context: Context,
            account: Account?,
            videoId: String,
            last: Set<String> = emptySet(),
            refusals: PlaybackRefusals = PlaybackRefusals(),
            probeOnly: Boolean = false,
            allowLive: Boolean = false,
            accept: suspend (PlaybackAnswer) -> T?
        ): T? {
            val carrier = account?.takeIf { it.kind == LoginKind.CODE }
            val network = NetworkMemory.key(context)
            val routeUsable = carrier == null || AccountRoute.usable(network, videoId)
            fun allowed(source: PlaybackSource) = source.usable && (routeUsable || source != TV_TIZEN)
            val walled = BotWall.plan(network, carrier != null, routeUsable, videoId)
            val queue = ArrayDeque(
                (walled ?: order(carrier != null, last + PlaybackIdentity.walledSources(), BotWall.webLast(network)))
                    .filter(::allowed)
            )
            if (walled != null) refusals.note(tr(TextKey.YoutubeIsBlockingRobotsOnThisNetwork))
            if (!routeUsable) refusals.add(TV_TIZEN, tr(TextKey.TakeABreakFor30MinutesBecause))
            var shortened = walled != null
            val challenged = HashSet<PlaybackSource>()
            entries.filterNot { it.usable }.forEach { refusals.add(it, it.unusableReason()) }
            val asked = HashSet<PlaybackSource>()
            while (true) {
                val source = queue.removeFirstOrNull() ?: return null
                asked += source
                val bearer = carrier?.takeIf { source == TV_TIZEN }
                val anonymousRoute = carrier == null && source == TV_TIZEN
                if (walled != null) BotWall.sent(network, source, videoId)
                val json = source.ask(context, carrier, videoId, refusals)
                if (json == null) {
                    if (anonymousRoute) BotWall.refuseAnonymousRoute(network)
                    continue
                }
                if (!probeOnly && json.dig("videoDetails", "isUpcoming") == true) {
                    throw IOException(if (allowLive) tr(TextKey.TheLiveStreamHasnTStartedYet) else tr(TextKey.TheVideoIsOrIsAboutTo))
                }
                if (!probeOnly && !allowLive && json.dig("videoDetails", "isLive") == true) {
                    throw IOException(tr(TextKey.TheVideoIsOrIsAboutTo))
                }
                val status = json.dig("playabilityStatus", "status") as? String
                if (status != "OK") {
                    val detail = json.dig("playabilityStatus", "reason") as? String
                    refusals.add(source, listOfNotNull(status, detail).joinToString(" - ").ifBlank { tr(TextKey.NoBroadcastData) })
                    if (anonymousRoute) BotWall.refuseAnonymousRoute(network)
                    if (bearer != null) {
                        if (BotCheck.isChallenge(status, detail) || BotCheck.isReloadPage(status, detail)) {
                            AccountRoute.fail(network, videoId)
                        }
                    } else if (BotCheck.isChallenge(status, detail)) {
                        challenged += source
                        if (BotWall.note(network, videoId, challenged, source) && !shortened) {
                            shortened = true
                            val plan = BotWall.plan(network, carrier != null, routeUsable, videoId).orEmpty()
                            queue.clear()
                            queue.addAll(plan.filter { allowed(it) && it !in asked })
                            continue
                        }
                    }
                    if (carrier != null && source != TV_TIZEN && status == "LOGIN_REQUIRED" && queue.remove(TV_TIZEN)) {
                        queue.addFirst(TV_TIZEN)
                    }
                    val admitTv = walled == null && carrier == null && source != WEB_EMBED && status == "UNPLAYABLE"
                    if (admitTv && allowed(TV_TIZEN) && TV_TIZEN !in asked) {
                        queue.remove(TV_TIZEN)
                        queue.addFirst(TV_TIZEN)
                    }
                    continue
                }
                if (!probeOnly && json.optJSONObject("streamingData") == null) {
                    refusals.add(source, tr(TextKey.NoStreamingdata))
                    continue
                }
                val answer = PlaybackAnswer(source, json)
                if (bearer != null && BotCheck.isSabrOnly(answer)) AccountRoute.fail(network, videoId)
                accept(answer)?.let {
                    if (bearer == null && source != TV_TIZEN) BotWall.clear(network)
                    if (source.token) {
                        BotWall.clearWebLast(network)
                        walledWinner = source
                        walledWinnerAt = System.currentTimeMillis()
                    } else if (walledWinner != null && carrier == null) {
                        walledWinner = null
                    }
                    return it
                }
            }
        }
    }
}
