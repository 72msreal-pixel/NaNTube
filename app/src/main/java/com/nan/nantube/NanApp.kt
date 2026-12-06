package com.nan.nantube

import android.annotation.SuppressLint
import android.app.Application
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.content.ComponentCallbacks2
import android.os.Handler
import android.os.Looper
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.nan.nantube.data.PlayerJs
import com.nan.nantube.data.PoToken
import com.nan.nantube.ui.MusicPlayer
import com.nan.nantube.ui.ShortsBackground

/**
 * Application: tối ưu RAM để nhạc nền / chơi game không bị hệ thống kill app.
 *  - Coil: cache ảnh trong RAM chỉ ~8% heap (mặc định 25%), cho phép RGB_565 khi ảnh không có alpha, cache đĩa 96MB.
 *  - Khi UI bị ẩn lâu: đóng WebView BotGuard (tốn nhiều RAM + 1 tiến trình renderer) và bỏ cache player JS.
 *    Cả hai tự dựng lại khi cần, nên nhạc / video vẫn phát bình thường.
 *  - Khi hệ thống báo thiếu RAM: dọn ngay.
 */
class NanApp : Application(), ImageLoaderFactory {
    private val main = Handler(Looper.getMainLooper())
    private val idleRelease = object : Runnable {
        override fun run() {
            if (ShortsBackground.appVisible) return
            releaseIfHidden(minIdleMs = idleMs())
            // Lặp lại trong lúc app còn ẩn: nhạc nền có thể dựng lại WebView khi cần, phải dọn lần nữa.
            main.postDelayed(this, idleMs())
        }
    }

    /** Đang nghe nhạc nền thì dọn nhanh hơn (30s) vì bài kế tiếp đã được chuẩn bị trước; bình thường 2 phút. */
    private fun idleMs() = if (MusicPlayer.playing) 30_000L else IDLE_MS

    override fun onCreate() {
        super.onCreate()
        reportLastExit()
    }

    /**
     * Chẩn đoán: cho biết lần trước app chết vì lý do gì (Android 17 giới hạn RAM theo app -> "MemoryLimiter",
     * hệ thống thiếu RAM -> LOW_MEMORY, Game Booster/hãng kill -> OTHER/SIGNALED...). Hiện Toast 1 lần + ghi file
     * files/exit_reasons.log và /NaNTube/exit_reasons.log. Xem thêm bằng: adb shell dumpsys activity exit-info com.nan.nantube
     */
    private fun reportLastExit() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val prefs = getSharedPreferences("nantube_exit", Context.MODE_PRIVATE)
            val seen = prefs.getLong("seen", 0L)
            val fresh = am.getHistoricalProcessExitReasons(packageName, 0, 5)
                .filter { it.timestamp > seen }
                .sortedBy { it.timestamp }
            if (fresh.isEmpty()) return
            prefs.edit().putLong("seen", fresh.last().timestamp).apply()
            val normal = setOf(ApplicationExitInfo.REASON_EXIT_SELF, ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED)
            val file = filesDir.resolve("exit_reasons.log")
            fresh.forEach {
                file.appendText("${java.util.Date(it.timestamp)} | ${reasonName(it.reason)} | imp=${it.importance} | rss=${it.rss / 1024}MB | ${it.description.orEmpty()}\n")
            }
            if (file.length() > 64 * 1024) file.writeText(file.readLines().takeLast(100).joinToString("\n", postfix = "\n"))
            // Bản sao ở bộ nhớ máy để mở được bằng trình quản lý file: /NaNTube/exit_reasons.log
            runCatching {
                if (com.nan.nantube.data.NanStorage.hasAccess(this)) {
                    val dir = com.nan.nantube.data.NanStorage.root.also { it.mkdirs() }
                    dir.resolve("exit_reasons.log").writeText(file.readText())
                }
            }
            val bad = fresh.lastOrNull { it.reason !in normal } ?: return
            main.postDelayed({
                android.widget.Toast.makeText(
                    this,
                    "App từng bị hệ thống tắt: ${reasonName(bad.reason)} ${bad.description.orEmpty()} (RAM ${bad.rss / 1024}MB)",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }, 2_000)
        }
    }

    private fun reasonName(r: Int) = when (r) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        else -> "REASON_$r"
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.08).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(96L * 1024 * 1024)
                .build()
        }
        .allowRgb565(true)
        .respectCacheHeaders(false)
        .build()

    @Suppress("DEPRECATION")
    @SuppressLint("InlinedApi")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL && level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) -> {
                // Thiếu RAM thật sự: dọn hết ngay, không chờ.
                main.removeCallbacks(idleRelease)
                clearImages(all = true)
                releaseIfHidden(minIdleMs = 0L)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                clearImages(all = true)
                scheduleIdleRelease()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                // App vừa chuyển nền (vd. mở game): bỏ bitmap đang cache, hẹn dọn WebView/JS nếu không quay lại.
                clearImages(all = false)
                scheduleIdleRelease()
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        main.removeCallbacks(idleRelease)
        clearImages(all = true)
        releaseIfHidden(minIdleMs = 0L)
    }

    private fun scheduleIdleRelease() {
        main.removeCallbacks(idleRelease)
        main.postDelayed(idleRelease, idleMs())
    }

    private fun clearImages(all: Boolean) {
        val cache = Coil.imageLoader(this).memoryCache ?: return
        if (all) cache.clear() else cache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
    }

    private fun releaseIfHidden(minIdleMs: Long) {
        if (ShortsBackground.appVisible) return
        PoToken.releaseIfIdle(minIdleMs)
        PlayerJs.trim()
    }

    private companion object {
        const val IDLE_MS = 2 * 60 * 1000L
    }
}
