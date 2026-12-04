package com.nan.nantube.data

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import com.nan.nantube.language.resolveDeviceLanguage
import android.speech.RecognizerIntent
import android.telephony.TelephonyManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object LanguagePrefs {
    private const val FEATURE = "language_settings"

    private val REGIONS = mapOf(
        "vi" to "VN", "en" to "US", "en-GB" to "GB", "en-IN" to "IN", "es" to "ES", "es-419" to "MX", "es-US" to "US",
        "pt" to "BR", "pt-PT" to "PT", "fr" to "FR", "fr-CA" to "CA", "de" to "DE", "it" to "IT", "nl" to "NL",
        "ru" to "RU", "uk" to "UA", "pl" to "PL", "tr" to "TR", "ar" to "SA", "iw" to "IL", "fa" to "IR", "ur" to "PK",
        "hi" to "IN", "bn" to "BD", "as" to "IN", "pa" to "IN", "gu" to "IN", "or" to "IN", "ta" to "IN", "te" to "IN",
        "kn" to "IN", "ml" to "IN", "mr" to "IN", "ne" to "NP", "si" to "LK", "th" to "TH", "lo" to "LA", "my" to "MM",
        "km" to "KH", "id" to "ID", "ms" to "MY", "fil" to "PH", "ja" to "JP", "ko" to "KR", "zh-CN" to "CN",
        "zh-TW" to "TW", "zh-HK" to "HK", "af" to "ZA", "zu" to "ZA", "sw" to "KE", "am" to "ET", "az" to "AZ",
        "bs" to "BA", "ca" to "ES", "eu" to "ES", "gl" to "ES", "cs" to "CZ", "da" to "DK", "et" to "EE", "hr" to "HR",
        "is" to "IS", "lv" to "LV", "lt" to "LT", "hu" to "HU", "no" to "NO", "uz" to "UZ", "ro" to "RO", "sq" to "AL",
        "sk" to "SK", "sl" to "SI", "sr" to "RS", "sr-Latn" to "RS", "fi" to "FI", "sv" to "SE", "be" to "BY",
        "bg" to "BG", "ky" to "KG", "kk" to "KZ", "mk" to "MK", "mn" to "MN", "el" to "GR", "hy" to "AM", "ka" to "GE"
    )

    private val COUNTRIES = Locale.getISOCountries().toSet()

    val SUPPORTED = REGIONS.keys.toList()

    var app by mutableStateOf<String?>(null)
        private set
    var video by mutableStateOf<String?>(null)
        private set
    var voice by mutableStateOf<String?>(null)
        private set
    var location by mutableStateOf<String?>(null)
        private set

    private var deviceLocale by mutableStateOf(systemLocale())
    private var deviceLanguage by mutableStateOf(resolveDeviceLanguage(deviceLocale, REGIONS.keys))
    private var deviceRegion by mutableStateOf<String?>(null)

    val tag: String get() = app ?: deviceLanguage

    fun refreshDevice(context: Context) {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        deviceLocale = systemLocale()
        deviceLanguage = resolveDeviceLanguage(deviceLocale, REGIONS.keys)
        deviceRegion = sequenceOf(telephony?.simCountryIso, telephony?.networkCountryIso)
            .map { it?.uppercase() }.firstOrNull { it in COUNTRIES }
    }

    private fun systemLocale(): Locale = Resources.getSystem().configuration.locales.let { if (it.isEmpty) Locale.getDefault() else it[0] }

    val hl: String get() = tag
    val gl: String get() = location ?: deviceRegion ?: (app?.let(Locale::forLanguageTag) ?: deviceLocale).country.takeIf { it in COUNTRIES }.orEmpty()
    val speechTag: String? get() = voice?.let { (if ('-' in it) it else "$it-${REGIONS.getValue(it)}").replaceFirst("iw-", "he-") }
    val locale: Locale get() = Locale.forLanguageTag(tag)
    val acceptHeader: String get() = "$hl,${hl.substringBefore('-')};q=0.9"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account: Account? = null
    private var ownerId: String? = null

    suspend fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, account) as? JSONObject }
        this.account = account
        ownerId = id
        app = pick(json, "app")
        video = pick(json, "video")
        voice = pick(json, "voice")
        location = json?.optString("location")?.takeIf { it in COUNTRIES }
    }

    fun updateApp(tag: String?) {
        app = tag?.takeIf(REGIONS::containsKey)
        save()
    }

    fun updateVideo(tag: String?) {
        video = tag
        save()
    }

    fun updateVoice(tag: String?) {
        voice = tag
        save()
    }

    fun updateLocation(code: String) {
        location = code
        save()
    }

    fun countryName(code: String): String = Locale.Builder().setRegion(code).build().getDisplayCountry(locale)

    fun countries(): List<String> {
        val collator = Collator.getInstance(locale)
        return COUNTRIES.sortedWith(compareBy(collator) { countryName(it) })
    }

    fun name(tag: String): String = displayName(tag, locale)

    fun nativeName(tag: String): String = displayName(tag, languageLocale(tag))

    private fun languageLocale(tag: String): Locale =
        Locale.forLanguageTag(if ('-' in tag) tag else "$tag-${REGIONS.getValue(tag)}")

    private fun displayName(tag: String, inLocale: Locale): String =
        languageLocale(tag).getDisplayName(inLocale).replaceFirstChar { it.titlecase(inLocale) }

    fun audioRank(lang: String?): Int {
        val want = (video ?: deviceLanguage).substringBefore('-')
        return if (lang?.substringBefore('-')?.substringBefore('_') == want) 0 else 1
    }

    private fun pick(json: JSONObject?, key: String) = json?.optString(key)?.takeIf { it in SUPPORTED }

    private fun save() {
        val owner = account
        val json = JSONObject().put("app", app ?: "").put("video", video ?: "")
            .put("voice", voice ?: "").put("location", location ?: "")
        scope.launch(Dispatchers.IO) { NanStorage.writeJson(FEATURE, owner, json) }
    }
}

fun JSONObject.localized(): JSONObject = put("hl", LanguagePrefs.hl).apply { if (LanguagePrefs.gl.isNotEmpty()) put("gl", LanguagePrefs.gl) }

fun JSONObject.acceptLocale(): JSONObject = put("acceptLanguage", LanguagePrefs.hl).apply { if (LanguagePrefs.gl.isNotEmpty()) put("acceptRegion", LanguagePrefs.gl) }

fun Intent.withSpeechLanguage(): Intent = apply {
    LanguagePrefs.speechTag?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
}
