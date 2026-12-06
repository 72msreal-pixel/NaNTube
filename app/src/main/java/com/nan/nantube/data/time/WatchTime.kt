package com.nan.nantube.data.time

import android.os.SystemClock
import com.nan.nantube.data.NanStorage
import java.util.TimeZone
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

object WatchTime {
    private const val FEATURE = "watch_time"
    private const val DAY_MS = 86_400_000L
    private const val KEEP_DAYS = 14
    private const val SAVE_EVERY_MS = 20_000L
    private const val MAX_STEP_MS = 5_000L

    private val total = HashMap<Long, Long>()
    private val shorts = HashMap<Long, Long>()
    private var loaded = false
    private var dirty = false
    private var savedAt = 0L

    fun today(): Long {
        val now = System.currentTimeMillis()
        return (now + TimeZone.getDefault().getOffset(now)) / DAY_MS
    }

    @Synchronized
    fun watched(day: Long): Long = total[day] ?: 0L

    @Synchronized
    fun shortsWatched(day: Long = today()): Long = shorts[day] ?: 0L

    fun week(back: Int = 0): List<Long> {
        val last = today() - back * 7L
        return (last - 6..last).map { watched(it) }
    }

    suspend fun ensureLoaded() {
        TimePrefs.ensureLoaded()
        if (loaded) return
        withContext(Dispatchers.IO) { load() }
    }

    @Synchronized
    private fun load() {
        if (loaded) return
        val json = NanStorage.readJson(FEATURE, null) as? JSONObject
        json?.keys()?.forEach { key ->
            val day = key.toLongOrNull() ?: return@forEach
            val item = json.optJSONObject(key) ?: return@forEach
            total[day] = item.optLong("t")
            shorts[day] = item.optLong("s")
        }
        loaded = true
    }

    @Synchronized
    private fun add(ms: Long, short: Boolean) {
        val day = today()
        total[day] = watched(day) + ms
        if (short) shorts[day] = shortsWatched(day) + ms
        dirty = true
    }

    private fun save() {
        val json = synchronized(this) {
            val oldest = today() - KEEP_DAYS
            total.keys.removeAll { it <= oldest }
            shorts.keys.removeAll { it <= oldest }
            dirty = false
            JSONObject().also { out ->
                total.forEach { (day, ms) -> out.put(day.toString(), JSONObject().put("t", ms).put("s", shorts[day] ?: 0L)) }
            }
        }
        NanStorage.writeJson(FEATURE, null, json)
    }

    suspend fun track(short: Boolean, playing: () -> Boolean, pause: () -> Unit) {
        ensureLoaded()
        var last = SystemClock.elapsedRealtime()
        try {
            while (true) {
                delay(1_000L)
                val now = SystemClock.elapsedRealtime()
                val step = (now - last).coerceAtMost(MAX_STEP_MS)
                last = now
                if (playing()) {
                    add(step, short)
                    TimeReminders.onPlaying(short, step, pause)
                }
                if (dirty && now - savedAt >= SAVE_EVERY_MS) {
                    savedAt = now
                    withContext(Dispatchers.IO) { save() }
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { if (dirty) save() }
        }
    }
}
