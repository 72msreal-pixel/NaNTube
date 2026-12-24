package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import com.nan.nantube.data.WatchPrefs
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.nan.nantube.data.Account
import com.nan.nantube.data.Connectivity
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.PlaybackIdentity
import com.nan.nantube.data.ShortsMedia
import com.nan.nantube.data.ShortsPlayback
import com.nan.nantube.data.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

class ShortSlot internal constructor(val video: VideoItem, val player: ExoPlayer) {
    var frame by mutableStateOf(false)
        internal set
    var buffering by mutableStateOf(false)
        internal set

    var ready by mutableStateOf(false)
        internal set
    var vertical by mutableStateOf(true)
        internal set

    var ended by mutableStateOf(false)
        internal set
    var error by mutableStateOf<String?>(null)
        internal set

    var externalPaused by mutableStateOf(false)
        internal set

    internal var source: String? = null
    internal var autoTries = 0
    internal var resumeMs = 0L
    internal val failed = HashSet<String>()
    internal var job: Job? = null
    internal var retryJob: Job? = null
    internal var wantPlay = false
    internal var activeRetried = false
    internal var released = false
}

object ShortsPool {
    private const val MAX_AUTO_RECOVERY = 4
    private const val READY_TIMEOUT_MS = 9_000L
    private const val NEIGHBOUR_WAIT_MS = 1_500L
    private const val HEAD_WAIT_MS = 4_000L
    private const val TRIM_DELAY_MS = 3_000L
    private const val RETRY_DELAY_MS = 4_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val slots = LinkedHashMap<String, ShortSlot>()
    private var app: Context? = null
    private var account: Account? = null
    private var claimed: Set<String> = emptySet()
    private var neighbourJob: Job? = null
    private var trimJob: Job? = null

    init {
        scope.launch { snapshotFlow { Connectivity.tick }.drop(1).collect { retryFailed() } }
    }

    private fun retryFailed() {
        slots.values.filter { it.error != null }.forEach { retry(it) }
    }

    private fun giveUp(slot: ShortSlot) {
        slot.error = tr(TextKey.ThisVideoCannotBePlayed)
        slot.retryJob?.cancel()
        slot.retryJob = scope.launch {
            delay(RETRY_DELAY_MS)
            if (!slot.released && slot.error != null) retry(slot)
        }
    }

    var quality by mutableStateOf<Int?>(null)
        private set

    var speed by mutableFloatStateOf(1f)
        private set

    var audioKey by mutableStateOf<String?>(null)
        private set

    var autoScroll by mutableStateOf(false)
        private set

    fun selectSpeed(value: Float) {
        speed = value
        slots.values.forEach { it.player.setPlaybackSpeed(value) }
    }

    private var held = false

    fun selectAutoScroll(on: Boolean) {
        autoScroll = on
        applyRepeat()
        saveSettings()
    }

    private const val SETTINGS = "shorts_settings"
    private const val KEY_AUTO_SCROLL = "autoScroll"
    private var settingsHooked = false
    private var settingsOwner: String? = null

    private fun loadSettings(owner: Account?) {
        val ownerId = owner?.id.orEmpty()
        scope.launch {
            val json = withContext(Dispatchers.IO) { NanStorage.readJson(SETTINGS, owner) as? JSONObject }
            if (settingsOwner != ownerId) return@launch
            autoScroll = json?.optBoolean(KEY_AUTO_SCROLL, false) ?: false
            applyRepeat()
        }
    }

    private fun saveSettings() {
        val owner = account
        val json = JSONObject().put(KEY_AUTO_SCROLL, autoScroll)
        scope.launch(Dispatchers.IO) { NanStorage.writeJson(SETTINGS, owner, json) }
    }

    fun selectAudio(key: String?) {
        audioKey = key
        for (slot in slots.values) applyAudio(slot)
    }

    private val AUDIO_REP = Regex("aud(\\d+)_")

    private fun audioIndex(format: androidx.media3.common.Format): Int? =
        format.id?.let { AUDIO_REP.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun playingAudio(id: String): String? {
        val slot = slots[id] ?: return null
        val choices = com.nan.nantube.data.ShortsPlayback.audioChoices(id)
        val group = slot.player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 && it.isSelected } ?: return null
        val index = audioIndex(group.getTrackFormat(0)) ?: return null
        return choices.firstOrNull { it.index == index }?.key
    }

