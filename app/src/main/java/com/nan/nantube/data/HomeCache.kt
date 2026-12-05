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

    fun readJson(account: Account?, arg: String, maxAge: Long = MAX_AGE_MS): JSONObject? {
        val raw = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getString(key(account, arg), null) ?: return null
        return try {
            JSONObject(raw).takeIf { System.currentTimeMillis() - it.optLong("at") <= maxAge }
        } catch (_: Exception) {
            null
        }
    }

    fun writeJson(account: Account?, arg: String, body: JSONObject) {
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        prefs.edit().putString(key(account, arg), body.put("at", System.currentTimeMillis()).toString()).apply()
    }

    fun read(account: Account?, arg: String, maxAge: Long = MAX_AGE_MS): Paged<VideoItem>? {
        val arr = readJson(account, arg, maxAge)?.optJSONArray("items") ?: return null
        val items = (0 until arr.length()).mapNotNull { VideoJson.decode(arr.optJSONObject(it)) }
        return if (items.isEmpty()) null else Paged(items, null)
    }

    fun write(account: Account?, arg: String, page: Paged<VideoItem>, keepShorts: Boolean = false) {
        val keep = page.items.filter { it.playlist == null && (keepShorts || !it.isShort) }.take(MAX_ITEMS)
        if (keep.isEmpty()) return
        val arr = JSONArray()
        keep.forEach { arr.put(VideoJson.encode(it)) }
        writeJson(account, arg, JSONObject().put("items", arr))
    }
}
