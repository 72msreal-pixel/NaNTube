package com.nan.nantube.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal class StreamFormat private constructor(val url: String, val uri: Uri, val fields: JSONObject) {
    val size: Long? get() = fields.optString("contentLength").toLongOrNull() ?: uri.getQueryParameter("clen")?.toLongOrNull()
    val initRange: String? get() = byteRange(fields.optJSONObject("initRange"))
    val indexRange: String? get() = byteRange(fields.optJSONObject("indexRange"))

    companion object {
        fun read(formats: JSONArray?): List<StreamFormat> {
            if (formats == null) return emptyList()
            return (0 until formats.length()).mapNotNull { index ->
                val fields = formats.optJSONObject(index) ?: return@mapNotNull null
                val url = fields.optString("url").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val uri = Uri.parse(url)
                val host = uri.host ?: return@mapNotNull null
                if (uri.scheme != "https" || (host != "googlevideo.com" && !host.endsWith(".googlevideo.com"))) return@mapNotNull null
                StreamFormat(url, uri, fields)
            }
        }

        private fun byteRange(node: JSONObject?): String? {
            val start = node?.optString("start")?.takeIf { it.isNotBlank() } ?: return null
            val end = node.optString("end").takeIf { it.isNotBlank() } ?: return null
            return "$start-$end"
        }
    }
}
