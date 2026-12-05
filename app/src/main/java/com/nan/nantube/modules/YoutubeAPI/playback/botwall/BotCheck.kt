package com.nan.nantube.data

import java.text.Normalizer

internal object BotCheck {
    private val CHALLENGE = listOf("bot", "captcha")
    private val RELOAD = listOf("page needs to be reloaded", "tai lai trang")
    private val MARKS = Regex("\\p{M}+")

    fun isChallenge(status: String?, reason: String?): Boolean =
        status == "LOGIN_REQUIRED" && mentions(reason, CHALLENGE)

    fun isReloadPage(status: String?, reason: String?): Boolean =
        status == "UNPLAYABLE" && mentions(reason, RELOAD)

    fun isSabrOnly(answer: PlaybackAnswer): Boolean {
        val data = answer.json.optJSONObject("streamingData") ?: return false
        return answer.missingReason("") == PlayerJs.SABR_ONLY &&
            data.optString("hlsManifestUrl").isEmpty() && data.optString("dashManifestUrl").isEmpty()
    }

    private fun mentions(reason: String?, words: List<String>): Boolean {
        if (reason == null) return false
        val plain = Normalizer.normalize(reason, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
        return words.any { it in plain }
    }
}
