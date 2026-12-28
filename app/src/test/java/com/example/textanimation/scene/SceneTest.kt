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
    private fun actorLetter(text: String) = buildScene(text)!!.let { it.units[it.scene!!.actorIndex].text }

    @Test fun kickIsAValidScene() {
        assertEquals(Scene("kick", 0), spec.scene)
        assertEquals(emptyList<String>(), validateSpec(spec))
    }
    @Test fun undrawnLettersOrNoActionWordGiveNothing() {
        assertNull(buildScene("kick é"))
        assertNull(buildScene("kite"))
        assertNull(buildScene("kick the football far away"))
    }
    @Test fun everyActionIsFoundByItsWord() {
        val words = mapOf(
            "kicks" to "kick", "JUMP!" to "jump", "diving" to "dive", "slide" to "slide", "killed" to "fall",
            "bounce" to "bounce", "loud" to "grow", "slim" to "slim", "skipping" to "skip", "wait..." to "wait",
        )
        for ((text, action) in words) {
            val built = buildScene(text)!!
            assertEquals(text, action, built.scene!!.actionId)
            assertEquals(text, emptyList<String>(), validateSpec(built))
        }
    }
    @Test fun theBestLetterIsCast() {
        assertEquals("m", actorLetter("jump"))
        assertEquals("i", actorLetter("dive"))
        assertEquals("o", actorLetter("bounce"))
        assertEquals("t", actorLetter("wait"))
        assertEquals("p", actorLetter("skipping"))
        assertEquals("M", actorLetter("ok JUMP"))
    }
    @Test fun anyActionCanBeForcedOnAnyText() {
        for (action in SceneAction.entries) {
            val forced = buildScene("Hello", action = action)!!
            for (actor in actorsFor(action, forced)) {
                val chosen = forced.copy(scene = Scene(action.id, actor))
                assertEquals(emptyList<String>(), validateSpec(chosen))
                for (time in 0L..3000L step 100) {
                    val frame = sceneFrame(chosen, time)
                    val points = frame.lines.flatMap { it.points } + frame.dots.map { it.centre }
                    assertTrue("$action $actor $time", points.all { it.x.isFinite() && it.y.isFinite() })
                }
            }
        }
    }
    @Test fun everyLetterHasARig() = (('A'..'Z') + ('a'..'z') + ('0'..'9')).forEach {
        assertTrue("$it", rigFor(it.toString()) != null)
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
