package com.nan.nantube.data

internal object BotWall {
    private const val TTL_MS = 15 * 60_000L
    private const val MAX_MS = 60 * 60_000L
    private const val PROBE_BASE_MS = 60_000L
    private const val PROBE_MAX_MS = 15 * 60_000L
    private const val AUTH_PROBE_BASE_MS = 5 * 60_000L
    private const val AUTH_PROBE_MAX_MS = 30 * 60_000L
    private const val SUSPECT_MS = 10 * 60_000L
    private const val PROBATION_MS = 30 * 60_000L
    private const val WEB_LAST_MS = 15 * 60_000L
    private const val BUDGET_MS = 3 * 60_000L
    private const val VIDEO_BUDGET = 3
    private const val MAX_BUDGET_VIDEOS = 8
    private const val MIN_CHALLENGES = 3
    private const val MIN_PLATFORM_CHALLENGES = 2

    fun plan(network: String, signedIn: Boolean, routeUsable: Boolean, videoId: String): List<PlaybackSource>? =
        NetworkMemory.use(network) {
            val now = System.currentTimeMillis()
            if (!walled(now)) return@use null
            val route = routeUsable && (signedIn || !tvRefused)
            val slow = signedIn && route
            val base = if (slow) AUTH_PROBE_BASE_MS else PROBE_BASE_MS
            val max = if (slow) AUTH_PROBE_MAX_MS else PROBE_MAX_MS
            val families = listOf(PlaybackSource.VISIONOS, PlaybackSource.ANDROID_VR)
            val probe = families[if (slow) 0 else probes % families.size]
                .takeIf { now - probedAt >= minOf(base shl minOf(probes, 10), max) }
            val used = spent[videoId]?.takeIf { now - it[1] < BUDGET_MS }?.get(0) ?: 0L
            listOfNotNull(probe, PlaybackSource.TV_TIZEN.takeIf { route })
                .take((VIDEO_BUDGET - used).toInt().coerceAtLeast(0))
        }

    fun sent(network: String, source: PlaybackSource, videoId: String) = NetworkMemory.use(network) {
        val now = System.currentTimeMillis()
        if (!walled(now)) return@use
        val spend = spent.remove(videoId)?.takeIf { now - it[1] < BUDGET_MS } ?: longArrayOf(0L, now)
        spend[0]++
        spent[videoId] = spend
        while (spent.size > MAX_BUDGET_VIDEOS) spent.remove(spent.keys.first())
        if (source != PlaybackSource.TV_TIZEN) {
            probedAt = now
            probes++
        }
    }

    fun note(network: String, videoId: String, challenged: Set<PlaybackSource>, source: PlaybackSource): Boolean =
        NetworkMemory.use(network) {
            val now = System.currentTimeMillis()
            if (challenged.size >= 2) webLastUntil = now + WEB_LAST_MS
            val strong = challenged.size >= MIN_CHALLENGES && challenged.count { !it.token } >= MIN_PLATFORM_CHALLENGES
            if (walled(now)) {
                wallUntil = minOf(now + TTL_MS, wallStarted + MAX_MS)
            } else if (strong || (!source.token && now < suspectUntil && suspectVideo != videoId)) {
                wallStarted = now
                wallUntil = now + TTL_MS
                probedAt = now
                probes = 0
                tvRefused = false
                suspectUntil = 0L
                spent.clear()
            } else {
                if (!source.token) {
                    suspectVideo = videoId
                    suspectUntil = now + SUSPECT_MS
                }
                return@use false
            }
            if (PlaybackSource.TV_TIZEN in challenged) tvRefused = true
            strong
        }

    fun refuseAnonymousRoute(network: String) = NetworkMemory.use(network) {
        if (walled(System.currentTimeMillis())) tvRefused = true
    }

    fun clear(network: String) = NetworkMemory.use(network) {
        wallStarted = 0L
        suspectUntil = 0L
    }

    fun webLast(network: String): Boolean = NetworkMemory.use(network) { System.currentTimeMillis() < webLastUntil }

    fun clearWebLast(network: String) = NetworkMemory.use(network) { webLastUntil = 0L }

    private fun NetworkState.walled(now: Long): Boolean {
        if (wallStarted == 0L) return false
        if (now < wallUntil) return true
        if (wallUntil < wallStarted + MAX_MS) {
            suspectVideo = null
            suspectUntil = wallUntil + PROBATION_MS
        }
        wallStarted = 0L
        spent.clear()
        return false
    }
}
