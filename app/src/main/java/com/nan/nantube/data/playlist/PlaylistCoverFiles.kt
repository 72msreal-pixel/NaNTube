package com.nan.nantube.data.playlist

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object PlaylistCoverFiles {
    private const val DIRECTORY = "playlist-covers"
    private val fileName = Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.cover")

    private fun destination(context: Context, name: String): File = File(File(context.filesDir, DIRECTORY), name)

    fun saved(context: Context, name: String?): File? = name?.takeIf(fileName::matches)
        ?.let { destination(context, it) }?.takeIf(File::isFile)

    fun draft(context: Context, name: String): File = File(File(context.cacheDir, DIRECTORY), name)

    fun newDraft(context: Context, extension: String): File {
        val directory = File(context.cacheDir, DIRECTORY)
        check(directory.isDirectory || directory.mkdirs() || directory.isDirectory)
        return File.createTempFile("cover-", ".$extension", directory)
    }

    suspend fun stage(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val file = newDraft(context, "img")
        try {
            val input = checkNotNull(context.contentResolver.openInputStream(uri))
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
            check(isImage(file))
            file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun isImage(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    fun persist(context: Context, draft: File): File {
        val file = destination(context, "${UUID.randomUUID()}.cover")
        return try {
            draft.copyTo(file)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }
}
