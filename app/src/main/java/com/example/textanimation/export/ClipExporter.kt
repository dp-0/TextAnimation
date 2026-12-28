package com.example.textanimation.export

import com.example.textanimation.config.LIMITS
import com.example.textanimation.render.frameCount
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.spec.AnimationSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException

enum class ExportError { CANCELLED, TOO_LONG, ENCODE_FAILED, STORAGE }

sealed interface ExportResult {
    data class Ok(val file: File, val mimeType: String) : ExportResult
    data class Failed(val error: ExportError) : ExportResult
}

interface FrameWriter : Closeable {
    fun add(timeMs: Long)
    fun finish()
}

private const val LOW_SPACE_BYTES = 20_000_000L

class ClipExporter(
    private val outputDir: File,
    private val writerFor: (ExportFormat, AnimationSpec, ClipSize, File) -> FrameWriter,
) {
    suspend fun export(
        spec: AnimationSpec,
        format: ExportFormat,
        size: ClipSize,
        onProgress: (Float) -> Unit,
    ): ExportResult {
        if (spec.durationMs > LIMITS.MAX_CLIP_MS) return ExportResult.Failed(ExportError.TOO_LONG)
        // A cancel is reported as a value. withContext returns only after render has cleaned up.
        return try {
            withContext(Dispatchers.Default) {
                render(spec, format, size, onProgress) { isActive }
            }
        } catch (e: CancellationException) {
            ExportResult.Failed(ExportError.CANCELLED)
        }
    }

    private fun render(
        spec: AnimationSpec,
        format: ExportFormat,
        size: ClipSize,
        onProgress: (Float) -> Unit,
        wanted: () -> Boolean,
    ): ExportResult {
        outputDir.mkdirs()
        outputDir.listFiles()?.forEach { it.delete() } // Earlier clips are already saved or abandoned.
        val file = File(outputDir, "clip-${System.currentTimeMillis()}.${format.name.lowercase()}")
        var done = false
        return try {
            writerFor(format, spec, size, file).use { writer ->
                val frames = frameCount(spec, LIMITS.FPS)
                for (i in 0 until frames) {
                    if (!wanted()) return@use ExportResult.Failed(ExportError.CANCELLED)
                    writer.add(i * 1000L / LIMITS.FPS)
                    onProgress((i + 1f) / frames)
                }
                writer.finish()
                done = true
                ExportResult.Ok(file, if (format == ExportFormat.GIF) "image/gif" else "video/mp4")
            }
        } catch (e: IOException) {
            done = false
            ExportResult.Failed(ExportError.STORAGE)
        } catch (e: Exception) {
            done = false
            failure()
        } catch (e: OutOfMemoryError) {
            done = false
            failure()
        } finally {
            if (!done) file.delete()
        }
    }

    private fun failure() = ExportResult.Failed(
        if (outputDir.usableSpace < LOW_SPACE_BYTES) ExportError.STORAGE else ExportError.ENCODE_FAILED,
    )
}