    private fun applyAudio(slot: ShortSlot) {
        if (slot.released) return
        val player = slot.player
        val groups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
        if (groups.size < 2) return
        val choices = com.nan.nantube.data.ShortsPlayback.audioChoices(slot.video.id)
        if (choices.isEmpty()) return
        val want = audioKey?.let { key -> choices.firstOrNull { it.key == key } } ?: choices.first()
        val group = groups.firstOrNull { audioIndex(it.getTrackFormat(0)) == want.index } ?: return
        val params = player.trackSelectionParameters
        if (params.overrides[group.mediaTrackGroup]?.trackIndices == listOf(0)) return
        player.trackSelectionParameters = params.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    fun hold(on: Boolean) {
        held = on
        applyRepeat()
    }

    private fun repeatModeFor() = if (autoScroll && !held) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE

    private fun applyRepeat() {
        for (slot in slots.values) {
            slot.player.repeatMode = repeatModeFor()
            if (slot.ended && repeatModeFor() == Player.REPEAT_MODE_ONE) slot.player.seekTo(0L)
        }
    }

    fun playingQuality(id: String): Int? =
        slots[id]?.player?.videoFormat?.let { minOf(it.width, it.height).takeIf { side -> side > 0 } }

    fun selectQuality(value: Int?) {
        quality = value
        for (slot in slots.values) applyQuality(slot)
    }

    private fun applyQuality(slot: ShortSlot) {
        if (slot.released || audioOnly) return
        val player = slot.player
        val params = player.trackSelectionParameters
        val want = quality
        if (want == null) {
            if (params.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }) {
                player.trackSelectionParameters = params.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
            }
            return
        }
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO || group.length == 0) continue
            var best = -1
            var bestGap = Int.MAX_VALUE
            for (i in 0 until group.length) {
                val f = group.getTrackFormat(i)
                val gap = kotlin.math.abs(minOf(f.width, f.height) - want)
                if (gap < bestGap) {
                    bestGap = gap
                    best = i
                }
            }
            if (best < 0) continue
            if (params.overrides[group.mediaTrackGroup]?.trackIndices == listOf(best)) continue
            player.trackSelectionParameters = params.buildUpon()
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, best))
                .build()
        }
    }

    private var version by mutableIntStateOf(0)

    fun bind(context: Context, account: Account?) {
        app = context.applicationContext
        this.account = account
        val owner = account?.id.orEmpty()
        if (settingsOwner != owner) {
            settingsOwner = owner
            NanStorage.init(context)
            loadSettings(account)
        }
        if (!settingsHooked) {
            settingsHooked = true
            NanStorage.addReloadListener { scope.launch { loadSettings(this@ShortsPool.account) } }
        }
    }

    fun slot(id: String): ShortSlot? {
        if (version < 0) return null
        return slots[id]
    }

    fun window(videos: List<VideoItem>) {
        trimJob?.cancel()
        claimed = videos.map { it.id }.toHashSet()
        trimUnclaimed()
        val current = videos.firstOrNull() ?: return
        val currentSlot = slots[current.id] ?: create(current)
        if (currentSlot != null && currentSlot.error != null && !currentSlot.activeRetried) {
            currentSlot.activeRetried = true
            retry(currentSlot)
        }
        neighbourJob?.cancel()
        neighbourJob = scope.launch {
            if (currentSlot != null) withTimeoutOrNull(NEIGHBOUR_WAIT_MS) { snapshotFlow { currentSlot.ready || currentSlot.error != null }.first { it } }
            for (video in videos.drop(1)) {
                val slot = slots[video.id] ?: create(video) ?: continue
                withTimeoutOrNull(NEIGHBOUR_WAIT_MS) { snapshotFlow { slot.ready || slot.error != null }.first { it } }
            }
        }
    }

    /** Video vừa nhường cho app khác: chỉ phát lại khi người dùng bấm phát. */
    private var yieldedId: String? = null

    /** Người dùng bấm phát. */
    fun resume(id: String) {
        yieldedId = null
        setActive(id, true)
    }

    fun setActive(id: String?, playing: Boolean) {
        if (id != null && id != yieldedId) yieldedId = null
        for ((videoId, slot) in slots) {
            val want = videoId == id && videoId != yieldedId && playing && ShortsBackground.mayPlay()
            slot.wantPlay = want
            if (want && slot.ended) slot.player.seekTo(0L)
            if (slot.player.playWhenReady != want) slot.player.playWhenReady = want
            slot.externalPaused = videoId == yieldedId
        }
    }

    var audioOnly by mutableStateOf(false)
        private set

    fun enterAudioOnly(on: Boolean) {
        if (audioOnly == on) return
        audioOnly = on
        for (slot in slots.values) applyAudioOnly(slot)
    }

    private fun applyAudioOnly(slot: ShortSlot) {
        if (slot.released) return
        val params = slot.player.trackSelectionParameters
        if (params.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == audioOnly) return
        slot.player.trackSelectionParameters = params.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly).build()
    }

    fun pauseAll() = setActive(null, false)

    fun anyPlaying(): Boolean = slots.values.any { !it.released && it.player.playWhenReady }

    var endedListener: ((String) -> Unit)? = null

    fun retry(slot: ShortSlot) {
        slot.autoTries = 0
        slot.resumeMs = 0L
        slot.failed.clear()
        ShortsPlayback.forget(slot.video.id)
        start(slot)
    }

    fun pagerGone() {
        if (ShortsMini.open) return
        pauseAll()
        claimed = emptySet()
        scheduleTrim(TRIM_DELAY_MS)
    }

    suspend fun preloadHead(account: Account?, videos: List<VideoItem>) {
        val context = app ?: return
        this.account = account
        val head = videos.take(2)
        val first = head.firstOrNull() ?: return
        val slot = slots[first.id] ?: create(first)
        head.drop(1).forEach { if (slots[it.id] == null) create(it) }
        scheduleTrim(20_000L)
        withTimeoutOrNull(HEAD_WAIT_MS) {
            coroutineScope {
                if (slot != null) launch { snapshotFlow { slot.ready || slot.error != null }.first { it } }
                launch {
                    try {
                        ShortsPlayback.info(context, account, first).await()
                        ShortsPlayback.commentCount(first.id).await()
                        ShortsPlayback.description(first.id).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun scheduleTrim(delayMs: Long) {
        trimJob?.cancel()
        trimJob = scope.launch {
            delay(delayMs)
            trimUnclaimed()
        }
    }

    private fun trimUnclaimed() {
        val iterator = slots.entries.iterator()
        var changed = false
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in claimed) {
                release(entry.value)
                iterator.remove()
                changed = true
            }
        }
        if (changed) version++
    }

    private fun release(slot: ShortSlot) {
        slot.released = true
        slot.job?.cancel()
        slot.retryJob?.cancel()
        com.nan.nantube.data.AudioEq.detach(slot.player)
        slot.player.release()
    }

    private fun create(video: VideoItem): ShortSlot? {
        val context = app ?: return null
        Connectivity.start(context)
        val player = ExoPlayer.Builder(context, com.nan.nantube.data.AudioEq.RenderersFactory(context))
            .setLoadControl(ShortsMedia.loadControl())
            .build().apply {
                repeatMode = repeatModeFor()
                playbackParameters = PlaybackParameters(ShortsPool.speed)
                playWhenReady = false
                setWakeMode(C.WAKE_MODE_NETWORK)
                // Như meetube: ExoPlayer tự xin / nhường audio focus
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                    true
                )
                com.nan.nantube.data.AudioEq.attach(this, context)
            }
        val slot = ShortSlot(video, player)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                recover(slot, ShortsMedia.isRefused(error))
            }

            override fun onRenderedFirstFrame() {
                slot.frame = true
            }

            override fun onTracksChanged(tracks: Tracks) {
                applyQuality(slot)
                applyAudio(slot)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady && !ShortsBackground.mayPlay()) {
                    slot.wantPlay = false
                    player.playWhenReady = false
                    return
                }
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                    // App khác phát: nhường hẳn, không để setActive / nạp lại tự phát đè
                    if (slot.wantPlay) {
                        yieldedId = slot.video.id
                        slot.wantPlay = false
                        slot.externalPaused = true
                        ShortsBackground.onSessionChanged()
                    }
                    return
                }
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
                slot.externalPaused = slot.wantPlay && !playWhenReady
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                slot.buffering = playbackState == Player.STATE_BUFFERING
                slot.ended = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) slot.ready = true
                if (playbackState == Player.STATE_ENDED) endedListener?.invoke(slot.video.id)
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) slot.vertical = size.width.toFloat() / size.height < 0.8f
            }
        })
        slots[video.id] = slot
        applyAudioOnly(slot)
        version++
        start(slot)
        return slot
    }

    private fun start(slot: ShortSlot) {
        val context = app ?: return
        if (slot.released) return
        slot.job?.cancel()
        slot.error = null
        slot.ready = false
        slot.frame = false
        slot.player.stop()
        slot.job = scope.launch {
            try {
                val plan = ShortsPlayback.plan(context, account, slot.video, slot.failed).await()
                slot.source = plan.source
                val source = withContext(Dispatchers.IO) { ShortsMedia.buildSource(context, plan) }
                if (slot.released) return@launch
                slot.player.setMediaSource(source, slot.resumeMs)
                slot.player.prepare()
                slot.player.playWhenReady = slot.wantPlay
                val loaded = withTimeoutOrNull(READY_TIMEOUT_MS) { snapshotFlow { slot.ready }.first { it } }
                if (loaded == null) recover(slot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                giveUp(slot)
            }
        }
    }

    private fun recover(slot: ShortSlot, mediaRefused: Boolean = false) {
        if (slot.released) return
        val failedSource = slot.source
        if (mediaRefused && failedSource != null) {
            PlaybackIdentity.noteRefused(slot.video.id, failedSource, slot.resumeMs, slot.player.bufferedPosition.coerceAtLeast(0L))
        }
        if (slot.autoTries >= MAX_AUTO_RECOVERY) {
            PlaybackIdentity.rerollSoon(slot.video.id)
            giveUp(slot)
            return
        }
        slot.autoTries++
        slot.resumeMs = slot.player.currentPosition.coerceAtLeast(0L)
        failedSource?.let { slot.failed.add(it) }
        ShortsPlayback.forget(slot.video.id)
        start(slot)
    }
}
