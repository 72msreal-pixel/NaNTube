package com.nan.nantube

import com.nan.nantube.data.DebugLog
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.widget.Toast

/**
 * Chẩn đoán vì sao lần chạy trước của app bị đóng (Android 11 trở lên).
 * Hệ điều hành ghi lại lý do: hết RAM, crash, ANR, bị đóng băng, bị app khác/hệ thống kill...
 * Mỗi lý do chỉ báo một lần, bằng Toast, và lưu lại trong SharedPreferences "nantube_exit".
 */
object ExitDiagnostics {
    private const val PREFS = "nantube_exit"

    fun report(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                .firstOrNull { it.processName == context.packageName } ?: return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getLong("last_ts", 0L) >= info.timestamp) return
            val reason = name(info.reason)
            val text = "Lần trước app bị đóng: $reason" +
                (info.description?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") +
                " · RAM ${info.pss / 1024}MB"
            prefs.edit().putLong("last_ts", info.timestamp).putString("last", text).apply()
            DebugLog.log("Thoát", "$text · tín hiệu=${info.status} · mức ưu tiên lúc chết=${importance(info.importance)}", at = info.timestamp)
            // Thoát bình thường do người dùng thì không cần báo.
            if (info.reason == ApplicationExitInfo.REASON_USER_REQUESTED || info.reason == ApplicationExitInfo.REASON_EXIT_SELF) return
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        } catch (_: Throwable) {
        }
    }

    private fun importance(level: Int) = mapOf(100 to "FOREGROUND", 125 to "FOREGROUND_SERVICE", 200 to "VISIBLE", 230 to "PERCEPTIBLE", 300 to "SERVICE", 400 to "CACHED")[level] ?: "KHÁC ($level)"

    private fun name(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "HẾT RAM (LOW_MEMORY)"
        ApplicationExitInfo.REASON_CRASH -> "CRASH (lỗi Java)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR (treo)"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "DÙNG QUÁ NHIỀU TÀI NGUYÊN"
        ApplicationExitInfo.REASON_SIGNALED -> "BỊ KILL BẰNG SIGNAL"
        ApplicationExitInfo.REASON_OTHER -> "HỆ THỐNG/HÃNG MÁY KILL (OTHER)"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "ĐỔI QUYỀN"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "PHỤ THUỘC BỊ CHẾT"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "KHỞI TẠO LỖI"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "NGƯỜI DÙNG ĐÓNG"
        ApplicationExitInfo.REASON_USER_STOPPED -> "NGƯỜI DÙNG DỪNG"
        ApplicationExitInfo.REASON_EXIT_SELF -> "TỰ THOÁT"
        ApplicationExitInfo.REASON_FREEZER -> "BỊ ĐÓNG BĂNG (FREEZER)"
        else -> "KHÁC ($reason)"
    }
}
