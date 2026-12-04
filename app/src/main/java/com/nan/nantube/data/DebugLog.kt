package com.nan.nantube.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DebugLog {
    private const val POLL_FILE = "poll-debug.log"
    private const val MAX_FILE_BYTES = 3_000_000L
    private const val MAX_BODY_CHARS = 12_000

    @Synchronized
    private fun write(name: String, title: String, body: String) {
        val file = NanStorage.logFile(name) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            if (file.length() > MAX_FILE_BYTES) file.delete()
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            file.appendText("[$time] $title\n${body.take(MAX_BODY_CHARS)}\n\n")
        }
    }

    fun poll(title: String, body: Any? = "") = write(POLL_FILE, title, body.toString())
}
