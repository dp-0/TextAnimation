package com.example.textanimation.scene

import kotlin.math.cos
import kotlin.math.sin

/** A point in cap heights: x to the right, y down, 0 at the top of a capital and 1 at its foot. */
data class Pt(val x: Float, val y: Float)

/** The point [length] from [from] at [degrees]: 0 points right, 90 down, -90 up. */
fun polar(from: Pt, degrees: Float, length: Float): Pt {
    val radians = Math.toRadians(degrees.toDouble())
    return Pt(from.x + length * cos(radians).toFloat(), from.y + length * sin(radians).toFloat())
}

/** One of our own letters, as round-ended lines. */
class Rig(val width: Float, val strokes: List<List<Pt>>)

private fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, to: Float, steps: Int = 24) =
    List(steps + 1) {
        val radians = Math.toRadians((from + (to - from) * it / steps).toDouble())
        Pt(cx + rx * cos(radians).toFloat(), cy + ry * sin(radians).toFloat())
    }

private val RIGS = mapOf(
    'K' to Rig(
        0.62f,
        listOf(
            listOf(Pt(0f, 0f), Pt(0f, 1f)),
            listOf(Pt(0f, 0.55f), Pt(0.6f, 0f)),
            listOf(Pt(0f, 0.55f), Pt(0.62f, 1f)),
        ),
    ),
    'I' to Rig(0f, listOf(listOf(Pt(0f, 0f), Pt(0f, 1f)))),
    'C' to Rig(0.72f, listOf(arc(0.43f, 0.5f, 0.43f, 0.5f, 45f, 315f))),
)

/** Null for letters we have not drawn yet. */
fun rigFor(letter: String): Rig? = letter.singleOrNull()?.let { RIGS[it.uppercaseChar()] }
