package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object VideoDownloads {
    private const val CHUNK_BYTES = 10L * 1024 * 1024
    private const val MAX_HEIGHT = 1080
    private const val MAX_ATTEMPTS = 4
    private const val AUDIO_LEAD_MS = 6_000L
    private const val METADATA_PREFS = "download_metadata"
    private val savedName = Regex("^(.+)-([A-Za-z0-9_-]{11})(?: [(][0-9]+[)])?[.](mp4|m4a|mp3)$")
    private val revision = MutableStateFlow(0)

    fun changes(context: Context): Flow<Unit> {
        val writes = revision.map { Unit }
        if (Build.VERSION.SDK_INT < 29) return writes
        val media = callbackFlow<Unit> {
            val resolver = context.contentResolver
            val observer = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) { trySend(Unit) }
            }
            resolver.registerContentObserver(MediaStore.Downloads.EXTERNAL_CONTENT_URI, true, observer)
            trySend(Unit)
            awaitClose { resolver.unregisterContentObserver(observer) }
        }
        return merge(writes, media).conflate()
    }

    suspend fun page(context: Context, account: Account? = null): VideoPage = withContext(Dispatchers.IO) {
        NanStorage.init(context)
        val names = if (Build.VERSION.SDK_INT >= 29) {
            val columns = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
            val where = "${MediaStore.Downloads.OWNER_PACKAGE_NAME} = ? AND " +
                "${MediaStore.Downloads.MIME_TYPE} IN (?, ?, ?) AND ${MediaStore.Downloads.IS_PENDING} = 0 AND " +
                "${MediaStore.Downloads.SIZE} > 0"
            val args = arrayOf(context.packageName, "video/mp4", "audio/mp4", "audio/mpeg")
            val order = "${MediaStore.Downloads.DATE_ADDED} DESC, ${MediaStore.Downloads._ID} DESC"
            val cursor = context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns, where, args, order)
                ?: error(tr(TextKey.UnableToReadDownloadsFolder))
            cursor.use { buildList { while (it.moveToNext()) add(it.getString(0).orEmpty()) } }
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()
                ?.filter { it.isFile && it.length() > 0 }
                ?.sortedByDescending { it.lastModified() }
                ?.map { it.name }.orEmpty()
        }
        val records = readRecords(account)
        val prefs = context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE)
        fun itemOf(name: String): VideoItem? {
            val match = savedName.matchEntire(name) ?: return null
            val (fileTitle, id, ext) = match.destructured
            val audio = ext != "mp4"
            val metadata = prefs.getString(if (audio) "a$id" else id, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: if (audio) null else records.optJSONObject(id)
            fun field(key: String): String? = (metadata?.opt(key) as? String)?.takeIf { it.isNotBlank() }
            return VideoItem(id, field("title") ?: fileTitle, field("channel"), field("duration"), null,
                metadata?.optBoolean("short") == true && !audio, music = audio)
        }
        val listed = names.mapNotNull { itemOf(it) }
        val seen = listed.map { it.id }.toHashSet()
        val restored = restoredNames(records).mapNotNull { name ->
            val item = itemOf(name) ?: return@mapNotNull null
            if (seen.add(item.id)) item else null
        }
        val hidden = readHidden(account)
        val items = (listed + restored).distinctBy { it.id to it.music }.filterNot { hiddenKey(it.id, it.music) in hidden }
        VideoPage(items, null, total = tr(TextKey.Text0Item, items.size))
    }

    suspend fun hide(context: Context, account: Account?, video: VideoItem) = withContext(Dispatchers.IO) {
        NanStorage.init(context)
        writeHidden(account, readHidden(account) + hiddenKey(video.id, video.music))
        revision.update { it + 1 }
    }

    suspend fun delete(context: Context, account: Account?, video: VideoItem) = withContext(Dispatchers.IO) {
        NanStorage.init(context)
        val id = video.id
        val exts = if (video.music) setOf("m4a", "mp3") else setOf("mp4")
        fun wanted(name: String): Boolean {
            val m = savedName.matchEntire(name) ?: return false
            return m.groupValues[2] == id && m.groupValues[3] in exts
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val where = "${MediaStore.Downloads.OWNER_PACKAGE_NAME} = ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
            val uris = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
                where, arrayOf(context.packageName, "%-$id%"), null
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (wanted(c.getString(1).orEmpty())) {
                            add(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)))
                        }
                    }
                }
            }.orEmpty()
            uris.forEach { resolver.delete(it, null, null) }
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()
                ?.filter { it.isFile && wanted(it.name) }
                ?.forEach { it.delete() }
        }
        val prefs = context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE)
        if (video.music) {
            prefs.edit().remove("a$id").apply()
        } else {
            prefs.edit().remove(id).apply()
            val records = readRecords(account)
            val entry = records.optJSONObject(id)
            if (entry != null) {
                val name = entry.optString("file").takeIf { it.isNotBlank() }
                if (name != null && NanStorage.hasAccess()) {
                    runCatching { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name).delete() }
                }
                records.remove(id)
                NanStorage.writeJson(RECORDS, account, records)
            }
        }
        unhide(account, hiddenKey(id, video.music))
        revision.update { it + 1 }
    }

    suspend fun usedBytes(context: Context): Long = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 29) {
            val columns = arrayOf(MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE)
            val where = "${MediaStore.Downloads.OWNER_PACKAGE_NAME} = ? AND " +
                "${MediaStore.Downloads.MIME_TYPE} IN (?, ?, ?) AND ${MediaStore.Downloads.IS_PENDING} = 0"
            val args = arrayOf(context.packageName, "video/mp4", "audio/mp4", "audio/mpeg")
            context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns, where, args, null)?.use { c ->
                var sum = 0L
                while (c.moveToNext()) {
                    if (savedName.matches(c.getString(0).orEmpty())) sum += c.getLong(1)
                }
                sum
            } ?: 0L
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()
                ?.filter { it.isFile && savedName.matches(it.name) }
                ?.sumOf { it.length() } ?: 0L
        }
    }

    suspend fun deleteAll(context: Context, account: Account?): Int = withContext(Dispatchers.IO) {
        NanStorage.init(context)
        var count = 0
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val where = "${MediaStore.Downloads.OWNER_PACKAGE_NAME} = ? AND ${MediaStore.Downloads.MIME_TYPE} IN (?, ?, ?)"
            val args = arrayOf(context.packageName, "video/mp4", "audio/mp4", "audio/mpeg")
            val uris = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
                where, args, null
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (savedName.matches(c.getString(1).orEmpty())) {
                            add(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)))
                        }
                    }
                }
            }.orEmpty()
            uris.forEach { count += runCatching { resolver.delete(it, null, null) }.getOrDefault(0) }
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()
                ?.filter { it.isFile && savedName.matches(it.name) }
                ?.forEach { if (it.delete()) count++ }
        }
        val records = readRecords(account)
        if (NanStorage.hasAccess()) {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            records.keys().forEach { id ->
                val name = records.optJSONObject(id)?.optString("file")?.takeIf { it.isNotBlank() } ?: return@forEach
                if (runCatching { File(downloads, name).delete() }.getOrDefault(false)) count++
            }
        }
        NanStorage.writeJson(RECORDS, account, JSONObject())
        NanStorage.delete(HIDDEN, account)
        context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        revision.update { it + 1 }
        count
    }

    suspend fun audioUri(context: Context, id: String): android.net.Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 29) {
            val where = "${MediaStore.Downloads.OWNER_PACKAGE_NAME} = ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ? AND " +
                "${MediaStore.Downloads.MIME_TYPE} IN (?, ?) AND ${MediaStore.Downloads.IS_PENDING} = 0 AND ${MediaStore.Downloads.SIZE} > 0"
            val args = arrayOf(context.packageName, "%-$id%", "audio/mp4", "audio/mpeg")
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID), where, args,
                "${MediaStore.Downloads.DATE_ADDED} DESC"
            )?.use { c ->
                if (c.moveToFirst()) android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) else null
            }
        } else {
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()
                ?.firstOrNull { it.isFile && it.length() > 0 && it.name.contains("-$id") && (it.extension == "m4a" || it.extension == "mp3") }
                ?.let { android.net.Uri.fromFile(it) }
        }
    }

    private const val RECORDS = "downloads"
    private const val HIDDEN = "downloads_hidden"

    private fun hiddenKey(id: String, music: Boolean) = if (music) "a$id" else id

    private fun readHidden(account: Account?): Set<String> =
        (NanStorage.readJson(HIDDEN, account) as? JSONArray)?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() }.orEmpty()

    private fun writeHidden(account: Account?, keys: Set<String>) = NanStorage.writeJson(HIDDEN, account, JSONArray(keys))

    private fun unhide(account: Account?, key: String) {
        val hidden = readHidden(account)
        if (key in hidden) writeHidden(account, hidden - key)
    }

    private fun readRecords(account: Account?): JSONObject =
        (NanStorage.readJson(RECORDS, account) as? JSONObject) ?: JSONObject()

    private fun recordDownload(account: Account?, video: VideoItem, fileName: String) {
        val records = readRecords(account)
        records.put(
            video.id,
            JSONObject().put("title", video.title).put("channel", video.channel).put("duration", video.duration)
                .put("short", video.isShort).put("file", fileName).put("at", System.currentTimeMillis())
        )
        NanStorage.writeJson(RECORDS, account, records)
    }

    private fun restoredNames(records: JSONObject): List<String> {
        if (!NanStorage.hasAccess()) return emptyList()
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return records.keys().asSequence().mapNotNull { id ->
            val entry = records.optJSONObject(id) ?: return@mapNotNull null
            val name = entry.optString("file").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val file = File(downloads, name)
            if (file.isFile && file.length() > 0) name to entry.optLong("at") else null
        }.sortedByDescending { it.second }.map { it.first }.toList()
    }

    private class Stream(
        val url: String, val size: Long, val mime: String, val height: Int, val bitrate: Int,
        val init: String? = null, val index: String? = null
    )

    private class Plan(val video: Stream?, val audio: Stream?, val details: JSONObject? = null)

    private class Refused(val code: Int) : IOException(tr(TextKey.VideoServerRefusesToLoadHttp0, code))

    suspend fun info(context: Context, account: Account?, videoId: String): DownloadInfo = withContext(Dispatchers.IO) {
        val refusals = PlaybackRefusals()
        PlaybackSource.walk(context.applicationContext, account, videoId, refusals = refusals) { answer ->
            val adaptive = streams(answer.streamingData.optJSONArray("adaptiveFormats"))
            val audio = adaptive.filter { it.mime.startsWith("audio/mp4") }.maxByOrNull { it.bitrate }
            val avc = adaptive.filter { it.mime.startsWith("video/mp4") && "avc1" in it.mime && it.height <= MAX_HEIGHT }
            val muxed = streams(answer.streamingData.optJSONArray("formats")).filter { it.mime.startsWith("video/mp4") }
            val qualities = if (audio != null && avc.isNotEmpty()) {
                avc.groupBy { it.height }.map { (height, list) -> QualityOption(height, list.first().size + audio.size) }
            } else {
                muxed.groupBy { it.height }.map { (height, list) -> QualityOption(height, list.first().size) }
            }.sortedByDescending { it.height }
            val audioBytes = audio?.size ?: muxed.minByOrNull { it.height }?.size ?: -1L
            if (qualities.isEmpty() && audio == null) {
                refusals.add(answer.source, answer.missingReason(tr(TextKey.NoDirectMp4LinkOnlyEncoded)))
                return@walk null
            }
            val length = answer.json.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull()?.times(1000) ?: -1L
            DownloadInfo(qualities, audioBytes, length)
        } ?: throw refusals.failure(tr(TextKey.Load))
    }

    private suspend fun produce(
        context: Context, account: Account?, video: VideoItem, request: DownloadRequest, work: File,
        onMeta: (JSONObject) -> Unit, onProgress: (Int) -> Unit
    ): File {
        var failure: Exception? = null
        val refusals = PlaybackRefusals()
        val file = PlaybackSource.walk(context, account, video.id, refusals = refusals) { answer ->
            val plan = readPlan(answer, request, refusals) ?: return@walk null
            plan.details?.let(onMeta)
            try {
                probePlan(plan)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
                return@walk null
            }
            try {
                assemble(plan, request, work, onProgress)
            } catch (e: Refused) {
                failure = e
                null
            }
        }
        if (file != null) return file
        val last = failure
        if (last is Refused) {
            throw IOException(tr(TextKey.YoutubeRejectedTheLinkOfThisVideo, last.code))
        }
        throw last ?: refusals.failure(tr(TextKey.Load))
    }

    private fun assemble(plan: Plan, request: DownloadRequest, work: File, onProgress: (Int) -> Unit): File {
        val clip = request.isClip
        val videoPlan = if (clip) plan.video?.let { clipPlan(it, request.clipStartMs, request.clipEndMs) } else null
        val audioPlan = if (clip) plan.audio?.let { clipPlan(it, maxOf(0L, request.clipStartMs - AUDIO_LEAD_MS), request.clipEndMs) } else null
        val videoLen = plan.video?.let { videoPlan?.fileLength() ?: it.size } ?: 0L
        val audioLen = plan.audio?.let { audioPlan?.fileLength() ?: it.size } ?: 0L
        val total = videoLen + audioLen

        var videoPart: File? = null
        var audioPart: File? = null
        if (plan.video != null) {
            videoPart = File(work, "video.part")
            fetch(plan.video, videoPart, videoPlan) { onProgress(percent(it, total)) }
        }
        if (plan.audio != null) {
            audioPart = File(work, "audio.part")
            fetch(plan.audio, audioPart, audioPlan) { onProgress(percent(videoLen + it, total)) }
        }
        onProgress(100)

        val window = if (clip) {
            MediaJoiner.Clip(
                request.clipStartMs * 1000, request.clipEndMs * 1000,
                (videoPlan?.startMs ?: 0L) * 1000, (audioPlan?.startMs ?: 0L) * 1000
            )
        } else null

        if (request.audioOnly) {
            val source = audioPart ?: error(tr(TextKey.NoAudioStream))
            if (request.audioFormat == AudioFormat.MP3) {
                return File(work, "audio.mp3").also {
                    Mp3Encoder.encode(source, it, window?.startUs ?: 0L, window?.endUs ?: 0L, window?.audioPartStartUs ?: 0L)
                }
            }
            return File(work, "audio.m4a").also { MediaJoiner.join(null, source, it, window) }
        }
        val videoFile = videoPart ?: error(tr(TextKey.NoVideoStream))
        if (audioPart == null && !clip) return videoFile
        return File(work, "joined.mp4").also { MediaJoiner.join(videoFile, audioPart ?: videoFile, it, window) }
    }

    private fun clipPlan(stream: Stream, startMs: Long, endMs: Long): ClipRanges.Plan? {
        val init = ClipRanges.range(stream.init)
        val index = ClipRanges.range(stream.index)
        if (init == null || index == null || init[0] != 0L || index[1] > 1024 * 1024) return null
        if (!stream.mime.startsWith("video/mp4") && !stream.mime.startsWith("audio/mp4")) return null
        return try {
            val head = readRange(stream.url, 0, index[1])
            ClipRanges.plan(head, init[1].toInt(), index[0].toInt(), startMs, endMs)
        } catch (e: Refused) {
            throw e
        } catch (_: IOException) {
            null
        }
    }

    suspend fun download(
        context: Context, account: Account?, video: VideoItem, request: DownloadRequest = DownloadRequest(),
        onProgress: (Int) -> Unit
    ): String =
        withContext(Dispatchers.IO) {
            val work = File(context.cacheDir, "download-${UUID.randomUUID()}").apply { mkdirs() }
            try {
                val result = produce(context.applicationContext, account, video, request, work, {}, onProgress)
                val name = fileName(video, request)
                publish(context, result, name, if (request.audioOnly) request.audioFormat.mime else "video/mp4")
                if (request.audioOnly && !request.isClip) {
                    val metadata = JSONObject().put("title", video.title).put("channel", video.channel)
                        .put("duration", video.duration).put("short", false)
                    context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE)
                        .edit().putString("a${video.id}", metadata.toString()).apply()
                }
                if (!request.audioOnly && !request.isClip) {
                    val metadata = JSONObject().put("title", video.title).put("channel", video.channel)
                        .put("duration", video.duration).put("short", video.isShort)
                    context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE)
                        .edit().putString(video.id, metadata.toString()).apply()
                    NanStorage.init(context)
                    runCatching { recordDownload(account, video, name) }
                }
                runCatching { unhide(account, hiddenKey(video.id, request.audioOnly)) }
                revision.update { it + 1 }
                name
            } finally {
                work.deleteRecursively()
            }
        }

    private fun probePlan(plan: Plan) {
        plan.video?.let { probe(it.url) }
        plan.audio?.let { probe(it.url) }
    }

    private fun percent(done: Long, total: Long): Int = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)

    private fun fileName(video: VideoItem, request: DownloadRequest): String {
        val clean = video.title.replace(Regex("[^\\p{L}\\p{M}\\p{N} _-]"), "_").trim().take(55).ifBlank { "Video" }
        val part = if (request.isClip) " (${DownloadText.clipLabel(request.clipStartMs, request.clipEndMs)})" else ""
        val ext = if (request.audioOnly) request.audioFormat.ext else "mp4"
        return "$clean$part-${video.id}.$ext"
    }

    private fun readPlan(answer: PlaybackAnswer, request: DownloadRequest, refusals: PlaybackRefusals): Plan? {
        val adaptive = streams(answer.streamingData.optJSONArray("adaptiveFormats"))
        val audio = adaptive.filter { it.mime.startsWith("audio/mp4") }.maxByOrNull { it.bitrate }
        val details = answer.json.optJSONObject("videoDetails")
        val muxed = streams(answer.streamingData.optJSONArray("formats")).filter { it.mime.startsWith("video/mp4") }
        if (request.audioOnly) {
            if (audio != null) return Plan(null, audio, details)
            val smallest = muxed.minByOrNull { it.size }
            if (smallest == null) refusals.add(answer.source, answer.missingReason(tr(TextKey.NoDirectMp4LinkOnlyEncoded)))
            return smallest?.let { Plan(null, it, details) }
        }
        val video = pickHeight(adaptive.filter { it.mime.startsWith("video/mp4") && "avc1" in it.mime && it.height <= MAX_HEIGHT }, request.height)
        if (video != null && audio != null) return Plan(video, audio, details)
        val progressive = pickHeight(muxed, request.height)
        if (progressive == null) refusals.add(answer.source, answer.missingReason(tr(TextKey.NoDirectMp4LinkOnlyEncoded)))
        return progressive?.let { Plan(it, null, details) }
    }

    private fun pickHeight(list: List<Stream>, wanted: Int?): Stream? {
        if (wanted == null) return list.maxByOrNull { it.height }
        return list.filter { it.height == wanted }.maxByOrNull { it.bitrate }
            ?: list.filter { it.height <= wanted }.maxByOrNull { it.height }
            ?: list.minByOrNull { it.height }
    }

    private fun streams(formats: JSONArray?): List<Stream> = StreamFormat.read(formats).mapNotNull { format ->
        val size = format.size?.takeIf { it > 0 } ?: return@mapNotNull null
        val fields = format.fields
        Stream(format.url, size, fields.optString("mimeType"), fields.optInt("height"),
            fields.optInt("bitrate"), format.initRange, format.indexRange)
    }

    private fun fetch(stream: Stream, target: File, plan: ClipRanges.Plan?, onBytes: (Long) -> Unit) {
        target.outputStream().use { out ->
            var offset = plan?.from ?: 0L
            val end = (plan?.to ?: (stream.size - 1)) + 1
            var done = 0L
            if (plan != null) {
                out.write(plan.header)
                done = plan.header.size.toLong()
                onBytes(done)
            }
            while (offset < end) {
                val last = minOf(offset + CHUNK_BYTES, end) - 1
                val bytes = readRange(stream.url, offset, last)
                if (bytes.isEmpty()) throw IOException(tr(TextKey.TheVideoServerReturnsEmptyData))
                out.write(bytes)
                offset += bytes.size
                done += bytes.size
                onBytes(done)
            }
        }
    }

    private fun readRange(url: String, start: Long, end: Long): ByteArray {
        var failure: IOException? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return requestRange(url, start, end)
            } catch (e: Refused) {
                throw e
            } catch (e: IOException) {
                failure = e
                try {
                    Thread.sleep(1_000L shl attempt)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
            }
        }
        throw failure ?: IOException(tr(TextKey.UnableToDownloadVideoData))
    }

    private fun requestRange(url: String, start: Long, end: Long): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", InnerTube.MEDIA_UA)
            conn.setRequestProperty("Range", "bytes=$start-$end")
            val code = conn.responseCode
            if (code == 403 || code == 404 || code == 410) throw Refused(code)
            if (code != 200 && code != 206) throw IOException(tr(TextKey.TheVideoServerReturnsHttp0, code))
            if (code == 200) {
                if (start > 0 || conn.contentLengthLong > CHUNK_BYTES * 2) throw IOException(tr(TextKey.TheServerIgnoresTheRequestToLoad))
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun probe(url: String) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", InnerTube.MEDIA_UA)
            conn.setRequestProperty("Range", "bytes=0-1")
            val code = conn.responseCode
            if (code == 403 || code == 404 || code == 410) throw Refused(code)
            if (code != 200 && code != 206) throw IOException(tr(TextKey.TheVideoServerReturnsHttp0, code))
        } finally {
            conn.disconnect()
        }
    }

    private fun publish(context: Context, source: File, name: String, mime: String) {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error(tr(TextKey.TheFileInTheDownloadsFolderCould))
            var published = false
            try {
                val out = resolver.openOutputStream(uri) ?: error(tr(TextKey.FilesInTheDownloadsFolderCouldNot))
                out.use { stream -> source.inputStream().use { it.copyTo(stream) } }
                val updated = resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                check(updated == 1) { tr(TextKey.FilesInTheDownloadsFolderCouldNot2) }
                published = true
            } finally {
                if (!published) runCatching { resolver.delete(uri, null, null) }
            }
        } else {
            val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: error(tr(TextKey.TheDeviceDoesNotHaveMemoryTo))
            val partial = File.createTempFile("nantube-", ".part", folder)
            try {
                source.copyTo(partial, overwrite = true)
                check(partial.renameTo(File(folder, name))) { tr(TextKey.FilesInTheDownloadsFolderCouldNot2) }
            } finally {
                partial.delete()
            }
        }
    }
}
