package com.example.textanimation.scene

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal fun Stage.play(action: SceneAction) = when (action) {
    SceneAction.KICK -> kick()
    SceneAction.JUMP -> jump()
    SceneAction.DIVE -> dive()
    SceneAction.SLIDE -> slide()
    SceneAction.FALL -> fall()
    SceneAction.BOUNCE -> bounce()
    SceneAction.GROW -> grow()
    SceneAction.SLIM -> slim()
    SceneAction.SKIP -> skip()
    SceneAction.WAIT -> waitFor()
}

private val WINDUP = Figure(0.02f, 0.55f, -68f, 0.55f, 88f, 0.46f, 172f, 0.50f, 142f, 0.55f, 0.75f)
private val STRIKE = Figure(0.24f, 0.53f, -132f, 0.56f, 101f, 0.50f, 325f, 0.50f, -4f, 0.72f, 0.70f)
private val HELD = Figure(0.22f, 0.54f, -128f, 0.56f, 100f, 0.49f, 322f, 0.50f, -2f, 0.70f, 0.70f)
private val CROUCH = Figure(0.05f, 0.72f, -72f, 0.50f, 150f, 0.34f, 150f, 0.45f, 35f, 0.34f, 0.75f)
private val LEAP = Figure(0.08f, 0.50f, -88f, 0.55f, 120f, 0.48f, 210f, 0.50f, 55f, 0.48f, 0.80f)
private val IDLE = Figure(0.08f, 0.55f, -94f, 0.55f, 98f, 0.47f, 130f, 0.34f, 78f, 0.47f, 0.75f)

private fun Stage.kick() {
    val morph = smooth((progress - 0.18f) / 0.14f)
    val figure = blend(
        listOf(0.32f to STANDING, 0.48f to WINDUP, 0.57f to STRIKE, 0.72f to HELD, 1f to HELD),
        Figure::mix,
    )
    rigs.indices.forEach { i ->
        when {
            i == actor -> figure(figure, morph)
            i < actor -> letter(i, Pose(dx = -room(morph)))
            // The kicked letter flies and settles leaning; the ones behind are nudged along.
            i == actor + 1 -> letter(
                i,
                Pose(
                    dx = track(0.555f to 0f, 0.63f to 0.34f, 0.73f to 0.22f, 0.82f to 0.19f),
                    dy = track(0.555f to 0f, 0.63f to -0.34f, 0.73f to 0f),
                    degrees = track(0.555f to 0f, 0.63f to 42f, 0.73f to 22f, 0.82f to 14f),
                ),
            )
            else -> letter(i, Pose(dx = track(0.565f to 0f, 0.63f to 0.20f, 0.76f to 0.11f)))
        }
    }
    if (progress in 0.565f..0.73f) {
        val spread = (progress - 0.565f) / 0.165f
        burst(
            Pt(lefts[actor + 1] - 0.10f, 0.52f),
            listOf(-125f, -95f, -65f, -30f, 30f, 65f, 95f, 125f),
            0.62f + 0.22f * spread,
        )
    }
}

private fun Stage.jump() {
    val morph = smooth((progress - 0.15f) / 0.15f)
    others { if (it < actor) Pose(dx = -room(morph)) else Pose() }
    val figure = blend(
        listOf(0.30f to STANDING, 0.42f to CROUCH, 0.55f to LEAP, 0.68f to LEAP, 0.78f to CROUCH, 0.88f to STANDING),
        Figure::mix,
    )
    val dy = track(0.42f to 0f, 0.60f to -1.15f, 0.78f to 0f)
    figure(figure, morph, dy = dy)
    if (progress > 0.42f && progress < 0.62f) {
        for (x in listOf(-0.04f, 0.20f, 0.44f)) thin(Pt(left + x, dy + 1.18f), Pt(left + x, dy + 1.42f))
    }
}

private fun Stage.waitFor() {
    val morph = smooth((progress - 0.15f) / 0.15f)
    others { if (it < actor) Pose(dx = -room(morph)) else Pose() }
    var figure = blend(listOf(0.30f to STANDING, 0.42f to IDLE), Figure::mix)
    var look = 0f
    if (progress > 0.42f) {
        val since = (progress - 0.42f) * Math.PI.toFloat()
        figure = figure.copy(leg = 78f - 22f * max(0f, sin(since * 14))) // Foot tap.
        look = 0.07f * sin(since * 5) // Looking about.
    }
    figure(figure, morph, headDx = look)
    listOf(0.55f, 0.68f, 0.81f).forEachIndexed { i, at ->
        if (progress > at) {
            val x = centreX + 0.45f + i * 0.2f
            lines += Line(listOf(Pt(x, -0.42f), Pt(x + 0.01f, -0.42f)), 0.6f)
        }
    }
}

