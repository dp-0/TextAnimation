package com.example.textanimation.export

import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.spec.AnimationSpec
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch

class ClipExporterTest {
    @get:Rule val folder = TemporaryFolder()
    private val spec = applyPreset("snap", "Hi").copy(durationMs = 1000)

    private class Fake(val file: File, val onAdd: () -> Unit = {}) : FrameWriter {
        var frames = 0
        var closed = false
        override fun add(timeMs: Long) {
            file.writeText("partial")
            onAdd()
            frames++
        }
        override fun finish() {}
        override fun close() { closed = true }
    }

    private var writer: Fake? = null
    private fun exporter(onAdd: () -> Unit = {}) =
        ClipExporter(folder.root) { _, _, _, file -> Fake(file, onAdd).also { writer = it } }
    private suspend fun ClipExporter.run(s: AnimationSpec = spec, progress: (Float) -> Unit = {}) =
        export(s, ExportFormat.GIF, ClipSize.SQUARE, progress)
    private fun assertCleanedUp() {
        assertTrue(writer!!.closed)
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test fun tooLongNeverStarts() = runBlocking {
        val result = exporter().run(spec.copy(durationMs = 10_001))
        assertEquals(ExportResult.Failed(ExportError.TOO_LONG), result)
        assertNull(writer)
    }
    @Test fun writesEveryFrame() = runBlocking {
        val progress = mutableListOf<Float>()
        val result = exporter().run { progress += it }
        assertEquals("image/gif", (result as ExportResult.Ok).mimeType)
        assertEquals(15, writer!!.frames)
        assertEquals(1f, progress.last(), 0f)
        assertTrue(writer!!.closed)
    }
    @Test fun cancelIsReportedAsAValue() = runBlocking {
        val started = CountDownLatch(1)
        val exporter = exporter { started.countDown(); Thread.sleep(20) }
        var result: ExportResult? = null
        val job = launch(kotlinx.coroutines.Dispatchers.IO) { result = exporter.run() }
        started.await()
        job.cancelAndJoin()
        assertEquals(ExportResult.Failed(ExportError.CANCELLED), result)
        assertCleanedUp()
    }
    @Test fun ioFailureIsStorage() = runBlocking {
        assertEquals(ExportResult.Failed(ExportError.STORAGE), exporter { throw IOException() }.run())
        assertCleanedUp()
    }
    @Test fun otherFailureIsEncode() = runBlocking {
        assertEquals(ExportResult.Failed(ExportError.ENCODE_FAILED), exporter { error("codec") }.run())
        assertCleanedUp()
    }
}
