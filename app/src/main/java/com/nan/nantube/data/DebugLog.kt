package com.nan.nantube.data

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object DebugLog {
    private const val PATH = "Logs/Debug.txt"
    private const val MAX_BYTES = 512 * 1024
    private const val MAX_TRACE_LINES = 14
    private val io = Executors.newSingleThreadExecutor()
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun log(tag: String, message: String, error: Throwable? = null, at: Long = System.currentTimeMillis()) {
        io.execute {
            runCatching {
                val file = NanStorage.file(PATH) ?: return@execute
                file.parentFile?.mkdirs()
                if (file.length() > MAX_BYTES) file.writeText(file.readText().takeLast(MAX_BYTES / 2).substringAfter('\n'))
                val trace = error?.let { Log.getStackTraceString(it).trim().lines().take(MAX_TRACE_LINES) }.orEmpty()
                file.appendText((listOf("${format.format(Date(at))} [$tag] $message") + trace).joinToString("\n", postfix = "\n"))
            }
        }
    }
}