private fun Stage.dive() {
    others()
    val pose = Pose(
        dx = track(0.15f to 0f, 0.32f to -0.9f, 0.50f to -0.45f, 0.66f to 0f),
        dy = track(0.15f to 0f, 0.32f to -1.3f, 0.50f to -1.7f, 0.66f to 0.55f, 0.72f to 1.25f, 0.84f to 0f),
        // Head first into the water, then surfaces upright.
        degrees = if (progress > 0.72f) 0f else track(0.15f to 0f, 0.32f to 45f, 0.50f to 120f, 0.66f to 180f),
    )
    letter(actor, pose)
    head(pose, track(0.15f to 0f, 0.25f to 1f, 0.84f to 1f, 0.95f to 0f))
    if (progress > 0.10f) {
        val count = ((width + 0.6f) / 0.1f).toInt() + 1
        val water = List(count) { Pt(lefts[0] - 0.3f + it * 0.1f, 1.24f + 0.04f * sin(it * 0.9f + progress * 30)) }
        thin(*water.toTypedArray())
    }
    if (progress > 0.66f && progress < 0.80f) {
        val spread = (progress - 0.66f) / 0.14f
        burst(Pt(centreX, 1.2f), listOf(-150f, -115f, -65f, -30f), 0.35f + 0.25f * spread)
    }
}

/** A chute that stays above the letters before the gap, then drops into it. */
private fun chute(u: Float) = Pt(
    (1 - u) * (1 - u) * -1.8f + 2 * u * (1 - u) * -0.15f,
    (1 - u) * (1 - u) * -2.0f + 2 * u * (1 - u) * -1.4f,
)

private fun Stage.slide() {
    others()
    val at = chute(track(0.15f to 0f, 0.65f to 1f))
    val pose = Pose(
        dx = at.x,
        dy = at.y,
        degrees = -track(0.15f to 42f, 0.50f to 30f, 0.65f to 8f, 0.73f to -7f, 0.82f to 0f),
        pivotY = 1f,
    )
    letter(actor, pose)
    head(pose, track(0.02f to 0f, 0.12f to 1f, 0.72f to 1f, 0.88f to 0f))
    if (progress < 0.86f) {
        val path = List(21) { i -> chute(i / 20f).let { Pt(centreX + it.x, 1.16f + it.y) } }
        thin(*(path + Pt(centreX + rig.width / 2 + 0.15f, 1.16f)).toTypedArray())
    }
    if (progress > 0.2f && progress < 0.62f) {
        for (k in listOf(0.2f, 0.5f, 0.8f)) {
            thin(Pt(centreX + at.x - 0.75f, at.y + k - 0.3f), Pt(centreX + at.x - 0.45f, at.y + k - 0.15f))
        }
    }
}

private fun Stage.fall() {
    val down = smooth((progress - 0.45f) / 0.2f)
    // The neighbours step apart to leave room for a letter lying down.
    others { Pose(dx = (if (it < actor) -0.55f else 0.55f) * down) }
    val wobble = track(0.15f to 0f, 0.23f to -9f, 0.31f to 9f, 0.39f to -12f, 0.45f to 0f)
    val pose = Pose(
        dx = -0.5f * down,
        degrees = wobble + track(0.45f to 0f, 0.64f to 97f, 0.72f to 86f, 0.80f to 90f),
        pivotY = 1f,
    )
    letter(actor, pose)
    head(pose, track(0.10f to 0f, 0.20f to 1f))
    if (progress > 0.64f && progress < 0.80f) {
        val spread = (progress - 0.64f) / 0.16f
        burst(Pt(centreX + 0.35f, 1.0f), listOf(-130f, -90f, -50f), 0.35f + 0.2f * spread)
    }
}

