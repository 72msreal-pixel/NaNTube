package com.nan.nantube.ui.time

import com.nan.nantube.data.LanguagePrefs
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
internal fun minutesText(total: Int): String {
    val hours = total / 60
    val minutes = total % 60
    return when {
        hours == 0 -> tr(TextKey.Text0Minutes, minutes)
        minutes == 0 -> tr(TextKey.Text0Hours2, hours)
        else -> tr(TextKey.Text0Hours1Minutes, hours, minutes)
    }
}

internal fun durationText(ms: Long) = minutesText((ms / 60_000L).toInt())

internal fun axisText(minutes: Int): String = when {
    minutes < 60 -> tr(TextKey.Text0Minutes, minutes)
    minutes % 60 == 0 -> tr(TextKey.Text0Hours, minutes / 60)
    else -> tr(TextKey.Text05Hours, minutes / 60)
}

internal fun clockText(minute: Int) = String.format(LanguagePrefs.locale, "%02d:%02d", minute / 60, minute % 60)

internal fun weekdayText(day: Long): String {
    val weekday = ((day % 7) + 4).toInt() % 7
    return java.text.DateFormatSymbols.getInstance(LanguagePrefs.locale).shortWeekdays[weekday + 1]
}
