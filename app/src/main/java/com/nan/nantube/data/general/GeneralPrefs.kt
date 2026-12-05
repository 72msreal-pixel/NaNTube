package com.nan.nantube.data.general

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nan.nantube.data.NanStorage
import org.json.JSONObject
import java.util.concurrent.Executors

enum class ThemeMode(private val textKey: TextKey) {
    SYSTEM(TextKey.DeviceInterface),
    LIGHT(TextKey.BrightInterface),
    DARK(TextKey.DarkInterface);

    val label: String get() = tr(textKey)
}

object GeneralPrefs {
    private const val FEATURE = "general_settings"

    var theme by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var rotateShorts by mutableStateOf(false)
        private set
    var restricted by mutableStateOf(false)
        private set
    var stats by mutableStateOf(false)
        private set

    private val writer = Executors.newSingleThreadExecutor()
    private var hooked = false

    fun init(context: Context) {
        NanStorage.init(context)
        load()
        if (!hooked) {
            hooked = true
            NanStorage.addReloadListener { load() }
        }
    }

    fun updateTheme(mode: ThemeMode) {
        theme = mode
        save()
    }

    fun updateRotateShorts(on: Boolean) {
        rotateShorts = on
        save()
    }

    fun updateRestricted(on: Boolean) {
        restricted = on
        save()
    }

    fun updateStats(on: Boolean) {
        stats = on
        save()
    }

    private fun load() {
        val json = NanStorage.readJson(FEATURE, null) as? JSONObject
        theme = ThemeMode.entries.firstOrNull { it.name == json?.optString("theme") } ?: ThemeMode.SYSTEM
        rotateShorts = json?.optBoolean("rotateShorts") == true
        restricted = json?.optBoolean("restricted") == true
        stats = json?.optBoolean("stats") == true
    }

    private fun save() {
        val json = JSONObject().put("theme", theme.name).put("rotateShorts", rotateShorts).put("restricted", restricted).put("stats", stats)
        writer.execute { NanStorage.writeJson(FEATURE, null, json) }
    }
}
