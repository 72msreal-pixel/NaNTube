package com.nan.nantube.data

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

object MusicDetector {
    private const val PARALLEL = 4
    private const val RETRY_MS = 60_000L
    private const val PER_ID_BUDGET_MS = 10_000L
    private const val PREFS = "music_detector"
    private const val PREFS_KEY = "v1"
    private const val MAX_SAVED = 6_000
    private const val MIN_SEC = 30
    private const val MAX_SEC = 20 * 60

    private val known = ConcurrentHashMap<String, Boolean>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val durations = ConcurrentHashMap<String, String>()
    private val durationFailedAt = ConcurrentHashMap<String, Long>()
    @Volatile private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        p.getString(PREFS_KEY, null)?.split(',')?.forEach { e ->
            if (e.length == 13 && e[11] == ':') known.putIfAbsent(e.substring(0, 11), e[12] == '1')
        }
    }

    private suspend fun resolveDuration(id: String): String? {
        val viaSearch = try {
            VideoRepository.durationViaSearch(ShortDetector.account, id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (viaSearch != null) return viaSearch
        return ShortDetector.lengthSeconds(id)?.let(::clock)
    }

    private fun clock(sec: Int): String {
        val h = sec / 3600
        val m = sec % 3600 / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    private fun save() {
        val p = prefs ?: return
        val all = known.entries.toList().takeLast(MAX_SAVED)
        p.edit().putString(PREFS_KEY, all.joinToString(",") { it.key + ":" + if (it.value) "1" else "0" }).apply()
    }

    fun applyCached(v: VideoItem): VideoItem {
        var out = v
        if (!out.music && known[out.id] == true) out = out.copy(music = true)
        if (out.duration == null && !out.live && !out.isShort) durations[out.id]?.let { out = out.copy(duration = it) }
        return out
    }

    fun needsDuration(v: VideoItem): Boolean {
        if (v.isShort || v.live || v.duration != null || !v.isMusic || v.id.length != 11 || durations.containsKey(v.id)) return false
        durationFailedAt[v.id]?.let { if (System.currentTimeMillis() - it < RETRY_MS) return false }
        return true
    }

    suspend fun fillDurations(current: () -> List<VideoItem>, mark: (Map<String, String>) -> Unit) {
        val tried = HashSet<String>()
        while (true) {
            val todo = current().filter { it.id !in tried && needsDuration(it) }.take(8)
            if (todo.isEmpty()) break
            tried.addAll(todo.map { it.id })
            val found = HashMap<String, String>()
            for (chunk in todo.map { it.id }.chunked(PARALLEL)) {
                val results = coroutineScope {
                    chunk.map { id ->
                        async(Dispatchers.IO) {
                            id to try {
                                withTimeoutOrNull(PER_ID_BUDGET_MS) { resolveDuration(id) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }.awaitAll()
                }
                for ((id, d) in results) {
                    if (d != null) {
                        durations[id] = d
                        durationFailedAt.remove(id)
                        found[id] = d
                    } else durationFailedAt[id] = System.currentTimeMillis()
                }
            }
            if (found.isNotEmpty()) mark(found)
        }
    }

    fun needsCheck(v: VideoItem): Boolean {
        if (v.isShort || v.live || v.music || v.id.length != 11 || known.containsKey(v.id)) return false
        failedAt[v.id]?.let { if (System.currentTimeMillis() - it < RETRY_MS) return false }
        val sec = ShortDetector.seconds(v.duration) ?: return false
        return sec in MIN_SEC..MAX_SEC
    }

    suspend fun check(ids: List<String>): Map<String, Boolean> {
        val out = HashMap<String, Boolean>()
        for (chunk in ids.distinct().chunked(PARALLEL)) {
            val results = coroutineScope {
                chunk.map { id -> async(Dispatchers.IO) { id to withTimeoutOrNull(PER_ID_BUDGET_MS) { probe(id) } } }.awaitAll()
            }
            var changed = false
            for ((id, isMusic) in results) {
                if (isMusic != null) {
                    known[id] = isMusic
                    failedAt.remove(id)
                    out[id] = isMusic
                    changed = true
                } else failedAt[id] = System.currentTimeMillis()
            }
            if (changed) save()
        }
        return out
    }

    suspend fun classify(current: () -> List<VideoItem>, mark: (Set<String>) -> Unit) {
        val tried = HashSet<String>()
        while (true) {
            val todo = current().filter { it.id !in tried && needsCheck(it) }.take(8)
            if (todo.isEmpty()) break
            tried.addAll(todo.map { it.id })
            val found = check(todo.map { it.id }).filterValues { it }.keys
            if (found.isNotEmpty()) mark(found)
        }
    }

    private suspend fun probe(id: String): Boolean? = try {
        val type = MusicRepository.videoType(id, ShortDetector.account)
        type == "MUSIC_VIDEO_TYPE_OMV" || type == "MUSIC_VIDEO_TYPE_ATV"
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
