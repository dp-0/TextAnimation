package com.example.textanimation.spec

import com.example.textanimation.spec.UnitMode.LETTER
import com.example.textanimation.spec.UnitMode.WORD
import org.junit.Assert.assertEquals
import org.junit.Test

class TextPiecesTest {
    private fun texts(s: String, m: UnitMode) = splitPieces(s, m).map { it.text }

    @Test fun letters() = assertEquals(listOf("S", "T", "O", "P"), texts("STOP", LETTER))
    @Test fun spacesBecomeFlags() =
        assertEquals(listOf(TextPiece("a", false), TextPiece("b", true)), splitPieces(" a  b ", LETTER))
    @Test fun words() = assertEquals(listOf("go", "now"), texts("go\nnow", WORD))
    @Test fun emojiStaysWhole() = assertEquals(listOf("👍🏽", "o"), texts("👍🏽o", LETTER))
    @Test fun nepaliMarksStayAttached() = assertEquals(listOf("कि"), texts("कि", LETTER))
    @Test fun blankIsEmpty() = assertEquals(emptyList<TextPiece>(), splitPieces("   ", WORD))
}
