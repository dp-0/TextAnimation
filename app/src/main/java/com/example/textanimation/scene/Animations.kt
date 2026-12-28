package com.example.textanimation.scene

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val PI = 3.1415927f

private fun clamp(t: Float) = t.coerceIn(0f, 1f)

private fun smooth(t: Float) = clamp(t).let { it * it * (3 - 2 * it) }

/** A single hump from 0 at [a] to 1 midway and back to 0 at [b]. */
private fun bump(p: Float, a: Float, b: Float) = if (p > a && p < b) sin(PI * (p - a) / (b - a)) else 0f

/** Rises from 0 to 1 between [a] and [b], stays, and falls back between [c] and [d]. */
private fun hold(p: Float, a: Float, b: Float, c: Float, d: Float) =
    smooth((p - a) / (b - a)) * smooth((d - p) / (d - c))

/** Eases between (time, value) keys. */
private fun track(p: Float, vararg keys: Pair<Float, Float>): Float {
    if (p <= keys.first().first) return keys.first().second
    for (i in 1 until keys.size) {
        val (t0, a) = keys[i - 1]
        val (t1, b) = keys[i]
        if (p <= t1) return a + (b - a) * smooth((p - t0) / (t1 - t0))
    }
    return keys.last().second
}

/**
 * The library. Every animation works on every character, and begins and ends as the plain letter.
 * [words] are the typed words that ask for it by name.
 */
