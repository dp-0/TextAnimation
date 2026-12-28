package com.example.textanimation.scene

import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationLibraryTest {
    private val characters = ('A'..'Z') + ('a'..'z') + ('0'..'9') + "!?.,'-\":;()".toList()

    private fun frame(spec: AnimationSpec, time: Long) = sceneFrame(spec, time, 1080, 1080)
    private fun points(frame: SceneFrame) = frame.lines.flatMap { it.points }
    private fun pick(text: String) = buildSpec(text)!!.let { text[it.acts[0].letterIndex] to it.acts[0].animationId }

    @Test fun everyCharacterHasAShape() = characters.forEach { assertTrue("$it", rigFor(it.toString()) != null) }

    @Test fun everyAnimationWorksOnEveryCharacter() {
        for (animation in Animation.entries) for (character in characters) {
            val spec = AnimationSpec("a${character}b", listOf(Act(1, animation.id)), 3000)
            for (time in 0L..3000L step 100) {
                val frame = frame(spec, time)
                val all = points(frame) + frame.dots.map { it.centre }
                assertTrue("$animation $character $time", all.all { it.x.isFinite() && it.y.isFinite() })
            }
        }
    }

    @Test fun everyAnimationStartsAndEndsAsPlainText() {
        fun spec(animation: Animation) = AnimationSpec("Nepal", listOf(Act(2, animation.id)), 3000)
        val plain = points(frame(spec(Animation.JUMP), 0))
        for (animation in Animation.entries) for (time in listOf(0L, 3000L)) {
            val frame = frame(spec(animation), time)
            val now = points(frame)
            assertTrue("$animation $time", frame.dots.isEmpty() && frame.lines.none { it.thin })
            assertEquals("$animation $time", plain.size, now.size)
            assertTrue("$animation $time", plain.zip(now).all { (a, b) -> distance(a, b) < 1f })
        }
    }

    @Test fun nepalMakesThePSpinBig() {
        assertEquals('p' to "zoom", pick("Nepal"))
        val spec = buildSpec("Nepal")!!
        fun height(time: Long) = points(frame(spec, time)).let { all -> all.maxOf { it.y } - all.minOf { it.y } }
        assertTrue(height(1500) > 2.5f * height(0))
    }

    @Test fun anyAnimationCanBeAppliedToText() {
        for (animation in Animation.entries) {
            val spec = specWith("Hi Nepal", animation)!!
            assertEquals(listOf(animation.id, animation.id), spec.acts.map { it.animationId })
        }
        assertNull(specWith(" ", Animation.JUMP))
    }

    @Test fun neighbouringSuggestionsMoveDifferentLetters() {
        val moved = (0..4).map { specWith("Nepal!", Animation.JUMP, turn = it)!!.acts.single().letterIndex }
        assertEquals(listOf(0, 1, 2, 3, 4), moved)
    }

    @Test fun aWordThatNamesAnAnimationGetsIt() {
        assertEquals("jump", pick("jump").second)
        assertEquals('k' to "kick", pick("kick"))
        assertEquals("swing", pick("Swing!").second)
    }

    @Test fun aSentenceStaysWholeAndEveryWordMoves() {
        val spec = buildSpec("I love my country Nepal")!!
        assertTrue(spec.scenes.isEmpty())
        assertEquals(listOf("I love my country Nepal"), shotsOf(spec).map { it.spec.text })
        assertEquals(5, spec.acts.size)
        assertEquals(5450, spec.durationMs) // 23 characters typed, then the last letter's move.
    }

    @Test fun onlyPunctuationOrANewLineStartsANewPart() {
        val spec = buildSpec("Hello my friend, I am here.\nBye now")!!
        assertEquals(listOf("Hello my friend,", "I am here.", "Bye now"), shotsOf(spec).map { it.spec.text })
        assertEquals(listOf(0L, 4400L, 7900L), shotsOf(spec).map { it.startMs })
    }

    @Test fun eachSceneIsShownAloneAndCanBeTapped() {
        val spec = buildSpec("country Hi")!!.copy(scenes = listOf(Scene(1, 1), Scene(1, 1)))
        // "Hi" fills the canvas in the second half; its H is left of the middle and starts at position 8.
        assertEquals(8, letterAt(spec, 480f, 540f, 1080, 1080, spec.durationMs - 1))
    }

    @Test fun tappingALetterFindsIt() {
        // "Hi" centred on a 1080 canvas: H left of the middle, I right of it, both across y = 540.
        val spec = buildSpec("Hi")!!
        assertEquals(0, letterAt(spec, 480f, 540f, 1080, 1080))
        assertEquals(1, letterAt(spec, 610f, 540f, 1080, 1080))
        assertNull(letterAt(spec, 5f, 5f, 1080, 1080))
    }

    @Test fun severalLettersTakeTurns() {
        val spec = AnimationSpec("Hi", listOf(Act(0, "jump"), Act(1, "spin")), 6000)
        val rest = points(frame(spec, 0))
        for (middle in listOf(1200L, 4200L)) assertTrue(points(frame(spec, middle)) != rest)
        assertTrue(points(frame(spec.copy(acts = emptyList()), 3000)).isNotEmpty())
    }

    @Test fun sentencesOverThreeWordsTypeInByDefault() {
        assertTrue(!buildSpec("one two three")!!.typewriter)
        assertTrue(buildSpec("one two three four")!!.typewriter)
    }

    @Test fun aLetterMovesAsSoonAsItIsTyped() {
        val plain = buildSpec("Hi Nepal")!!
        val typed = plain.withTypewriter(true)
        assertEquals(3200, typed.durationMs)
        assertEquals(1, frame(typed, 0).lines.size) // Only the cursor.
        assertTrue(frame(typed, 600).lines.size < frame(plain, 0).lines.size) // Still typing...
        val still = typed.copy(acts = emptyList())
        fun highest(spec: AnimationSpec) = points(frame(spec, 600)).minOf { it.y }
        assertTrue(highest(typed) < highest(still)) // ...with the i already stretching above the rest.
        assertEquals(frame(plain, 6000).lines.size, frame(typed, 3200).lines.size)
    }

    @Test fun longTextStaysOnTheCanvas() {
        val spec = buildSpec("the quick brown fox jumps over the lazy dog ".repeat(4).trim())!!
        assertTrue(points(frame(spec, spec.durationMs)).all { it.x in 0f..1080f && it.y in 0f..1080f })
    }

    @Test fun whatCannotBeDrawnGivesNothing() {
        assertNull(buildSpec("  "))
        assertNull(buildSpec("नेपाल"))
        assertNull(buildSpec("a".repeat(201)))
        assertEquals("It's...", buildSpec("It’s…")!!.text)
    }
}
