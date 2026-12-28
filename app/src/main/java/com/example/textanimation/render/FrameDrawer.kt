package com.example.textanimation.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.example.textanimation.scene.STROKE_WIDTH
import com.example.textanimation.scene.THIN_WIDTH
import com.example.textanimation.scene.sceneFrame
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.FontChoice
import kotlin.math.roundToInt

private fun typeface(font: FontChoice): Typeface = when (font) {
    FontChoice.SANS -> Typeface.SANS_SERIF
    FontChoice.SERIF -> Typeface.SERIF
    FontChoice.MONO -> Typeface.MONOSPACE
    FontChoice.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
}

fun drawFrame(canvas: Canvas, spec: AnimationSpec, timeMs: Long, width: Int, height: Int) {
    if (spec.scene != null) {
        drawScene(canvas, spec, timeMs, width, height)
        return
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = typeface(spec.style.font)
        textAlign = Paint.Align.CENTER
    }
    val layout = layoutUnits(spec, width, height) { text, size ->
        paint.textSize = size
        paint.measureText(text)
    }
    paint.textSize = layout.textSize
    val baseline = -(paint.ascent() + paint.descent()) / 2

    // Fill only this clip's area, so a caller may draw into a larger canvas.
    paint.color = Color.parseColor(spec.style.background)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

    for (item in layout.items) {
        val unit = spec.units[item.unitIndex]
        val state = stateAt(unit, timeMs, spec.style.color)
        paint.color = Color.parseColor(state.color)
        paint.alpha = (state.opacity * 255).roundToInt()
        canvas.save()
        canvas.translate(item.centerX + (state.x * width).toFloat(), item.centerY + (state.y * height).toFloat())
        canvas.rotate(state.rotation.toFloat())
        canvas.scale(state.scale.toFloat(), state.scale.toFloat())
        canvas.drawText(unit.text, 0f, baseline, paint)
        canvas.restore()
    }
}

/** Letter-character scenes use our own stroke alphabet, not a font. */
private fun drawScene(canvas: Canvas, spec: AnimationSpec, timeMs: Long, width: Int, height: Int) {
    val frame = sceneFrame(spec, timeMs)
    val cap = minOf(spec.style.sizeFraction * height * 1.5, 0.75 * width / frame.width).toFloat()
    val left = (spec.style.positionX * width).toFloat() - frame.width * cap / 2
    val top = (spec.style.positionY * height).toFloat() - cap / 2

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.parseColor(spec.style.background)
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

    paint.color = Color.parseColor(spec.style.color)
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    for (line in frame.lines) {
        paint.strokeWidth = (if (line.thin) THIN_WIDTH else STROKE_WIDTH) * cap
        val path = Path()
        line.points.forEachIndexed { i, p ->
            val x = left + p.x * cap
            val y = top + p.y * cap
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }
    paint.style = Paint.Style.FILL
    for (dot in frame.dots) {
        canvas.drawCircle(left + dot.centre.x * cap, top + dot.centre.y * cap, dot.radius * cap, paint)
    }
}
