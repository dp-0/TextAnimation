package com.example.textanimation.export

import java.io.OutputStream

private const val CLEAR = 256
private const val END = 257
private const val MAX_CODES = 4096
private const val TABLE_SIZE = 8192

/**
 * A minimal looping GIF89a writer: one 256-colour palette per frame, no dithering.
 * Works on plain int arrays with no per-pixel allocation, which matters on phones.
 */
class GifEncoder(private val out: OutputStream, private val width: Int, private val height: Int) {
    private val indexed = ByteArray(width * height)

    // Colours are grouped into 15-bit buckets (5 bits per channel).
    private val count = IntArray(32768)
    private val red = IntArray(32768)
    private val green = IntArray(32768)
    private val blue = IntArray(32768)
    private val slot = IntArray(32768)

    private val keys = IntArray(TABLE_SIZE)
    private val values = IntArray(TABLE_SIZE)
    private val block = ByteArray(255)
    private var blockSize = 0
    private var bits = 0
    private var bitCount = 0

    init {
        out.write("GIF89a".toByteArray())
        short(width)
        short(height)
        out.write(byteArrayOf(0, 0, 0))
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    /** [pixels] are ARGB, row by row; alpha is ignored. */
    fun add(pixels: IntArray, delayCs: Int) {
        val palette = quantize(pixels)
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
        short(delayCs)
        out.write(byteArrayOf(0, 0, 0x2C))
        short(0)
        short(0)
        short(width)
        short(height)
        out.write(0x87)
        out.write(palette)
        compress()
    }

    fun finish() {
        out.write(0x3B)
        out.flush()
    }

    private fun short(value: Int) {
        out.write(value and 0xFF)
        out.write(value shr 8 and 0xFF)
    }

    private fun bucket(p: Int) = (p shr 9 and 0x7C00) or (p shr 6 and 0x3E0) or (p shr 3 and 0x1F)

    /** Fills [indexed] and returns the palette: the 256 most used buckets, others mapped to the nearest. */
    private fun quantize(pixels: IntArray): ByteArray {
        count.fill(0)
        red.fill(0)
        green.fill(0)
        blue.fill(0)
        for (i in indexed.indices) {
            val p = pixels[i]
            val b = bucket(p)
            count[b]++
            red[b] += p shr 16 and 0xFF
            green[b] += p shr 8 and 0xFF
            blue[b] += p and 0xFF
        }
        val used = (0 until 32768).filter { count[it] > 0 }.sortedByDescending { count[it] }
        val palette = ByteArray(768)
        // With too many colours, the last 64 entries cover the whole range so that no rare hue is lost.
        val exact = if (used.size <= 256) used.size else 256 - 64
        for (n in 0 until exact) {
            val b = used[n]
            palette[n * 3] = (red[b] / count[b]).toByte()
            palette[n * 3 + 1] = (green[b] / count[b]).toByte()
            palette[n * 3 + 2] = (blue[b] / count[b]).toByte()
            slot[b] = n
        }
        val size = if (used.size <= 256) exact else exact + addCoarse(palette, exact, used)
        for (n in exact until used.size) {
            val b = used[n]
            slot[b] = nearest(palette, size, red[b] / count[b], green[b] / count[b], blue[b] / count[b])
        }
        for (i in indexed.indices) indexed[i] = slot[bucket(pixels[i])].toByte()
        return palette
    }

    /** Adds the average colour of each occupied 2-2-2 bit cell from [from] on, and returns how many. */
    private fun addCoarse(palette: ByteArray, from: Int, used: List<Int>): Int {
        val sums = Array(64) { IntArray(4) }
        for (b in used) {
            val cell = sums[((b shr 13) shl 4) or (((b shr 8) and 3) shl 2) or ((b shr 3) and 3)]
            cell[0] += red[b]
            cell[1] += green[b]
            cell[2] += blue[b]
            cell[3] += count[b]
        }
        var added = 0
        for (cell in sums) {
            if (cell[3] == 0) continue
            for (channel in 0..2) palette[(from + added) * 3 + channel] = (cell[channel] / cell[3]).toByte()
            added++
        }
        return added
    }

    private fun nearest(palette: ByteArray, size: Int, r: Int, g: Int, b: Int): Int {
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (n in 0 until size) {
            val dr = r - (palette[n * 3].toInt() and 0xFF)
            val dg = g - (palette[n * 3 + 1].toInt() and 0xFF)
            val db = b - (palette[n * 3 + 2].toInt() and 0xFF)
            val distance = dr * dr + dg * dg + db * db
            if (distance < bestDistance) {
                best = n
                bestDistance = distance
            }
        }
        return best
    }

    /** GIF's variable-width LZW over [indexed]. */
    private fun compress() {
        out.write(8)
        var codeSize = 9
        var next = END + 1
        keys.fill(-1)
        emit(CLEAR, codeSize)
        var prefix = indexed[0].toInt() and 0xFF
        for (i in 1 until indexed.size) {
            val value = indexed[i].toInt() and 0xFF
            val key = (prefix shl 8) or value
            var at = (key * 31) and (TABLE_SIZE - 1)
            while (keys[at] != -1 && keys[at] != key) at = (at + 1) and (TABLE_SIZE - 1)
            if (keys[at] == key) {
                prefix = values[at]
                continue
            }
            emit(prefix, codeSize)
            if (next < MAX_CODES) {
                keys[at] = key
                values[at] = next
                if (next == 1 shl codeSize) codeSize++
                next++
            } else {
                emit(CLEAR, codeSize)
                keys.fill(-1)
                codeSize = 9
                next = END + 1
            }
            prefix = value
        }
        emit(prefix, codeSize)
        if (next == 1 shl codeSize && codeSize < 12) codeSize++
        emit(END, codeSize)
        if (bitCount > 0) byte(bits)
        bits = 0
        bitCount = 0
        flushBlock()
        out.write(0)
    }

    private fun emit(code: Int, codeSize: Int) {
        bits = bits or (code shl bitCount)
        bitCount += codeSize
        while (bitCount >= 8) {
            byte(bits)
            bits = bits ushr 8
            bitCount -= 8
        }
    }

    private fun byte(value: Int) {
        block[blockSize++] = value.toByte()
        if (blockSize == block.size) flushBlock()
    }

    private fun flushBlock() {
        if (blockSize == 0) return
        out.write(blockSize)
        out.write(block, 0, blockSize)
        blockSize = 0
    }
}
