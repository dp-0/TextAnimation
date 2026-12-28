package com.example.textanimation.scene

import com.example.textanimation.spec.EmojiMove
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.StickerKind
import com.example.textanimation.spec.id
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val W = 1000
private const val H = 1000

class StickersTest {
    private val men = StickMove.entries.map { Sticker(StickerKind.STICKMAN, it.id, y = 0.5, size = 0.4) }
    private val emojis = EmojiMove.entries.map { Sticker(StickerKind.EMOJI, it.id, "x", y = 0.5, size = 0.4) }

    private fun pose(sticker: Sticker, time: Long): List<Float> {
        val frame = stickerFrame(sticker, time, W, H)
        return frame.lines.flatMap { line -> line.points.flatMap { listOf(it.x, it.y) } } +
            frame.dots.flatMap { listOf(it.centre.x, it.centre.y, it.radius) } +
            listOfNotNull(frame.emoji).flatMap { listOf(it.centre.x, it.centre.y, it.size, it.degrees) }
    }

    @Test fun everyMoveRepeatsEachLoop() {
        for (sticker in men + emojis) assertEquals(sticker.move, pose(sticker, 250), pose(sticker, 250 + STICKER_LOOP_MS))
    }

    @Test fun movesActuallyMove() {
        for (sticker in men + emojis) {
            if (sticker.move == EmojiMove.STILL.id) assertEquals(pose(sticker, 0), pose(sticker, 300))
            else assertNotEquals(sticker.move, pose(sticker, 0), pose(sticker, 300))
        }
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
}