enum class Animation(
    val id: String,
    val title: String,
    private val words: String,
    private val motion: Actor.(Float) -> Unit,
) {
    JUMP("jump", "Jump", "jump|jumps|jumping|hop", Actor::jump),
    SWING("swing", "Swing", "swing|swings|swinging", Actor::swing),
    SPIN("spin", "Spin", "spin|spins|spinning|turn", Actor::spin),
    ZOOM("zoom", "Big spin", "big|zoom|huge", Actor::zoom),
    FLIP("flip", "Flip", "flip|flips|flipping", Actor::flip),
    ROLL("roll", "Roll", "roll|rolls|rolling", Actor::roll),
    BOUNCE("bounce", "Bounce", "bounce|bounces|bouncing", Actor::bounce),
    STRETCH("stretch", "Stretch", "stretch|grow|tall", Actor::stretch),
    WIDE("wide", "Widen", "wide|fat", Actor::wide),
    PUFF("puff", "Puff up", "puff|loud|volume", Actor::puff),
    SLIM("slim", "Slim", "slim|thin", Actor::slim),
    SHAKE("shake", "Shake", "shake|shaking|shiver", Actor::shake),
    WAVE("wave", "Ripple", "ripple|wave|sea", Actor::wave),
    SLITHER("slither", "Slither", "slither|snake", Actor::slither),
    CHOMP("chomp", "Chomp", "chomp|eat|bite", Actor::chomp),
    SPLIT("split", "Legs split", "split|legs", Actor::split),
    WALK("walk", "Walk", "walk|walks|walking|run|running", Actor::walk),
    KICK("kick", "Kick", "kick|kicks|kicked|kicking", Actor::kick),
    HELLO("hello", "Wave hello", "hello|hi|bye", Actor::hello),
    CHEER("cheer", "Cheer", "cheer|yay|win", Actor::cheer),
    FLY("fly", "Fly", "fly|flies|flying|bird", Actor::fly),
    HELICOPTER("helicopter", "Helicopter", "helicopter|lift", Actor::helicopter),
    SLEEP("sleep", "Sleep", "sleep|sleeping|nap|wait", Actor::sleep),
    FALL("fall", "Fall", "fall|falls|falling|die|kill|killed", Actor::fall),
    DIVE("dive", "Dive", "dive|dives|diving|swim", Actor::dive),
    SLIDE("slide", "Slide", "slide|slides|sliding", Actor::slide),
    SKIP("skip", "Skip rope", "skip|skips|skipping", Actor::skip);

    private val names = words.split('|').toSet()

    /** [word] with any punctuation ignored. */
    fun namedBy(word: String) = word.filter { it.isLetter() }.lowercase() in names

    /** Draws [actor] at [progress], which runs 0..1. */
    internal fun play(actor: Actor, progress: Float) = actor.motion(clamp(progress))

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

private fun Actor.jump(p: Float) {
    val air = bump(p, 0.3f, 0.75f)
    val dy = -1.1f * air
    val squash = 1 - 0.35f * bump(p, 0.1f, 0.32f) - 0.3f * bump(p, 0.73f, 0.92f)
    draw(change = transform(dy = dy, scaleY = squash, py = foot))
    if (air > 0.25f) {
        for (x in listOf(centreX - 0.18f, centreX, centreX + 0.18f)) {
            line(Pt(x, foot + dy + 0.18f), Pt(x, foot + dy + 0.40f))
        }
    }
}

private fun Actor.swing(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val pivot = top - 0.5f * e
    val move = transform(degrees = 40 * sin(4 * PI * clamp((p - 0.15f) / 0.7f)), py = pivot)
    draw(change = move)
    if (e > 0.02f) line(Pt(centreX, pivot), move(Pt(centreX, top)))
    room(0.3f * e)
}

private fun Actor.spin(p: Float) = draw(change = transform(degrees = 720 * smooth((p - 0.1f) / 0.8f)))

private fun Actor.zoom(p: Float) {
    val k = hold(p, 0.08f, 0.38f, 0.65f, 0.92f)
    val big = max(1f, min(0.7f * viewWidth / max(width, 0.7f), 0.75f * viewHeight / height))
    val s = 1 + (big - 1) * k
    draw(
        weight = 1 + (s - 1) * 0.45f,
        change = transform(
            dx = (viewCentre.x - centreX) * k,
            dy = (viewCentre.y - centreY) * k,
            degrees = 360 * smooth((p - 0.08f) / 0.42f),
            scaleX = s,
            scaleY = s,
        ),
    )
    clear = k
}

private fun Actor.flip(p: Float) {
    val u = clamp((p - 0.1f) / 0.8f)
    draw(change = transform(dy = -0.35f * sin(PI * u), scaleX = cos(4 * PI * smooth(u))))
}

private fun Actor.roll(p: Float) {
    val u = clamp((p - 0.1f) / 0.8f)
    val k = sin(PI * u)
    val degrees = if (u < 0.5f) -360 * smooth(u * 2) else -360 + 360 * smooth(u * 2 - 1)
    draw(change = transform(dx = -1.8f * k, dy = -1.3f * min(1f, k * 2.5f), degrees = degrees))
}

private fun Actor.bounce(p: Float) {
    val u = clamp((p - 0.1f) / 0.8f)
    val up = if (u > 0 && u < 1) abs(sin(3 * PI * u)) * (1 - u * 0.7f) else 0f
    val near = if (u > 0.02f && u < 0.98f) max(0f, 1 - up / 0.15f) else 0f
    draw(change = transform(dy = -1.2f * up, scaleX = 1 + 0.25f * near, scaleY = 1 - 0.3f * near, py = foot))
}

private fun Actor.stretch(p: Float) {
    val s = 1 + 1.2f * bump(p, 0.1f, 0.65f) - 0.35f * bump(p, 0.65f, 0.8f) + 0.12f * bump(p, 0.8f, 0.95f)
    draw(change = transform(scaleY = s, py = foot))
}

private fun Actor.wide(p: Float) {
    val k = bump(p, 0.1f, 0.9f)
    draw(weight = 1 + 0.5f * k, change = transform(scaleX = 1 + 1.6f * k))
    room((0.8f * width + 0.12f) * k)
}

private fun Actor.puff(p: Float) {
    val k = bump(p, 0.1f, 0.9f)
    val s = 1 + 0.6f * k + 0.07f * sin(p * 40) * k
    draw(weight = 1 + 0.6f * k, change = transform(scaleX = s, scaleY = s))
    room((0.3f * width + 0.2f) * k)
}

private fun Actor.slim(p: Float) {
    val k = bump(p, 0.1f, 0.9f)
    draw(weight = 1 - 0.75f * k, change = transform(scaleX = 1 - 0.75f * k, scaleY = 1 + 0.3f * k, py = foot))
}

private fun Actor.shake(p: Float) {
    val k = bump(p, 0.1f, 0.9f)
    draw(change = transform(dx = 0.13f * sin(p * 60) * k, degrees = 10 * sin(p * 47) * k))
}

private fun Actor.wave(p: Float) {
    val k = bump(p, 0.05f, 0.95f)
    draw { Pt(it.x, it.y + 0.22f * sin(2 * PI * (it.x * 1.2f + it.y * 0.3f - p * 3)) * k) }
}

private fun Actor.slither(p: Float) {
    val k = bump(p, 0.05f, 0.95f)
    draw { Pt(it.x + 0.24f * sin(2 * PI * (it.y * 1.1f - p * 3)) * k, it.y) }
}

private fun Actor.chomp(p: Float) {
    val u = clamp((p - 0.1f) / 0.8f)
    val k = if (u > 0 && u < 1) abs(sin(3 * PI * u)) else 0f
    draw {
        // The two halves part like jaws, hinged on the left.
        val side = ((it.y - centreY) / (0.2f * height)).coerceIn(-1f, 1f)
        Pt(it.x, it.y + side * 0.42f * k * (it.x + 0.15f) / (width + 0.15f))
    }
}

private const val LEG = 0.6f

/** The letter lifted and a little smaller, with room for legs below. Returns where the two hips are. */
private fun Actor.onLegs(e: Float, dx: Float = 0f, dy: Float = 0f, degrees: Float = 0f): Pair<Pt, Pt> {
    val bottom = foot - LEG * e
    draw(
        weight = 1 - 0.1f * e,
        change = transform(
            dx = dx, dy = bottom - foot + dy, degrees = degrees,
            scaleX = 1 - 0.1f * e, scaleY = 1 - 0.2f * e, py = foot,
        ),
    )
    return Pt(centreX - 0.17f + dx, bottom + dy) to Pt(centreX + 0.17f + dx, bottom + dy)
}

private fun Actor.split(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val k = bump(p, 0.25f, 0.85f)
    val (left, right) = onLegs(e, dy = LEG * 0.8f * k * e)
    if (e > 0.02f) {
        for ((hip, side) in listOf(left to -1f, right to 1f)) {
            line(hip, Pt(hip.x + side * (0.05f + 0.75f * k) * e, foot), weight = 0.7f)
        }
    }
    room(0.65f * k + 0.12f * e)
}

private fun Actor.walk(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val u = clamp((p - 0.15f) / 0.7f)
    val dx = 0.35f * sin(2 * PI * u)
    val (left, right) = onLegs(e, dx = dx, dy = -0.07f * abs(sin(8 * PI * u)) * e)
    if (e > 0.02f) {
        listOf(left, right).forEachIndexed { i, hip ->
            val phase = 8 * PI * u + i * PI
            line(hip, Pt(hip.x + 0.3f * sin(phase) * e, foot - 0.18f * max(0f, cos(phase)) * e), weight = 0.7f)
        }
    }
    room(0.5f * e)
}

private fun Actor.kick(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.82f, 1f)
    // The kicking leg: down, drawn back, swung through, lowered.
    val angle = track(p, 0.2f to 90f, 0.42f to 145f, 0.45f to 145f, 0.55f to -5f, 0.7f to -5f, 0.85f to 90f)
    val reach = hold(p, 0.45f, 0.55f, 0.7f, 0.85f)
    val (standing, kicking) = onLegs(e, degrees = -20 * reach)
    if (e > 0.02f) {
        line(standing, Pt(standing.x, foot), weight = 0.7f)
        line(kicking, polar(kicking, angle, LEG * e + 0.35f * reach), weight = 0.7f)
    }
    room(0.2f * e, 0.45f * e)
    val hit = hold(p, 0.52f, 0.63f, 0.7f, 0.95f)
    next = Nudge(0.75f * hit, -0.7f * hit * (1 - 0.6f * smooth((p - 0.63f) / 0.1f)), 50 * hit)
    if (p > 0.53f && p < 0.68f) burst(Pt(width + 0.65f, foot - 0.45f), listOf(-100f, -55f, -10f, 35f), 0.2f)
}

