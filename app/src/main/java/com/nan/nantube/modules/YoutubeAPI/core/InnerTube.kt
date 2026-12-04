package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.webkit.CookieManager
import com.nan.nantube.data.general.GeneralPrefs
import java.security.MessageDigest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

class AuthRejected : Exception(tr(TextKey.TheLoginSessionIsNoLongerValid))

object InnerTube {
    internal const val BASE = "https://www.youtube.com/youtubei/v1/"
    private const val WEB_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    /** [allowEmpty]: phản hồi 2xx không có thân (YouTube hay trả vậy khi thích / bỏ thích) coi là `{}` thay vì lỗi. */
    suspend fun call(endpoint: String, extra: JSONObject, account: Account?, asWeb: Boolean = false, allowEmpty: Boolean = false): JSONObject {
        if (account?.kind == LoginKind.WEB) return webAccountCall(endpoint, extra, account, allowEmpty)
        val tv = account?.kind == LoginKind.CODE && !asWeb
        val body = JSONObject(extra.toString())
        val headers = HashMap<String, String>()
        var url = BASE + endpoint + "?prettyPrint=false"
        if (tv) {
            val visitor = visitorData()
            body.put("context", JSONObject().put("client", mtTvClient(visitor)).put("user", safetyUser()))
            headers["User-Agent"] = MT_TV_UA
            headers["X-YouTube-Client-Name"] = "7"
            headers["X-YouTube-Client-Version"] = MT_TV_VERSION
            if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
            headers.putAll(bearerHeaders(account!!))
        } else {
            body.put("context", guestContext())
            url += "&key=$WEB_KEY"
            headers["Origin"] = ORIGIN
            headers["X-YouTube-Client-Name"] = "1"
            headers["X-YouTube-Client-Version"] = MT_WEB_VERSION
            if (account?.kind == LoginKind.CODE) headers.putAll(bearerHeaders(account))
        }

        val res = Http.postJson(url, body, headers)
        if (res.code == 401 || (tv && res.code == 403)) throw AuthRejected()
        if (allowEmpty && res.code in 200..299 && res.body.isBlank()) return JSONObject()
        return res.requireJson()
    }


    /** The ANDROID client is the only one that returns comment channel guidelines. */
    internal suspend fun callAndroid(endpoint: String, extra: JSONObject): JSONObject {
        val version = "20.10.38"
        val ua = "com.google.android.youtube/$version (Linux; U; Android 14) gzip"
        val client = JSONObject().put("clientName", "ANDROID").put("clientVersion", version)
            .put("androidSdkVersion", 34).put("osName", "Android").put("osVersion", "14")
            .put("platform", "MOBILE").put("userAgent", ua).localized()
        val body = JSONObject(extra.toString())
            .put("context", JSONObject().put("client", client).put("user", safetyUser()))
            .put("racyCheckOk", true).put("contentCheckOk", true)
        val headers = mapOf("User-Agent" to ua, "X-YouTube-Client-Name" to "3", "X-YouTube-Client-Version" to version, "Origin" to ORIGIN)
        return Http.postJson(BASE + endpoint + "?prettyPrint=false&key=$WEB_KEY", body, headers).requireJson()
    }

    internal fun hasWebSession(): Boolean =
        rawCookies(ORIGIN)?.let { mtAuthorization(it, System.currentTimeMillis() / 1000, ORIGIN) != null } == true

    internal suspend fun chatWebPost(endpoint: String, body: JSONObject, authUser: Int, clickTracking: String? = null): JSONObject {
        require(endpoint.matches(Regex("[a-z_]+(?:/[a-z_]+)*")))
        val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
        val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
        val visitor = visitorData()
        val client = JSONObject().put("clientName", "WEB").put("clientVersion", MT_WEB_VERSION)
            .localized()
        if (!visitor.isNullOrEmpty()) client.put("visitorData", visitor)
        val context = JSONObject().put("client", client)
        if (!clickTracking.isNullOrBlank()) context.put("clickTracking", JSONObject().put("clickTrackingParams", clickTracking))
        val payload = JSONObject(body.toString()).put("context", context)
        val headers = mutableMapOf(
            "Cookie" to cookies, "Authorization" to auth,
            "Origin" to ORIGIN, "X-Origin" to ORIGIN, "Referer" to "$ORIGIN/",
            "X-Goog-AuthUser" to authUser.toString(),
            "X-Youtube-Client-Name" to "1", "X-Youtube-Client-Version" to MT_WEB_VERSION,
            "User-Agent" to MT_WEB_UA
        )
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
        val res = Http.postJson("$BASE$endpoint", payload, headers)
        if (res.code == 401 || res.code == 403) throw AuthRejected()
        if (res.code !in 200..299) throw Exception(tr(TextKey.YoutubeReturnedHttp0, res.code))
        return try { JSONObject(res.body) } catch (_: Exception) { throw Exception(tr(TextKey.ChatResponsesAreUnreadable)) }
    }

