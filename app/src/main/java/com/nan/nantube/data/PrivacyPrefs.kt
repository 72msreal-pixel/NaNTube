package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PrivacyPrefs {
    private const val PREFS = "nantube_privacy"
    private const val KEY_INCOGNITO = "incognito"

    var incognito by mutableStateOf(false)
        private set

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        incognito = p.getBoolean(KEY_INCOGNITO, false)
    }

    fun updateIncognito(on: Boolean) {
        incognito = on
        prefs?.edit()?.putBoolean(KEY_INCOGNITO, on)?.apply()
    }
}
