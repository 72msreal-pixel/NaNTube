package com.nan.nantube.data.time

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar

enum class TimePrompt { Bedtime, Break, ShortsLimit }

object TimeReminders {
    private const val BEDTIME_WINDOW = 90
    private const val STREAK_RESET_MS = 5 * 60_000L
    private const val MINUTE_MS = 60_000L

    var prompt by mutableStateOf<TimePrompt?>(null)
        private set

    private var streak = 0L
    private var lastPlay = 0L
    private var bedtimeDay = -1L

    fun onPlaying(short: Boolean, stepMs: Long, pause: () -> Unit) {
        if (prompt != null) {
            pause()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastPlay > STREAK_RESET_MS) streak = 0L
        lastPlay = now
        streak += stepMs
        prompt = when {
            short && TimePrefs.shortsLimit > 0 && WatchTime.shortsWatched() >= TimePrefs.shortsLimit * MINUTE_MS -> TimePrompt.ShortsLimit
            bedtimeHit() -> TimePrompt.Bedtime
            TimePrefs.breakEvery > 0 && streak >= TimePrefs.breakEvery * MINUTE_MS -> TimePrompt.Break
            else -> null
        }
        if (prompt != null) pause()
    }

    fun dismiss() {
        prompt = null
        streak = 0L
    }

    private fun bedtimeHit(): Boolean {
        val at = TimePrefs.bedtime.takeIf { it >= 0 } ?: return false
        val clock = Calendar.getInstance()
        val minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE)
        if ((minute - at + 1440) % 1440 > BEDTIME_WINDOW) return false
        val window = WatchTime.today() - if (minute >= at) 0 else 1
        if (window == bedtimeDay) return false
        bedtimeDay = window
        return true
    }
}
