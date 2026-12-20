package com.nan.nantube.data

import org.json.JSONObject

internal class NetworkState {
    var wallStarted = 0L
    var wallUntil = 0L
    var probedAt = 0L
    var probes = 0
    var tvRefused = false
    var suspectVideo: String? = null
    var suspectUntil = 0L
    var routeUntil = 0L
    var webLastUntil = 0L
    val benched = LinkedHashMap<String, Long>()
    val spent = LinkedHashMap<String, LongArray>()

    fun toJson(): JSONObject = JSONObject()
        .put("wallStarted", wallStarted).put("wallUntil", wallUntil)
        .put("probedAt", probedAt).put("probes", probes).put("tvRefused", tvRefused)
        .put("suspectVideo", suspectVideo.orEmpty()).put("suspectUntil", suspectUntil)
        .put("routeUntil", routeUntil).put("webLastUntil", webLastUntil)
        .put("benched", JSONObject(benched as Map<*, *>))

    companion object {
        fun fromJson(json: JSONObject) = NetworkState().apply {
            wallStarted = json.optLong("wallStarted")
            wallUntil = json.optLong("wallUntil")
            probedAt = json.optLong("probedAt")
            probes = json.optInt("probes")
            tvRefused = json.optBoolean("tvRefused")
            suspectVideo = json.optString("suspectVideo").ifEmpty { null }
            suspectUntil = json.optLong("suspectUntil")
            routeUntil = json.optLong("routeUntil")
            webLastUntil = json.optLong("webLastUntil")
            json.optJSONObject("benched")?.let { map -> map.keys().forEach { benched[it] = map.optLong(it) } }
        }
    }
}
