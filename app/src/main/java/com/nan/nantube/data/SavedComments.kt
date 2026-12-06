package com.nan.nantube.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object SavedComments {
    private const val FEATURE = "saved_comments"
    private const val LEGACY_PREFS = "nantube_saved_comments"
    private const val LEGACY_KEY = "saved"

    private var appContext: Context? = null
    private var legacyPending = true
    private val cache = HashMap<String, ArrayList<JSONObject>>()

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        NanStorage.init(context)
        NanStorage.addReloadListener { synchronized(this) { cache.clear() } }
    }

    private fun key(account: Account?) = account?.id ?: "guest"

    @Synchronized
    private fun list(account: Account?): ArrayList<JSONObject> = cache.getOrPut(key(account)) {
        val items = ArrayList<JSONObject>()
        val arr = NanStorage.readJson(FEATURE, account) as? JSONArray
        if (arr != null) for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { items.add(it) }
        if (legacyPending) {
            legacyPending = false
            val old = migrateLegacy()
            if (old.isNotEmpty()) {
                items.addAll(old.filter { o -> items.none { it.optString("id") == o.optString("id") } })
                NanStorage.writeJson(FEATURE, account, JSONArray(items))
            }
        }
        items
    }

    private fun migrateLegacy(): List<JSONObject> {
        val prefs = appContext?.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE) ?: return emptyList()
        val raw = prefs.getString(LEGACY_KEY, null) ?: return emptyList()
        val result = ArrayList<JSONObject>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { result.add(it) }
        }
        prefs.edit().remove(LEGACY_KEY).apply()
        return result
    }

    @Synchronized
    fun all(account: Account?): List<JSONObject> = list(account).toList()

    @Synchronized
    fun remove(account: Account?, id: String) {
        if (list(account).removeAll { it.optString("id") == id }) save(account)
    }

    private fun save(account: Account?) = NanStorage.writeJson(FEATURE, account, JSONArray(list(account)))

    @Synchronized
    fun clear(account: Account?) {
        list(account).clear()
        save(account)
    }

    @Synchronized
    fun contains(account: Account?, id: String) = list(account).any { it.optString("id") == id }

    @Synchronized
    fun hasVideo(account: Account?, videoId: String) = list(account).any { it.optString("video") == videoId }

    @Synchronized
    fun toggle(account: Account?, videoId: String, item: CommentItem): Boolean {
        val items = list(account)
        val had = items.removeAll { it.optString("id") == item.id }
        if (!had) {
            items.add(
                0,
                JSONObject().put("id", item.id).put("video", videoId).put("author", item.author).put("text", item.text)
                    .put("savedAt", System.currentTimeMillis())
            )
        }
        save(account)
        return !had
    }
}
