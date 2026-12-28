package com.example.textanimation.render

import com.example.textanimation.spec.AnimationSpec

data class Placed(val unitIndex: Int, val centerX: Float, val centerY: Float)

data class BlockLayout(val textSize: Float, val items: List<Placed>)

private const val MAX_FILL = 0.9f
private const val LINE_HEIGHT = 1.25f

private class Item(val index: Int, val width: Float, val gap: Float)

fun layoutUnits(
    spec: AnimationSpec,
    width: Int,
    height: Int,
    measure: (text: String, textSize: Float) -> Float,
): BlockLayout {
    val maxWidth = width * MAX_FILL
    var textSize = (spec.style.sizeFraction * height).toFloat()
    while (true) {
        val space = measure(" ", textSize)
        val items = spec.units.mapIndexed { i, unit ->
            Item(i, measure(unit.text, textSize), if (unit.spaceBefore) space else 0f)
        }
        val lines = wrap(spec, items, maxWidth)
        val fits = lines.size * textSize * LINE_HEIGHT <= height * MAX_FILL && items.all { it.width <= maxWidth }
        if (fits || textSize <= 1f) return place(spec, lines, textSize, width, height)
        textSize *= 0.9f
    }
}

/** Wraps between words; only a word wider than a whole line breaks between its letters. */
private fun wrap(spec: AnimationSpec, items: List<Item>, maxWidth: Float): List<List<Item>> {
    val words = mutableListOf<MutableList<Item>>()
    for (item in items) {
        if (words.isEmpty() || spec.units[item.index].spaceBefore) words.add(mutableListOf())
        words.last().add(item)
    }
    val lines = mutableListOf(mutableListOf<Item>())
    var used = 0f
    fun newLine() {
        lines.add(mutableListOf())
        used = 0f
    }
    for (word in words) {
        val wordWidth = word.sumOf { it.width.toDouble() }.toFloat()
        if (lines.last().isNotEmpty() && used + word.first().gap + wordWidth > maxWidth) newLine()
        for (item in word) {
            if (lines.last().isNotEmpty() && used + item.width > maxWidth) newLine()
            used += item.width + if (lines.last().isEmpty()) 0f else item.gap
            lines.last().add(item)
        }
    }
    return lines
}

private fun place(spec: AnimationSpec, lines: List<List<Item>>, textSize: Float, width: Int, height: Int): BlockLayout {
    val lineHeight = textSize * LINE_HEIGHT
    val centerX = (spec.style.positionX * width).toFloat()
    val top = (spec.style.positionY * height).toFloat() - lineHeight * lines.size / 2
    val placed = lines.flatMapIndexed { row, line ->
        fun gap(i: Int) = if (i == 0) 0f else line[i].gap
        var x = centerX - line.indices.sumOf { (line[it].width + gap(it)).toDouble() }.toFloat() / 2
        line.mapIndexed { i, item ->
            x += gap(i)
            val result = Placed(item.index, x + item.width / 2, top + lineHeight * (row + 0.5f))
            x += item.width
            result
        }
    }
    return BlockLayout(textSize, placed)
}