private val BOUNCES = listOf(
    0.12f to Pt(-0.9f, -1.9f), 0.36f to Pt(-0.18f, 0f), 0.52f to Pt(-0.08f, -1.0f),
    0.66f to Pt(0f, 0f), 0.76f to Pt(0f, -0.45f), 0.86f to Pt(0f, 0f),
)

/** Offset of the bouncing letter at [time]: it speeds up falling and slows down rising. */
private fun bounceAt(time: Float): Pt {
    if (time <= BOUNCES.first().first) return BOUNCES.first().second
    for (i in 1 until BOUNCES.size) {
        val (t0, a) = BOUNCES[i - 1]
        val (t1, b) = BOUNCES[i]
        if (time <= t1) {
            val u = (time - t0) / (t1 - t0)
            val v = if (b.y > a.y) u * u else 1 - (1 - u) * (1 - u)
            return Pt(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * v)
        }
    }
    return Pt(0f, 0f)
}

private fun Stage.bounce() {
    others()
    val at = bounceAt(progress)
    val nearGround = max(0f, 1 - listOf(0.36f, 0.66f, 0.86f).minOf { abs(progress - it) } / 0.04f)
    letter(actor, Pose(dx = at.x, dy = at.y, scaleX = 1 + 0.25f * nearGround, scaleY = 1 - 0.3f * nearGround))
    val trail = (0 until 63).map { 0.12f + it * 0.012f }
        .filter { it <= min(progress, 0.86f) }
        .map { time -> bounceAt(time).let { Pt(centreX + it.x, it.y + 0.6f) } }
    trail.chunked(2).filter { it.size == 2 }.forEach { thin(it[0], it[1]) }
}

private fun Stage.grow() {
    val count = rigs.size
    val beat = if (progress > 0.7f && progress < 0.92f) 0.08f * sin((progress - 0.7f) * 40) else 0f
    rigs.indices.forEach { i ->
        val rise = smooth((progress - 0.2f - 0.3f * i / count) / 0.25f)
        val target = 1 + 1.2f * i / max(1, count - 1)
        letter(i, Pose(scaleY = 1 + (target - 1) * rise + beat * rise))
    }
    // Sound arcs.
    listOf(0.55f, 0.65f, 0.75f).forEachIndexed { j, at ->
        if (progress > at) {
            val radius = 0.45f + 0.3f * j
            val arc = List(13) { polar(Pt(width + 0.1f, 0.3f), -42f + 84f * it / 12, radius) }
            thin(*arc.toTypedArray())
        }
    }
}

private fun Stage.slim() {
    others()
    val pose = Pose(
        scaleX = track(0.15f to 1f, 0.25f to 1.35f, 0.65f to 0.35f, 0.75f to 0.5f, 0.85f to 0.4f),
        scaleY = 1 + 0.2f * smooth((progress - 0.3f) / 0.35f),
        weight = track(0.15f to 1f, 0.25f to 1.25f, 0.65f to 0.22f, 0.75f to 0.34f, 0.85f to 0.28f),
    )
    letter(actor, pose)
    head(pose, track(0.10f to 0f, 0.20f to 1f))
}

private fun Stage.skip() {
    // A doubled letter skips as a pair, like the two p's in "skipping".
    val partner = actor + 1
    val paired = partner < rigs.size && rigs[partner] === rig
    val pair = if (paired) listOf(actor, partner) else listOf(actor)
    val on = smooth((progress - 0.15f) / 0.1f)
    val turns = max(0f, min(progress, 0.85f) - 0.25f) / 0.6f * 3
    val below = cos(turns * 2 * Math.PI.toFloat()) // 1 while the rope passes under the feet.
    val hop = if (progress > 0.25f && progress < 0.85f) -0.55f * max(0f, below) * max(0f, below) * on else 0f
    rigs.indices.forEach { i ->
        letter(i, if (i in pair) Pose(dy = hop, scaleY = 1 - 0.2f * on) else Pose())
    }
    if (progress > 0.15f) {
        val from = lefts[pair.first()] - 0.30f
        val to = lefts[pair.last()] + rig.width + 0.30f
        val middle = 0.55f + 1.0f * below
        val rope = List(21) {
            val s = it / 20f
            val y = 0.6f * (1 - s) * (1 - s) + 2 * (1 - s) * s * (2 * middle - 0.6f) + 0.6f * s * s
            Pt(from + (to - from) * s, y)
        }
        thin(*rope.toTypedArray())
    }
}