private fun Actor.hello(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    draw(change = transform(degrees = 6 * sin(p * 25) * e, py = foot))
    if (e > 0.02f) {
        val shoulder = joint(width, centreY)
        val elbow = polar(shoulder, -15f, 0.28f * e)
        line(shoulder, elbow, weight = 0.7f)
        line(elbow, polar(elbow, -75 + 35 * sin(p * 32), 0.38f * e), weight = 0.7f)
        val other = joint(0f, centreY)
        line(other, polar(other, 125f, 0.4f * e), weight = 0.7f)
    }
    room(0.35f * e, 0.55f * e)
}

private fun Actor.cheer(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val up = abs(sin(3 * PI * clamp((p - 0.2f) / 0.6f))) * e
    val dy = -0.4f * up
    draw(change = transform(dy = dy))
    if (e > 0.02f) {
        for (side in listOf(-1f, 1f)) {
            val joined = joint(if (side < 0) 0f else width, centreY)
            val shoulder = Pt(joined.x, joined.y + dy)
            val elbow = polar(shoulder, -90 + side * 75, 0.4f * e)
            line(shoulder, elbow, weight = 0.7f)
            line(elbow, polar(elbow, -90 + side * (30 - 18 * up), 0.45f * e), weight = 0.7f)
        }
    }
    room(0.55f * e)
}

