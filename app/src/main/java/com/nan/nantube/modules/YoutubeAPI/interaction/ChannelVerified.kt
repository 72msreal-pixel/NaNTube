package com.nan.nantube.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

object ChannelVerified {
    private const val BASE = "https://www.youtube.com/youtubei/v1/"
    private const val WEB_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    private val MARKERS = listOf(
        "BADGE_STYLE_TYPE_VERIFIED",
        "CHECK_CIRCLE_THICK",
        "CHECK_CIRCLE_FILLED",
        "OFFICIAL_ARTIST_BADGE"
    )

    private val known = ConcurrentHashMap<String, Boolean>()
    private val gate = Semaphore(3)

    fun cached(channelId: String?): Boolean? = channelId?.let { known[it] }

    fun read(channelId: String, header: JSONObject?): Boolean {
        val text = header?.toString().orEmpty()
        return MARKERS.any { text.contains(it) }.also { known[channelId] = it }
    }

    suspend fun check(channelId: String?): Boolean {
        val id = channelId?.takeIf { it.startsWith("UC") } ?: return false
        known[id]?.let { return it }
        return try {
            gate.withPermit {
                known[id]?.let { return@withPermit it }
                val client = JSONObject().put("clientName", "WEB").put("clientVersion", "2.20250120.01.00")
                    .put("hl", "en").put("gl", "US")
                val body = JSONObject().put("context", JSONObject().put("client", client)).put("browseId", id)
                val res = Http.postJson(
                    "${BASE}browse?prettyPrint=false&key=$WEB_KEY", body,
                    mapOf("Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")
                )
                if (res.code !in 200..299) return@withPermit false
                read(id, JSONObject(res.body).optJSONObject("header"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}
