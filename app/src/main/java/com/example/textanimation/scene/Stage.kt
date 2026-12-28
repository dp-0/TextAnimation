package com.example.textanimation.scene

import kotlin.math.cos
import kotlin.math.sin

/** Weight of the helper lines (ropes, water, impact marks) relative to a letter stroke. */
const val THIN = 0.18f

class Line(val points: List<Pt>, val weight: Float = 1f) {
    val thin get() = weight == THIN
}

class Dot(val centre: Pt, val radius: Float)

internal fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** The kicker, jumper or waiter as a jointed figure. Angles in degrees, lengths in cap heights. */
internal data class Figure(
    val hipX: Float,
    val hipY: Float,
    val torso: Float,
    val torsoLength: Float,
    val stand: Float,
    val standLength: Float,
    val arm: Float,
    val armLength: Float,
    val leg: Float,
    val legLength: Float,
    /** How far up the torso the arm joins: 0 at the hip. */
    val shoulder: Float,
) {
    fun mix(to: Figure, f: Float): Figure {
        fun m(a: Float, b: Float) = a + (b - a) * f
        return Figure(
            m(hipX, to.hipX), m(hipY, to.hipY), m(torso, to.torso), m(torsoLength, to.torsoLength),
            m(stand, to.stand), m(standLength, to.standLength), m(arm, to.arm), m(armLength, to.armLength),
            m(leg, to.leg), m(legLength, to.legLength), m(shoulder, to.shoulder),
        )
    }

    /** Torso, standing leg, arm, free leg. */
    fun limbs(offset: Float): List<List<Pt>> {
        val hip = Pt(offset + hipX, hipY)
        val neck = polar(hip, torso, torsoLength)
        val join = polar(hip, torso, torsoLength * shoulder)
        return listOf(
            listOf(hip, neck),
            listOf(hip, polar(hip, stand, standLength)),
            listOf(join, polar(join, arm, armLength)),
            listOf(hip, polar(hip, leg, legLength)),
        )
    }
}

internal val STANDING = Figure(0.08f, 0.55f, -92f, 0.55f, 100f, 0.47f, 35f, 0.48f, 75f, 0.47f, 0.75f)

/** The figure was posed for a K; narrower and wider letters line up their right edge with it. */
private const val FIGURE_WIDTH = 0.62f

/** How a whole letter is moved: turned about ([pivotX], [pivotY]) after scaling from its foot. */
internal data class Pose(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val degrees: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val weight: Float = 1f,
    val pivotX: Float? = null,
    val pivotY: Float = 0.5f,
) {
    /** Where the point [p] of a letter [width] wide, resting at [left], ends up. */
    fun apply(p: Pt, left: Float, width: Float): Pt {
        val x = width / 2 + (p.x - width / 2) * scaleX
        val y = 1 + (p.y - 1) * scaleY
        val px = pivotX ?: (width / 2)
        val radians = Math.toRadians(degrees.toDouble())
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        val rx = x - px
        val ry = y - pivotY
        return Pt(left + dx + px + rx * c - ry * s, dy + pivotY + rx * s + ry * c)
    }
}

/** One frame being drawn. [progress] runs 0..1 over the clip. */
internal class Stage(
    val rigs: List<Rig>,
    val lefts: List<Float>,
    val width: Float,
    val actor: Int,
    val progress: Float,
) {
    val lines = mutableListOf<Line>()
    val dots = mutableListOf<Dot>()

    val rig get() = rigs[actor]
    val left get() = lefts[actor]
    val centreX get() = left + rig.width / 2

    /** A value that eases between (time, value) keys. */
    fun track(vararg keys: Pair<Float, Float>): Float = blend(keys.asList()) { a, b, f -> a + (b - a) * f }

    fun <T> blend(keys: List<Pair<Float, T>>, mix: (T, T, Float) -> T): T {
        val next = keys.indexOfFirst { it.first >= progress }
        if (next == 0) return keys.first().second
        if (next < 0) return keys.last().second
        val (t0, a) = keys[next - 1]
        val (t1, b) = keys[next]
        return mix(a, b, smooth((progress - t0) / (t1 - t0)))
    }

    fun letter(i: Int, pose: Pose = Pose()) {
        rigs[i].strokes.forEach { stroke ->
            lines += Line(stroke.map { pose.apply(it, lefts[i], rigs[i].width) }, pose.weight)
        }
    }

    /** Every letter but the actor, each moved by [pose]. */
    fun others(pose: (Int) -> Pose = { Pose() }) {
        rigs.indices.filter { it != actor }.forEach { letter(it, pose(it)) }
    }

    /** A head on the actor, unless the letter already has a dot to serve as one. */
    fun head(pose: Pose, size: Float) {
        val points = rig.strokes.flatten()
        val dotted = rig.strokes.any { stroke -> stroke.all { kotlin.math.abs(it.y - stroke[0].y) < 0.05f && it.x == stroke[0].x } }
        if (size <= 0.01f || dotted) return
        val above = Pt(rig.width / 2, points.minOf { it.y } - 0.30f)
        dots += Dot(pose.apply(above, left, rig.width), 0.17f * size)
    }

    /**
     * The actor turned [morph] of the way from its letter into [figure].
     * Each quarter of the letter travels to the nearest limb.
     */
    fun figure(figure: Figure, morph: Float, dx: Float = 0f, dy: Float = 0f, headDx: Float = 0f) {
        val offset = rig.width - FIGURE_WIDTH
        val pose = figure.limbs(offset)
        val strokes = when {
            morph <= 0f -> rig.strokes
            morph >= 1f -> pose
            else -> piecesFor(rig.strokes, STANDING.limbs(offset)).zip(pose) { piece, limb ->
                resample(piece, 16).zip(resample(limb, 16)) { p, q ->
                    Pt(p.x + (q.x - p.x) * morph, p.y + (q.y - p.y) * morph)
                }
            }
        }
        strokes.forEach { stroke -> lines += Line(stroke.map { Pt(left + dx + it.x, dy + it.y) }) }
        if (morph > 0.01f) {
            val neck = polar(pose[0][1], figure.torso, 0.30f)
            dots += Dot(Pt(left + dx + neck.x + headDx, dy + neck.y), 0.19f * morph)
        }
    }

    /** Space the letters before a figure give up, so its head and body fit. */
    fun room(morph: Float) = (maxOf(0f, FIGURE_WIDTH - rig.width) + 0.25f) * morph

    fun thin(vararg points: Pt) {
        lines += Line(points.asList(), THIN)
    }

    /** Short strokes flying out from [centre]. */
    fun burst(centre: Pt, angles: List<Float>, from: Float) {
        angles.forEach { thin(polar(centre, it, from), polar(centre, it, from + 0.20f)) }
    }
}
