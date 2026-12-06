package com.nan.nantube.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import org.json.JSONObject

object PipPrefs {
    private const val FEATURE = "app_settings"
    private const val KEY_POPUP = "autoPip"
    private const val KEY_BACKGROUND = "backgroundPlay"
    private const val KEY_UNRESTRICTED = "unrestricted"
    private const val KEY_WATCH_ONLY = "backgroundWatchOnly"

    var popup by mutableStateOf(true)
        private set
    var background by mutableStateOf(true)
        private set
    var unrestricted by mutableStateOf(true)
        private set
    var watchOnly by mutableStateOf(true)
        private set

    private var hooked = false
    private var account: Account? = null

    fun bind(account: Account?) {
        if (this.account?.id == account?.id && bound) return
        this.account = account
        bound = true
        load()
    }

    private var bound = false

    fun init(context: Context) {
        NanStorage.init(context)
        load()
        if (!hooked) {
            hooked = true
            NanStorage.addReloadListener { load() }
        }
    }

    private fun load() {
        val json = (NanStorage.readJson(FEATURE, account) as? JSONObject
            ?: if (account != null) NanStorage.readJson(FEATURE, null) as? JSONObject else null)
        if (json == null) {
            popup = true; background = true; unrestricted = true; watchOnly = true
            return
        }
        popup = json.optBoolean(KEY_POPUP, true)
        background = json.optBoolean(KEY_BACKGROUND, true)
        unrestricted = json.optBoolean(KEY_UNRESTRICTED, true)
        watchOnly = json.optBoolean(KEY_WATCH_ONLY, true)
    }

    fun updatePopup(on: Boolean) {
        popup = on
        save()
    }

    fun updateBackground(on: Boolean) {
        background = on
        save()
    }

    fun updateUnrestricted(on: Boolean) {
        unrestricted = on
        save()
    }

    fun updateWatchOnly(on: Boolean) {
        watchOnly = on
        save()
    }

    private fun save() {
        val json = JSONObject()
            .put(KEY_POPUP, popup)
            .put(KEY_BACKGROUND, background)
            .put(KEY_UNRESTRICTED, unrestricted)
            .put(KEY_WATCH_ONLY, watchOnly)
        val owner = account
        Thread { runCatching { NanStorage.writeJson(FEATURE, owner, json) } }.start()
    }
}
