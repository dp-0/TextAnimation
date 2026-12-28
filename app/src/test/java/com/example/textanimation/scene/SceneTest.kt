package com.example.textanimation.scene

import com.example.textanimation.analysis.suggest
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneTest {
    private val spec = buildScene("KICK")!!

    @Test fun kickIsAValidScene() {
        assertEquals(Scene("kick", 0), spec.scene)
        assertEquals(emptyList<String>(), validateSpec(spec))
    }
    @Test fun anyCaseAndLaterWords() = assertEquals(1, buildScene("ik Kick")?.scene?.actorIndex?.minus(1))
    @Test fun undrawnLettersOrNoKickGiveNothing() {
        assertNull(buildScene("KITE"))
        assertNull(buildScene("kick!"))
        assertNull(buildScene("ick"))
    }
    @Test fun startsAsPlainLetters() {
        val first = sceneFrame(spec, 0)
        assertTrue(first.dots.isEmpty())
        assertTrue(first.lines.none { it.thin })
    }
    @Test fun endsAsAKickerClearOfItsTarget() {
        val last = sceneFrame(spec, spec.durationMs)
        assertEquals(1, last.dots.size)
        val footX = last.lines[3].points.last().x
        val targetLeft = last.lines[4].points.minOf { it.x }
        assertTrue("$footX $targetLeft", footX + STROKE_WIDTH < targetLeft)
    }
    @Test fun sceneIsSuggestedFirst() = assertEquals("kick", suggest("KICK").first().presetId)
}
