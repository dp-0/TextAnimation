package com.example.textanimation.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.textanimation.config.LIMITS
import com.example.textanimation.render.drawFrame
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import java.io.File

private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
private const val WAIT_US = 10_000L
private const val STALL_MS = 10_000L

/** H.264 in MP4. Frames go in as YUV buffers, so each carries its own timestamp. */
class Mp4Writer(private val spec: AnimationSpec, private val size: ClipSize, file: File) : FrameWriter {
    private val width = size.width
    private val height = size.height
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val pixels = IntArray(width * height)
    private val codec = MediaCodec.createEncoderByType(MIME)
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var muxing = false
    private var ended = false
    private var index = 0

    init {
        try {
            val format = MediaFormat.createVideoFormat(MIME, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, LIMITS.FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_NTSC)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    override fun add(timeMs: Long) {
        drawFrame(canvas, spec, timeMs, size.width, size.height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val input = awaitInput()
        fill(requireNotNull(codec.getInputImage(input)))
        codec.queueInputBuffer(input, 0, width * height * 3 / 2, timeUs(index++), 0)
        drain(untilEnd = false)
    }

    override fun finish() {
        codec.queueInputBuffer(awaitInput(), 0, 0, timeUs(index), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(untilEnd = true)
        muxer.stop()
        muxing = false
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        if (muxing) runCatching { muxer.stop() }
        runCatching { muxer.release() }
        bitmap.recycle()
    }

    private fun timeUs(frame: Int) = frame * 1_000_000L / LIMITS.FPS

    private fun awaitInput(): Int {
        val deadline = System.currentTimeMillis() + STALL_MS
        while (true) {
            val input = codec.dequeueInputBuffer(WAIT_US)
            if (input >= 0) return input
            drain(untilEnd = false)
            check(System.currentTimeMillis() < deadline) { "encoder stalled" }
        }
    }

    private fun drain(untilEnd: Boolean) {
        val deadline = System.currentTimeMillis() + STALL_MS
        while (!ended) {
            val output = codec.dequeueOutputBuffer(info, if (untilEnd) WAIT_US else 0)
            if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                muxing = true
            } else if (output >= 0) {
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                if (!config && info.size > 0) {
                    muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(output)), info)
                }
                codec.releaseOutputBuffer(output, false)
            } else if (!untilEnd) {
                return
            }
            check(System.currentTimeMillis() < deadline) { "encoder stalled" }
        }
    }

    /** ARGB to BT.601 limited-range 4:2:0, honouring the codec's plane strides. */
    private fun fill(image: Image) {
        val (yPlane, uPlane, vPlane) = image.planes
        val yRow = ByteArray(width)
        for (row in 0 until height) {
            for (col in 0 until width) {
                val p = pixels[row * width + col]
                val r = p shr 16 and 0xFF
                val g = p shr 8 and 0xFF
                val b = p and 0xFF
                yRow[col] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uPlane.buffer.put(row / 2 * uPlane.rowStride + col / 2 * uPlane.pixelStride, u.toByte())
                    vPlane.buffer.put(row / 2 * vPlane.rowStride + col / 2 * vPlane.pixelStride, v.toByte())
                }
            }
            yPlane.buffer.position(row * yPlane.rowStride)
            yPlane.buffer.put(yRow)
        }
    }
}
