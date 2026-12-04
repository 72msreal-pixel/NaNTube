package com.nan.nantube.data

import android.content.Context
import org.json.JSONArray
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

object SearchHistory {
    private const val PREFS = "nantube_search"
    private const val KEY = "history"
    private const val MAX = 30

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(owner: String?) = if (owner == null) KEY else "$KEY:$owner"

    fun load(context: Context, owner: String? = null): List<String> = try {
        val arr = JSONArray(prefs(context).getString(key(owner), "[]"))
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    } catch (_: Exception) {
        emptyList()
    }

    private fun save(context: Context, owner: String?, list: List<String>) {
        val arr = JSONArray()
        list.take(MAX).forEach { arr.put(it) }
        prefs(context).edit().putString(key(owner), arr.toString()).apply()
    }

    fun add(context: Context, query: String, owner: String? = null) {
        val q = query.trim()
        if (PrivacyPrefs.incognito || q.isEmpty()) return
        save(context, owner, listOf(q) + load(context, owner).filter { !it.equals(q, ignoreCase = true) })
    }

    fun remove(context: Context, query: String, owner: String? = null) =
        save(context, owner, load(context, owner).filter { !it.equals(query, ignoreCase = true) })

    fun clear(context: Context, owner: String? = null) = save(context, owner, emptyList())

    suspend fun clearAccount(account: Account) {
        InnerTube.callAny("history/clear_search_history", JSONObject().put("nop", "false"), account)
    }

    /**
     * Xóa 1 mục khỏi lịch sử tìm kiếm của tài khoản trên YouTube (complete/deleteitems, endpoint của ô tìm kiếm web),
     * rồi hỏi lại server để chắc chắn mục đó đã mất. Trả về lịch sử mới của server nếu xóa thật sự thành công, ngược lại null.
     */
    suspend fun removeFromAccount(account: Account, query: String): List<String>? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val before = SearchSuggest.historyOrNull(account)
        // Chỉ tin kết quả khi mục đã mất VÀ các mục khác vẫn còn. Danh sách rỗng bất ngờ = có thể tải lỗi, không coi là thành công.
        fun gone(list: List<String>?): Boolean {
            if (list == null || list.any { it.equals(q, ignoreCase = true) }) return false
            val others = before?.count { !it.equals(q, ignoreCase = true) } ?: 0
            return list.isNotEmpty() || others == 0
        }
        if (before != null && before.none { it.equals(q, ignoreCase = true) }) return before
        val enc = URLEncoder.encode(q, "UTF-8")
        val common = "hl=${LanguagePrefs.hl}&gl=${LanguagePrefs.gl}&ds=yt&xhr=t&oe=utf-8&xssi=t&delq=$enc"
        val web = account.kind == LoginKind.WEB
        val auth = try {
            InnerTube.authHeaders(account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        val attempts = listOfNotNull(
            if (web) {
                "https://suggestqueries-clients6.youtube.com/complete/deleteitems?client=youtube&gs_ri=youtube&cp=1&authuser=${account.authUser}&$common" to
                    (auth + mapOf("Origin" to InnerTube.ORIGIN, "Referer" to InnerTube.ORIGIN + "/"))
            } else null,
            "https://clients1.google.com/complete/deleteitems?client=youtube-lr&$common" to (if (web) emptyMap() else auth),
            "https://clients1.google.com/complete/deleteitems?client=youtube&$common" to (if (web) emptyMap() else auth),
            "https://suggestqueries-clients6.youtube.com/complete/deleteitems?client=youtube&authuser=${account.authUser}&$common" to
                (if (web) auth + mapOf("Origin" to InnerTube.ORIGIN, "Referer" to InnerTube.ORIGIN + "/") else auth)
        )
        for ((url, headers) in attempts) {
            try {
                Http.get(url, headers)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            val after = SearchSuggest.historyOrNull(account)
            if (gone(after)) return after
        }
        return null
    }

    private fun hiddenKey(owner: String?) = "hidden:" + (owner ?: "guest")

    fun hidden(context: Context, owner: String? = null): Set<String> = try {
        val arr = JSONArray(prefs(context).getString(hiddenKey(owner), "[]"))
        List(arr.length()) { arr.optString(it).lowercase() }.filter { it.isNotBlank() }.toSet()
    } catch (_: Exception) {
        emptySet()
    }

    fun hide(context: Context, query: String, owner: String? = null) {
        val arr = JSONArray()
        (hidden(context, owner) + query.trim().lowercase()).take(200).forEach { arr.put(it) }
        prefs(context).edit().putString(hiddenKey(owner), arr.toString()).apply()
    }

    fun unhide(context: Context, query: String, owner: String? = null) {
        val set = hidden(context, owner) - query.trim().lowercase()
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        prefs(context).edit().putString(hiddenKey(owner), arr.toString()).apply()
    }
}
