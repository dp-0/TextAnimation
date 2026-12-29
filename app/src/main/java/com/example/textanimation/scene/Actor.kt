package com.example.textanimation.scene

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Weight of helper lines (ropes, water, marks) relative to a letter stroke. */
const val THIN = 0.18f

class Line(val points: List<Pt>, val weight: Float = 1f) {
    val thin get() = weight == THIN
}

class Dot(val centre: Pt, val radius: Float)

internal fun distance(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

private fun length(line: List<Pt>) = line.zipWithNext { a, b -> distance(a, b) }.sum()

/** [count] points spread evenly along [line], so that it can bend. */
private fun resample(line: List<Pt>, count: Int): List<Pt> {
    val total = length(line)
    return List(count) { i ->
        var remaining = total * i / (count - 1)
        var segment = 0
        while (segment < line.size - 2 && remaining > distance(line[segment], line[segment + 1])) {
            remaining -= distance(line[segment], line[segment + 1])
            segment++
        }
        val a = line[segment]
        val b = line[segment + 1]
        val span = distance(a, b)
        val f = if (span == 0f) 0f else (remaining / span).coerceAtMost(1f)
        Pt(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    }
}

/** How a letter that is not acting is moved aside. */
internal class Nudge(val dx: Float = 0f, val dy: Float = 0f, val degrees: Float = 0f)

/**
 * The letter being animated, in cap heights with x = 0 at its left edge.
 * [viewCentre], [viewWidth] and [viewHeight] describe the whole canvas in the same units.
 */
internal class Actor(rig: Rig, val viewCentre: Pt, val viewWidth: Float, val viewHeight: Float) {
    private val head = rig.head
    private val thickness = rig.weight
    private val strokes = rig.strokes.map { if (length(it) > 0.05f) resample(it, 33) else it }
    val width = rig.width
    val top = min(strokes.minOf { stroke -> stroke.minOf { it.y } }, head?.let { it.centre.y - it.radius } ?: Float.MAX_VALUE)
    val foot = strokes.maxOf { stroke -> stroke.maxOf { it.y } }
    val height = max(foot - top, 0.01f)
    val centreX = width / 2
    val centreY = (top + foot) / 2

    val lines = mutableListOf<Line>()
    val dots = mutableListOf<Dot>()

    /** Space the rest of the line gives up on each side. */
    var roomLeft = 0f
    var roomRight = 0f

    /** 0..1: how far every other letter is pushed off the canvas. */
    var clear = 0f

    /** Extra motion for the letter right after this one. */
    var next = Nudge()

    fun room(left: Float, right: Float = left) {
        roomLeft = left
        roomRight = right
    }

    /** Scales about ([px], [py]), turns about the same point, then moves. */
    fun transform(
        dx: Float = 0f,
        dy: Float = 0f,
        degrees: Float = 0f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        px: Float = centreX,
        py: Float = centreY,
    ): (Pt) -> Pt {
        val radians = Math.toRadians(degrees.toDouble())
        val c = cos(radians).toFloat()
        val s = sin(radians).toFloat()
        return { p ->
            val x = (p.x - px) * scaleX
            val y = (p.y - py) * scaleY
            Pt(px + dx + x * c - y * s, py + dy + x * s + y * c)
        }
    }

    /** Draws the letter's own strokes (and head), each point passed through [change]. */
    fun draw(weight: Float = 1f, change: (Pt) -> Pt = { it }) {
        strokes.forEach { lines += Line(it.map(change), weight * thickness) }
        head?.let {
            val centre = change(it.centre)
            // The head swells and shrinks with the body around it.
            val across = distance(centre, change(Pt(it.centre.x + it.radius, it.centre.y)))
            val down = distance(centre, change(Pt(it.centre.x, it.centre.y + it.radius)))
            dots += Dot(centre, (across + down) / 2)
        }
    }

    fun line(vararg points: Pt, weight: Float = THIN) {
        lines += Line(points.asList(), weight)
    }

    /** Short strokes flying out from [centre]. */
    fun burst(centre: Pt, angles: List<Float>, from: Float) {
        angles.forEach { line(polar(centre, it, from), polar(centre, it, from + 0.22f)) }
    }

    /** The point of the letter closest to ([x], [y]), where a limb or wing joins it. */
    fun joint(x: Float, y: Float): Pt = strokes.flatten().minBy { distance(it, Pt(x, y)) }
}
