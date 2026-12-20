package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class HttpResult(val code: Int, val body: String, val cookies: List<String> = emptyList()) {
    fun requireJson(): JSONObject {
        if (code !in 200..299) {
            val reason = try {
                JSONObject(body).dig("error", "message") as? String
            } catch (_: Exception) {
                null
            }
            throw Exception(tr(TextKey.YoutubeReturnsHttpError0, code) + (reason?.let { ": $it" } ?: ""))
        }
        return try {
            JSONObject(body)
        } catch (_: Exception) {
            throw Exception(tr(TextKey.ResponseIsNotReadable))
        }
    }
}

object Http {
    const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    suspend fun post(
        url: String,
        body: String,
        contentType: String,
        headers: Map<String, String> = emptyMap()
    ): HttpResult = request(url, headers, 15_000, 20_000, body, contentType)

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 8_000): HttpResult =
        request(url, headers, 8_000, timeoutMs)

    private suspend fun request(
        url: String,
        headers: Map<String, String>,
        connectMs: Int,
        readMs: Int,
        body: String? = null,
        contentType: String? = null
    ): HttpResult = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = if (body == null) "GET" else "POST"
            conn.connectTimeout = connectMs
            conn.readTimeout = readMs
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
            }
            conn.setRequestProperty("User-Agent", DEFAULT_UA)
            conn.setRequestProperty("Accept-Language", "${LanguagePrefs.acceptHeader},en;q=0.8")
            headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val cookies = if (body == null) {
                conn.headerFields.filterKeys { it.equals("Set-Cookie", ignoreCase = true) }.values.flatten()
            } else emptyList()
            HttpResult(code, text, cookies)
        } catch (e: Exception) {
            conn.disconnect()
            throw e
        }
    }

    suspend fun postForm(url: String, fields: Map<String, String>): HttpResult =
        post(
            url,
            fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" },
            "application/x-www-form-urlencoded"
        )

    suspend fun postJson(url: String, json: JSONObject, headers: Map<String, String> = emptyMap()): HttpResult =
        post(url, json.toString(), "application/json", headers)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
