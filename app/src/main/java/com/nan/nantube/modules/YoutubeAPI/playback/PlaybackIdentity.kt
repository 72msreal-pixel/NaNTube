package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object PlaybackIdentity {
    private const val WINDOW_MS = 6L * 60 * 60 * 1000
    private const val BUDGET = 4
    private const val WALL_MS = 60_000L
    private const val TOLERANCE_MS = 5_000L
    private const val MAX_WALLS = 32

    private val lock = Mutex()
    private var prefs: SharedPreferences? = null

    @Volatile private var kept: String? = null
    @Volatile private var keptAt = 0L

    @Volatile private var current: String? = null

    @Volatile private var due = false
    private val rerolls = ArrayDeque<Long>()
    private val walls = LinkedHashMap<String, Long>()
    private val rerolledVideos = ConcurrentHashMap.newKeySet<String>()
    private val doubtful = ConcurrentHashMap.newKeySet<String>()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences("nantube_playback_identity", Context.MODE_PRIVATE)
        prefs = store
        val now = System.currentTimeMillis()
        store.getString("kept", null)?.takeIf { now - store.getLong("keptAt", 0L) < WINDOW_MS }?.let {
            kept = it
            keptAt = store.getLong("keptAt", 0L)
        }
        store.getString("rerolls", "").orEmpty().split(',').mapNotNullTo(rerolls) { it.toLongOrNull() }
        store.getString("walls", "").orEmpty().split(',').forEach { entry ->
            val key = entry.substringBefore('=')
            val until = entry.substringAfter('=', "").toLongOrNull() ?: return@forEach
            if (key.isNotEmpty() && until > now) walls[key] = until
        }
    }

    suspend fun visitor(): String? = lock.withLock {
        if (due) {
            due = false
            mint()
        }
        val fresh = kept?.takeIf { System.currentTimeMillis() - keptAt < WINDOW_MS }
        val visitor = fresh ?: InnerTube.visitorData()
        current = visitor
        visitor
    }

    suspend fun walledSources(): Set<String> {
        val prefix = fingerprint(visitor()) + "|"
        val now = System.currentTimeMillis()
        return synchronized(walls) {
            if (walls.values.removeAll { it <= now }) save()
            walls.keys.filter { it.startsWith(prefix) }.mapTo(HashSet()) { it.removePrefix(prefix) }
        }
    }

    fun noteRefused(videoId: String, source: String, startedMs: Long, reachedMs: Long) {
        if (PlaybackSource.entries.none { it.name == source && it.identityBound }) return
        val wall = when (classify(startedMs, reachedMs)) {
            Mark.NONE -> return
            Mark.WALL -> true
            Mark.AMBIGUOUS -> isWalled(fingerprint(current), source) || !doubtful.add(videoId)
        }
        if (!wall) return
        synchronized(walls) {
            val key = fingerprint(current) + "|" + source
            walls.remove(key)
            walls[key] = System.currentTimeMillis() + WINDOW_MS
            while (walls.size > MAX_WALLS) walls.remove(walls.keys.first())
            save()
        }
        rerollSoon(videoId)
    }

    fun rerollSoon(videoId: String, force: Boolean = false) {
        if (rerolledVideos.add(videoId) || force) due = true
        if (rerolledVideos.size > 64) rerolledVideos.clear()
    }

    private suspend fun mint() {
        val now = System.currentTimeMillis()
        val spent = synchronized(walls) {
            rerolls.removeAll { now - it >= WINDOW_MS }
            rerolls.size >= BUDGET
        }
        if (spent) return
        val fresh = InnerTube.mintVisitor() ?: return
        synchronized(walls) {
            rerolls.addLast(now)
            kept = fresh
            keptAt = now
            save()
        }
        PoToken.invalidate(force = true)
    }

    private enum class Mark { NONE, WALL, AMBIGUOUS }

    private fun classify(startedMs: Long, reachedMs: Long): Mark = when {
        reachedMs < WALL_MS - TOLERANCE_MS -> Mark.NONE
        startedMs < WALL_MS - TOLERANCE_MS -> if (reachedMs < WALL_MS + TOLERANCE_MS) Mark.WALL else Mark.NONE
        reachedMs - startedMs < 2 * TOLERANCE_MS -> Mark.AMBIGUOUS
        else -> Mark.NONE
    }

    private fun isWalled(fingerprint: String, source: String): Boolean =
        synchronized(walls) { (walls["$fingerprint|$source"] ?: 0L) > System.currentTimeMillis() }

    private fun fingerprint(visitor: String?): String = Integer.toHexString(visitor.orEmpty().hashCode())

    private fun save() {
        val store = prefs ?: return
        store.edit()
            .putString("kept", kept).putLong("keptAt", keptAt)
            .putString("rerolls", rerolls.joinToString(","))
            .putString("walls", walls.entries.joinToString(",") { "${it.key}=${it.value}" })
            .apply()
    }
}
