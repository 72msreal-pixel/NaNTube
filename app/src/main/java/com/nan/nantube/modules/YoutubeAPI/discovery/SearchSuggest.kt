package com.nan.nantube.data

import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import org.json.JSONArray

object SearchSuggest {
    const val MAX = 20

    private val HTML_TAG = Regex("<[^>]*>")

    suspend fun suggestions(query: String, account: Account? = null): List<String> {
        val q = query.trim()
        return if (q.isEmpty()) emptyList() else fetch(q, account)
    }

    suspend fun history(account: Account?): List<String> = if (account == null) emptyList() else fetch("", account)

    /** Lịch sử tìm kiếm mới nhất từ server (bỏ cache). null = không liên lạc được với server. */
    suspend fun historyOrNull(account: Account): List<String>? = fetchRaw("", account, fresh = true)

    private suspend fun fetch(q: String, account: Account?): List<String> = fetchRaw(q, account, false) ?: emptyList()

    private suspend fun fetchRaw(q: String, account: Account?, fresh: Boolean): List<String>? {
        var reached = false
        val enc = URLEncoder.encode(q, "UTF-8")
        val hl = LanguagePrefs.hl
        val gl = LanguagePrefs.gl
        val web = account?.kind == LoginKind.WEB
        val webUrl = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&hl=$hl&gl=$gl&gs_ri=youtube&ds=yt&cp=1&xhr=t&oe=utf-8&xssi=t&authuser=${account?.authUser}&q=$enc"
        val urls = listOfNotNull(
            webUrl.takeIf { web },
            "https://clients1.google.com/complete/search?client=youtube-lr&ds=yt&xhr=t&oe=utf-8&xssi=t&hl=$hl&gl=$gl&q=$enc",
            "https://clients1.google.com/complete/search?client=youtube&ds=yt&hl=$hl&gl=$gl&xhr=t&oe=utf-8&xssi=t&q=$enc",
            "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=$hl&oe=utf-8&q=$enc".takeIf { q.isNotEmpty() }
        )
        val auth = try {
            InnerTube.authHeaders(account)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        for (url in urls) {
            try {
                val headers = when {
                    url == webUrl -> auth + mapOf("Origin" to InnerTube.ORIGIN, "Referer" to InnerTube.ORIGIN + "/")
                    web -> emptyMap()
                    else -> auth
                }
                val res = Http.get(url, if (fresh) headers + mapOf("Cache-Control" to "no-cache", "Pragma" to "no-cache") else headers)
                if (res.code in 200..299) {
                    reached = true
                    parse(res.body).takeIf { it.isNotEmpty() }?.let { return it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return if (reached) emptyList() else null
    }

    internal fun parse(body: String): List<String> {
        val start = body.indexOf('[')
        if (start < 0) return emptyList()
        val list = try {
            JSONArray(body.substring(start)).optJSONArray(1)
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (i in 0 until list.length()) {
            val raw = when (val item = list.opt(i)) {
                is String -> item
                is JSONArray -> item.optString(0)
                else -> ""
            }
            val text = raw.replace(HTML_TAG, "").trim()
            if (text.isNotEmpty()) out.add(text)
            if (out.size >= MAX) break
        }
        return out.toList()
    }
}
