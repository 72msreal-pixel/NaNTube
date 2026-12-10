package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Danh sách Shorts đã xem, TÁCH RIÊNG THEO TÀI KHOẢN đang dùng (khách = "guest").
 * Key lưu: "seen:<idTàiKhoản>". Key cũ "seen" (dùng chung mọi acc) bị xoá.
 */
object ShortsSeen {
    private const val PREFS = "nantube_shorts_seen"
    private const val LEGACY_KEY = "seen"
    private const val KEY = "seen:"
    private const val GUEST = "guest"
    private const val MAX = 3000
    private const val KEEP_MS = 7L * 24 * 60 * 60 * 1000

    private val seenByOwner = HashMap<String, LinkedHashMap<String, Long>>()
    private var prefs: SharedPreferences? = null

    private fun owner(): String = AccountStore.selected?.id?.takeIf { it.isNotBlank() } ?: GUEST

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        if (p.contains(LEGACY_KEY)) p.edit().remove(LEGACY_KEY).apply()
    }

    private fun seen(owner: String): LinkedHashMap<String, Long> = seenByOwner.getOrPut(owner) {
        val map = LinkedHashMap<String, Long>()
        val cutoff = System.currentTimeMillis() - KEEP_MS
        for (entry in prefs?.getString(KEY + owner, "").orEmpty().split(',')) {
            val at = entry.substringAfter(':', "").toLongOrNull() ?: continue
            val id = entry.substringBefore(':')
            if (at > cutoff && id.isNotEmpty()) map.putIfAbsent(id, at)
        }
        map
    }

    @Synchronized
    fun add(id: String?) {
        if (PrivacyPrefs.incognito || id.isNullOrEmpty()) return
        val owner = owner()
        val seen = seen(owner)
        seen.remove(id)
        seen[id] = System.currentTimeMillis()
        while (seen.size > MAX) seen.remove(seen.keys.first())
        prefs?.edit()?.putString(KEY + owner, seen.entries.joinToString(",") { "${it.key}:${it.value}" })?.apply()
    }

    /** Xoá danh sách Shorts đã xem của tài khoản đang dùng. */
    @Synchronized
    fun clear() {
        clear(owner())
    }

    /** Xoá danh sách Shorts đã xem của tài khoản có id này (dùng khi xoá acc khỏi app). */
    @Synchronized
    fun clear(ownerId: String) {
        seenByOwner.remove(ownerId)
        prefs?.edit()?.remove(KEY + ownerId)?.apply()
    }

    @Synchronized
    fun contains(id: String?): Boolean = id != null && seen(owner()).containsKey(id)
}
