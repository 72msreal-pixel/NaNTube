package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.nan.nantube.MusicPlaybackService
import com.nan.nantube.data.Account
import com.nan.nantube.data.MusicItem
import com.nan.nantube.data.MusicLyrics
import com.nan.nantube.data.ShortsMedia
import com.nan.nantube.data.ShortsPlayback
import com.nan.nantube.data.ShortsCaptions
import com.nan.nantube.data.Transcript
import com.nan.nantube.data.CaptionCue
import com.nan.nantube.data.VideoDownloads
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.WatchHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Track(val id: String, val title: String, val artist: String?, val art: String?, val local: Boolean = false) {
    fun asVideo() = VideoItem(id, title, artist, null, null, false, music = true)
}

enum class RepeatKind { Off, All, One }

private class SessionPlayer(player: Player) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .addAll(
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
        )
        .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun hasNextMediaItem(): Boolean = true
    override fun hasPreviousMediaItem(): Boolean = true
    override fun seekToNext() { MusicPlayer.next() }
    override fun seekToNextMediaItem() { MusicPlayer.next() }
    override fun seekToPrevious() { MusicPlayer.prev() }
    override fun seekToPreviousMediaItem() { MusicPlayer.prev() }
}

object MusicPlayer {
    var queue by mutableStateOf<List<Track>>(emptyList())
        private set
    var index by mutableIntStateOf(-1)
        private set
    var playing by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableStateOf(RepeatKind.All)
        private set
    var label by mutableStateOf(tr(TextKey.Playlist2))
        private set

    var liked by mutableStateOf(false)
        private set
    private val likedCache = HashMap<String, Boolean>()

    var expanded by mutableStateOf(false)

    val current: Track? get() = queue.getOrNull(index)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var account: Account? = null
    private var player: ExoPlayer? = null
    private var sessionPlayer: Player? = null
    private var job: Job? = null
    private var historyJob: Job? = null
    private var retried = false
    private var netRetries = 0
    private val past = ArrayList<Int>()

    fun sessionPlayer(): Player? = sessionPlayer

    private fun startService() {
        val context = app ?: return
        if (MusicPlaybackService.running) return
        try {
            context.startService(Intent(context, MusicPlaybackService::class.java))
        } catch (_: Exception) {
        }
    }

    private fun mediaItem(track: Track, uri: Uri): MediaItem = MediaItem.Builder()
        .setUri(uri)
        .setMediaId(track.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setArtworkUri(track.art?.let { Uri.parse(it) })
                .build()
        )
        .build()

    private fun currentPlayer(): ExoPlayer? = player?.takeIf { it.currentMediaItem?.mediaId == current?.id }
    fun position(): Long = currentPlayer()?.currentPosition ?: 0L
    fun duration(): Long = currentPlayer()?.duration?.takeIf { it > 0 } ?: 0L

    fun openDownload(track: Track) { DownloadPanel.open(track.asVideo(), account) }

    suspend fun transcript(track: Track, refresh: Boolean): List<CaptionCue> {
        val context = checkNotNull(app)
        val signedIn = account
        if (track.local || !Regex("[A-Za-z0-9_-]{11}").matches(track.id)) return emptyList()
        return withContext(Dispatchers.IO) {
            MusicLyrics.find(track.id, track.title, track.artist, refresh).ifEmpty {
                ShortsPlayback.transcriptTrack(context, signedIn, track.id, refresh)
                    ?.let { Transcript.load(it) }
                    .orEmpty()
            }
        }
    }

    fun playQueued(at: Int) {
        if (at !in queue.indices) return
        if (shuffle && at != index) past.add(index)
        load(at)
    }

    fun upcomingIndices(): List<Int> = when {
        index !in queue.indices || repeat == RepeatKind.One -> emptyList()
        shuffle -> queue.indices.filter { it != index }
        repeat == RepeatKind.All -> (index + 1 until queue.size).toList() + (0 until index).toList()
        else -> (index + 1 until queue.size).toList()
    }

