package com.example.textanimation.render

import com.example.textanimation.analysis.applyPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val measure = { t: String, s: Float -> t.length * s * 0.5f }
    private fun layout(text: String, preset: String = "bounce") =
        layoutUnits(applyPreset(preset, text), 1000, 1000, measure)
    private fun BlockLayout.lines() = items.map { it.centerY }.distinct().size

    @Test fun shortLineIsCentered() {
        val l = layout("ab")
        assertEquals(listOf(470f, 530f), l.items.map { it.centerX })
        assertEquals(listOf(500f, 500f), l.items.map { it.centerY })
    }
    @Test fun wideWordsWrap() = assertEquals(2, layout("aaaaaaaa bbbbbbbb", "slide").lines())
    @Test fun longWordBreaksBetweenLetters() = assertEquals(2, layout("a".repeat(20)).lines())
    @Test fun unbreakableWordShrinks() {
        val l = layout("a".repeat(30), "slide")
        assertTrue(measure("a".repeat(30), l.textSize) <= 900f)
    }
    @Test fun longestTextStaysInside() {
        val l = layout("a".repeat(200))
        assertTrue(l.textSize < 120f)
        assertTrue(l.items.all { it.centerX in 0f..1000f && it.centerY in 0f..1000f })
        assertEquals(200, l.items.size)
    }
}
