package com.nan.nantube.data

import android.content.Context
import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

internal object PlayerJs {
    private const val ORIGIN = "https://www.youtube.com"
    private const val TTL = 30 * 60 * 1000L
    private const val MAX_JS_BYTES = 12 * 1024 * 1024
    private const val SOLVE_TIMEOUT_MS = 35_000L
    const val SABR_ONLY = "YouTube chỉ trả luồng SABR"
    private val idPattern = Regex("/s/player/([a-fA-F0-9]{8})/")
    private val stsPattern = Regex("(?:signatureTimestamp|\\bsts)[\"']?\\s*:\\s*([0-9]{5})\\b")
    private val playerLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cached: Player? = null

    internal class Player(val path: String, val code: String, val sts: Int, val loadedAt: Long)

    fun supported(): Boolean = JsSandbox.supported()

    /** Bỏ bản player JS (vài MB chuỗi) khỏi RAM; lần giải mã sau sẽ tải lại. */
    fun trim() {
        cached = null
    }

    fun cachedSts(): Int? = cached?.takeIf { fresh(it) }?.sts

    private fun fresh(player: Player) = android.os.SystemClock.elapsedRealtime() - player.loadedAt < TTL

    fun warmUp(context: Context) {
        val app = context.applicationContext
        scope.launch {
            try {
                if (supported()) CipherSolver.solve(app, get(), emptyMap())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("NanPlayerJs", "warmUp: ${e.message}")
            }
        }
    }

    suspend fun get(): Player = playerLock.withLock {
        cached?.takeIf { fresh(it) }?.let { return@withLock it }
        val path = TvPage.fetch()?.playerPath ?: webPlayerPath()
        val response = Http.get(ORIGIN + path, timeoutMs = 20_000)
        if (response.code !in 200..299 || response.body.length > MAX_JS_BYTES) {
            throw IOException("Không đọc được player JS")
        }
        val sts = stsPattern.find(response.body)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw IOException("Player JS không có signatureTimestamp")
        Player(path, response.body, sts, android.os.SystemClock.elapsedRealtime()).also { cached = it }
    }

    private suspend fun webPlayerPath(): String {
        val api = Http.get("$ORIGIN/iframe_api")
        if (api.code !in 200..299) throw IOException("iframe_api: HTTP ${api.code}")
        val id = idPattern.find(api.body.replace("\\/", "/"))?.groupValues?.get(1)
            ?: throw IOException("Không tìm thấy player JS")
        return "/s/player/$id/player_ias.vflset/en_US/base.js"
    }

    internal fun mediaUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val uri = Uri.parse(raw)
        val host = uri.host ?: return null
        return uri.takeIf {
            it.scheme == "https" && it.userInfo == null &&
                (host == "googlevideo.com" || host.endsWith(".googlevideo.com"))
        }
    }

    private class Candidate(val format: JSONObject, val uri: Uri, val sig: String?, val sp: String?, val n: String?)

    suspend fun normalize(context: Context, player: Player, data: JSONObject): String? {
        val candidates = buildList {
            for (name in listOf("formats", "adaptiveFormats")) {
                val formats = data.optJSONArray(name) ?: continue
                for (index in 0 until formats.length()) {
                    val format = formats.optJSONObject(index) ?: continue
                    val direct = mediaUri(format.opt("url") as? String)
                    val cipher = sequenceOf("signatureCipher", "cipher")
                        .mapNotNull { format.opt(it) as? String }.firstOrNull { it.isNotBlank() }
                        ?.let { Uri.parse("https://localhost/?$it") }
                    val uri = direct ?: mediaUri(cipher?.getQueryParameter("url")) ?: continue
                    val sig = if (direct == null) cipher?.getQueryParameter("s")?.takeIf { it.isNotEmpty() } else null
                    val sp = sig?.let { cipher?.getQueryParameter("sp")?.ifBlank { null } ?: "signature" }
                    if (sp != null && (!Regex("[A-Za-z0-9_-]{1,40}").matches(sp) || sp == "n")) continue
                    val n = uri.getQueryParameter("n")?.takeIf { it.isNotEmpty() }
                    add(Candidate(format, uri, sig, sp, n))
                    if (n != null) format.remove("url")
                }
            }
        }
        if (candidates.isEmpty()) {
            return if (data.has("serverAbrStreamingUrl")) SABR_ONLY else null
        }
        val sigs = candidates.mapNotNull { it.sig }.distinct()
        val ns = candidates.mapNotNull { it.n }.distinct()
        var error: String? = null
        val solved = if (sigs.isEmpty() && ns.isEmpty()) emptyMap() else try {
            withTimeout(SOLVE_TIMEOUT_MS) { CipherSolver.solve(context, player, mapOf("sig" to sigs, "n" to ns)) }
                .also { error = it.error }.values
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            error = "quá thời gian"
            emptyMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.cause?.message ?: e.message
            emptyMap()
        }
        val bySig = solved["sig"].orEmpty()
        val byN = solved["n"].orEmpty()
        for (entry in candidates) {
            val replacements = mutableMapOf<String, String>()
            entry.sig?.let { bySig[it]?.let { value -> replacements[entry.sp!!] = value } }
            entry.n?.let { byN[it]?.let { value -> replacements["n"] = value } }
            if ((entry.sig != null && entry.sp !in replacements) || (entry.n != null && "n" !in replacements)) continue
            entry.format.put("url", replaceQuery(entry.uri, replacements).toString())
        }
        return error?.let { "không giải mã được link: ${it.take(160)}" }
    }

    internal fun replaceQuery(uri: Uri, replacements: Map<String, String>): Uri {
        if (replacements.isEmpty()) return uri
        val query = uri.encodedQuery.orEmpty().split('&').filter {
            it.isNotEmpty() && Uri.decode(it.substringBefore('=')) !in replacements
        } + replacements.map { "${Uri.encode(it.key)}=${Uri.encode(it.value)}" }
        return uri.buildUpon().encodedQuery(query.joinToString("&")).build()
    }
}
