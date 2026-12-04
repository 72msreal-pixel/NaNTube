package com.nan.nantube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.VideoItem

class PipControls(val prev: () -> Unit, val next: () -> Unit, val toggle: () -> Unit)

object PipState {
    var supported by mutableStateOf(false)

    var inPip by mutableStateOf(false)

    var shortId by mutableStateOf<String?>(null)

    var video: VideoItem? = null

    var playing by mutableStateOf(false)

    val short: Boolean get() = watchId == null

    val ratio: android.util.Rational get() = if (short) android.util.Rational(9, 16) else android.util.Rational(16, 9)

    val playingShort: Boolean get() = shortId != null && playing

    var watchId by mutableStateOf<String?>(null)

    var watchPlaying by mutableStateOf(false)

    var watchStop: (() -> Unit)? = null

    internal var watchPb by mutableStateOf<WatchPlayback?>(null)

    var watchCanPrev by mutableStateOf(false)

    var watchCanNext by mutableStateOf(false)

    internal var watchOwner: Any? = null

    fun endWatch() {
        watchId = null
        watchPlaying = false
        watchCanPrev = false
        watchCanNext = false
    }

    val armed: Boolean
        get() = supported && (playingShort || (watchId != null && watchPlaying && (WatchMini.pb ?: watchPb)?.onTheGo != true))

    var controls: PipControls? = null

    var snapshot: (() -> Pair<List<VideoItem>, Int>)? = null

    var miniRequest by mutableStateOf(false)

    var openExperiments by mutableStateOf(false)

    fun request() {
        if (PipPrefs.popup) miniRequest = true else openExperiments = true
    }

    var returnId by mutableStateOf<String?>(null)
}

@Composable
internal fun WatchPipSession() {
    val token = remember { Any() }
    DisposableEffect(token) {
        PipState.watchOwner = token
        onDispose {
            if (PipState.watchOwner === token) {
                PipState.watchOwner = null
                PipState.endWatch()
            }
        }
    }
}
