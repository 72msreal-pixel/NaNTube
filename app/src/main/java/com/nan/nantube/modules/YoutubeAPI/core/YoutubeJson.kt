package com.nan.nantube.data

import org.json.JSONArray
import org.json.JSONObject

internal fun lastThumbnailUrl(node: Any?, resolveScheme: Boolean = true): String? {
    val thumbs = node as? JSONArray ?: return null
    val url = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() } ?: return null
    return if (resolveScheme && url.startsWith("//")) "https:$url" else url
}

private val AVATAR_SIZE = Regex("=s\\d+(?=-|$)")

internal fun sharpAvatarUrl(node: Any?, px: Int = 256): String? =
    lastThumbnailUrl(node)?.replace(AVATAR_SIZE, "=s$px")

fun Any?.dig(vararg path: Any): Any? {
    var cur: Any? = this
    for (p in path) {
        cur = when {
            p is String && cur is JSONObject -> cur.opt(p)
            p is Int && cur is JSONArray -> cur.opt(p)
            else -> return null
        }
        if (cur == null || cur == JSONObject.NULL) return null
    }
    return cur
}

fun ytText(node: Any?): String? {
    return when (node) {
        null -> null
        is String -> node.ifBlank { null }
        is JSONObject -> {
            node.optString("simpleText").ifBlank { null }
                ?: node.optJSONArray("runs")?.let { runs ->
                    buildString { for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty()) }
                        .ifBlank { null }
                }
                ?: node.optString("content").ifBlank { null }
        }
        else -> null
    }
}

class RichText(val text: String, val emojis: Map<String, String> = emptyMap())

fun ytRichText(node: Any?): RichText {
    if (node !is JSONObject) return RichText(ytText(node).orEmpty())
    val emojis = LinkedHashMap<String, String>()
    val runs = node.optJSONArray("runs")
    if (runs != null) {
        val text = buildString {
            for (i in 0 until runs.length()) {
                val r = runs.optJSONObject(i) ?: continue
                val e = r.optJSONObject("emoji")
                if (e == null) { append(r.optString("text")); continue }
                val url = lastThumbnailUrl(e.dig("image", "thumbnails"))
                val shortcut = e.optJSONArray("shortcuts")?.optString(0).orEmpty()
                    .ifBlank { (e.dig("image", "accessibility", "accessibilityData", "label") as? String)?.let { ":$it:" }.orEmpty() }
                if (e.optBoolean("isCustomEmoji") && url != null && shortcut.isNotBlank()) {
                    emojis[shortcut] = url
                    append(shortcut)
                } else append(e.optString("emojiId").ifBlank { shortcut })
            }
        }
        return RichText(text, emojis)
    }
    val sb = StringBuilder(node.optString("content"))
    val attachments = node.optJSONArray("attachmentRuns") ?: return RichText(sb.toString())
    val list = (0 until attachments.length()).mapNotNull { attachments.optJSONObject(it) }.sortedByDescending { it.optInt("startIndex") }
    for (a in list) {
        val start = a.optInt("startIndex", -1)
        val len = a.optInt("length", 0)
        if (start < 0 || len <= 0 || start + len > sb.length) continue
        val url = lastThumbnailUrl(a.dig("element", "type", "imageType", "image", "sources")) ?: continue
        val original = sb.substring(start, start + len)
        val shortcut = when {
            original.length > 2 && original.startsWith(":") && original.endsWith(":") -> original
            original.isBlank() || original == "\uFFFC" -> ":emoji$start:"
            else -> continue
        }
        emojis[shortcut] = url
        sb.replace(start, start + len, shortcut)
    }
    return RichText(sb.toString(), emojis)
}

fun findKey(node: Any?, name: String): JSONObject? {
    when (node) {
        is JSONObject -> {
            node.optJSONObject(name)?.let { return it }
            val it = node.keys()
            while (it.hasNext()) findKey(node.opt(it.next()), name)?.let { r -> return r }
        }
        is JSONArray -> for (i in 0 until node.length()) findKey(node.opt(i), name)?.let { return it }
    }
    return null
}

fun findAllKeys(node: Any?, name: String, out: MutableList<JSONObject> = mutableListOf()): MutableList<JSONObject> {
    when (node) {
        is JSONObject -> {
            val it = node.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = node.opt(k)
                if (k == name && v is JSONObject) out.add(v) else findAllKeys(v, name, out)
            }
        }
        is JSONArray -> for (i in 0 until node.length()) findAllKeys(node.opt(i), name, out)
    }
    return out
}

fun realLinkUrl(raw: String?): String? {
    val u = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (u.contains("youtube.com/redirect")) {
        Regex("[?&]q=([^&]+)").find(u)?.groupValues?.get(1)?.let {
            return try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
        }
    }
    return u
}

private fun isCut(t: String) = t.endsWith("…") || t.endsWith("...")

fun ytTextFullLinks(node: Any?): String? {
    if (node !is JSONObject) return ytText(node)
    val runs = node.optJSONArray("runs")
    if (runs != null) {
        val out = buildString {
            for (i in 0 until runs.length()) {
                val r = runs.optJSONObject(i) ?: continue
                val text = r.optString("text")
                val url = if (isCut(text.trim())) realLinkUrl(findKey(r.optJSONObject("navigationEndpoint"), "urlEndpoint")?.optString("url")) else null
                append(url ?: text)
            }
        }
        return out.ifBlank { null }
    }
    val content = node.optString("content").ifBlank { null } ?: return ytText(node)
    val cmds = node.optJSONArray("commandRuns") ?: return content
    val sb = StringBuilder(content)
    val list = (0 until cmds.length()).mapNotNull { cmds.optJSONObject(it) }.sortedByDescending { it.optInt("startIndex") }
    for (c in list) {
        val start = c.optInt("startIndex", -1)
        val len = c.optInt("length", 0)
        if (start < 0 || len <= 0 || start + len > sb.length) continue
        if (!isCut(sb.substring(start, start + len).trim())) continue
        val url = realLinkUrl(findKey(c, "urlEndpoint")?.optString("url")) ?: continue
        sb.replace(start, start + len, url)
    }
    return sb.toString().ifBlank { null }
}

internal fun rawThumbnailUrl(node: Any?): String? = lastThumbnailUrl(node, resolveScheme = false)
