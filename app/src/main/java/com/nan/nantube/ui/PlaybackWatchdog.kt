package com.nan.nantube.ui

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal object PlaybackWatchdog {
    private const val TICK_MS = 1_000L
    private const val ORPHAN_TICKS = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    @Volatile
    private var activities = 0

    fun activityCreated() {
        activities++
    }

    fun activityDestroyed() {
        activities = (activities - 1).coerceAtLeast(0)
    }

    fun start(context: Context) {
        if (job != null) return
        val manager = context.applicationContext.getSystemService(ActivityManager::class.java)
        job = scope.launch {
            var orphanTicks = 0
            while (isActive) {
                delay(TICK_MS)
                val orphan = activities == 0 || runCatching { manager.appTasks.isEmpty() }.getOrDefault(false)
                orphanTicks = if (orphan) orphanTicks + 1 else 0
                val away = !ShortsBackground.appVisible && !PipState.inPip
                val stray = away && !ShortsBackground.hiddenAllowed
                if ((orphanTicks >= ORPHAN_TICKS || stray) && ShortsBackground.audible()) silence()
            }
        }
    }

    fun silence() {
        ShortsBackground.stopAll()
        WatchPlayback.silenceAll()
    }
}
