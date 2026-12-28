package com.example.textanimation.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.random.Random

class GifEncoderTest {
    private fun encode(width: Int, height: Int, vararg frames: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = GifEncoder(out, width, height)
        frames.forEach { encoder.add(it, delayCs = 7) }
        encoder.finish()
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): List<IntArray> {
        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        reader.input = ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
        return (0 until reader.getNumImages(true)).map {
            val image = reader.read(it)
            image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        }
    }

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun framesRoundTripExactly() {
        val a = IntArray(12) { if (it % 2 == 0) black else white }
        val b = IntArray(12) { if (it < 6) 0xFF336699.toInt() else black }
        val decoded = decode(encode(4, 3, a, b))
        assertEquals(2, decoded.size)
        assertArrayEquals(a, decoded[0])
        assertArrayEquals(b, decoded[1])
    }

    /** Noise over 200 greys forces every code width and several dictionary resets. */
    @Test fun longNoisyDataSurvivesDictionaryResets() {
        val greys = IntArray(32) { val v = it * 8; black or (v shl 16) or (v shl 8) or v }
        val random = Random(1)
        val frame = IntArray(300 * 200) { greys[random.nextInt(greys.size)] }
        assertArrayEquals(frame, decode(encode(300, 200, frame))[0])
    }

    @Test fun moreThan256ColorsStaysClose() {
        val frame = IntArray(64 * 64) { black or ((it % 64 * 4) shl 16) or ((it / 64 * 4) shl 8) }
        val decoded = decode(encode(64, 64, frame))[0]
        for (i in frame.indices) {
            for (shift in listOf(16, 8, 0)) {
                val diff = (frame[i] shr shift and 0xFF) - (decoded[i] shr shift and 0xFF)
                assert(diff in -40..40) { "pixel $i off by $diff" }
            }
        }
    }
}
