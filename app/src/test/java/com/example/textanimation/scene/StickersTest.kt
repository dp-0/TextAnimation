package com.example.textanimation.scene

import com.example.textanimation.editor.withFigure
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.id
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val W = 1000
private const val H = 1000

class StickersTest {
    private val men = StickMove.entries.map { Sticker(it.id, y = 0.5, size = 0.4) }

    private fun pose(sticker: Sticker, time: Long): List<Float> {
        val frame = stickerFrame(sticker, time, W, H)
        return frame.lines.flatMap { line -> line.points.flatMap { listOf(it.x, it.y) } } +
            frame.dots.flatMap { listOf(it.centre.x, it.centre.y, it.radius) }
    }

    @Test fun everyMoveRepeatsEachLoop() {
        for (sticker in men) assertEquals(sticker.move, pose(sticker, 250), pose(sticker, 250 + STICKER_LOOP_MS))
    }

    @Test fun movesActuallyMove() {
        for (sticker in men) assertNotEquals(sticker.move, pose(sticker, 0), pose(sticker, 300))
    }

    @Test fun posesStayNearTheBox() {
        // The box runs from 300 to 700; a quarter of a side outside it is allowed.
        for (sticker in men) for (time in 0 until STICKER_LOOP_MS step 50) {
            val points = stickerFrame(sticker, time, W, H).lines.flatMap { it.points }
            assertTrue(sticker.move, points.all { it.x in 200f..800f && it.y in 200f..800f })
        }
    }

    @Test fun flippedMirrorsAroundTheCentre() {
        val man = men.first()
        val plain = stickerFrame(man, 100, W, H).lines.flatMap { it.points }
        val flipped = stickerFrame(man.copy(flipped = true), 100, W, H).lines.flatMap { it.points }
        for ((a, b) in plain.zip(flipped)) {
            assertEquals(1000f - a.x, b.x, 0.01f)
            assertEquals(a.y, b.y, 0.01f)
        }
    }

    @Test fun topmostStickerWins() {
        val two = listOf(men[0], men[1])
        assertEquals(1, stickerAt(two, 500f, 500f, W, H))
        assertNull(stickerAt(two, 50f, 50f, W, H))
    }

    @Test fun everyLetterAnimationMovesTheStickManThenRests() {
        for (animation in Animation.entries) {
            val man = men.first().copy(animation = animation.id)
            val rest = pose(man, 0)
            fun atRest(time: Long) = pose(man, time).let { now ->
                now.size == rest.size && now.zip(rest).all { (a, b) -> abs(a - b) < 0.5f }
            }
            assertTrue(animation.id, listOf(500L, 900L).any { !atRest(it) })
            assertTrue(animation.id, atRest(STICKER_PLAY_MS))
            assertTrue(animation.id, atRest(STICKER_REPEAT_MS))
        }
    }

    @Test fun theHeadFollowsTheBody() {
        val man = men.first().copy(animation = "jump")
        val rest = stickerFrame(man, 0, W, H).dots.single().centre.y
        assertTrue(stickerFrame(man, STICKER_PLAY_MS / 2, W, H).dots.single().centre.y < rest - 50)
    }

    @Test fun aStickManInTheTextTakesItsTurn() {
        val spec = buildSpec("Hi")!!.withFigure(0, "wave", "jump")
        fun head(time: Long) = sceneFrame(spec, time, W, H).dots.single().centre.y
        assertTrue(head(1500) < head(0))
    }
}