    private suspend fun webAccountCall(endpoint: String, extra: JSONObject, account: Account, allowEmpty: Boolean = false): JSONObject {
        val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
        val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
        val visitor = visitorData()
        val body = JSONObject(extra.toString())
        body.put("context", JSONObject().put("client", mtWebClient(visitor).localized()).put("user", safetyUser()))
        val headers = mutableMapOf(
            "Cookie" to cookies,
            "Authorization" to auth,
            "Origin" to ORIGIN,
            "X-Origin" to ORIGIN,
            "Referer" to "$ORIGIN/",
            "X-Goog-AuthUser" to account.authUser.toString(),
            "X-Youtube-Client-Name" to "1",
            "X-Youtube-Client-Version" to MT_WEB_VERSION,
            "User-Agent" to MT_WEB_UA
        )
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
        val res = Http.postJson("$BASE$endpoint?prettyPrint=false", body, headers)
        if (res.code == 401) throw AuthRejected()
        if (allowEmpty && res.code in 200..299 && res.body.isBlank()) return JSONObject()
        return res.requireJson()
    }

    internal suspend fun authHeaders(account: Account?): Map<String, String> = when (account?.kind) {
        LoginKind.CODE -> bearerHeaders(account)
        LoginKind.WEB -> webAuthHeaders(account.authUser)
        null -> emptyMap()
    }

    suspend fun callTvAnonymous(endpoint: String, extra: JSONObject): JSONObject {
        val visitor = visitorData()
        val body = JSONObject(extra.toString()).put("context", JSONObject().put("client", mtTvClient(visitor)).put("user", safetyUser()))
        val headers = mutableMapOf(
            "User-Agent" to MT_TV_UA,
            "X-YouTube-Client-Name" to "7",
            "X-YouTube-Client-Version" to MT_TV_VERSION
        )
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
        return Http.postJson("$BASE$endpoint?prettyPrint=false&key=$WEB_KEY", body, headers).requireJson()
    }

