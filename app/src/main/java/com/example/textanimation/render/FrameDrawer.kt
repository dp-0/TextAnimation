package com.example.textanimation.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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
