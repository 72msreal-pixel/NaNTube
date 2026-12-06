package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.annotation.SuppressLint
import android.content.Context
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Base64
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.annotation.RequiresApi
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal class PoTokenException(message: String) : IOException(message)

internal class BadWebViewException(message: String) : IOException(message)

internal object PoToken {
    private const val TAG = "NanPoToken"
    private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"

    private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
    private const val BOTGUARD_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
        "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
    private const val JS_INTERFACE = "PoTokenWebView"
    private const val INIT_TIMEOUT_MS = 20_000L
    private const val MINT_TIMEOUT_MS = 10_000L
    private const val FAIL_BACKOFF_MS = 20_000L

    private const val RESET_MIN_INTERVAL_MS = 60_000L
    private const val CONTENT_CACHE_MAX = 24

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).writeTimeout(15, TimeUnit.SECONDS).build()

    @Volatile private var current: BotGuardSession? = null
    @Volatile private var building: Deferred<BotGuardSession>? = null
    @Volatile private var failedAt = 0L
    @Volatile private var lastError: Throwable? = null
    @Volatile private var lastResetAt = 0L

    @Volatile private var badWebView = false
    @Volatile private var lastUsedAt = System.currentTimeMillis()

    /**
     * Giải phóng WebView BotGuard (chiếm vài chục - cả trăm MB RAM + 1 tiến trình renderer) khi lâu không dùng.
     * Phiên sẽ được dựng lại tự động ở lần cần pot kế tiếp.
     */
    fun releaseIfIdle(minIdleMs: Long): Boolean {
        if (building?.isActive == true) return false
        if (System.currentTimeMillis() - lastUsedAt < minIdleMs) return false
        val old = current ?: return false
        current = null
        old.close()
        return true
    }

    fun usable(): Boolean = !badWebView && webViewPresent

    private val webViewPresent: Boolean by lazy {
        try {
            CookieManager.getInstance()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun unusableReason(): String = if (!webViewPresent) tr(TextKey.TheMachineDoesNotHaveWebviewTo) else tr(TextKey.TheMachineSWebviewCannotRunBotguard)

    fun warmUp(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                delay(1_500)
                if (!usable()) return@launch
                val visitor = PlaybackIdentity.visitor()
                val bg = get(app)
                if (!visitor.isNullOrEmpty()) bg.sessionPot(visitor)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w(TAG, "warmUp: ${e.message}")
            }
        }
    }

    suspend fun forVideo(context: Context, visitor: String, videoId: String): String =
        withRetry(context) { it.contentPot(visitor, videoId) }

    suspend fun forSession(context: Context, visitor: String): String =
        withRetry(context) { it.sessionPot(visitor) }

    fun invalidate(force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!force && now - lastResetAt < RESET_MIN_INTERVAL_MS) return false
        lastResetAt = now
        val old = current
        current = null
        lastError = null
        failedAt = 0L
        old?.close()
        return true
    }

    private suspend fun <T> withRetry(context: Context, block: suspend (BotGuardSession) -> T): T {
        val app = context.applicationContext
        var attempt = 0
        while (true) {
            val bg = get(app)
            try {
                return block(bg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BadWebViewException) {
                badWebView = true
                throw e
            } catch (e: PoTokenException) {
                if (attempt++ >= 1) throw e
                android.util.Log.w(TAG, tr(TextKey.MintErrorRebuildSession0, e.message))
                bg.close()
                invalidate(force = true)
            }
        }
    }

    private suspend fun get(app: Context): BotGuardSession {
        lastUsedAt = System.currentTimeMillis()
        current?.let { if (it.reusable) return it }
        val job = lock.withLock {
            current?.let { if (it.reusable) return it }
            building?.let { if (it.isActive) return@withLock it }
            if (System.currentTimeMillis() - failedAt < FAIL_BACKOFF_MS) {
                throw lastError as? IOException ?: PoTokenException(tr(TextKey.BotguardJustFailedWaitFor0Seconds, FAIL_BACKOFF_MS / 1000))
            }
            current?.close()
            current = null
            scope.async { BotGuardSession.create(app) }.also { building = it }
        }
        return try {
            job.await().also {
                current = it
                if (building === job) building = null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (building === job) building = null
            failedAt = System.currentTimeMillis()
            lastError = e
            if (e is BadWebViewException) badWebView = true
            throw e
        }
    }

    fun apply(streamingData: JSONObject, contentPot: String, manifestPot: String?) {
        for (name in listOf("formats", "adaptiveFormats")) {
            val formats = streamingData.optJSONArray(name) ?: continue
            for (i in 0 until formats.length()) {
                val format = formats.optJSONObject(i) ?: continue
                val url = format.optString("url").ifBlank { null } ?: continue
                format.put("url", PlayerJs.replaceQuery(Uri.parse(url), mapOf("pot" to contentPot)).toString())
            }
        }
        if (!manifestPot.isNullOrEmpty()) {
            for (key in listOf("hlsManifestUrl", "dashManifestUrl")) {
                val url = streamingData.optString(key).ifBlank { null } ?: continue
                if ("/pot/" !in url) streamingData.put(key, "$url/pot/$manifestPot")
            }
        }
    }

    internal class BotGuardSession private constructor(private val webView: WebView) {
        private val bridge = Bridge()
        private val ready = CompletableDeferred<Unit>()
        private val waiters = HashMap<String, MutableList<CompletableDeferred<String>>>()
        private val mintLock = Mutex()
        private val sessionPots = ConcurrentHashMap<String, String>()
        private val contentPots = object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > CONTENT_CACHE_MAX
        }

        @Volatile private var expiresAtMs = Long.MAX_VALUE
        @Volatile var dead = false
            private set

        val expired: Boolean get() = System.currentTimeMillis() > expiresAtMs

        val reusable: Boolean get() = !dead && !expired

        suspend fun sessionPot(visitor: String): String {
            sessionPots[visitor]?.let { return it }
            return mintLock.withLock {
                sessionPots[visitor] ?: generate(visitor).also { sessionPots[visitor] = it }
            }
        }

        suspend fun contentPot(visitor: String, videoId: String): String {
            require(VIDEO_ID.matches(videoId)) { tr(TextKey.InvalidVideoId) }
            sessionPot(visitor)
            synchronized(contentPots) { contentPots[videoId] }?.let { return it }
            return generate(videoId).also { synchronized(contentPots) { contentPots[videoId] = it } }
        }

        private suspend fun generate(identifier: String): String {
            if (dead) throw PoTokenException(tr(TextKey.BotguardSessionIsClosed))
            val result = CompletableDeferred<String>()
            synchronized(waiters) { waiters.getOrPut(identifier) { mutableListOf() }.add(result) }
            val script = """try {
                    identifier = ${JSONObject.quote(identifier)}
                    u8Identifier = ${newUint8Array(identifier.toByteArray())}
                    poTokenU8 = obtainPoToken(webPoSignalOutput, integrityToken, u8Identifier)
                    poTokenU8String = ""
                    for (i = 0; i < poTokenU8.length; i++) {
                        if (i != 0) poTokenU8String += ","
                        poTokenU8String += poTokenU8[i]
                    }
                    $JS_INTERFACE.onObtainPoTokenResult(identifier, poTokenU8String)
                } catch (error) {
                    $JS_INTERFACE.onObtainPoTokenError(identifier, error + "\n" + error.stack)
                }"""
            runOnMain { webView.evaluateJavascript(script, null) }
            return try {
                withTimeout(MINT_TIMEOUT_MS) { result.await() }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                synchronized(waiters) { waiters[identifier]?.remove(result) }
                throw PoTokenException(tr(TextKey.MintNoResponseIn0Seconds, MINT_TIMEOUT_MS / 1000))
            }
        }

        fun close() {
            if (dead) return
            dead = true
            failWaiters(PoTokenException(tr(TextKey.BotguardSessionIsClosed)))
            ready.completeExceptionally(PoTokenException(tr(TextKey.BotguardSessionIsClosed)))
            Handler(Looper.getMainLooper()).post {
                try {
                    webView.clearHistory()
                    webView.loadUrl("about:blank")
                    webView.onPause()
                    webView.removeAllViews()
                    webView.destroy()
                } catch (_: Throwable) {
                }
            }
        }

        private fun failWaiters(error: Throwable) {
            val all = synchronized(waiters) { waiters.values.flatten().also { waiters.clear() } }
            all.forEach { it.completeExceptionally(error) }
        }

        private fun onInitError(error: Throwable) {
            android.util.Log.w(TAG, tr(TextKey.BotguardError0, error.message))
            ready.completeExceptionally(error)
            failWaiters(error)
            close()
        }

        inner class Bridge {
            @JavascriptInterface
            fun downloadAndRunBotguard() {
                scope.launch(Dispatchers.IO) {
                    try {
                        val body = botguardRequest("https://www.youtube.com/api/jnn/v1/Create", "[ \"$REQUEST_KEY\" ]")
                        val challenge = parseChallenge(body)
                        runOnMain {
                            webView.evaluateJavascript(
                                """try {
                                    data = $challenge
                                    runBotGuard(data).then(function (result) {
                                        this.webPoSignalOutput = result.webPoSignalOutput
                                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                                    }, function (error) {
                                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                                    })
                                } catch (error) {
                                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                                }""",
                                null
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        onInitError(e as? IOException ?: PoTokenException("Create: ${e.message}"))
                    }
                }
            }

            @JavascriptInterface
            fun onJsInitializationError(error: String) {
                onInitError(jsError("onJsInitializationError: $error"))
            }

            @JavascriptInterface
            fun onRunBotguardResult(botguardResponse: String) {
                scope.launch(Dispatchers.IO) {
                    try {
                        val body = botguardRequest(
                            "https://www.youtube.com/api/jnn/v1/GenerateIT",
                            "[ \"$REQUEST_KEY\", \"$botguardResponse\" ]"
                        )
                        val data = JSONArray(body)
                        val integrity = data.opt(0) as? String ?: throw PoTokenException(tr(TextKey.GenerateitDoesNotReturnIntegritytoken))
                        val ttl = data.optLong(1, 0L)
                        if (ttl <= 0L) throw PoTokenException(tr(TextKey.GenerateitDoesNotPayDeadlines))
                        expiresAtMs = System.currentTimeMillis() + (ttl - 600) * 1_000
                        runOnMain {
                            webView.evaluateJavascript(
                                """this.integrityToken = ${newUint8Array(decodeYtBase64(integrity))}
                                   $JS_INTERFACE.onJsInitializationDone($ttl)""",
                                null
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        onInitError(e as? IOException ?: PoTokenException("GenerateIT: ${e.message}"))
                    }
                }
            }

            @JavascriptInterface
            fun onJsInitializationDone(expirationTimeInSeconds: Long) {
                android.util.Log.d(TAG, tr(TextKey.BotguardReadyTerm0S, expirationTimeInSeconds))
                ready.complete(Unit)
            }

            @JavascriptInterface
            fun onObtainPoTokenError(identifier: String, error: String) {
                android.util.Log.w(TAG, tr(TextKey.MintError0, error))
                val failure = jsError("onObtainPoTokenError: $error")
                failWaiters(failure)
                close()
            }

            @JavascriptInterface
            fun onObtainPoTokenResult(identifier: String, poTokenU8: String) {
                val token = try {
                    u8ToYtBase64(poTokenU8)
                } catch (e: Exception) {
                    failWaiters(PoTokenException(tr(TextKey.UnsolvableToken0, e.message)))
                    return
                }
                val list = synchronized(waiters) { waiters.remove(identifier) }.orEmpty()
                list.forEach { it.complete(token) }
            }
        }

        companion object {
            suspend fun create(context: Context): BotGuardSession {
                if (hasThermalServiceBug(context)) throw BadWebViewException(tr(TextKey.ThermalserviceIsNotAvailable))
                if (hasUsbServiceBug(context)) throw BadWebViewException(tr(TextKey.UsbServiceIsNotAvailable))

                val html = withContext(Dispatchers.IO) {
                    context.assets.open("po_token.html").bufferedReader().use { it.readText() }
                }
                val created = CompletableDeferred<BotGuardSession>()
                runOnMain {
                    try {
                        created.complete(BotGuardSession(newWebView(context)))
                    } catch (e: Throwable) {
                        created.completeExceptionally(BadWebViewException("${e::class.simpleName}: ${e.message}"))
                    }
                }
                val bg = created.await()
                runOnMain {
                    bg.webView.addJavascriptInterface(bg.bridge, JS_INTERFACE)
                    bg.webView.webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                            if (m.message().contains("Uncaught")) {
                                bg.onInitError(BadWebViewException("\"${m.message()}\", source: ${m.sourceId()} (${m.lineNumber()})"))
                            }
                            return super.onConsoleMessage(m)
                        }
                    }
                    bg.webView.loadDataWithBaseURL(
                        "https://www.youtube.com",
                        html.replaceFirst("</script>", "\n$JS_INTERFACE.downloadAndRunBotguard()</script>"),
                        "text/html", "utf-8", null
                    )
                }
                try {
                    withTimeout(INIT_TIMEOUT_MS) { bg.ready.await() }
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    bg.close()
                    throw PoTokenException(tr(TextKey.BotguardWasUnavailableFor0Seconds, INIT_TIMEOUT_MS / 1000))
                } catch (e: Throwable) {
                    bg.close()
                    throw e
                }
                return bg
            }

            @SuppressLint("SetJavaScriptEnabled")
            private fun newWebView(context: Context): WebView {
                val webView = WebView(context)
                val settings = webView.settings
                settings.javaScriptEnabled = true
                if (Build.VERSION.SDK_INT >= 26) {
                    try {
                        settings.safeBrowsingEnabled = false
                    } catch (_: Throwable) {
                    }
                }
                settings.userAgentString = BOTGUARD_UA
                settings.blockNetworkLoads = true
                return webView
            }
        }
    }

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    private fun runOnMain(block: () -> Unit) {
        if (!Handler(Looper.getMainLooper()).post { block() }) throw PoTokenException(tr(TextKey.CannotRunOnMainThread))
    }

    private fun jsError(message: String): IOException =
        if (message.contains("SyntaxError")) BadWebViewException(message) else PoTokenException(message)

    private fun botguardRequest(url: String, data: String): String {
        val request = Request.Builder().url(url)
            .header("User-Agent", BOTGUARD_UA)
            .header("Accept", "application/json")
            .header("x-goog-api-key", GOOGLE_API_KEY)
            .header("x-user-agent", "grpc-web-javascript/0.1")
            .post(data.toByteArray().toRequestBody("application/json+protobuf".toMediaType()))
            .build()
        return http.newCall(request).execute().use { response ->
            if (response.code != 200) throw PoTokenException(tr(TextKey.ResponseCode0, response.code))
            response.body?.string()?.takeIf { it.isNotEmpty() } ?: throw PoTokenException(tr(TextKey.TheResponseBodyIsEmpty))
        }
    }

    private fun parseChallenge(raw: String): String {
        val scrambled = JSONArray(raw)
        val data = if (scrambled.length() > 1 && scrambled.opt(1) is String) {
            JSONArray(descramble(scrambled.getString(1)))
        } else {
            scrambled.optJSONArray(0) ?: throw PoTokenException(tr(TextKey.TheChallengeIsNotBeingAbleTo))
        }
        fun text(index: Int) = data.opt(index) as? String
        fun firstString(array: JSONArray?): String? {
            if (array == null) return null
            for (i in 0 until array.length()) (array.opt(i) as? String)?.let { return it }
            return null
        }
        val script = firstString(data.optJSONArray(1))
        val url = firstString(data.optJSONArray(2))
        val challenge = JSONObject()
            .put("messageId", text(0) ?: JSONObject.NULL)
            .put(
                "interpreterJavascript",
                JSONObject()
                    .put("privateDoNotAccessOrElseSafeScriptWrappedValue", script ?: JSONObject.NULL)
                    .put("privateDoNotAccessOrElseTrustedResourceUrlWrappedValue", url ?: JSONObject.NULL)
            )
            .put("interpreterHash", text(3) ?: JSONObject.NULL)
            .put("program", text(4) ?: JSONObject.NULL)
            .put("globalName", text(5) ?: JSONObject.NULL)
            .put("clientExperimentsStateBlob", text(7) ?: JSONObject.NULL)
        if (script == null) throw PoTokenException(tr(TextKey.TheChallengeDoesNotHaveAnInterpreter))
        return challenge.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
    }

    private fun decodeYtBase64(text: String): ByteArray =
        Base64.decode(text.replace('-', '+').replace('_', '/').replace('.', '='), Base64.DEFAULT)

    private fun descramble(scrambled: String): String {
        val bytes = decodeYtBase64(scrambled)
        return String(ByteArray(bytes.size) { (bytes[it] + 97).toByte() }, Charsets.UTF_8)
    }

    private fun newUint8Array(contents: ByteArray): String =
        "new Uint8Array([" + contents.joinToString(",") { (it.toInt() and 0xFF).toString() } + "])"

    private fun u8ToYtBase64(csv: String): String {
        val bytes = csv.split(",").map { it.trim().toInt().toByte() }.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP).replace('+', '-').replace('/', '_')
    }

    private fun hasThermalServiceBug(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        if (Build.VERSION.SDK_INT != 29) return false
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return !ThermalApi29.available(power)
    }

    @RequiresApi(29)
    private object ThermalApi29 {
        fun available(power: PowerManager): Boolean {
            val listener = PowerManager.OnThermalStatusChangedListener { }
            return try {
                power.addThermalStatusListener(listener)
                power.removeThermalStatusListener(listener)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun hasUsbServiceBug(context: Context): Boolean {
        if (Build.VERSION.SDK_INT != 31) return false
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        val devices = manager.deviceList
        if (devices.isNullOrEmpty()) return false
        for (device in devices.values) {
            if (device == null) return true
            try {
                device.interfaceCount
            } catch (_: Exception) {
                return true
            }
        }
        return false
    }
}
