package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

object ShortDetector {
    private const val TAG = "ShortDetector"
    private const val MAX_SHORT_SEC = 180
    private const val PARALLEL = 4
    private const val RETRY_MS = 60_000L
    private const val PER_ID_BUDGET_MS = 12_000L
    private const val PREFS = "short_detector"
    private const val PREFS_KEY = "v2"
    private val NOT_SHORT_TITLE = Regex(
        "tuyển tập|tổng hợp|compilation|best of|full (album|episode|movie)|non-?stop|playlist|\\d+\\s*(hours?|giờ)",
        RegexOption.IGNORE_CASE
    )
    private const val MAX_SAVED = 6_000

    private val known = ConcurrentHashMap<String, Boolean>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    @Volatile private var prefs: android.content.SharedPreferences? = null
    @Volatile private var appContext: Context? = null

    @Volatile var account: Account? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        p.getString(PREFS_KEY, null)?.split(',')?.forEach { e ->
            val i = e.indexOf(':')
            if (i == 11 && e.length == 13) known.putIfAbsent(e.substring(0, 11), e[12] == '1')
        }
    }

    private fun save() {
        val p = prefs ?: return
        val all = known.entries.toList().takeLast(MAX_SAVED)
        p.edit().remove("v").putString(PREFS_KEY, all.joinToString(",") { it.key + ":" + if (it.value) "1" else "0" }).apply()
    }

    fun applyCached(v: VideoItem): VideoItem = if (!v.isShort && known[v.id] == true) v.copy(isShort = true) else v

    fun needsCheck(v: VideoItem): Boolean {
        if (v.isShort || v.live || v.id.length != 11 || known.containsKey(v.id)) return false
        if (v.isMusic || NOT_SHORT_TITLE.containsMatchIn(v.title)) return false
        failedAt[v.id]?.let { if (System.currentTimeMillis() - it < RETRY_MS) return false }
        val sec = seconds(v.duration) ?: return false
        return sec in 1..MAX_SHORT_SEC
    }

    fun declare(shorts: Collection<String>, others: Collection<String>) {
        if (shorts.isEmpty() && others.isEmpty()) return
        for (id in others) if (id.length == 11) { known[id] = false; failedAt.remove(id) }
        for (id in shorts) if (id.length == 11) { known[id] = true; failedAt.remove(id) }
        save()
    }

    internal fun seconds(duration: String?): Int? {
        val parts = duration?.trim()?.split(':') ?: return null
        if (parts.isEmpty() || parts.size > 3) return null
        var total = 0
        for (p in parts) total = total * 60 + (p.trim().toIntOrNull() ?: return null)
        return total
    }

    suspend fun resolve(items: List<VideoItem>, budgetMs: Long = 4_000L): List<VideoItem> {
        val todo = items.map(::applyCached).filter { needsCheck(it) }.map { it.id }
        if (todo.isNotEmpty()) withTimeoutOrNull(budgetMs) { check(todo) }
        return items.map(::applyCached)
    }

    suspend fun check(ids: List<String>): Map<String, Boolean> {
        val out = HashMap<String, Boolean>()
        for (chunk in ids.distinct().chunked(PARALLEL)) {
            val results = coroutineScope {
                chunk.map { id -> async(Dispatchers.IO) { id to withTimeoutOrNull(PER_ID_BUDGET_MS) { probe(id) } } }.awaitAll()
            }
            var changed = false
            for ((id, isShort) in results) {
                if (isShort != null) {
                    known[id] = isShort
                    failedAt.remove(id)
                    out[id] = isShort
                    changed = true
                } else {
                    failedAt[id] = System.currentTimeMillis()
                }
            }
            if (changed) save()
        }
        return out
    }

    private suspend fun probe(id: String): Boolean? {
        val context = appContext ?: return null
        val refusals = PlaybackRefusals()
        val isShort = PlaybackSource.walk(context, account, id, refusals = refusals, probeOnly = true) { answer ->
            verdict(answer.json).also { Log.d(TAG, "$id: ${answer.source.name} -> ${describe(answer.json)} => $it") }
        }
        if (isShort == null) Log.d(TAG, tr(TextKey.Text0Unreadable1, id, refusals))
        return isShort
    }

    internal suspend fun lengthSeconds(id: String): Int? {
        val context = appContext ?: return null
        return PlaybackSource.walk(context, account, id, probeOnly = true) { answer ->
            answer.json.dig("videoDetails", "lengthSeconds")?.toString()?.toIntOrNull()?.takeIf { it > 0 }
        }
    }

    internal fun verdict(json: JSONObject): Boolean? {
        if ((json.dig("playabilityStatus", "status") as? String) != "OK") return null
        if (json.dig("videoDetails", "isLive") == true || json.dig("videoDetails", "isUpcoming") == true) return false
        val sec = json.dig("videoDetails", "lengthSeconds")?.toString()?.toIntOrNull()
        if (sec != null && sec > MAX_SHORT_SEC) return false
        if (json.dig("microformat", "playerMicroformatRenderer", "isShortsEligible") == false) return false
        val (w, h) = dimensions(json) ?: return null
        return w * 10 <= h * 8
    }

    internal fun dimensions(json: JSONObject): Pair<Int, Int>? {
        val data = json.optJSONObject("streamingData")
        for (key in listOf("adaptiveFormats", "formats")) {
            val arr = data?.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                if (!f.optString("mimeType").startsWith("video/")) continue
                val w = f.optInt("width")
                val h = f.optInt("height")
                if (w > 0 && h > 0) return w to h
            }
        }
        val embed = json.optJSONObject("microformat")?.optJSONObject("playerMicroformatRenderer")?.optJSONObject("embed")
        val w = embed?.opt("width")?.toString()?.toIntOrNull() ?: 0
        val h = embed?.opt("height")?.toString()?.toIntOrNull() ?: 0
        return if (w > 0 && h > 0) w to h else null
    }

    private fun describe(json: JSONObject): String =
        "status=${json.dig("playabilityStatus", "status")} len=${json.dig("videoDetails", "lengthSeconds")} dim=${dimensions(json)}"
}
