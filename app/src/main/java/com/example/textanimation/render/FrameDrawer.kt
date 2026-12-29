package com.example.textanimation.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import com.example.textanimation.scene.STROKE_WIDTH
import com.example.textanimation.scene.coverCrop
import com.example.textanimation.scene.sceneFrame
import com.example.textanimation.scene.stickerFrame
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Sticker

/** Used by both the preview and export, so they always match. */
fun drawFrame(
    canvas: Canvas,
    spec: AnimationSpec,
    timeMs: Long,
    width: Int,
    height: Int,
    background: Boolean = true,
) {
    val frame = sceneFrame(spec, timeMs, width, height)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (background) {
        paint.color = Color.parseColor(spec.style.background)
        // Fill only this clip's area, so a caller may draw into a larger canvas.
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        spec.style.backgroundImage?.let { path ->
            // A picture that cannot be read leaves the colour showing.
            BackgroundBitmaps.get(path)?.let { picture -> drawPicture(canvas, picture, width, height) }
        }
    }

    paint.color = Color.parseColor(spec.style.color)
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    for (line in frame.lines) {
        paint.strokeWidth = STROKE_WIDTH * line.weight * frame.cap
        val path = Path()
        line.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        canvas.drawPath(path, paint)
    }
    paint.style = Paint.Style.FILL
    for (dot in frame.dots) canvas.drawCircle(dot.centre.x, dot.centre.y, dot.radius, paint)

    for (sticker in spec.stickers) drawSticker(canvas, sticker, timeMs, width, height, paint.color)
}

/** The picture covers the whole clip, centred and cropped rather than stretched. */
private fun drawPicture(canvas: Canvas, picture: Bitmap, width: Int, height: Int) {
    val crop = coverCrop(picture.width, picture.height, width, height)
    canvas.drawBitmap(
        picture,
        Rect(crop.left, crop.top, crop.right, crop.bottom),
        Rect(0, 0, width, height),
        null,
    )
}

/** One sticker alone; the stick-man takes [color]. */
fun drawSticker(canvas: Canvas, sticker: Sticker, timeMs: Long, width: Int, height: Int, color: Int) {
    val frame = stickerFrame(sticker, timeMs, width, height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = color
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    for (line in frame.lines) {
        paint.strokeWidth = frame.stroke * line.weight
        val path = Path()
        line.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        canvas.drawPath(path, paint)
    }
    paint.style = Paint.Style.FILL
    for (dot in frame.dots) canvas.drawCircle(dot.centre.x, dot.centre.y, dot.radius, paint)
}
