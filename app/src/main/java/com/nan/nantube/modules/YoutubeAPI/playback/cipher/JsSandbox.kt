package com.nan.nantube.data

import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

internal object JsSandbox {
    fun supported(): Boolean = Build.VERSION.SDK_INT >= 26 && Api26.supported()

    suspend fun evaluate(context: Context, script: (java.io.Writer) -> Unit): String =
        runInterruptible(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < 26) throw IOException("Android quá cũ để giải mã link")
            val file = File.createTempFile("sandbox-", ".js", context.cacheDir)
            try {
                file.bufferedWriter().use(script)
                Api26.evaluate(context, file)
            } finally {
                file.delete()
            }
        }

    @RequiresApi(26)
    private object Api26 {
        private const val MAX_HEAP_BYTES = 512L * 1024 * 1024

        fun supported(): Boolean = JavaScriptSandbox.isSupported()

        fun evaluate(context: Context, file: File): String {
            val connect = JavaScriptSandbox.createConnectedInstanceAsync(context)
            try {
                connect.get(8, TimeUnit.SECONDS).use { sandbox ->
                    if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_FROM_FD)) {
                        throw IOException("WebView quá cũ để giải mã link, hãy cập nhật Android System WebView")
                    }
                    val params = IsolateStartupParameters()
                    if (sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)) {
                        params.maxHeapSizeBytes = MAX_HEAP_BYTES
                    }
                    sandbox.createIsolate(params).use { isolate ->
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                            return isolate.evaluateJavaScriptAsync(fd).get(25, TimeUnit.SECONDS)
                        }
                    }
                }
            } finally {
                if (!connect.isDone) connect.cancel(true)
            }
        }
    }
}
