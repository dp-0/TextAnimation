package com.example.textanimation.scene

/** The kicker as a jointed figure. Angles in degrees, lengths in cap heights. */
private class Figure(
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
}

private val STANDING = Figure(0.08f, 0.55f, -92f, 0.55f, 100f, 0.47f, 35f, 0.48f, 75f, 0.47f, 0.75f)
private val WINDUP = Figure(0.02f, 0.55f, -68f, 0.55f, 88f, 0.46f, 172f, 0.50f, 142f, 0.55f, 0.75f)
private val STRIKE = Figure(0.24f, 0.53f, -132f, 0.56f, 101f, 0.50f, 325f, 0.50f, -4f, 0.72f, 0.70f)
private val HELD = Figure(0.22f, 0.54f, -128f, 0.56f, 100f, 0.49f, 322f, 0.50f, -2f, 0.70f, 0.70f)

private class Key<T>(val at: Float, val value: T)

private val KICKER = listOf(
    Key(0.32f, STANDING), Key(0.48f, WINDUP),
    Key(0.57f, STRIKE), Key(0.72f, HELD), Key(1f, HELD),
)

private class Move(val dx: Float = 0f, val dy: Float = 0f, val degrees: Float = 0f) {
    fun mix(to: Move, f: Float) =
        Move(dx + (to.dx - dx) * f, dy + (to.dy - dy) * f, degrees + (to.degrees - degrees) * f)
}

/** The letter that gets kicked. */
private val TARGET = listOf(
    Key(0f, Move()), Key(0.555f, Move()), Key(0.63f, Move(0.34f, -0.34f, 42f)),
    Key(0.73f, Move(0.22f, 0f, 22f)), Key(0.82f, Move(0.19f, 0f, 14f)), Key(1f, Move(0.19f, 0f, 14f)),
)

/** Letters after the target get nudged along. */
private val BEHIND = listOf(
    Key(0f, Move()), Key(0.565f, Move()), Key(0.63f, Move(0.20f)),
    Key(0.76f, Move(0.11f)), Key(1f, Move(0.11f)),
)

private fun <T> sample(keys: List<Key<T>>, progress: Float, mix: (T, T, Float) -> T): T {
    val next = keys.indexOfFirst { it.at >= progress }
    if (next <= 0) return if (next == 0) keys.first().value else keys.last().value
    val a = keys[next - 1]
    val b = keys[next]
    val t = (progress - a.at) / (b.at - a.at)
    return mix(a.value, b.value, t * t * (3 - 2 * t))
}

// The letter turns into the figure between these two moments.
private const val MORPH_FROM = 0.18f
private const val MORPH_TO = 0.32f

/** The figure was posed for a K; narrower and wider letters line up their right edge with it. */
private const val FIGURE_WIDTH = 0.62f

private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private fun limbs(f: Figure, offset: Float): List<List<Pt>> {
    val hip = Pt(offset + f.hipX, f.hipY)
    val neck = polar(hip, f.torso, f.torsoLength)
    val shoulder = polar(hip, f.torso, f.torsoLength * f.shoulder)
    return listOf(
        listOf(hip, neck),
        listOf(hip, polar(hip, f.stand, f.standLength)),
        listOf(shoulder, polar(shoulder, f.arm, f.armLength)),
        listOf(hip, polar(hip, f.leg, f.legLength)),
    )
}

private const val HEAD_RADIUS = 0.19f
private const val HEAD_GAP = 0.30f
private val IMPACT_ANGLES = listOf(-125f, -95f, -65f, -30f, 30f, 65f, 95f, 125f)

/** [lefts] are the letters' resting x positions; [progress] runs 0..1 over the clip. */
internal fun kickFrame(rigs: List<Rig>, lefts: List<Float>, actor: Int, progress: Float): Pair<List<Line>, List<Dot>> {
    val lines = mutableListOf<Line>()
    val dots = mutableListOf<Dot>()
    val morph = smooth((progress - MORPH_FROM) / (MORPH_TO - MORPH_FROM))
    // Letters before the kicker step back to make room for its head and body.
    val room = (maxOf(0f, FIGURE_WIDTH - rigs[actor].width) + 0.25f) * morph
    rigs.forEachIndexed { i, rig ->
        val left = lefts[i]
        if (i == actor) {
            val offset = rig.width - FIGURE_WIDTH
            val figure = sample(KICKER, progress, Figure::mix)
            val pose = limbs(figure, offset)
            val strokes = when {
                morph <= 0f -> rig.strokes
                morph >= 1f -> pose
                else -> {
                    val from = piecesFor(rig.strokes, limbs(STANDING, offset))
                    from.zip(pose) { piece, limb ->
                        resample(piece, 16).zip(resample(limb, 16)) { p, q ->
                            Pt(p.x + (q.x - p.x) * morph, p.y + (q.y - p.y) * morph)
                        }
                    }
                }
            }
            strokes.forEach { stroke -> lines += Line(stroke.map { Pt(left + it.x, it.y) }) }
            if (morph > 0.01f) {
                val (hip, neck) = pose[0]
                val head = polar(neck, figure.torso, HEAD_GAP)
                dots += Dot(Pt(left + head.x, head.y), HEAD_RADIUS * morph)
            }
        } else {
            val move = when {
                i == actor + 1 -> sample(TARGET, progress, Move::mix)
                i > actor + 1 -> sample(BEHIND, progress, Move::mix)
                else -> Move(-room)
            }
            val centre = Pt(rig.width / 2, 0.5f)
            rig.strokes.forEach { stroke ->
                lines += Line(stroke.map { p ->
                    val turned = turn(p, centre, move.degrees)
                    Pt(left + move.dx + turned.x, move.dy + turned.y)
                })
            }
        }
    }
    if (progress in 0.565f..0.73f) {
        val spread = (progress - 0.565f) / 0.165f
        val centre = Pt(lefts[actor + 1] - 0.10f, 0.52f)
        IMPACT_ANGLES.forEach { angle ->
            val from = 0.62f + 0.22f * spread
            lines += Line(listOf(polar(centre, angle, from), polar(centre, angle, from + 0.20f)), thin = true)
        }
    }
    return lines to dots
}

private fun turn(p: Pt, around: Pt, degrees: Float): Pt {
    val radians = Math.toRadians(degrees.toDouble())
    val x = p.x - around.x
    val y = p.y - around.y
    val cos = kotlin.math.cos(radians).toFloat()
    val sin = kotlin.math.sin(radians).toFloat()
    return Pt(around.x + x * cos - y * sin, around.y + x * sin + y * cos)
}
