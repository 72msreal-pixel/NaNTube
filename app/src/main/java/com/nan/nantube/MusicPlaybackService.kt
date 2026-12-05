package com.nan.nantube

import com.nan.nantube.data.DebugLog
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.nan.nantube.ui.MusicPlayer

@androidx.annotation.OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        var player = MusicPlayer.sessionPlayer()
        if (player == null) {
            // Hệ thống khởi động lại service sau khi app bị kill: thử lấy lại phiên nhạc đã lưu và tự phát tiếp.
            runCatching {
                AppInit.ensure(this)
                MusicPlayer.restore(this, autoplay = true)
            }.onFailure { DebugLog.log("Nhạc", "Khôi phục phiên nhạc lỗi", it) }
            player = MusicPlayer.sessionPlayer()
        }
        if (player == null) {
            DebugLog.log("Nhạc", "Service khởi động nhưng không có player, tự dừng")
            stopSelf()
            return
        }
        running = true
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            getSystemService(android.app.NotificationManager::class.java)?.createNotificationChannel(
                android.app.NotificationChannel(CHANNEL_ID, tr(TextKey.PlayingMusicChannel), android.app.NotificationManager.IMPORTANCE_LOW)
            )
        }
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .build()
                .also { it.setSmallIcon(R.drawable.ic_notification) }
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
        addSession(session!!)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        DebugLog.log("Nhạc", "Vuốt app khỏi đa nhiệm, đang phát=${p?.playWhenReady}")
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        DebugLog.log("Nhạc", "Service nhạc bị huỷ, đang phát=${session?.player?.playWhenReady}")
        running = false
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "music_playback"

        @Volatile
        var running = false
            private set
    }
}
