package com.example.textanimation.export

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.textanimation.config.LIMITS
import com.example.textanimation.render.drawFrame
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import java.io.File

/** Half the clip size, to keep GIF files small. Loops forever. */
class GifWriter(private val spec: AnimationSpec, size: ClipSize, file: File) : FrameWriter {
    private val width = size.width / 2
    private val height = size.height / 2
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val pixels = IntArray(width * height)
    private val out = file.outputStream().buffered()
    private val encoder = GifEncoder(out, width, height)
    private var index = 0

    override fun add(timeMs: Long) {
        drawFrame(canvas, spec, timeMs, width, height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        // GIF delays are whole centiseconds; differencing running totals keeps the length exact.
        val delay = (index + 1) * 100 / LIMITS.FPS - index * 100 / LIMITS.FPS
        index++
        encoder.add(pixels, delay)
    }

    override fun finish() {
        encoder.finish()
    }

    override fun close() {
        out.close()
        bitmap.recycle()
    }
}
