package com.nan.nantube.data

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object HeartDebug {
    private const val TAG = "NanHeart"
    private const val MAX_PAGES = 12
    private const val MAX_HITS = 80
    private const val MAX_CHARS = 14_000
    private val pages = ArrayDeque<String>()
    private val token = Regex("[A-Za-z0-9_%=-]{40,}")
    private val clock = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun page(items: List<CommentItem>, tv: Boolean, signed: Boolean) {
        val line = "${clock.format(Date())} tv=$tv signed=$signed items=${items.size} heartedBy=${items.count { it.heartedBy != null }} " +
            "hearted=${items.count { it.hearted }} canHeart=${items.count { it.canHeart }} " +
            "heartAct=${items.count { it.heartAction != null }} unheartAct=${items.count { it.unheartAction != null }}"
        if (pages.size >= MAX_PAGES) pages.removeFirst()
        pages.addLast(line)
        Log.d(TAG, line)
    }

    @Synchronized
    fun report(c: CommentItem, account: Account?): String {
        val raw = CommentsRepository.rawOf[c.id]?.let { runCatching { JSONObject(it) }.getOrNull() }
        val out = StringBuilder()
        out.append("== NaNTube heart debug ==\n")
        out.append("account: kind=${account?.kind} handle=${account?.handle} photo=${account?.photo != null}\n")
        out.append("comment: id=${c.id} author=${c.author} channel=${c.authorChannelId} level=${c.level}\n")
        out.append("flags: creator=${c.creator} own=${c.own} fromTv=${c.fromTv}\n")
        out.append("heart: heartedBy=${c.heartedBy} hearted=${c.hearted} heartOf=${CommentsRepository.heartOf(c.id)} ")
        out.append("canHeart=${c.canHeart} url=${CommentsRepository.heartUrl(c, account)}\n")
        out.append("actions: heart=${brief(c.heartAction)} unheart=${brief(c.unheartAction)} like=${brief(c.likeAction)} dislike=${brief(c.dislikeAction)}\n")
        if (raw == null) {
            out.append("raw: none\n")
        } else {
            out.append("-- heart keys in raw --\n")
            val hits = ArrayList<String>()
            walk(raw, "", hits)
            if (hits.isEmpty()) out.append("(no key contains heart or creatorThumb)\n")
            hits.forEach { out.append(it).append('\n') }
            out.append("-- element keys --\n").append(raw.optJSONObject("element")?.let(::keysOf)).append('\n')
            out.append("-- entities --\n")
            raw.optJSONObject("entities")?.let { entities ->
                entities.keys().forEach { key -> out.append(brief(key)).append(": ").append(entities.optJSONObject(key)?.let(::entityLine)).append('\n') }
            }
        }
        out.append("-- recent pages --\n")
        pages.forEach { out.append(it).append('\n') }
        return out.take(MAX_CHARS).toString()
    }

    private fun walk(node: Any?, path: String, out: MutableList<String>) {
        if (out.size >= MAX_HITS) return
        when (node) {
            is JSONObject -> node.keys().forEach { key ->
                val value = node.opt(key)
                if (key.contains("heart", true) || key.contains("creatorThumb", true)) out.add("$path/$key = ${brief(value.toString(), 300)}")
                else walk(value, "$path/$key", out)
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), "$path[$i]", out)
        }
    }

    private fun keysOf(o: JSONObject) = o.keys().asSequence().sorted().joinToString(",")

    private fun entityLine(o: JSONObject): String {
        val scalars = o.keys().asSequence().filter { k ->
            val v = o.opt(k)
            (v is String || v is Boolean || v is Number) && listOf("state", "heart", "creator").any { k.contains(it, true) }
        }.joinToString(" ") { "$it=${brief(o.opt(it).toString(), 80)}" }
        return "[${keysOf(o)}] $scalars".trim()
    }

    private fun brief(value: String?, max: Int = 60): String =
        if (value == null) "null" else token.replace(value) { it.value.take(10) + "..(${it.value.length})" }.take(max)
}