private fun Actor.fly(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val dy = -1.0f * hold(p, 0.2f, 0.45f, 0.65f, 0.9f) - 0.1f * sin(p * 38) * e
    val dx = 0.35f * sin(2 * PI * clamp((p - 0.2f) / 0.7f))
    draw(change = transform(dx = dx, dy = dy))
    if (e > 0.02f) {
        val beat = sin(p * 38)
        for (side in listOf(-1f, 1f)) {
            val joined = joint(if (side < 0) 0f else width, centreY)
            val root = Pt(joined.x + dx, joined.y + dy)
            val elbow = Pt(root.x + side * 0.32f * e, root.y - (0.12f + 0.3f * beat) * e)
            val tip = Pt(elbow.x + side * 0.3f * e, elbow.y + (0.14f - 0.2f * beat) * e)
            line(root, elbow, weight = 0.55f)
            line(elbow, tip, weight = 0.4f)
        }
    }
    room(0.55f * e)
}

private fun Actor.helicopter(p: Float) {
    val e = hold(p, 0f, 0.2f, 0.8f, 1f)
    val k = hold(p, 0.25f, 0.55f, 0.65f, 0.92f)
    val dy = -1.0f * k
    draw(change = transform(dy = dy, degrees = 8 * sin(p * 20) * k))
    if (e > 0.02f) {
        val hub = Pt(centreX, top + dy - 0.33f * e)
        line(Pt(centreX, top + dy), hub, weight = 0.4f)
        val half = 0.65f * e * abs(cos(p * 55)) + 0.08f * e
        line(Pt(hub.x - half, hub.y), Pt(hub.x + half, hub.y), weight = 0.55f)
    }
}

private fun Actor.sleep(p: Float) {
    val k = hold(p, 0.05f, 0.35f, 0.75f, 0.98f)
    draw(change = transform(degrees = 78 * k, px = width, py = foot))
    listOf(0.35f, 0.48f, 0.61f).forEachIndexed { i, at ->
        if (p > at && p < 0.85f) {
            val x = width + 0.15f + i * 0.28f
            val y = top - 0.05f - i * 0.28f
            val s = 0.12f + 0.05f * i
            line(Pt(x, y), Pt(x + s, y), Pt(x, y + s), Pt(x + s, y + s))
        }
    }
    room(0f, height * k)
}

private fun Actor.fall(p: Float) {
    val wobble = 9 * sin(p * 45) * bump(p, 0.05f, 0.3f)
    val down = smooth((p - 0.28f) / 0.2f) * (1 - smooth((p - 0.75f) / 0.2f))
    draw(change = transform(degrees = wobble + 90 * down, px = width, py = foot))
    room(0f, height * down)
    if (p > 0.48f && p < 0.62f) burst(Pt(width + height * 0.6f, foot - 0.15f), listOf(-130f, -90f, -50f), 0.3f)
}

