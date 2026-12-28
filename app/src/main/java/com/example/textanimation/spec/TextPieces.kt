package com.example.textanimation.spec

import java.text.BreakIterator

enum class UnitMode { LETTER, WORD }

data class TextPiece(val text: String, val spaceBefore: Boolean)

fun splitPieces(text: String, mode: UnitMode): List<TextPiece> =
    text.split(Regex("\\s+")).filter { it.isNotEmpty() }.flatMapIndexed { w, word ->
        val parts = if (mode == UnitMode.WORD) listOf(word) else graphemes(word)
        parts.mapIndexed { i, part -> TextPiece(part, spaceBefore = w > 0 && i == 0) }
    }

private fun graphemes(word: String): List<String> {
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(word)
    val result = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        result += word.substring(start, end)
        start = end
        end = iterator.next()
    }
    return result
}
