package com.nan.nantube.data

object LikeCounts {
    private class Entry(val raw: String, var base: Boolean? = null)

    private val entries = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > 200
    }

    private val PLAIN = Regex("\\d{1,15}(?:[,.'\\s\u00a0\u202f]\\d{3})*")

    @Synchronized
    fun raw(videoId: String): String? = entries[videoId]?.raw

    @Synchronized
    fun remember(videoId: String, raw: String): String {
        entries[videoId]?.let { return it.raw }
        entries[videoId] = Entry(raw)
        return raw
    }

    @Synchronized
    fun noteState(videoId: String, liked: Boolean) {
        val entry = entries[videoId] ?: return
        if (entry.base == null) entry.base = liked
    }

    @Synchronized
    fun show(videoId: String, likedNow: Boolean): String? {
        val entry = entries[videoId] ?: return null
        val base = entry.base ?: return entry.raw
        return adjust(entry.raw, base, likedNow)
    }

    fun adjust(raw: String, likedInRaw: Boolean, likedNow: Boolean): String {
        if (likedInRaw == likedNow || !PLAIN.matches(raw)) return raw
        val digits = raw.filter { it.isDigit() }
        if (digits.length > 15) return raw
        val count = digits.toLong() + if (likedNow) 1 else -1
        if (count < 0) return raw
        val out = StringBuilder(count.toString())
        val separators = raw.filterNot { it.isDigit() }
        if (separators.isNotEmpty()) {
            var i = out.length - 3
            while (i > 0) {
                out.insert(i, separators[0])
                i -= 3
            }
        }
        return out.toString()
    }
}
