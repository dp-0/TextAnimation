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
    @Test fun anyCaseAndLaterWords() = assertEquals(2, buildScene("ik Kick")!!.scene!!.actorIndex)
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
        // The I leans, so measure it at its middle, the height the leg reaches.
        val targetMiddle = last.lines[4].points.map { it.x }.average().toFloat()
        assertTrue("$footX $targetMiddle", footX + STROKE_WIDTH < targetMiddle)
    }
    @Test fun sceneIsSuggestedFirst() = assertEquals("kick", suggest("KICK").first().presetId)
}
