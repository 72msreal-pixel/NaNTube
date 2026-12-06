package com.nan.nantube

import android.annotation.SuppressLint
import android.app.Application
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
