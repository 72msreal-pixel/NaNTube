package com.nan.nantube.language

import java.util.Locale

private val languageAliases = mapOf("he" to "iw", "in" to "id", "tl" to "fil", "nb" to "no", "nn" to "no")

internal fun resolveDeviceLanguage(locale: Locale, supported: Set<String>): String {
    val language = languageAliases[locale.language] ?: locale.language
    val region = locale.country
    val script = locale.script
    val byRegion = when (language) {
        "zh" -> when {
            script == "Hans" -> "zh-CN"
            region == "HK" || region == "MO" -> "zh-HK"
            script == "Hant" || region == "TW" -> "zh-TW"
            else -> "zh-CN"
        }
        "es" -> if (region.isBlank() || region == "ES") "es" else if (region == "US") "es-US" else "es-419"
        "sr" -> if (script == "Latn") "sr-Latn" else "sr"
        else -> "$language-$region"
    }
    return sequenceOf(byRegion, language).firstOrNull(supported::contains) ?: "en"
}
