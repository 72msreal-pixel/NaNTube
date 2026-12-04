package com.nan.nantube.data

import android.content.Context
import com.nan.nantube.data.storage.VideoJson
import org.json.JSONArray
import org.json.JSONObject

object HomeCache {
    private const val PREFS = "nantube_home_cache"
    private const val MAX_ITEMS = 30
    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    private fun key(account: Account?, arg: String) = (account?.id ?: "") + "|" + arg

    fun read(account: Account?, arg: String): Paged<VideoItem>? {
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return null
        val raw = prefs.getString(key(account, arg), null) ?: return null
        return try {
            val o = JSONObject(raw)
            if (System.currentTimeMillis() - o.optLong("at") > MAX_AGE_MS) return null
            val arr = o.getJSONArray("items")
            val items = (0 until arr.length()).mapNotNull { VideoJson.decode(arr.optJSONObject(it)) }
            if (items.isEmpty()) null else Paged(items, null)
        } catch (_: Exception) {
            null
        }
    }

    fun write(account: Account?, arg: String, page: Paged<VideoItem>) {
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        val keep = page.items.filter { it.playlist == null && !it.isShort }.take(MAX_ITEMS)
        if (keep.isEmpty()) return
        val arr = JSONArray()
        keep.forEach { arr.put(VideoJson.encode(it)) }
        prefs.edit().putString(key(account, arg), JSONObject().put("at", System.currentTimeMillis()).put("items", arr).toString()).apply()
    }
}
