package com.nan.nantube.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

object NanStorage {
    const val FOLDER = "NaNTube"
    private const val GUEST = "guest"
    private const val ACCOUNTS = "accounts"
    private const val MIRROR = "nantube-data"
    private const val CONFIG = "config.json"
    private val legacySettingsKeys = setOf("app", "download", "quality", "shorts", "watch")
    private val legacyDataKeys = setOf("saved_comments", "downloads", "downloads_hidden", "playlist")
    private val trackedFiles = setOf(CONFIG, "playlist.json", "saved_comments.json")
    private val featureName = Regex("[a-z][a-z0-9_]*")

    private var appContext: Context? = null
    private val listeners = ArrayList<() -> Unit>()
    private val stamps = HashMap<String, Long>()

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        prepare()
    }

    fun onAccessChanged() {
        val callbacks = synchronized(this) {
            if (!hasAccess()) return
            prepare()
            listeners.toList()
        }
        callbacks.forEach { runCatching { it() } }
    }

    fun refresh() {
        val callbacks = synchronized(this) {
            if (!hasAccess()) return
            val current = fileStamps()
            if (current == stamps) return
            stamps.clear()
            stamps.putAll(current)
            listeners.toList()
        }
        callbacks.forEach { runCatching { it() } }
    }

    @Synchronized
    fun addReloadListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun hasAccess(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        return if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    fun accessSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < 30) return null
        return Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val root: File get() = File(Environment.getExternalStorageDirectory(), FOLDER)

    private fun mirrorRoot() = appContext?.let { File(it.filesDir, MIRROR) }

    fun logFile(name: String): File? = (if (hasAccess()) root else appContext?.filesDir)
        ?.let { File(it, "logs/$name") }

    private fun ownerDir(account: Account?): String {
        val id = account?.id?.map { if (it.isLetterOrDigit() || it in "@._-") it else '_' }?.joinToString("")
        return "$ACCOUNTS/${id?.takeUnless { it.isBlank() || it == "." || it == ".." } ?: GUEST}"
    }

    private fun parse(text: String): Any = if (text.trimStart().startsWith('[')) JSONArray(text) else JSONObject(text)

    private fun readAt(path: String): Any? {
        val external = if (hasAccess()) File(root, path).takeIf { it.isFile } else null
        val mirror = mirrorRoot()?.let { File(it, path) }?.takeIf { it.isFile }
        val source = if (mirror != null && (external == null || mirror.lastModified() > external.lastModified())) mirror else external
        return source?.let { parse(it.readText()) }
    }

    private fun writeAt(path: String, value: Any): Boolean {
        val text = when (value) {
            is JSONObject -> value.toString(2)
            is JSONArray -> value.toString(2)
            else -> error("Dữ liệu phải là JSON")
        }
        var written = false
        mirrorRoot()?.let { base -> written = runCatching { atomicWrite(File(base, path), text) }.isSuccess }
        if (hasAccess()) {
            val target = File(root, path)
            val externalWritten = runCatching { atomicWrite(target, text) }.isSuccess
            if (externalWritten && target.name in trackedFiles) stamps[path] = target.lastModified()
            written = written || externalWritten
        }
        return written
    }

    private fun location(feature: String, account: Account?): Pair<String, String?> {
        val key = feature.removeSuffix("_settings")
        require(featureName.matches(feature) && key != "config")
        val dir = ownerDir(account)
        return if (feature.endsWith("_settings")) "$dir/$CONFIG" to key else "$dir/$feature.json" to null
    }

    private fun config(path: String): JSONObject = readAt(path)?.let { it as JSONObject } ?: JSONObject()

    @Synchronized
    fun readJson(feature: String, account: Account?, strict: Boolean = false): Any? {
        val (path, key) = location(feature, account)
        val read = { if (key == null) readAt(path) else config(path).opt(key) }
        return if (strict) read() else runCatching(read).getOrNull()
    }

    @Synchronized
    fun writeJson(feature: String, account: Account?, json: Any): Boolean {
        val (path, key) = location(feature, account)
        return runCatching { writeAt(path, if (key == null) json else config(path).put(key, json)) }.getOrDefault(false)
    }

    @Synchronized
    fun updateJson(feature: String, account: Account?, transform: (Any?) -> Any) {
        val (path, key) = location(feature, account)
        val settings = key?.let { config(path) }
        val value = transform(if (key == null) readAt(path) else settings?.opt(key))
        if (!writeAt(path, if (key == null) value else settings!!.put(key, value))) throw IOException("Không lưu được dữ liệu NaNTube")
    }

    @Synchronized
    fun delete(feature: String, account: Account?) {
        val (path, key) = location(feature, account)
        if (key == null) deleteAt(path)
        else runCatching { writeAt(path, config(path).apply { remove(key) }) }
    }

    @Synchronized
    fun removeAccountBackup() = deleteAt("shared/accounts.json")

    private fun deleteAt(path: String) {
        mirrorRoot()?.let { File(it, path).delete() }
        if (hasAccess()) File(root, path).delete()
    }

    private fun atomicWrite(target: File, text: String) {
        val dir = requireNotNull(target.parentFile)
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Không tạo được thư mục ${dir.path}")
        val temp = File.createTempFile(target.name, ".tmp", dir)
        try {
            temp.writeText(text)
            if (!temp.renameTo(target)) throw IOException("Không ghi được ${target.path}")
        } finally {
            temp.delete()
        }
    }

    private fun fileStamps() = File(root, ACCOUNTS).listFiles { it.isDirectory }.orEmpty()
        .flatMap { dir -> trackedFiles.mapNotNull { name ->
            File(dir, name).takeIf { it.isFile }?.let { "$ACCOUNTS/${dir.name}/$name" to it.lastModified() }
        } }.toMap()

    private fun prepare() {
        mirrorRoot()?.let(::migrate)
        if (hasAccess()) {
            migrate(root)
            syncMirrorToExternal()
            stamps.clear()
            stamps.putAll(fileStamps())
        }
    }

    private fun migrate(base: File) {
        val guest = File(base, GUEST)
        val guestDir = File(base, "$ACCOUNTS/$GUEST")
        guest.listFiles { it.isFile && it.extension == "json" }.orEmpty().forEach { old ->
            runCatching {
                val target = File(guestDir, old.name)
                if (!target.exists()) {
                    atomicWrite(target, old.readText())
                    target.setLastModified(old.lastModified())
                }
                old.delete()
            }
        }
        guest.delete()
        File(base, ACCOUNTS).listFiles { it.isDirectory }.orEmpty().forEach { dir ->
            runCatching { migrateConfig(dir) }
        }
    }

    private fun migrateConfig(dir: File) {
        File(dir, "debug_replies.json").delete()
        val file = File(dir, CONFIG)
        val json = if (file.isFile) JSONObject(file.readText()) else JSONObject()
        val before = json.toString()
        val stamp = file.lastModified()
        val legacySettings = dir.listFiles { it.isFile && it.extension == "json" && it.nameWithoutExtension.removeSuffix("_settings") in legacySettingsKeys }
            .orEmpty().filter { old ->
                val key = old.nameWithoutExtension.removeSuffix("_settings")
                json.has(key) || runCatching { json.put(key, parse(old.readText())) }.isSuccess
            }
        json.remove("debug_replies")
        for (key in legacyDataKeys) {
            val target = File(dir, "$key.json")
            val value = json.opt(key)
            if (value !is JSONObject && value !is JSONArray) continue
            if (!target.exists()) {
                atomicWrite(target, if (value is JSONObject) value.toString(2) else (value as JSONArray).toString(2))
                if (stamp > 0L) target.setLastModified(stamp)
            }
            json.remove(key)
        }
        if (before != json.toString() || (legacySettings.isNotEmpty() && !file.exists())) {
            atomicWrite(file, json.toString(2))
            if (stamp > 0L && legacySettings.isEmpty()) file.setLastModified(stamp)
        }
        legacySettings.forEach { it.delete() }
    }

    private fun syncMirrorToExternal() {
        val base = mirrorRoot() ?: return
        File(base, ACCOUNTS).walkTopDown().filter { it.isFile && it.extension == "json" }.forEach { src ->
            runCatching {
                val dst = File(root, src.relativeTo(base).path)
                if (!dst.exists() || src.lastModified() > dst.lastModified()) atomicWrite(dst, src.readText())
            }
        }
    }
}
