package com.nan.nantube.data

import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException

internal class TvPage(val visitor: String?, val playerPath: String?) {
    companion object {
        const val URL = "https://www.youtube.com/tv"
        const val UA =
            "Mozilla/5.0 (Linux armeabi-v7a; Android 7.1.2; Fire OS 6.0) Cobalt/22.lts.3.306369-gold (unlike Gecko) v8/8.8.278.8-jit gles Starboard/13, Amazon_ATV_mediatek8695_2019/NS6294 (Amazon, AFTMM, Wireless) com.amazon.firetv.youtube/22.3.r2.v66.0"

        private const val VISITOR_COOKIE = "VISITOR_INFO1_LIVE"
        private const val CONSENT_COOKIE = "SOCS=CAISEwgDEgk5NTA1MzE4OTQaAmVuIAEaBgiA7frSBg"
        private val VISITOR = Regex("\"visitorData\":\"(.*?)\"")
        private val PLAYER_URL = Regex("\"player_url\":\"(.*?)\"")
        private val PLAYER_PATH = Regex("/s/player/[a-fA-F0-9]{8}/[A-Za-z0-9_./-]+\\.js")

        @Volatile var prefs: SharedPreferences? = null

        suspend fun fetch(): TvPage? = try {
            val cookie = listOfNotNull(prefs?.getString("cookie", null), CONSENT_COOKIE).joinToString("; ")
            val res = Http.get(URL, mapOf("User-Agent" to UA, "Cookie" to cookie), timeoutMs = 15_000)
            if (res.code !in 200..299) null else {
                res.cookies.firstOrNull { it.startsWith("$VISITOR_COOKIE=") }?.substringBefore(';')?.let {
                    prefs?.edit()?.putString("cookie", it)?.apply()
                }
                TvPage(
                    VISITOR.find(res.body)?.groupValues?.get(1)?.takeIf { it.isNotBlank() },
                    PLAYER_URL.find(res.body)?.groupValues?.get(1)?.replace("\\/", "/")
                        ?.removePrefix("https://www.youtube.com")?.takeIf(PLAYER_PATH::matches)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}
