package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import org.json.JSONObject

class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val url: String,
    val fullUrl: String,
    val expiresInSec: Int,
    val intervalSec: Int
)

class OAuthTokens(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

class AuthException(message: String) : Exception(message)

object DeviceCodeAuth {
    const val CLIENT_ID = "861556708454-d6dlm3lh05idd8npek18k6be8ba3oc68.apps.googleusercontent.com"
    const val CLIENT_SECRET = "SboVhoG9s0rNafixCSGGKXAT"
    private const val SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content"
    private const val CODE_URL = "https://www.youtube.com/o/oauth2/device/code"
    private const val TOKEN_URL = "https://www.youtube.com/o/oauth2/token"

    const val SIGN_IN_URL = "https://yt.be/activate"
    private const val QR_SIGN_IN_URL = "https://youtube.com/qr/activate/"

    private const val MIN_POLL_SEC = 3

    suspend fun requestCode(): DeviceCode {
        val res = Http.postForm(
            CODE_URL,
            mapOf(
                "client_id" to CLIENT_ID,
                "scope" to SCOPE,
                "device_id" to UUID.randomUUID().toString(),
                "model_name" to "ytlr::"
            )
        )
        val json = parse(res)
        val userCode = json.optString("user_code")
        val deviceCode = json.optString("device_code")
        if (res.code !in 200..299 || userCode.isBlank() || deviceCode.isBlank()) {
            throw AuthException(describe(json, res))
        }
        return DeviceCode(
            deviceCode = deviceCode,
            userCode = userCode,
            url = SIGN_IN_URL,
            fullUrl = QR_SIGN_IN_URL + userCode.replace(" ", "-"),
            expiresInSec = json.optInt("expires_in", 1800),
            intervalSec = maxOf(json.optInt("interval", MIN_POLL_SEC), MIN_POLL_SEC)
        )
    }

    suspend fun awaitTokens(code: DeviceCode): OAuthTokens {
        var interval = code.intervalSec
        val deadline = System.currentTimeMillis() + code.expiresInSec * 1000L
        while (coroutineContext.isActive) {
            delay(interval * 1000L)
            if (System.currentTimeMillis() > deadline) throw AuthException(tr(TextKey.TheCodeHasExpiredPleaseGetA))
            val res = try {
                Http.postForm(
                    TOKEN_URL,
                    mapOf(
                        "client_id" to CLIENT_ID,
                        "client_secret" to CLIENT_SECRET,
                        "code" to code.deviceCode,
                        "grant_type" to "http://oauth.net/grant_type/device/1.0"
                    )
                )
            } catch (e: java.io.IOException) {
                continue
            }
            val json = parse(res)
            val access = json.optString("access_token")
            if (access.isNotBlank()) return toTokens(json, access)
            when (json.optString("error")) {
                "authorization_pending", "" -> Unit
                "slow_down" -> interval += 2
                "access_denied" -> throw AuthException(tr(TextKey.YouDeclinedToLogIn))
                "expired_token" -> throw AuthException(tr(TextKey.TheCodeHasExpiredPleaseGetA))
                else -> throw AuthException(describe(json, res))
            }
        }
        throw kotlinx.coroutines.CancellationException()
    }

    suspend fun refresh(refreshToken: String): OAuthTokens {
        val res = Http.postForm(
            TOKEN_URL,
            mapOf(
                "client_id" to CLIENT_ID,
                "client_secret" to CLIENT_SECRET,
                "refresh_token" to refreshToken,
                "grant_type" to "refresh_token"
            )
        )
        val json = parse(res)
        val access = json.optString("access_token")
        if (access.isBlank()) throw AuthException(describe(json, res))
        return toTokens(json, access, fallbackRefresh = refreshToken)
    }

    private fun toTokens(json: JSONObject, access: String, fallbackRefresh: String? = null) = OAuthTokens(
        accessToken = access,
        refreshToken = json.optString("refresh_token").ifBlank { fallbackRefresh },
        expiresAt = System.currentTimeMillis() + (json.optLong("expires_in", 3600) - 60) * 1000L
    )

    private fun parse(res: HttpResult): JSONObject = try {
        JSONObject(res.body)
    } catch (_: Exception) {
        JSONObject()
    }

    private fun describe(json: JSONObject, res: HttpResult): String {
        val desc = json.optString("error_description").ifBlank { json.optString("error") }
        return if (desc.isNotBlank()) "$desc (HTTP ${res.code})" else tr(TextKey.NetworkOrServerErrorHttp0, res.code)
    }
}
