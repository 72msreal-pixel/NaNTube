package com.nan.nantube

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
            }
            player = MusicPlayer.sessionPlayer()
        }
        if (player == null) {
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

    private var foreground = false

    /**
     * Log thực tế cho thấy tiến trình bị lmkd giết ở mức "service nền" (imp=300) hoặc "cached" (400) chứ chưa phải
     * foreground service (125). Nên ép lên foreground NGAY khi service được khởi động, không chờ Media3 (Media3 chỉ lên
     * foreground khi player đang isPlaying, nên lúc nạp bài / đệm / chuyển bài app lại tụt xuống mức dễ bị giết).
     * Dùng chung id với Media3 để thông báo nhạc thật sẽ thay thế thông báo tạm này.
     */
    private fun promoteToForeground() {
        if (foreground) return
        try {
            val title = com.nan.nantube.ui.MusicPlayer.current?.title.orEmpty()
            val notification = if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.Notification.Builder(this, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION") android.app.Notification.Builder(this)
            }.setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification)
            }
            foreground = true
        } catch (_: Exception) {
            // Android 12+ chặn startForeground khi service bị khởi động lại từ nền; Media3 sẽ tự lên foreground khi phát.
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (session != null) promoteToForeground()
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Chỉ ở foreground khi đang phát / nạp bài. Khi tạm dừng thì để Media3 hạ foreground, nhờ đó người dùng
     * vuốt xóa được thông báo (trước đây ép foreground cả lúc pause nên xóa xong nó hiện lại).
     */
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (!startInForegroundRequired) foreground = false
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        running = false
        foreground = false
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