    suspend fun callAny(endpoint: String, extra: JSONObject, account: Account?, webFirst: Boolean = false): JSONObject {
        if (account?.kind != LoginKind.CODE) return call(endpoint, extra, account)
        return try {
            call(endpoint, extra, account, asWeb = webFirst)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (first: Exception) {
            try {
                call(endpoint, extra, account, asWeb = !webFirst)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                throw first
            }
        }
    }

    internal const val MEDIA_UA = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36"

    private const val MT_WEB_VERSION = "2.20260708.00.00"
    private const val MT_WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36"

    private const val ID_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    internal fun randomId(length: Int): String {
        val random = java.security.SecureRandom()
        return buildString { repeat(length) { append(ID_ALPHABET[random.nextInt(ID_ALPHABET.length)]) } }
    }

    internal fun utcOffsetMinutes(): Int = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000

    @Volatile
    private var cachedVisitor: String? = null
    private var visitorPrefs: android.content.SharedPreferences? = null
    private val visitorLock = kotlinx.coroutines.sync.Mutex()
    private val warmScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private const val VISITOR_TTL_MS = 3L * 24 * 60 * 60 * 1000

    fun initVisitor(context: android.content.Context) {
        if (visitorPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences("nantube_visitor", android.content.Context.MODE_PRIVATE)
        visitorPrefs = prefs
        TvPage.prefs = prefs
        val saved = prefs.getString("v", null)
        if (!saved.isNullOrBlank() && prefs.getBoolean("tv", false) && System.currentTimeMillis() - prefs.getLong("at", 0L) < VISITOR_TTL_MS) cachedVisitor = saved
        else warmScope.launch { visitorData() }
    }

    suspend fun visitorData(): String? {
        cachedVisitor?.let { return it }
        return visitorLock.withLock { cachedVisitor ?: fetchVisitor() }
    }

    private suspend fun fetchVisitor(): String? {
        val fromTv = TvPage.fetch()?.visitor
        val visitor = fromTv ?: mintVisitor() ?: return null
        cachedVisitor = visitor
        try { visitorPrefs?.edit()?.putString("v", visitor)?.putLong("at", System.currentTimeMillis())?.putBoolean("tv", fromTv != null)?.apply() } catch (_: Exception) {}
        return visitor
    }

    internal suspend fun mintVisitor(): String? {
        return try {
            val body = JSONObject().put("context", JSONObject().put("client", mtWebClient(null)).put("user", safetyUser()))
                .put("racyCheckOk", true).put("contentCheckOk", true)
            val res = Http.postJson(BASE + "visitor_id", body, mapOf(
                "Accept-Language" to "en-US, en;q=0.9",
                "Cookie" to "SOCS=CAE=",
                "Origin" to ORIGIN,
                "Referer" to ORIGIN,
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0",
                "X-Youtube-Client-Name" to "1",
                "X-Youtube-Client-Version" to "2.20250213.05.00"
            ))
            if (res.code !in 200..299) return null
            JSONObject(res.body).dig("responseContext", "visitorData")
                ?.let { it as? String }?.takeIf { it.isNotBlank() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    internal fun safetyUser() = JSONObject().put("enableSafetyMode", GeneralPrefs.restricted).put("lockedSafetyMode", false)

    private fun mtWebClient(visitor: String?): JSONObject {
        val client = JSONObject()
            .put("clientName", "WEB").put("clientVersion", MT_WEB_VERSION)
            .put("clientScreen", "WATCH").put("userAgent", MT_WEB_UA)
            .put("browserName", "Chrome").put("browserVersion", "147.0.0.0")
            .acceptLocale()
            .put("utcOffsetMinutes", utcOffsetMinutes().toString())
        if (!visitor.isNullOrEmpty()) client.put("visitorData", visitor)
        return client
    }

    private fun mtAuthorization(cookieHeader: String?, nowSeconds: Long, origin: String): String? {
        val cookies = parseCookies(cookieHeader.orEmpty())
        val sapisid = cookies["SAPISID"]?.takeIf { it.isNotEmpty() }
            ?: cookies["__Secure-3PAPISID"]?.takeIf { it.isNotEmpty() } ?: return null
        fun token(name: String, secret: String) = "$name ${nowSeconds}_${sha1("$nowSeconds $secret $origin")}"
        val tokens = mutableListOf(token("SAPISIDHASH", sapisid))
        cookies["__Secure-1PAPISID"]?.takeIf { it.isNotEmpty() }?.let { tokens.add(token("SAPISID1PHASH", it)) }
        cookies["__Secure-3PAPISID"]?.takeIf { it.isNotEmpty() }?.let { tokens.add(token("SAPISID3PHASH", it)) }
        return tokens.joinToString(" ")
    }

    internal suspend fun commentRequest(endpoint: String, data: JSONObject, account: Account, tv: Boolean): JSONObject {
        require(!tv || account.kind == LoginKind.CODE)
        val visitor = visitorData()
        val tvVersion = "7.20260707.07.00"
        val cobalt = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)"
        val client = if (tv) JSONObject()
            .put("clientName", "TVHTML5").put("clientVersion", tvVersion)
            .put("clientScreen", "WATCH").put("userAgent", cobalt)
            .acceptLocale()
            .put("utcOffsetMinutes", utcOffsetMinutes().toString())
            .put("tvAppInfo", JSONObject().put("appQuality", "TV_APP_QUALITY_FULL_ANIMATION").put("zylonLeftNav", true))
            .put("webpSupport", false).put("animatedWebpSupport", true)
        else mtWebClient(visitor).localized()
        if (tv && visitor != null) client.put("visitorData", visitor)
        val body = JSONObject(data.toString())
            .put("context", JSONObject().put("client", client).put("user", safetyUser()))
            .put("racyCheckOk", true).put("contentCheckOk", true)
        val headers = mutableMapOf(
            "X-YouTube-Client-Name" to if (tv) "7" else "1",
            "X-YouTube-Client-Version" to if (tv) tvVersion else MT_WEB_VERSION,
            "User-Agent" to if (account.kind == LoginKind.CODE) TvPage.UA else MT_WEB_UA,
            "Referer" to if (account.kind == LoginKind.CODE) TvPage.URL else "$ORIGIN/"
        )
        if (account.kind == LoginKind.CODE) {
            headers.putAll(bearerHeaders(account))
        } else {
            val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
            val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
            headers.putAll(mapOf("Authorization" to auth, "Cookie" to cookies, "Origin" to ORIGIN,
                "X-Origin" to ORIGIN, "X-Goog-AuthUser" to account.authUser.toString()))
        }
        if (visitor != null) headers["X-Goog-Visitor-Id"] = visitor
        val result = Http.postJson(BASE + endpoint + "?prettyPrint=false", body, headers)
        if (result.code == 401) throw AuthRejected()
        if (result.code in 200..299 && result.body.isBlank() && endpoint == "comment/perform_comment_action") return JSONObject()
        return result.requireJson()
    }

    internal class TrackingPlayer(val json: JSONObject, val visitor: String?)

    private const val MT_TV_VERSION = "7.20260707.07.00"
    private const val MT_TV_UA =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)"

    internal suspend fun tvTrackingPlayer(account: Account, videoId: String, cpn: String): TrackingPlayer {
        require(account.kind == LoginKind.CODE)
        val visitor = visitorData()
        val headers = HashMap<String, String>()
        val client = JSONObject()
            .put("clientName", "TVHTML5").put("clientVersion", MT_TV_VERSION)
            .put("clientScreen", "WATCH").put("userAgent", MT_TV_UA)
            .acceptLocale()
            .put("utcOffsetMinutes", utcOffsetMinutes().toString())
        if (!visitor.isNullOrEmpty()) client.put("visitorData", visitor)
        val sts = try {
            PlayerJs.get().sts.toString().let { if (it.length == 5) it + "001" else it }.toLong()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val playbackContext = sts?.let {
            JSONObject()
                .put("contentPlaybackContext", JSONObject()
                    .put("html5Preference", "HTML5_PREF_WANTS").put("lactMilliseconds", 60000)
                    .put("isInlinePlaybackNoAd", true).put("signatureTimestamp", it))
                .put("devicePlaybackCapabilities", JSONObject().put("supportsVp9Encoding", true).put("supportXhr", false))
        }
        headers["Origin"] = ORIGIN
        headers["User-Agent"] = MT_TV_UA
        headers["X-Youtube-Client-Name"] = "7"
        headers["X-Youtube-Client-Version"] = MT_TV_VERSION
        headers.putAll(bearerHeaders(account))
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor

        val body = JSONObject().put("context", JSONObject().put("client", client).put("user", safetyUser()))
        playbackContext?.let { body.put("playbackContext", it) }
        body.put("racyCheckOk", true).put("contentCheckOk", true)
            .put("videoId", videoId).put("cpn", cpn)
        val res = Http.postJson(BASE + "player?prettyPrint=false", body, headers)
        if (res.code == 401 || res.code == 403) throw AuthRejected()
        return TrackingPlayer(res.requireJson(), visitor)
    }

    internal suspend fun webTrackingPlayer(account: Account, videoId: String, cpn: String): TrackingPlayer {
        require(account.kind == LoginKind.WEB)
        val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
        val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
        val visitor = visitorData()
        val sts = try {
            PlayerJs.get().sts.toLong()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val body = JSONObject()
            .put("context", JSONObject().put("client", mtWebClient(visitor).localized()).put("user", safetyUser()))
        sts?.let {
            body.put("playbackContext", JSONObject().put("contentPlaybackContext", JSONObject()
                .put("html5Preference", "HTML5_PREF_WANTS").put("lactMilliseconds", 60000)
                .put("isInlinePlaybackNoAd", true).put("signatureTimestamp", it)))
        }
        body.put("racyCheckOk", true).put("contentCheckOk", true).put("videoId", videoId).put("cpn", cpn)
        val headers = mutableMapOf(
            "Cookie" to cookies,
            "Authorization" to auth,
            "Origin" to ORIGIN,
            "X-Origin" to ORIGIN,
            "Referer" to "$ORIGIN/",
            "X-Goog-AuthUser" to account.authUser.toString(),
            "X-Youtube-Client-Name" to "1",
            "X-Youtube-Client-Version" to MT_WEB_VERSION,
            "User-Agent" to MT_WEB_UA
        )
        if (!visitor.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = visitor
        val res = Http.postJson(BASE + "player?prettyPrint=false", body, headers)
        if (res.code == 401 || res.code == 403) throw AuthRejected()
        return TrackingPlayer(res.requireJson(), visitor)
    }

    internal fun webStatsHeaders(account: Account, visitor: String?): Map<String, String> {
        require(account.kind == LoginKind.WEB)
        val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
        val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
        return mutableMapOf(
            "Cookie" to cookies,
            "Authorization" to auth,
            "Origin" to ORIGIN,
            "X-Origin" to ORIGIN,
            "Referer" to "$ORIGIN/",
            "X-Goog-AuthUser" to account.authUser.toString(),
            "User-Agent" to MT_WEB_UA
        ).apply { if (!visitor.isNullOrEmpty()) put("X-Goog-Visitor-Id", visitor) }
    }

    internal suspend fun tvStatsHeaders(account: Account, visitor: String?): Map<String, String> {
        require(account.kind == LoginKind.CODE)
        return mutableMapOf("User-Agent" to TvPage.UA, "Referer" to TvPage.URL).apply {
            putAll(bearerHeaders(account))
            if (!visitor.isNullOrEmpty()) put("X-Goog-Visitor-Id", visitor)
        }
    }

    private fun guestContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject().localized().put("clientName", "WEB").put("clientVersion", MT_WEB_VERSION)
    )

    internal suspend fun mtReelDetails(videoId: String, params: String?): JSONObject {
        val visitor = visitorData()
        val details = JSONObject().put("disablePlayerResponse", true)
        if (!params.isNullOrBlank()) details.put("params", params)
        details.put("playerRequest", JSONObject().put("videoId", videoId))
        val body = details
            .put("context", JSONObject().put("client", mtWebClient(visitor)).put("user", safetyUser()))
            .put("racyCheckOk", true).put("contentCheckOk", true)
        val headers = mutableMapOf("User-Agent" to TvPage.UA, "Referer" to TvPage.URL)
        if (visitor != null) headers["X-Goog-Visitor-Id"] = visitor
        val url = BASE + "reel/reel_item_watch?key=$WEB_KEY&prettyPrint=false&t=" + randomId(12)
        return Http.postJson(url, body, headers).requireJson()
    }

    private fun mtTvClient(visitor: String?): JSONObject = JSONObject()
        .put("clientName", "TVHTML5").put("clientVersion", MT_TV_VERSION)
        .put("clientScreen", "WATCH").put("userAgent", MT_TV_UA)
        .acceptLocale()
        .put("utcOffsetMinutes", utcOffsetMinutes().toString())
        .put("visitorData", visitor ?: "")
        .put("tvAppInfo", JSONObject().put("appQuality", "TV_APP_QUALITY_FULL_ANIMATION").put("zylonLeftNav", true))
        .put("webpSupport", false).put("animatedWebpSupport", true)

    internal suspend fun mtTvBrowse(account: Account, extra: JSONObject): JSONObject {
        val visitor = visitorData()
        val headers = mutableMapOf("User-Agent" to TvPage.UA, "Referer" to TvPage.URL)
        headers.putAll(bearerHeaders(account))
        val body = JSONObject(extra.toString())
            .put("context", JSONObject().put("client", mtTvClient(visitor)).put("user", safetyUser()))
            .put("racyCheckOk", true).put("contentCheckOk", true)
        val res = Http.postJson(BASE + "browse?prettyPrint=false", body, headers)
        if (res.code == 401 || res.code == 403) throw AuthRejected()
        return res.requireJson()
    }

    internal suspend fun mtFeedback(account: Account, token: String): Int {
        val visitor = visitorData()
        val headers = mutableMapOf<String, String>()
        val client: JSONObject
        if (account.kind == LoginKind.CODE) {
            client = mtTvClient(visitor)
            headers.putAll(bearerHeaders(account))
            headers["User-Agent"] = TvPage.UA
            headers["Referer"] = TvPage.URL
        } else {
            client = mtWebClient(visitor)
            val cookies = rawCookies(ORIGIN) ?: throw AuthRejected()
            val auth = mtAuthorization(cookies, System.currentTimeMillis() / 1000, ORIGIN) ?: throw AuthRejected()
            headers.putAll(mapOf("Authorization" to auth, "Cookie" to cookies, "Origin" to ORIGIN, "X-Origin" to ORIGIN,
                "Referer" to "$ORIGIN/", "X-Goog-AuthUser" to account.authUser.toString(),
                "X-Youtube-Client-Name" to "1", "X-Youtube-Client-Version" to MT_WEB_VERSION, "User-Agent" to MT_WEB_UA))
            if (visitor != null) headers["X-Goog-Visitor-Id"] = visitor
        }
        val body = JSONObject()
            .put("context", JSONObject().put("client", client).put("user", safetyUser()))
            .put("racyCheckOk", true).put("contentCheckOk", true)
            .put("feedbackTokens", org.json.JSONArray().put(token))
        val res = Http.postJson(BASE + "feedback?prettyPrint=false", body, headers)
        if (res.code == 401) throw AuthRejected()
        return res.code
    }

    private suspend fun bearerHeaders(account: Account): Map<String, String> = buildMap {
        put("Authorization", "Bearer " + freshToken(account))
        account.pageId?.let { put("X-Goog-Pageid", it) }
    }

    private suspend fun freshToken(account: Account): String {
        val access = account.accessToken
        if (access != null && System.currentTimeMillis() < account.expiresAt) return access
        val refresh = account.refreshToken ?: throw AuthRejected()
        val tokens = try {
            DeviceCodeAuth.refresh(refresh)
        } catch (e: AuthException) {
            throw AuthRejected()
        }
        AccountStore.updateTokens(account.id, tokens.accessToken, tokens.expiresAt)
        return tokens.accessToken
    }

    internal const val ORIGIN = "https://www.youtube.com"

    internal fun webCookieHeader(): String? = rawCookies(ORIGIN)

    private fun rawCookies(origin: String): String? = try {
        CookieManager.getInstance().getCookie(origin)
    } catch (_: Exception) {
        null
    }

    private fun parseCookies(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        raw.split(";").forEach { p ->
            val i = p.indexOf('=')
            if (i > 0) out[p.substring(0, i).trim()] = p.substring(i + 1).trim()
        }
        return out
    }

    fun webCookies(): Map<String, String> = rawCookies(ORIGIN)?.let(::parseCookies) ?: emptyMap()

    fun isWebSignedIn(): Boolean {
        val c = webCookies()
        return c.containsKey("SAPISID") || c.containsKey("__Secure-3PAPISID")
    }

    internal fun webAuthHeaders(authUser: Int, origin: String = ORIGIN): Map<String, String> {
        val raw = rawCookies(origin) ?: return emptyMap()
        val auth = mtAuthorization(raw, System.currentTimeMillis() / 1000, origin) ?: return mapOf("Cookie" to raw)
        return mapOf(
            "Cookie" to raw,
            "Authorization" to auth,
            "X-Goog-AuthUser" to authUser.toString(),
            "X-Origin" to origin
        )
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    class Profile(
        val googleName: String?,
        val email: String?,
        val channelName: String?,
        val handle: String?,
        val subs: String?,
        val photo: String?,
        val pageId: String?
    )

    private fun pageId(item: JSONObject?): String? {
        val tokens = item?.dig("serviceEndpoint", "selectActiveIdentityEndpoint", "supportedTokens") as? org.json.JSONArray
            ?: return null
        return (0 until tokens.length()).firstNotNullOfOrNull { tokens.dig(it, "pageIdToken", "pageId") as? String }
    }

    suspend fun profile(account: Account): Profile? {
        val body = JSONObject().put(
            "accountReadMask",
            JSONObject().put("returnOwner", true).put("returnBrandAccounts", true).put("returnPersonaAccounts", false)
        )
        val json = call("account/accounts_list", body, account)
        val header = findKey(json, "googleAccountHeaderRenderer")
        val items = findAllKeys(json, "accountItem")
        val item = items.firstOrNull { it.optBoolean("isSelected") } ?: items.firstOrNull()
        var email = header?.let { ytText(it.opt("email")) }
        var handle = item?.let { ytText(it.opt("channelHandle")) }
        var subs: String? = null
        val byline = item?.let { ytText(it.opt("accountByline")) }
        if (byline != null) {
            when {
                byline.startsWith("@") -> if (handle == null) handle = byline
                byline.contains("@") -> if (email == null) email = byline
                else -> subs = byline
            }
        }
        if (header == null && item == null) return null
        return Profile(
            googleName = header?.let { ytText(it.opt("name")) },
            email = email,
            channelName = item?.let { ytText(it.opt("accountName")) },
            handle = handle,
            subs = subs,
            photo = item?.dig("accountPhoto", "thumbnails", 0, "url") as? String,
            pageId = pageId(item)
        )
    }

    private val SUBS_REGEX = Regex(
        "(Không có người đăng ký|No subscribers|\\d[\\d.,\\u00a0\\u202f ]*\\s?(?:N|Tr|K|M|B|nghìn|triệu|tỷ)?\\s?(?:người đăng ký|subscribers?))",
        RegexOption.IGNORE_CASE
    )

    private fun findSubs(node: Any?): String? {
        when (node) {
            is String -> SUBS_REGEX.find(node)?.let { return it.value.trim() }
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) findSubs(node.opt(keys.next()))?.let { return it }
            }
            is org.json.JSONArray -> for (i in 0 until node.length()) findSubs(node.opt(i))?.let { return it }
        }
        return null
    }

    suspend fun channelId(handle: String, account: Account): String? {
        val h = if (handle.startsWith("@")) handle else "@$handle"
        val resolved = call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/$h"), account)
        return findKey(resolved, "browseEndpoint")?.optString("browseId")?.takeIf { it.isNotBlank() }
    }

    suspend fun channelSubs(handle: String, account: Account): String? {
        val h = if (handle.startsWith("@")) handle else "@$handle"
        val resolved = call("navigation/resolve_url", JSONObject().put("url", "https://www.youtube.com/$h"), account)
        val id = findKey(resolved, "browseEndpoint")?.optString("browseId")?.takeIf { it.isNotBlank() } ?: return null
        val page = call("browse", JSONObject().put("browseId", id), account)
        return findSubs(page)
    }

    private fun Account.withProfile(p: Profile?) = if (p == null) this else copy(
        name = p.channelName ?: name,
        googleName = p.googleName ?: googleName,
        email = p.email ?: email,
        handle = p.handle ?: handle,
        subs = p.subs ?: subs,
        photo = p.photo ?: photo,
        pageId = p.pageId ?: pageId
    )

    suspend fun refreshProfiles() {
        for (acc in AccountStore.accounts.toList()) {
            try {
                val p = profile(acc)
                var updated = if (p != null) acc.withProfile(p) else acc
                if (updated.subs == null) {
                    updated.handle?.let { h ->
                        val subs = try {
                            channelSubs(h, updated)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        if (subs != null) updated = updated.copy(subs = subs)
                    }
                }
                if (updated != acc) AccountStore.replace(updated)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    suspend fun accountForTokens(tokens: OAuthTokens): Account {
        val temp = Account(
            id = "code-" + tokens.accessToken.take(12), kind = LoginKind.CODE, name = tr(TextKey.YoutubeAccount),
            accessToken = tokens.accessToken, refreshToken = tokens.refreshToken, expiresAt = tokens.expiresAt
        )
        val full = try {
            temp.withProfile(profile(temp))
        } catch (_: Exception) {
            temp
        }
        val stable = (full.email ?: full.handle ?: full.name.takeIf { it != temp.name })
            ?.let { "code-" + it.lowercase() } ?: temp.id
        return full.copy(id = stable)
    }

    suspend fun webAccount(slot: Int): Account? {
        val temp = Account(id = "web-$slot", kind = LoginKind.WEB, name = "", authUser = slot)
        val json = call("account/account_menu", JSONObject(), temp)
        val header = findKey(json, "activeAccountHeaderRenderer") ?: return null
        val name = ytText(header.opt("accountName")) ?: return null
        val email = ytText(header.opt("email"))
        val handle = ytText(header.opt("channelHandle"))
        val photo = header.dig("accountPhoto", "thumbnails", 0, "url") as? String
        val base = Account(
            id = "web-", kind = LoginKind.WEB, name = name, handle = handle, email = email,
            photo = photo, authUser = slot
        )
        val full = try {
            base.withProfile(profile(base.copy(id = "web-$slot")))
        } catch (_: Exception) {
            base
        }
        val key = (full.email ?: full.handle ?: full.name).lowercase()
        return full.copy(id = "web-$key")
    }
}
