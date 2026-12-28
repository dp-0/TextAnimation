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
        assertNull(buildScene("kick é"))
        assertNull(buildScene("kite"))
        assertNull(buildScene("kick the football far away"))
    }
    @Test fun wordFormsAndPunctuationCount() {
        for (text in listOf("kicks", "Kicked!", "KICKING", "kick the ball")) {
            assertEquals(text, emptyList<String>(), validateSpec(buildScene(text)!!))
        }
    }
    @Test fun everyLetterHasARig() = (('A'..'Z') + ('a'..'z') + ('0'..'9')).forEach {
        assertTrue("$it", rigFor(it.toString()) != null)
    }
    @Test fun anyLetterWithANeighbourCanKick() {
        val ball = buildScene("kick ball")!!
        assertEquals(listOf(0, 1, 2, 4, 5, 6), kickActors(ball))
        for (actor in kickActors(ball)) {
            val chosen = ball.copy(scene = Scene("kick", actor))
            assertEquals(emptyList<String>(), validateSpec(chosen))
            for (time in listOf(0L, 750L, 3000L)) {
                val points = sceneFrame(chosen, time).lines.flatMap { it.points }
                assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
            }
        }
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
