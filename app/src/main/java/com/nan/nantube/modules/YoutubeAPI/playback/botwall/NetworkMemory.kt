package com.nan.nantube.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONObject

internal object NetworkMemory {
    private const val MAX_NETWORKS = 4

    private var prefs: SharedPreferences? = null
    private val states = LinkedHashMap<String, NetworkState>()

    @Synchronized
    fun key(context: Context): String {
        load(context)
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork ?: return "none"
        val capabilities = manager.getNetworkCapabilities(network)
        val transport = when {
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "vpn"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "wifi"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cell"
            else -> "other"
        }
        return "$transport:${network.networkHandle}"
    }

    @Synchronized
    fun <T> use(key: String, block: NetworkState.() -> T): T {
        val state = states.remove(key) ?: NetworkState()
        states[key] = state
        while (states.size > MAX_NETWORKS) states.remove(states.keys.first())
        return state.block().also { save() }
    }

    private fun load(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences("nantube_botwall", Context.MODE_PRIVATE)
        prefs = store
        try {
            val saved = JSONObject(store.getString("networks", "{}").orEmpty())
            saved.keys().forEach { states[it] = NetworkState.fromJson(saved.getJSONObject(it)) }
        } catch (_: org.json.JSONException) {
        }
    }

    private fun save() {
        val json = JSONObject()
        states.forEach { (key, state) -> json.put(key, state.toJson()) }
        prefs?.edit()?.putString("networks", json.toString())?.apply()
    }
}
