package com.nan.nantube.data

internal object AccountRoute {
    private const val BENCH_MS = 30 * 60_000L
    private const val MAX_VIDEOS = 8

    fun usable(network: String, videoId: String): Boolean = NetworkMemory.use(network) {
        val now = System.currentTimeMillis()
        now >= routeUntil && now >= (benched[videoId] ?: 0L)
    }

    fun fail(network: String, videoId: String) = NetworkMemory.use(network) {
        val now = System.currentTimeMillis()
        benched.values.removeAll { it <= now }
        if (benched.keys.any { it != videoId }) routeUntil = now + BENCH_MS
        benched.remove(videoId)
        benched[videoId] = now + BENCH_MS
        while (benched.size > MAX_VIDEOS) benched.remove(benched.keys.first())
    }
}