private fun Actor.dive(p: Float) {
    val dx = track(p, 0.1f to 0f, 0.3f to -0.9f, 0.48f to -0.45f, 0.64f to 0f)
    val dy = track(p, 0.1f to 0f, 0.3f to -1.3f, 0.48f to -1.7f, 0.64f to 0.55f, 0.72f to 1.2f, 0.9f to 0f)
    // Head first into the water, then surfaces upright.
    val degrees = if (p > 0.72f) 0f else track(p, 0.1f to 0f, 0.3f to 45f, 0.48f to 120f, 0.64f to 180f)
    draw(change = transform(dx = dx, dy = dy, degrees = degrees))
    if (p > 0.1f && p < 0.95f) {
        val count = ((width + 2.6f) / 0.1f).toInt() + 1
        val water = List(count) { Pt(-1.3f + it * 0.1f, foot + 0.24f + 0.05f * sin(it * 0.9f + p * 30)) }
        line(*water.toTypedArray())
    }
    if (p > 0.64f && p < 0.8f) {
        val spread = (p - 0.64f) / 0.16f
        burst(Pt(centreX, foot + 0.2f), listOf(-150f, -115f, -65f, -30f), 0.35f + 0.25f * spread)
    }
}

/** A chute that starts high on the left and drops into the letter's place. */
private fun chute(u: Float) = Pt(
    (1 - u) * (1 - u) * -1.6f + 2 * u * (1 - u) * -0.1f,
    (1 - u) * (1 - u) * -2.3f + 2 * u * (1 - u) * -2.0f,
)

private fun Actor.slide(p: Float) {
    val dx: Float
    val dy: Float
    val degrees: Float
    if (p < 0.3f) {
        // Hops up to the top of the chute.
        val up = smooth((p - 0.05f) / 0.2f)
        dx = chute(0f).x * up
        dy = chute(0f).y * up - 0.5f * sin(PI * up)
        degrees = -40 * up
    } else {
        val at = chute(smooth((p - 0.35f) / 0.4f))
        dx = at.x
        dy = at.y
        degrees = -40 * (1 - smooth((p - 0.6f) / 0.2f)) + 8 * bump(p, 0.72f, 0.9f)
    }
    draw(change = transform(dx = dx, dy = dy, degrees = degrees, py = foot))
    if (p > 0.08f && p < 0.88f) {
        val path = List(21) { i -> chute(i / 20f).let { Pt(centreX + it.x, foot + 0.14f + it.y) } }
        line(*(path + Pt(centreX + width / 2 + 0.2f, foot + 0.14f)).toTypedArray())
    }
    if (p > 0.42f && p < 0.68f) {
        for (k in listOf(0.2f, 0.5f, 0.8f)) {
            line(Pt(centreX + dx - 0.8f, centreY + dy + k - 0.8f), Pt(centreX + dx - 0.52f, centreY + dy + k - 0.66f))
        }
    }
}

private fun Actor.skip(p: Float) {
    val e = hold(p, 0f, 0.18f, 0.82f, 1f)
    val below = cos(clamp((p - 0.18f) / 0.64f) * 3 * 2 * PI) // 1 while the rope passes under the feet.
    val hop = if (p > 0.18f && p < 0.82f) -0.55f * max(0f, below) * max(0f, below) else 0f
    draw(change = transform(dy = hop, scaleY = 1 - 0.2f * e, py = foot))
    if (e > 0.5f) {
        val from = -0.32f
        val to = width + 0.32f
        val middle = centreY + (height * 0.75f + 0.3f) * below
        val rope = List(21) {
            val s = it / 20f
            val y = centreY * ((1 - s) * (1 - s) + s * s) + 2 * (1 - s) * s * (2 * middle - centreY)
            Pt(from + (to - from) * s, y)
        }
        line(*rope.toTypedArray())
    }
    room(0.3f * e)
}
