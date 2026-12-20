package com.nan.nantube.data.format

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import java.math.BigDecimal

private val SUBS = Regex("(\\d[\\d.,]*)\\s?(N|nghìn|K|Tr|triệu|M|tỷ|B)?\\s?(?:người đăng ký|subscribers?)", RegexOption.IGNORE_CASE)
private val NONE = Regex("Không có người đăng ký|No subscribers", RegexOption.IGNORE_CASE)

private fun scale(unit: String): Long = when (unit.lowercase()) {
    "n", "nghìn", "k" -> 1_000L
    "tr", "triệu", "m" -> 1_000_000L
    else -> 1_000_000_000L
}

fun subsLabel(raw: String): String {
    if (NONE.containsMatchIn(raw)) return tr(TextKey.ThereAreNoSubscribers)
    val m = SUBS.find(raw) ?: return raw
    val (number, unit) = m.destructured
    val count = if (unit.isEmpty()) number.filter(Char::isDigit).toLongOrNull()
    else number.replace(',', '.').toBigDecimalOrNull()?.multiply(BigDecimal(scale(unit)))?.toLong()
    return count?.let { tr(TextKey.Text0Subscriber, java.text.NumberFormat.getIntegerInstance(LanguagePrefs.locale).format(it)) } ?: raw
}
