package com.example.textanimation

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.export.ClipExporter
import com.example.textanimation.export.ExportResult
import com.example.textanimation.export.GifWriter
import com.example.textanimation.export.Mp4Writer
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExportDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exporter = ClipExporter(File(context.cacheDir, "test-clips")) { format, spec, size, file ->
        if (format == ExportFormat.GIF) GifWriter(spec, size, file) else Mp4Writer(spec, size, file)
    }
    private val spec = applyPreset("snap", "Hi 👍🏽 कि").copy(durationMs = 2000)

    private fun export(format: ExportFormat, size: ClipSize): File = runBlocking {
        val result = exporter.export(spec, format, size) {}
        assertTrue("$format $size: $result", result is ExportResult.Ok)
        (result as ExportResult.Ok).file
    }

    @Test fun mp4InEverySize() {
        for (size in ClipSize.entries) {
            val meta = MediaMetadataRetriever()
            meta.setDataSource(export(ExportFormat.MP4, size).path)
            val value = { key: Int -> meta.extractMetadata(key)!!.toInt() }
            assertEquals(2000.0, value(MediaMetadataRetriever.METADATA_KEY_DURATION).toDouble(), 100.0)
            assertEquals(size.width, value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
            assertEquals(size.height, value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
            meta.release()
        }
    }

    @Test fun gifInEverySize() {
        for (size in ClipSize.entries) {
            val bitmap = BitmapFactory.decodeFile(export(ExportFormat.GIF, size).path)
            assertEquals(size.width / 2, bitmap.width)
            assertEquals(size.height / 2, bitmap.height)
        }
    }
}
