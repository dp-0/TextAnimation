package com.example.textanimation.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.textanimation.scene.sampleSizeFor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

private const val MAX_SIDE = 2048

/**
 * The app's own copies of the pictures behind text. A picked picture is copied here, scaled down, because
 * the link to the original may stop working. Every operation runs one at a time, so a copy cannot be
 * deleted in the moment between being written and being recorded in a spec.
 *
 * [open] turns the picked link into a stream; in the app it reads through the content resolver.
 */
class BackgroundImages(private val folder: File, private val open: (Uri) -> InputStream?) {
    private val files = Executors.newSingleThreadExecutor { task ->
        Thread(task, "background-images").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    // Copies written but not yet recorded in a spec. Sweeps leave them alone.
    private val pending = ConcurrentHashMap.newKeySet<String>()

    /** Copies the picture at [uri] into the folder, and returns its path, or null if it cannot be read. */
    suspend fun store(uri: Uri): String? = withContext(files) {
        folder.mkdirs()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_SIDE)
        }
        val picture = open(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@withContext null
        val file = File(folder, "${UUID.randomUUID()}.jpg")
        try {
            val written = file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (!written) {
                file.delete()
                return@withContext null
            }
        } catch (_: IOException) {
            file.delete()
            return@withContext null
        } finally {
            picture.recycle()
        }
        pending += file.absolutePath
        file.absolutePath
    }

    /** Called once the copy at [path] is recorded in a spec, so it is no longer pending. */
    fun release(path: String) {
        pending -= path
    }

    /**
     * Deletes every copy that is neither named by [referenced] nor pending. Call it after anything that can
     * drop a saved clip or preset, and at start.
     */
    suspend fun sweep(referenced: suspend () -> Set<String>) = withContext(files) {
        val keep = referenced() + pending
        folder.listFiles()?.forEach { if (it.absolutePath !in keep) it.delete() }
    }
}