    fun play(context: Context, account: Account?, tracks: List<Track>, start: Int, label: String, open: Boolean = true) {
        if (tracks.isEmpty()) return
        app = context.applicationContext
        this.account = account
        queue = tracks
        this.label = label
        past.clear()
        if (open) expanded = true
        saveQueue()
        load(start.coerceIn(0, tracks.size - 1))
    }

    // ---- Lưu / khôi phục phiên phát: để bị hệ điều hành kill (Game Booster, tiết kiệm pin...) vẫn lấy lại được bài đang nghe ----
    private const val SESSION_PREFS = "nantube_music_session"
    private const val SESSION_MAX_AGE_MS = 6L * 60 * 60 * 1000
    private var saveJob: Job? = null

    private fun sessionPrefs() = app?.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)

    private fun saveQueue() {
        val prefs = sessionPrefs() ?: return
        val arr = JSONArray()
        queue.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("title", it.title)
                    .put("artist", it.artist ?: JSONObject.NULL).put("art", it.art ?: JSONObject.NULL).put("local", it.local)
            )
        }
        prefs.edit().putString("queue", arr.toString()).putString("label", label)
            .putString("account", account?.id).apply()
    }

    private fun saveState() {
        val prefs = sessionPrefs() ?: return
        if (current == null) return
        prefs.edit().putInt("index", index).putLong("position", position())
            .putBoolean("playing", player?.playWhenReady == true)
            .putBoolean("shuffle", shuffle).putString("repeat", repeat.name)
            .putLong("saved_at", System.currentTimeMillis()).apply()
    }

    private fun startSaving() {
        if (saveJob?.isActive == true) return
        saveJob = scope.launch {
            while (true) {
                delay(5_000)
                saveState()
                warmNext()
            }
        }
    }

    private var warmedFor = -1
    private var pendingNext = -1

    /**
     * Chuẩn bị link bài kế tiếp ~30s trước khi hết bài. Nhờ vậy lúc chuyển bài không cần chạm WebView/JS nữa,
     * nên có thể giải phóng chúng khi app ở nền mà nhạc không bị khựng giữa 2 bài.
     */
    private fun warmNext() {
        val p = player ?: return
        val ctx = app ?: return
        if (!p.isPlaying || queue.size < 2 || repeat == RepeatKind.One) return
        val dur = p.duration
        if (dur <= 0L || dur - p.currentPosition > 30_000L) return
        if (warmedFor == index) return
        val next = when {
            shuffle -> (0 until queue.size).filter { it != index }.randomOrNull()
            index + 1 < queue.size -> index + 1
            repeat == RepeatKind.All -> 0
            else -> null
        } ?: return
        val track = queue[next]
        if (track.local) return
        warmedFor = index
        pendingNext = if (shuffle) next else -1
        ShortsPlayback.warm(ctx, account, track.asVideo(), bytes = false)
    }

    private fun clearSession() {
        saveJob?.cancel()
        saveJob = null
        sessionPrefs()?.edit()?.clear()?.apply()
    }

    /**
     * Khôi phục phiên đã lưu. autoplay = true dùng khi service bị hệ thống khởi động lại sau khi app bị kill:
     * chỉ tự phát nếu lúc bị kill nhạc đang chạy và chưa quá 6 giờ. autoplay = false thì chỉ dựng lại thanh nhạc ở trạng thái tạm dừng.
     */
    fun restore(context: Context, autoplay: Boolean): Boolean {
        if (queue.isNotEmpty() || player != null) return false
        val prefs = context.applicationContext.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
        val savedAt = prefs.getLong("saved_at", 0L)
        if (savedAt == 0L || System.currentTimeMillis() - savedAt > SESSION_MAX_AGE_MS) return false
        val tracks = try {
            val arr = JSONArray(prefs.getString("queue", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Track(
                    o.getString("id"), o.getString("title"),
                    o.optString("artist").takeIf { s -> s.isNotBlank() && s != "null" },
                    o.optString("art").takeIf { s -> s.isNotBlank() && s != "null" },
                    o.optBoolean("local", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        if (tracks.isEmpty()) return false
        val at = prefs.getInt("index", 0).coerceIn(0, tracks.size - 1)
        val wasPlaying = prefs.getBoolean("playing", false)
        app = context.applicationContext
        account = prefs.getString("account", null)?.let { id -> com.nan.nantube.data.AccountStore.accounts.firstOrNull { it.id == id } }
        queue = tracks
        label = prefs.getString("label", null) ?: label
        shuffle = prefs.getBoolean("shuffle", false)
        repeat = runCatching { RepeatKind.valueOf(prefs.getString("repeat", null) ?: "All") }.getOrDefault(RepeatKind.All)
        past.clear()
        ensurePlayer() // tạo player ngay để MusicPlaybackService lấy được session
        load(at, resumeMs = prefs.getLong("position", 0L), play = autoplay && wasPlaying)
        return true
    }

    fun playItems(context: Context, account: Account?, items: List<MusicItem>, tapped: MusicItem, label: String) {
        val songs = items.filter { it.videoId != null }
        val at = songs.indexOfFirst { it === tapped || it.videoId == tapped.videoId }.coerceAtLeast(0)
        play(context, account, songs.map { Track(it.videoId!!, it.title, it.subtitle, it.art) }, at, label)
    }

    fun playVideos(context: Context, account: Account?, videos: List<VideoItem>, tapped: VideoItem, label: String, local: Boolean) {
        val at = videos.indexOfFirst { it.id == tapped.id }.coerceAtLeast(0)
        play(context, account, videos.map { Track(it.id, it.title, it.channel, "https://i.ytimg.com/vi/${it.id}/hqdefault.jpg", local) }, at, label)
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val context = checkNotNull(app)
        return ExoPlayer.Builder(context).setLoadControl(ShortsMedia.musicLoadControl()).build().also { p ->
            // false: không xin/nhường audio focus, để game hay app khác giành focus cũng không làm ngắt nhạc phát nền
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false
            )
            PlaybackFocus.attach(context, p, music = true)
            p.setHandleAudioBecomingNoisy(true)
            p.setWakeMode(C.WAKE_MODE_NETWORK)
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; saveState() }
                override fun onPlaybackStateChanged(state: Int) {
                    when (state) {
                        Player.STATE_BUFFERING -> loading = true
                        Player.STATE_READY -> { loading = false; retried = false; netRetries = 0 }
                        Player.STATE_ENDED -> onEnded()
                    }
                }
                override fun onPlayerError(e: PlaybackException) { onFailed(e) }
            })
            player = p
            sessionPlayer = SessionPlayer(p)
        }
    }

    private fun load(i: Int, resumeMs: Long = 0L, play: Boolean = true) {
        val track = queue.getOrNull(i) ?: return
        index = i
        pendingNext = -1
        liked = likedCache[track.id] ?: false
        refreshLike(track.id)
        loading = true
        error = null
        job?.cancel()
        job = scope.launch {
            try {
                val source = withContext(Dispatchers.IO) { source(track) }
                val p = ensurePlayer()
                p.setMediaSource(source, resumeMs)
                p.prepare()
                p.playWhenReady = play
                if (play) startService()
                startSaving()
                saveState()
                if (play) trackHistory(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loading = false
                error = e.message?.takeIf { it.isNotBlank() } ?: tr(TextKey.ThisSongCannotBePlayed)
            }
        }
    }

    private fun trackHistory(track: Track) {
        historyJob?.cancel()
        val acc = account ?: return
        if (track.local || track.id.length != 11) return
        historyJob = scope.launch {
            WatchHistory.track(acc, track.asVideo()) {
                val pos = position()
                if (pos > 0L) WatchHistory.Playback(pos / 1000f, duration().takeIf { it > 0 }?.let { it / 1000f }) else null
            }
        }
    }

    private fun refreshLike(id: String) {
        val acc = account ?: return
        scope.launch {
            val status = ShortsPlayback.likeStatus(acc, id) ?: return@launch
            likedCache[id] = status
            if (current?.id == id) liked = status
        }
    }

    fun toggleLike() {
        val context = app ?: return
        val track = current ?: return
        val acc = account ?: run {
            android.widget.Toast.makeText(context, tr(TextKey.PleaseLogInToLikeTheSong), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val now = !liked
        liked = now
        likedCache[track.id] = now
        scope.launch {
            try {
                ShortsPlayback.like(acc, track.id, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                likedCache[track.id] = !now
                if (current?.id == track.id) liked = !now
                android.widget.Toast.makeText(context, tr(TextKey.DonTLikeTheSong), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun source(track: Track): MediaSource {
        val context = checkNotNull(app)
        if (track.local) {
            val uri = VideoDownloads.audioUri(context, track.id) ?: throw IllegalStateException(tr(TextKey.NoDownloadedAudioFileFound))
            return ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(mediaItem(track, uri))
        }
        val plan = ShortsPlayback.plan(context, account, track.asVideo()).await()
        val stream = plan.audio ?: plan.audios.firstOrNull() ?: plan.muxed ?: throw IllegalStateException(tr(TextKey.YoutubeDoesNotPayForTheAudio))
        return ProgressiveMediaSource.Factory(ShortsMedia.dataSourceFactory(context)).createMediaSource(mediaItem(track, Uri.parse(stream.url)))
    }

    private fun onFailed(e: PlaybackException) {
        val track = current ?: return
        if (!track.local && !retried && ShortsMedia.isRefused(e.cause)) {
            retried = true
            ShortsPlayback.forget(track.id)
            load(index, position())
            return
        }
        if (!track.local && netRetries < 4) {
            // Mạng chập chờn (vd. đang chơi game): tự thử lại từ vị trí cũ thay vì dừng hẳn.
            netRetries++
            val at = index
            val pos = position()
            loading = true
            scope.launch {
                delay(1_500L * netRetries)
                if (index == at && player?.isPlaying != true) load(at, pos)
            }
            return
        }
        loading = false
        error = if (track.local) tr(TextKey.ThisFileCannotBeOpened) else tr(TextKey.ThisSongCannotBePlayedPleaseTry)
    }

    private fun onEnded() {
        if (repeat == RepeatKind.One) { player?.seekTo(0); player?.play(); return }
        step(auto = true)
    }

    fun next() = step(auto = false)

    private fun step(auto: Boolean) {
        val n = queue.size
        if (n == 0) return
        val target = when {
            shuffle && n > 1 -> {
                past.add(index)
                val chosen = pendingNext.takeIf { auto && it in 0 until n && it != index }
                chosen ?: generateSequence { (0 until n).random() }.first { it != index }
            }
            index + 1 < n -> index + 1
            repeat == RepeatKind.All || !auto -> 0
            else -> { player?.pause(); return }
        }
        load(target)
    }

    fun prev() {
        if (position() > 3_000L) { player?.seekTo(0); return }
        val n = queue.size
        if (n == 0) return
        val target = when {
            shuffle && past.isNotEmpty() -> past.removeAt(past.size - 1)
            index > 0 -> index - 1
            else -> n - 1
        }
        load(target)
    }

    fun toggle() {
        val p = player ?: return
        if (error != null) { load(index); return }
        if (p.isPlaying) p.pause() else { p.play(); startService() }
        saveState()
    }

    fun retry() = load(index)
    fun seekTo(ms: Long) { currentPlayer()?.seekTo(ms.coerceIn(0L, duration().takeIf { it > 0L } ?: Long.MAX_VALUE)) }
    fun toggleShuffle() { shuffle = !shuffle; saveState() }
    fun cycleRepeat() {
        repeat = when (repeat) { RepeatKind.All -> RepeatKind.One; RepeatKind.One -> RepeatKind.Off; RepeatKind.Off -> RepeatKind.All }
    }

    fun close() {
        job?.cancel()
        historyJob?.cancel()
        app?.let { runCatching { it.stopService(Intent(it, MusicPlaybackService::class.java)) } }
        sessionPlayer = null
        player?.let { PlaybackFocus.detach(it) }
        player?.release()
        player = null
        queue = emptyList()
        index = -1
        playing = false
        loading = false
        error = null
        expanded = false
        clearSession()
    }
}
