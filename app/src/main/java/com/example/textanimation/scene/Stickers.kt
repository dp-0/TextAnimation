package com.example.textanimation.scene

import com.example.textanimation.spec.EmojiMove
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.StickerKind
import com.example.textanimation.spec.id
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val STICKER_LOOP_MS = 1200L

private const val STROKE = 0.06f
private const val HEAD = 0.12f
private const val ARM = 0.17f
private const val LEG = 0.19f
private const val EMOJI_SIZE = 0.85f

class EmojiDraw(val text: String, val centre: Pt, val size: Float, val degrees: Float)

/** One sticker at one moment, in pixels. */
class StickerFrame(val lines: List<Line>, val dots: List<Dot>, val emoji: EmojiDraw?, val stroke: Float)

private fun side(sticker: Sticker, width: Int, height: Int) = (sticker.size * min(width, height)).toFloat()

/** Index of the topmost sticker under the point, or null. */
fun stickerAt(stickers: List<Sticker>, x: Float, y: Float, width: Int, height: Int): Int? =
    stickers.indices.lastOrNull {
        val sticker = stickers[it]
        val half = side(sticker, width, height) / 2
        abs(x - (sticker.x * width).toFloat()) <= half && abs(y - (sticker.y * height).toFloat()) <= half
    }

fun stickerFrame(sticker: Sticker, timeMs: Long, width: Int, height: Int): StickerFrame {
    val side = side(sticker, width, height)
    val centre = Pt((sticker.x * width).toFloat(), (sticker.y * height).toFloat())
    val phase = (timeMs % STICKER_LOOP_MS) / STICKER_LOOP_MS.toFloat()
    val wave = sin(2 * PI * phase).toFloat()
    // Twice a loop, and starting at its peak.
    val beat = cos(4 * PI * phase).toFloat()

    if (sticker.kind == StickerKind.EMOJI) {
        var x = centre.x
        var y = centre.y
        var size = side * EMOJI_SIZE
        var degrees = 0f
        when (EmojiMove.entries.firstOrNull { it.id == sticker.move }) {
            EmojiMove.BOUNCE -> y -= side * 0.25f * abs(wave)
            EmojiMove.SPIN -> degrees = 360f * phase
            EmojiMove.PULSE -> size *= 0.85f + 0.15f * wave
            EmojiMove.SHAKE -> x += side * 0.08f * beat
            EmojiMove.STILL, null -> Unit
        }
        return StickerFrame(emptyList(), emptyList(), EmojiDraw(sticker.emoji, Pt(x, y), size, degrees), side * STROKE)
    }
    val move = StickMove.entries.firstOrNull { it.id == sticker.move } ?: StickMove.WAVE
    val (lines, head) = stickMan(move, wave, beat)
    val mirror = if (sticker.flipped) -1f else 1f
    fun pixel(p: Pt) = Pt(centre.x + p.x * mirror * side, centre.y + p.y * side)
    return StickerFrame(
        lines.map { points -> Line(points.map(::pixel)) },
        listOf(Dot(pixel(head), HEAD * side)),
        null,
        side * STROKE,
    )
}

/** The angles of a limb's two halves; 0 points right and 90 down. */
private class Limb(val upper: Float, val lower: Float) {
    fun from(joint: Pt, length: Float): List<Pt> {
        val middle = polar(joint, upper, length)
        return listOf(joint, middle, polar(middle, lower, length))
    }
}

/** Limb lines and the head's centre, in a box running from -0.5 to 0.5 with the figure facing right. */
private fun stickMan(move: StickMove, wave: Float, beat: Float): Pair<List<List<Pt>>, Pt> {
    var dx = 0f
    var dy = 0f
    var sway = 0f
    var hipY = 0.12f
    var leftArm = Limb(120f, 100f)
    var rightArm = Limb(60f, 80f)
    var leftLeg = Limb(105f, 95f)
    var rightLeg = Limb(75f, 85f)
    when (move) {
        StickMove.WAVE -> rightArm = Limb(-30f, -90f + 35f * beat)
        StickMove.DANCE -> {
            dx = 0.06f * wave
            dy = -0.04f * abs(wave)
            leftArm = Limb(200f + 30f * wave, 260f + 30f * wave)
            rightArm = Limb(-20f + 30f * wave, -80f + 30f * wave)
            leftLeg = Limb(105f + 10f * wave, 95f)
            rightLeg = Limb(75f + 10f * wave, 85f)
        }
        StickMove.RUN -> {
            dy = -0.03f * abs(wave)
            leftLeg = Limb(90f + 40f * wave, 120f + 40f * wave + 20f * abs(wave))
            rightLeg = Limb(90f - 40f * wave, 120f - 40f * wave + 20f * abs(wave))
            leftArm = Limb(90f - 45f * wave, 30f - 45f * wave)
            rightArm = Limb(90f + 45f * wave, 30f + 45f * wave)
        }
        StickMove.JUMP -> {
            val air = max(0f, wave)
            val crouch = max(0f, -wave)
            dy = -0.2f * air + 0.05f * crouch
            leftArm = Limb(120f + 100f * air, 100f + 150f * air)
            rightArm = Limb(60f - 100f * air, 80f - 150f * air)
            leftLeg = Limb(105f + 30f * crouch, 95f - 30f * crouch)
            rightLeg = Limb(75f - 30f * crouch, 85f + 30f * crouch)
        }
        StickMove.POINT -> rightArm = Limb(-5f + 8f * wave, -5f + 8f * wave)
        StickMove.CLAP -> {
            val open = (1f + beat) / 2
            leftArm = Limb(130f, -50f - 60f * open)
            rightArm = Limb(50f, 230f + 60f * open)
        }
        StickMove.SIT -> {
            sway = 0.03f * wave
            hipY = 0.18f
            leftLeg = Limb(5f, 90f + 15f * wave)
            rightLeg = Limb(-5f, 90f - 15f * wave)
        }
    }
    val neck = Pt(dx + sway, -0.19f + dy)
    val shoulder = Pt(neck.x, neck.y + 0.04f)
    val hip = Pt(dx, hipY + dy)
    val lines = listOf(
        listOf(neck, hip),
        leftArm.from(shoulder, ARM),
        rightArm.from(shoulder, ARM),
        leftLeg.from(hip, LEG),
        rightLeg.from(hip, LEG),
    )
    return lines to Pt(neck.x, neck.y - HEAD)
}
