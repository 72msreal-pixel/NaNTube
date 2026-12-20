package com.nan.nantube

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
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
import androidx.work.workDataOf
import coil.imageLoader
import coil.request.ImageRequest
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.InnerTube
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.NotifyPrefs
import com.nan.nantube.data.VideoItem
import com.nan.nantube.data.findKey
import com.nan.nantube.data.isWatchingText
import com.nan.nantube.data.ytText
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LiveReminder(val id: String, val title: String, val channel: String, val start: Long, val account: String)

object LiveReminders {
    private const val PREFS = "nantube_live_reminders"
    private const val KEY = "all"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context): JSONObject = try {
        JSONObject(prefs(context).getString(KEY, "{}") ?: "{}")
    } catch (_: Exception) {
        JSONObject()
    }

    private fun save(context: Context, all: JSONObject) {
        prefs(context).edit().putString(KEY, all.toString()).apply()
    }

    fun isOn(context: Context, videoId: String): Boolean {
        val owner = load(context).optJSONObject(videoId)?.optString("account").orEmpty()
        return load(context).has(videoId) && (owner.isBlank() || owner == AccountStore.selected?.id)
    }

    fun all(context: Context, accountId: String?): List<LiveReminder> {
        val all = load(context)
        return all.keys().asSequence().mapNotNull { id ->
            all.optJSONObject(id)?.let { LiveReminder(id, it.optString("title"), it.optString("channel"), it.optLong("start"), it.optString("account")) }
        }.filter { it.account.isBlank() || it.account == accountId }.sortedBy { if (it.start > 0) it.start else Long.MAX_VALUE }.toList()
    }

    internal fun get(context: Context, videoId: String): JSONObject? = load(context).optJSONObject(videoId)

    fun add(context: Context, video: VideoItem, startMs: Long?) {
        val all = load(context)
        all.put(
            video.id,
            JSONObject().put("title", video.title).put("channel", video.channel.orEmpty())
                .put("start", startMs ?: 0L).put("created", System.currentTimeMillis())
                .put("account", AccountStore.selected?.id.orEmpty())
        )
        save(context, all)
        LiveReminderWorker.enqueue(context, video.id, 0L)
    }

    fun remove(context: Context, videoId: String) {
        val all = load(context)
        if (all.has(videoId)) {
            all.remove(videoId)
            save(context, all)
        }
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(LiveReminderWorker.workName(videoId))
    }

    internal fun updateStart(context: Context, videoId: String, startMs: Long) {
        val all = load(context)
        all.optJSONObject(videoId)?.put("start", startMs)
        save(context, all)
    }
}

class LiveReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        AccountStore.init(ctx)
        NanStorage.init(ctx)
        val id = inputData.getString("id") ?: return Result.success()
        val reminder = LiveReminders.get(ctx, id) ?: return Result.success()
        val now = System.currentTimeMillis()
        var start = reminder.optLong("start")
        val created = reminder.optLong("created")
        if (if (start > 0) now > start + 6 * HOUR else now > created + 24 * HOUR) {
            LiveReminders.remove(ctx, id)
            return Result.success()
        }
        val ownerId = reminder.optString("account")
        val owner = AccountStore.accounts.firstOrNull { it.id == ownerId }
        if (ownerId.isNotBlank() && owner == null) {
            LiveReminders.remove(ctx, id)
            return Result.success()
        }
        // Nhắc live của acc khác (không phải acc đang dùng) thì chưa báo, chờ khi đổi lại.
        if ((owner != null && owner.id != AccountStore.selected?.id) || !NotifyPrefs.read(owner).enabled) {
            enqueue(ctx, id, 15 * MINUTE)
            return Result.success()
        }
        var live: Boolean? = null
        try {
            val root = InnerTube.call("next", JSONObject().put("videoId", id), null)
            val counter = findKey(root, "videoViewCountRenderer")
            live = counter?.optBoolean("isLive") == true || isWatchingText(ytText(counter?.opt("viewCount")))
            if (start <= 0L) {
                findKey(root, "upcomingEventData")?.optString("startTime")?.toLongOrNull()?.takeIf { it > 0 }?.let {
                    start = it * 1000
                    LiveReminders.updateStart(ctx, id, start)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        if (live == true) {
            post(ctx, id, reminder.optString("title"), reminder.optString("channel"))
            LiveReminders.remove(ctx, id)
            return Result.success()
        }
        val remaining = start - now
        val delay = when {
            start <= 0L -> 5 * MINUTE
            remaining > 20 * MINUTE -> minOf(15 * MINUTE, remaining - 10 * MINUTE)
            remaining > 0 -> maxOf(30_000L, remaining)
            else -> MINUTE
        }
        enqueue(ctx, id, delay)
        return Result.success()
    }

    private suspend fun post(ctx: Context, videoId: String, title: String, channel: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL_ID, tr(TextKey.ReminderOfTheLiveBroadcast), NotificationManager.IMPORTANCE_HIGH))
        }
        val video = VideoItem(id = videoId, title = title, channel = channel.ifBlank { null }, duration = null, views = null, isShort = false, live = true)
        val notifId = ("live:" + videoId).hashCode()
        val tap = PendingIntent.getActivity(
            ctx, notifId, MainActivity.openVideoIntent(ctx, video), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (channel.isBlank()) tr(TextKey.StreamingLive) else tr(TextKey.Text0IsLive, channel))
            .setContentText(title)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        picture(ctx, "https://i.ytimg.com/vi/$videoId/mqdefault.jpg")?.let {
            builder.setLargeIcon(it)
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(it).bigLargeIcon(null as Bitmap?))
        }
        try {
            NotificationManagerCompat.from(ctx).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private suspend fun picture(ctx: Context, url: String): Bitmap? = try {
        (ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).allowHardware(false).build()).drawable as? BitmapDrawable)?.bitmap
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val CHANNEL_ID = "live_reminders"
        private const val MINUTE = 60_000L
        private const val HOUR = 3_600_000L

        fun workName(videoId: String) = "live_reminder_$videoId"

        fun enqueue(context: Context, videoId: String, delayMs: Long) {
            val request = OneTimeWorkRequestBuilder<LiveReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("id" to videoId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(workName(videoId), ExistingWorkPolicy.REPLACE, request)
        }
    }
}
