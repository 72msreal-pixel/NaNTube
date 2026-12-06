package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.net.Uri
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

object TvPlayback {
    private const val ORIGIN = "https://www.youtube.com"
    private const val LOUNGE = "$ORIGIN/api/lounge"
    private const val FORM = "application/x-www-form-urlencoded"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/96.0.4664.45 Safari/537.36"
    private val headers = mapOf("User-Agent" to USER_AGENT, "Origin" to ORIGIN, "Referer" to "$ORIGIN/")

    private class Session(val sid: String, val gsessionId: String, val lastEvent: Int)

    suspend fun play(code: String, videoId: String) {
        val token = pair(code).token
        playWithToken(token, videoId)
    }

    suspend fun playOn(tv: PairedTv, videoId: String) = playWithToken(tv.token, videoId)

    private suspend fun playWithToken(token: String, videoId: String) {
        val rid = (10_000..89_999).random()
        val session = connect(token, rid)
        sendVideo(session, token, rid + 1, videoId)
    }

    suspend fun pair(code: String): PairedTv {
        val digits = code.filter { it.isDigit() }
        require(digits.length == 12) { tr(TextKey.TheTvCodeMustHave12Digits) }
        val res = Http.post("$LOUNGE/pairing/get_screen", form("pairing_code" to digits), FORM, headers)
        check(res.code in 200..299) { tr(TextKey.CannotPairTvCheckTheCodeAnd) }
        val screen = JSONObject(res.body).optJSONObject("screen")
        val token = screen?.optString("loungeToken")?.ifBlank { null } ?: error(tr(TextKey.TheTvCodeIsInvalidOrHas))
        val name = screen.optString("name").ifBlank { null } ?: "TV"
        return PairedTv(name, token)
    }

    private suspend fun connect(token: String, rid: Int): Session {
        val body = form(
            "app" to "web", "mdx-version" to "3", "name" to "NaNTube", "id" to UUID.randomUUID().toString(),
            "device" to "REMOTE_CONTROL", "capabilities" to "que,dsdtr,atsp", "method" to "setPlaylist",
            "magnaKey" to "cloudPairedDevice", "ui" to "", "theme" to "cl", "loungeIdToken" to token
        )
        val res = Http.post(bindUrl("RID" to rid.toString(), "auth_failure_option" to "send_error"), body, FORM, headers)
        check(res.code in 200..299) { tr(TextKey.CannotConnectToTv) }
        return parseSession(res.body)
    }

    private suspend fun sendVideo(session: Session, token: String, rid: Int, videoId: String) {
        val url = bindUrl(
            "RID" to rid.toString(), "SID" to session.sid, "gsessionid" to session.gsessionId,
            "AID" to session.lastEvent.toString(), "loungeIdToken" to token
        )
        val body = form(
            "count" to "1", "ofs" to "0", "req0__sc" to "setPlaylist", "req0_videoId" to videoId,
            "req0_videoIds" to videoId, "req0_currentIndex" to "0", "req0_currentTime" to "0",
            "req0_listId" to "", "req0_audioOnly" to "false", "req0_params" to "", "req0_playerParams" to ""
        )
        val res = Http.post(url, body, FORM, headers)
        check(res.code in 200..299) { tr(TextKey.TheTvDidNotReceiveThePlay) }
    }

    private fun parseSession(body: String): Session {
        var rest = body.trimStart()
        var sid: String? = null
        var gsid: String? = null
        var lastEvent = 0
        while (rest.isNotEmpty()) {
            val newline = rest.indexOf('\n')
            val length = if (newline < 0) null else rest.substring(0, newline).trim().toIntOrNull()
            if (length == null) break
            val end = minOf(newline + 1 + length, rest.length)
            val frame = JSONArray(rest.substring(newline + 1, end))
            for (i in 0 until frame.length()) {
                val message = frame.optJSONArray(i) ?: continue
                lastEvent = maxOf(lastEvent, message.optInt(0))
                val event = message.optJSONArray(1) ?: continue
                when (event.optString(0)) {
                    "c" -> sid = event.optString(1).ifBlank { null }
                    "S" -> gsid = event.optString(1).ifBlank { null }
                }
            }
            rest = rest.substring(end).trimStart()
        }
        if (sid == null || gsid == null) error(tr(TextKey.TheTvDoesNotReturnTheConnection))
        return Session(sid, gsid, lastEvent)
    }

    private fun form(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { "${Uri.encode(it.first)}=${Uri.encode(it.second)}" }

    private fun bindUrl(vararg params: Pair<String, String>): String =
        Uri.parse("$LOUNGE/bc/bind").buildUpon().apply {
            appendQueryParameter("VER", "8")
            appendQueryParameter("CVER", "1")
            appendQueryParameter("zx", UUID.randomUUID().toString().replace("-", "").take(12))
            params.forEach { appendQueryParameter(it.first, it.second) }
        }.build().toString()
}
