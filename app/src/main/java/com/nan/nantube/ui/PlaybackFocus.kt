package com.nan.nantube.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioPlaybackConfiguration
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import java.util.WeakHashMap

/**
 * Xử lý audio focus kiểu app nhạc (Zing MP3...) thay cho cơ chế mặc định của ExoPlayer:
 *  - Cuộc gọi / trợ lý ảo / báo thức (mất focus tạm thời): tạm dừng, xong thì tự phát lại.
 *  - Thông báo (CAN_DUCK): hạ nhỏ âm lượng rồi trả lại.
 *  - Game hoặc app khác giành focus vĩnh viễn: bỏ qua, nhạc vẫn chạy nên không bị ngắt khi chơi game.
 * Player phải tạo với handleAudioFocus = false.
 */
internal object PlaybackFocus {
    private const val DUCK_VOLUME = 0.2f
    private val attached = WeakHashMap<Player, Focus>()

    fun attach(context: Context, player: Player, music: Boolean = false) {
        if (attached.containsKey(player)) return
        attached[player] = Focus(context.applicationContext, player, music)
    }

    fun detach(player: Player) {
        attached.remove(player)?.release()
    }

    private class Focus(context: Context, private val player: Player, private val music: Boolean) : Player.Listener {
        private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private val main = Handler(Looper.getMainLooper())
        private var request: AudioFocusRequest? = null
        private var holding = false
        private var pausedByFocus = false
        private var duckedFrom: Float? = null
        private var released = false

        private val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(if (music) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()

        private val listener = AudioManager.OnAudioFocusChangeListener { change -> main.post { onChange(change) } }

        // Nhường cho video/phim của app khác, nhưng không nhường cho game: phân biệt bằng AudioAttributes của luồng đang phát.
        private var focusLost = false
        private var yielded = false
        private val playbackCallback: Any? = if (music && Build.VERSION.SDK_INT >= 26) {
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                    main.post { evaluate(configs) }
                }
            }
        } else null

        init {
            player.addListener(this)
            if (player.playWhenReady) request()
            if (playbackCallback != null && Build.VERSION.SDK_INT >= 26) {
                audio.registerAudioPlaybackCallback(playbackCallback as AudioManager.AudioPlaybackCallback, main)
            }
        }

        private fun otherMovieIsPlaying(configs: List<AudioPlaybackConfiguration>): Boolean {
            if (Build.VERSION.SDK_INT < 26) return false
            // Video của chính NaNTube thì app tự xử lý, không tính.
            if (ShortsBackground.currentVideo != null && ShortsBackground.isPlaying) return false
            var movie = false
            for (c in configs) {
                val a = c.audioAttributes
                if (a.usage == AudioAttributes.USAGE_GAME) return false // có game đang phát tiếng -> không nhường
                if (a.contentType == AudioAttributes.CONTENT_TYPE_MOVIE &&
                    (a.usage == AudioAttributes.USAGE_MEDIA || a.usage == AudioAttributes.USAGE_UNKNOWN)
                ) movie = true
            }
            return movie
        }

        private fun evaluate(configs: List<AudioPlaybackConfiguration>) {
            if (released) return
            val movie = otherMovieIsPlaying(configs)
            if (movie && focusLost && !yielded && player.playWhenReady) {
                yielded = true
                pausedByFocus = true
                player.pause()
            } else if (!movie && yielded) {
                // Video đã dừng / thoát: phát lại nhạc và lấy lại focus.
                yielded = false
                focusLost = false
                pausedByFocus = false
                abandon()
                player.play()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (released) return
            if (playWhenReady) {
                pausedByFocus = false
                yielded = false
                request()
            } else if (!pausedByFocus) {
                // Người dùng tự dừng: trả focus lại cho app khác.
                restoreVolume()
                abandon()
            }
        }

        /**
         * Chỉ cuộc gọi điện thoại thật (đang đổ chuông / đang gọi) mới được phép tạm dừng nhạc.
         * Game thường xin focus tạm thời (TRANSIENT / CAN_DUCK) liên tục cho hiệu ứng âm thanh, voice chat...
         * nếu pause theo từng lần đó thì nhạc sẽ ngắt rồi bật lại liên tục. Zing MP3 cũng bỏ qua các trường hợp này.
         */
        private fun phoneBusy(): Boolean {
            val mode = audio.mode
            return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE
        }

        private fun onChange(change: Int) {
            if (released) return
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    focusLost = true
                    if (phoneBusy() && player.playWhenReady) {
                        pausedByFocus = true
                        player.pause()
                    }
                    // Game / app khác: bỏ qua, nhạc vẫn phát (trừ khi là video/phim -> evaluate() sẽ nhường).
                    if (playbackCallback != null && Build.VERSION.SDK_INT >= 26) {
                        main.postDelayed({ if (!released) evaluate(audio.activePlaybackConfigurations) }, 700)
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    // Game / app khác: bỏ qua. Chỉ ghi nhận để evaluate() nhường nếu đó là video/phim.
                    focusLost = true
                    if (playbackCallback != null && Build.VERSION.SDK_INT >= 26) {
                        main.postDelayed({ if (!released) evaluate(audio.activePlaybackConfigurations) }, 700)
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    focusLost = false
                    yielded = false
                    restoreVolume()
                    if (pausedByFocus) {
                        pausedByFocus = false
                        player.play()
                    }
                }
                // LOSS (vĩnh viễn) và LOSS_TRANSIENT_CAN_DUCK: cố ý bỏ qua, không pause, không hạ âm lượng.
            }
        }

        private fun restoreVolume() {
            duckedFrom?.let { player.volume = it }
            duckedFrom = null
        }

        private fun request() {
            if (holding) return
            holding = true
            if (Build.VERSION.SDK_INT >= 26) {
                val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(listener, main)
                    .build()
                request = r
                audio.requestAudioFocus(r)
            } else {
                @Suppress("DEPRECATION")
                audio.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        }

        private fun abandon() {
            if (!holding) return
            holding = false
            if (Build.VERSION.SDK_INT >= 26) {
                request?.let { audio.abandonAudioFocusRequest(it) }
                request = null
            } else {
                @Suppress("DEPRECATION")
                audio.abandonAudioFocus(listener)
            }
        }

        fun release() {
            if (released) return
            released = true
            if (playbackCallback != null && Build.VERSION.SDK_INT >= 26) {
                runCatching { audio.unregisterAudioPlaybackCallback(playbackCallback as AudioManager.AudioPlaybackCallback) }
            }
            player.removeListener(this)
            restoreVolume()
            abandon()
        }
    }
}
