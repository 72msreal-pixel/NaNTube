package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Vị trí xem dở của từng video, TÁCH RIÊNG THEO TÀI KHOẢN (khách = "guest").
 * Key lưu: "<idTàiKhoản>|<idVideo>". Key cũ chỉ có "<idVideo>" (bản cũ dùng chung mọi acc) sẽ bị xoá,
 * vì không biết nó thuộc acc nào — giữ lại thì acc khác vẫn bị dính thời gian xem của acc kia.
 */
object WatchPositions {
    private const val PREFS = "nantube_watch_positions"
    private const val SHORT_MAX_MS = 6 * 60 * 1000L
    private const val ENDED_MS = 3_000L
    private const val FINISHED_MS = 1_000L
    private const val MAX_ENTRIES = 300
    private const val TRIM_COUNT = 50
    private const val SERVER_MAX_PROGRESS = 0.95f
    private const val SEP = '|'
    private const val GUEST = "guest"

    private class Entry(val positionMs: Long, val durationMs: Long, val savedAt: Long)

    private var legacyPurged = false

    private fun owner(account: Account?) = account?.id?.takeIf { it.isNotBlank() } ?: GUEST

    private fun key(account: Account?, id: String) = "${owner(account)}$SEP$id"

    @Synchronized
    private fun prefs(context: Context): SharedPreferences {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!legacyPurged) {
            legacyPurged = true
            val legacy = prefs.all.keys.filter { SEP !in it }
            if (legacy.isNotEmpty()) prefs.edit().apply { legacy.forEach { remove(it) } }.apply()
        }
        return prefs
    }

    private fun read(prefs: SharedPreferences, key: String): Entry? {
        val parts = prefs.getString(key, null)?.split('|') ?: return null
        if (parts.size != 3) return null
        return Entry(parts[0].toLongOrNull() ?: return null, parts[1].toLongOrNull() ?: return null, parts[2].toLongOrNull() ?: 0L)
    }

    fun save(context: Context, account: Account?, id: String, positionMs: Long, durationMs: Long) {
        if (PrivacyPrefs.incognito || durationMs <= 0L) return
        val finished = durationMs - positionMs <= FINISHED_MS
        val position = if (finished) durationMs else positionMs.coerceAtLeast(0L)
        val prefs = prefs(context)
        val edit = prefs.edit().putString(key(account, id), "$position|$durationMs|${System.currentTimeMillis()}")
        if (prefs.all.size >= MAX_ENTRIES) {
            prefs.all.keys.mapNotNull { k -> read(prefs, k)?.let { k to it.savedAt } }
                .sortedBy { it.second }.take(TRIM_COUNT).forEach { edit.remove(it.first) }
        }
        edit.apply()
    }

    /** Xoá vị trí xem dở của MỘT tài khoản (khách nếu null). */
    fun clear(context: Context, account: Account?) = clear(context, owner(account))

    /** Xoá vị trí xem dở của tài khoản có id này (dùng khi xoá acc khỏi app). */
    fun clear(context: Context, ownerId: String) {
        val prefs = prefs(context)
        val mine = prefs.all.keys.filter { it.startsWith("$ownerId$SEP") }
        if (mine.isNotEmpty()) prefs.edit().apply { mine.forEach { remove(it) } }.apply()
    }

    fun resumeMs(context: Context, account: Account?, video: VideoItem, durationMs: Long): Long {
        val saved = read(prefs(context), key(account, video.id))
        if (saved != null) {
            val ended = saved.durationMs - saved.positionMs < ENDED_MS
            return if (saved.durationMs < SHORT_MAX_MS || ended) 0L else saved.positionMs
        }
        val progress = video.progress
        if (durationMs < SHORT_MAX_MS || progress <= 0f || progress >= SERVER_MAX_PROGRESS) return 0L
        return (durationMs * progress).toLong()
    }
}
