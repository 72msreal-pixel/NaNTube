package com.nan.nantube.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.nan.nantube.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Kiểm tra bản mới trên GitHub Releases, tải APK và mở trình cài đặt của hệ thống. */
object AppUpdater {
    private const val LATEST = "https://api.github.com/repos/72msreal-pixel/NaNTube/releases/latest"

    class Release(val version: String, val url: String, val size: Long, val notes: String)

    enum class Stage { Idle, Available, Downloading, Ready, Failed }

    var release by mutableStateOf<Release?>(null)
        private set
    var stage by mutableStateOf(Stage.Idle)
        private set
    var progress by mutableFloatStateOf(0f)
        private set

    private val http by lazy { OkHttpClient() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var checked = false

    /** Chỉ kiểm tra một lần mỗi lần mở app; lỗi mạng thì im lặng bỏ qua. */
    fun check() {
        if (checked) return
        checked = true
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { fetchLatest() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                checked = false
                null
            } ?: return@launch
            if (isNewer(found.version, BuildConfig.VERSION_NAME)) {
                release = found
                stage = Stage.Available
            }
        }
    }

    private fun fetchLatest(): Release? {
        val request = Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string() ?: return null)
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (!asset.optString("name").endsWith(".apk")) continue
                return Release(
                    version = json.getString("tag_name").removePrefix("v"),
                    url = asset.getString("browser_download_url"),
                    size = asset.optLong("size"),
                    notes = if (json.isNull("body")) "" else json.optString("body").trim()
                )
            }
            return null
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val a = remote.split(".").map { it.toIntOrNull() ?: return false }
        val b = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }

    private fun apkFile(context: Context, version: String) = File(context.cacheDir, "updates/NaNTube-$version.apk")

    /** Xóa APK của bản đã cài (hoặc cũ hơn). Bản mới hơn đã tải nhưng chưa cài thì giữ lại. */
    fun cleanup(context: Context) {
        val dir = File(context.cacheDir, "updates")
        scope.launch(Dispatchers.IO) {
            dir.listFiles()?.forEach { file ->
                val version = file.name.removePrefix("NaNTube-").substringBefore(".apk")
                if (!isNewer(version, BuildConfig.VERSION_NAME)) file.delete()
            }
        }
    }

    fun download(context: Context) {
        val target = release ?: return
        if (job?.isActive == true) return
        val app = context.applicationContext
        stage = Stage.Downloading
        progress = 0f
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val file = apkFile(app, target.version)
                    if (file.length() == target.size && isValid(app, file)) return@withContext
                    // Xóa các bản tải cũ trước khi tải bản mới
                    file.parentFile?.deleteRecursively()
                    file.parentFile?.mkdirs()
                    val part = File(file.path + ".part")
                    http.newCall(Request.Builder().url(target.url).build()).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                        val body = response.body ?: throw IOException("empty body")
                        body.byteStream().use { input ->
                            part.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var done = 0L
                                var shown = 0
                                while (true) {
                                    ensureActive()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    output.write(buffer, 0, n)
                                    done += n
                                    val percent = if (target.size > 0) (done * 100 / target.size).toInt() else 0
                                    if (percent != shown) {
                                        shown = percent
                                        progress = (percent / 100f).coerceAtMost(1f)
                                    }
                                }
                            }
                        }
                    }
                    if (part.length() != target.size || !part.renameTo(file) || !isValid(app, file)) {
                        throw IOException("bad apk")
                    }
                }
                progress = 1f
                stage = Stage.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                stage = Stage.Failed
            }
        }
    }

    private fun isValid(context: Context, file: File) =
        context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName == context.packageName

    fun canInstall(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Mở màn hình cài đặt của hệ thống; Android tự đối chiếu chữ ký với bản đang cài. */
    fun install(context: Context) {
        val version = release?.version ?: return
        val file = apkFile(context, version)
        if (!file.exists()) {
            stage = Stage.Available
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            stage = Stage.Failed
        }
    }

    fun dismiss() {
        job?.cancel()
        stage = Stage.Idle
    }
}
