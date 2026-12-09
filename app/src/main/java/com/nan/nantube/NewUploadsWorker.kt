package com.nan.nantube

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.imageLoader
import coil.request.ImageRequest
import com.nan.nantube.data.Account
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.ChannelNotify
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.NotificationItem
import com.nan.nantube.data.NotificationRepository
import com.nan.nantube.data.NotifyPrefs
import com.nan.nantube.data.toVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class NewUploadsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        AccountStore.init(ctx)
        NanStorage.init(ctx)
        try {
            poll(ctx)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        schedule(ctx, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    private suspend fun poll(ctx: Context) {
        val prefs = AccountStore.libraryPrefs() ?: return
        // Chỉ quét tài khoản đang dùng (khách = không quét): acc khác đã bị tắt/đổi đi thì không được báo nữa.
        for (account in listOfNotNull(AccountStore.selected)) {
            val config = NotifyPrefs.read(account)
            val lastKey = "push_last:${account.id}"
            val now = System.currentTimeMillis()
            if (!config.enabled || now - prefs.getLong(lastKey, 0L) < config.intervalMin * MINUTE_MS - SLACK_MS) continue
            val items = try {
                NotificationRepository.uploadsFeed(account)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            prefs.edit().putLong(lastKey, now).apply()
            val seenKey = "push_seen:${account.id}"
            val stored = prefs.getString(seenKey, null)
            val seen = LinkedHashSet<String>(stored?.split(",")?.filter { it.isNotEmpty() }.orEmpty())
            val fresh = ArrayList<NotificationItem>()
            for (n in items) {
                val id = n.videoId ?: continue
                if (!seen.add(id)) continue
                if (stored != null && ChannelNotify.isOn(account, n.channelId, n.channel)) fresh.add(n)
            }
            val send = if (config.mode == NotifyPrefs.MODE_ONE) nextOne(prefs, account, items, fresh) else fresh
            send.forEach {
                try {
                    post(ctx, account, NotificationRepository.withChannel(account, it))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            prefs.edit().putString(seenKey, seen.toList().takeLast(MAX_SEEN).joinToString(",")).apply()
        }
    }

    private fun nextOne(prefs: SharedPreferences, account: Account, items: List<NotificationItem>, fresh: List<NotificationItem>): List<NotificationItem> {
        val key = "push_pending:${account.id}"
        val byId = items.mapNotNull { n -> n.videoId?.let { it to n } }.toMap()
        val queue = LinkedHashSet<String>(fresh.mapNotNull { it.videoId })
        prefs.getString(key, null)?.split(",")?.filterTo(queue) { it.isNotEmpty() }
        queue.retainAll { id -> byId[id]?.let { ChannelNotify.isOn(account, it.channelId, it.channel) } == true }
        val head = queue.firstOrNull()
        if (head != null) queue.remove(head)
        prefs.edit().putString(key, queue.joinToString(",")).apply()
        return listOfNotNull(head?.let { byId[it] })
    }

    private suspend fun post(ctx: Context, account: Account, n: NotificationItem) {
        val videoId = n.videoId ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL_ID, tr(TextKey.NewVideo), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val notifId = videoId.hashCode()
        val open = n.toVideo()?.let { MainActivity.openVideoIntent(ctx, it) }
            ?: Intent(Intent.ACTION_VIEW, Uri.parse(n.url ?: "https://www.youtube.com/watch?v=$videoId")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val tap = PendingIntent.getActivity(ctx, notifId, open, flags)
        val play = PendingIntent.getActivity(ctx, notifId * 3 + 1, Intent(open), flags)
        val mute = PendingIntent.getBroadcast(
            ctx, notifId * 3 + 2,
            NotificationActionReceiver.intent(ctx, NotificationActionReceiver.ACTION_MUTE, account.id, n, notifId), flags
        )
        val later = PendingIntent.getBroadcast(
            ctx, notifId * 3 + 3,
            NotificationActionReceiver.intent(ctx, NotificationActionReceiver.ACTION_LATER, account.id, n, notifId), flags
        )
        val channelName = n.channel ?: n.title
        val text = n.body.removePrefix("Video tải lên: ").removePrefix(tr(TextKey.UploadedVideos))
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(channelName)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(0, tr(TextKey.Play), play)
            .addAction(0, tr(TextKey.TurnOff), mute)
            .addAction(0, tr(TextKey.WatchLater), later)
        thumbnail(ctx, n.thumbnail ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg")?.let { picture ->
            builder.setLargeIcon(picture)
                .setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?).setSummaryText(text))
        }
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIF_TAG, notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private suspend fun thumbnail(ctx: Context, url: String): Bitmap? = try {
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).build()
        (ctx.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val CHANNEL_ID = "new_uploads"
        private const val WORK_NAME = "new_uploads_chain"
        private const val LEGACY_WORK = "new_uploads"
        private const val MINUTE_MS = 60_000L
        private const val SLACK_MS = 60_000L
        private const val MAX_SEEN = 400
        const val NOTIF_TAG = "new_upload"

        /** Gọi khi đổi tài khoản / chuyển khách / xoá acc: bỏ thông báo của acc cũ và lập lại lịch cho acc mới. */
        fun onAccountSwitched(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    clearPosted(app)
                    AccountStore.selected?.let { acc ->
                        AccountStore.libraryPrefs()?.edit()
                            ?.remove("push_seen:${acc.id}")
                            ?.remove("push_pending:${acc.id}")
                            ?.remove("push_last:${acc.id}")
                            ?.apply()
                    }
                    schedule(app, ExistingWorkPolicy.REPLACE)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }

        private fun clearPosted(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val manager = NotificationManagerCompat.from(context)
            nm.activeNotifications.filter { it.tag == NOTIF_TAG }.forEach { manager.cancel(NOTIF_TAG, it.id) }
        }

        fun schedule(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
            AccountStore.init(context)
            NanStorage.init(context)
            val work = WorkManager.getInstance(context.applicationContext)
            work.cancelUniqueWork(LEGACY_WORK)
            val interval = AccountStore.selected?.let { NotifyPrefs.read(it) }?.takeIf { it.enabled }?.intervalMin
            if (interval == null) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = OneTimeWorkRequestBuilder<NewUploadsWorker>()
                .setInitialDelay(interval.toLong(), TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
                )
                .build()
            work.enqueueUniqueWork(WORK_NAME, policy, request)
        }
    }
}
