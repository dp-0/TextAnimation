package com.example.textanimation.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.example.textanimation.scene.STROKE_WIDTH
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

/** One sticker alone; the stick-man takes [color]. */
fun drawSticker(canvas: Canvas, sticker: Sticker, timeMs: Long, width: Int, height: Int, color: Int) {
    val frame = stickerFrame(sticker, timeMs, width, height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = color
    frame.emoji?.let { emoji ->
        paint.textSize = emoji.size
        paint.textAlign = Paint.Align.CENTER
        val metrics = paint.fontMetrics
        canvas.save()
        canvas.rotate(emoji.degrees, emoji.centre.x, emoji.centre.y)
        canvas.drawText(emoji.text, emoji.centre.x, emoji.centre.y - (metrics.ascent + metrics.descent) / 2, paint)
        canvas.restore()
    }
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = frame.stroke
    for (line in frame.lines) {
        val path = Path()
        line.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        canvas.drawPath(path, paint)
    }
    paint.style = Paint.Style.FILL
    for (dot in frame.dots) canvas.drawCircle(dot.centre.x, dot.centre.y, dot.radius, paint)
}
