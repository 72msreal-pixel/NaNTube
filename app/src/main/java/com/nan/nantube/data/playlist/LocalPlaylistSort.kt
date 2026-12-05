package com.nan.nantube.data.playlist

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.parsePublished
import com.nan.nantube.data.publishedIn
import java.util.Locale

internal enum class LocalPlaylistSort(private val textKey: TextKey) {
    Manual(TextKey.Handmade),
    AddedNewest(TextKey.DateAddedLatest),
    AddedOldest(TextKey.DateAddedOldest),
    Popular(TextKey.MostPopular),
    PublishedNewest(TextKey.PublicationDateLatest),
    PublishedOldest(TextKey.PublicationDateOldest);

    fun order(added: List<VideoItem>, manual: List<VideoItem>): List<VideoItem> = when (this) {
        Manual -> manual
        AddedNewest -> added
        AddedOldest -> added.asReversed()
        Popular -> added.sortedWithKnownFirst(true) { viewCount(it.views) }
        PublishedNewest, PublishedOldest -> {
            val now = System.currentTimeMillis()
            added.sortedWithKnownFirst(this == PublishedNewest) { publicationTime(it, now) }
        }
    }

    val label: String get() = tr(textKey)
}

private fun <T, K : Comparable<K>> List<T>.sortedWithKnownFirst(descending: Boolean, key: (T) -> K?): List<T> {
    val comparator = if (descending) nullsLast(reverseOrder<K>()) else nullsLast(naturalOrder<K>())
    return map { it to key(it) }.sortedWith(compareBy(comparator) { it.second }).map { it.first }
}

private val viewsPattern = Regex("""^(\d+(?:[.,]\d+)*)\s*(tỷ|triệu|nghìn|ngàn|tr(?!\p{L})|[bkmnt](?!\p{L}))?""")

private fun viewCount(text: String?): Double? {
    val normalized = text?.trim()?.lowercase(Locale.ROOT) ?: return null
    if (normalized == "không có lượt xem" || normalized == "no views") return 0.0
    if (publishedIn(normalized)?.let(normalized::startsWith) == true) return null
    val (number, unit) = viewsPattern.find(normalized)?.destructured ?: return null
    val value = if (unit.isEmpty()) number.filter(Char::isDigit) else number.replace(',', '.')
    return value.toDoubleOrNull()?.times(when (unit) {
        "tỷ", "b" -> 1e9
        "triệu", "m", "tr", "t" -> 1e6
        "nghìn", "ngàn", "k", "n" -> 1e3
        else -> 1.0
    })
}

private val agePattern = Regex("""(\d+)\s*(\p{L}+)""")

private fun publicationTime(video: VideoItem, now: Long): Long? {
    val text = video.published ?: publishedIn(video.views) ?: return null
    parsePublished(text.trim())?.let { return it.first }
    if (text.equals("Hôm nay", true) || text.equals("Today", true)) return now
    val age = publishedIn(text) ?: return null
    val (amount, unit) = agePattern.find(age.lowercase(Locale.ROOT))?.destructured ?: return null
    val seconds = when (unit) {
        "giây", "second", "seconds" -> 1L
        "phút", "minute", "minutes" -> 60L
        "giờ", "hour", "hours" -> 3_600L
        "ngày", "day", "days" -> 86_400L
        "tuần", "week", "weeks" -> 604_800L
        "tháng", "month", "months" -> 2_592_000L
        "năm", "year", "years" -> 31_536_000L
        else -> return null
    }
    return now - (amount.toLongOrNull() ?: return null) * seconds * 1_000L
}
