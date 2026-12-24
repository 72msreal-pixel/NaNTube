package com.nan.nantube.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

enum class Tick { NONE, CHECK, ARTIST }

object ChannelVerified {
    private val ARTIST_MARKERS = listOf(
        "BADGE_STYLE_TYPE_VERIFIED_ARTIST",
        "OFFICIAL_ARTIST_BADGE",
        "\"AUDIO_BADGE\""
    )

    private val MARKERS = listOf(
        "BADGE_STYLE_TYPE_VERIFIED",
        "CHECK_CIRCLE_THICK",
        "CHECK_CIRCLE_FILLED"
    )

    private val known = ConcurrentHashMap<String, Tick>()
    private val gate = Semaphore(3)

    private val ids = ConcurrentHashMap<String, String>()

    fun cached(channelId: String?): Tick? = channelId?.let { known[it] }

    fun cachedId(handle: String): String? = ids[handle]

    /** Bình luận không kèm ID kênh: đổi @handle ra ID. */
    suspend fun idOf(handle: String): String? {
        if (!handle.startsWith("@")) return null
        ids[handle]?.let { return it }
        return try {
            gate.withPermit {
                val body = JSONObject().put("url", "https://www.youtube.com/$handle")
                val answer = InnerTube.call("navigation/resolve_url", body, null)
                findKey(answer, "browseEndpoint")?.optString("browseId")
                    ?.takeIf { it.startsWith("UC") }?.also { ids[handle] = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun read(channelId: String, header: JSONObject?): Tick {
        val text = header?.toString().orEmpty()
        val tick = when {
            ARTIST_MARKERS.any { text.contains(it) } -> Tick.ARTIST
            MARKERS.any { text.contains(it) } -> Tick.CHECK
            else -> Tick.NONE
        }
        return tick.also { known[channelId] = it }
    }

    suspend fun check(channelId: String?): Tick {
        val id = channelId?.takeIf { it.startsWith("UC") } ?: return Tick.NONE
        known[id]?.let { return it }
        return try {
            gate.withPermit {
                known[id]?.let { return@withPermit it }
                // Cùng request với bảng hồ sơ (chỗ tick đang hiện đúng)
                val header = InnerTube.call("browse", JSONObject().put("browseId", id), null).optJSONObject("header")
                // Không có header thì không nhớ NONE, lần sau hỏi lại
                if (header == null) Tick.NONE else read(id, header)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Tick.NONE
        }
    }
}
