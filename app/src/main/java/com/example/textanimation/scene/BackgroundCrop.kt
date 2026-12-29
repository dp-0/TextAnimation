package com.example.textanimation.scene

import kotlin.math.max
import kotlin.math.roundToInt

/** A part of a picture in its own pixels: [right] and [bottom] are exclusive. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * The part of a picture of [imageWidth] x [imageHeight] that fills a [viewWidth] x [viewHeight] canvas
 * without stretching: centred, with the overflow cut from the edges.
 */
fun coverCrop(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int): PixelRect {
    require(imageWidth > 0 && imageHeight > 0 && viewWidth > 0 && viewHeight > 0) { "sizes must be positive" }
    val scale = max(viewWidth.toDouble() / imageWidth, viewHeight.toDouble() / imageHeight)
    val cropWidth = viewWidth / scale
    val cropHeight = viewHeight / scale
    val left = ((imageWidth - cropWidth) / 2).roundToInt()
    val top = ((imageHeight - cropHeight) / 2).roundToInt()
    return PixelRect(left, top, left + cropWidth.roundToInt(), top + cropHeight.roundToInt())
}

/** The smallest power of two to divide a picture by so its longer side is at most [maxSide] pixels. */
fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
    var sample = 1
    while (max(width, height) / sample > maxSide) sample *= 2
    return sample
}
