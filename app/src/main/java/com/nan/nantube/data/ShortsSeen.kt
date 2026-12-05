package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences

object ShortsSeen {
    private const val PREFS = "nantube_shorts_seen"
    private const val KEY = "seen"
    private const val MAX = 3000
    private const val KEEP_MS = 7L * 24 * 60 * 60 * 1000

    private val seen = LinkedHashMap<String, Long>()
    private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val cutoff = System.currentTimeMillis() - KEEP_MS
        for (entry in p.getString(KEY, "").orEmpty().split(',')) {
            val at = entry.substringAfter(':', "").toLongOrNull() ?: continue
            val id = entry.substringBefore(':')
            if (at > cutoff && id.isNotEmpty()) seen.putIfAbsent(id, at)
        }
    }

    @Synchronized
    fun add(id: String?) {
        if (PrivacyPrefs.incognito || id.isNullOrEmpty()) return
        seen.remove(id)
        seen[id] = System.currentTimeMillis()
        while (seen.size > MAX) seen.remove(seen.keys.first())
        prefs?.edit()?.putString(KEY, seen.entries.joinToString(",") { "${it.key}:${it.value}" })?.apply()
    }

    @Synchronized
    fun clear() {
        seen.clear()
        prefs?.edit()?.remove(KEY)?.apply()
    }

    @Synchronized
    fun contains(id: String?): Boolean = id != null && seen.containsKey(id)
}
