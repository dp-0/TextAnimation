package com.example.textanimation.spec

import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.SceneAction
import com.example.textanimation.scene.actorsFor
import com.example.textanimation.scene.rigFor

private val COLOR = Regex("#[0-9A-Fa-f]{6}")

/** Returns one message per problem, each starting with the field path. Empty means valid. */
fun validateSpec(spec: AnimationSpec): List<String> {
    val errors = mutableListOf<String>()
    fun check(ok: Boolean, path: String, rule: String) {
        if (!ok) errors += "$path: $rule"
    }

    check(spec.version == 1, "version", "must be 1")
    check(spec.durationMs in 1..LIMITS.MAX_CLIP_MS, "durationMs", "must be 1..${LIMITS.MAX_CLIP_MS}")
    check(spec.units.size in 1..LIMITS.MAX_TEXT_CHARS, "units", "must have 1..${LIMITS.MAX_TEXT_CHARS} items")

    with(spec.style) {
        check(sizeFraction in 0.02..0.5, "style.sizeFraction", "must be 0.02..0.5")
        check(COLOR.matches(color), "style.color", "must be #RRGGBB")
        check(COLOR.matches(background), "style.background", "must be #RRGGBB")
        check(positionX in 0.0..1.0, "style.positionX", "must be 0..1")
        check(positionY in 0.0..1.0, "style.positionY", "must be 0..1")
    }

    spec.units.forEachIndexed { i, unit ->
        val path = "units[$i]"
        check(unit.startMs >= 0, "$path.startMs", "must not be negative")
        // Subtraction, so a huge startMs cannot overflow past the check.
        check(
            unit.durationMs > 0 && unit.durationMs <= spec.durationMs - unit.startMs.coerceAtLeast(0),
            "$path.durationMs", "must be positive and end within the clip",
        )
        check(unit.easing in EASINGS, "$path.easing", "must be one of $EASINGS")
        check(unit.keyframes.isNotEmpty(), "$path.keyframes", "must not be empty")
        unit.keyframes.forEachIndexed { k, key ->
            val kp = "$path.keyframes[$k]"
            check(key.t in 0.0..1.0 && (k == 0 || key.t > unit.keyframes[k - 1].t), "$kp.t", "must rise within 0..1")
            check(key.x in -2.0..2.0, "$kp.x", "must be -2..2")
            check(key.y in -2.0..2.0, "$kp.y", "must be -2..2")
            check(key.scale > 0.0 && key.scale <= 10.0, "$kp.scale", "must be over 0, at most 10")
            check(key.rotation.isFinite(), "$kp.rotation", "must be a number")
            check(key.opacity in 0.0..1.0, "$kp.opacity", "must be 0..1")
            check(key.color == null || COLOR.matches(key.color), "$kp.color", "must be #RRGGBB")
        }
    }
    spec.scene?.let { scene ->
        val action = SceneAction.of(scene.actionId)
        val drawable = spec.units.all { rigFor(it.text) != null }
        check(action != null, "scene.actionId", "is not a known action")
        check(drawable, "scene", "has characters that cannot be drawn")
        check(
            action != null && drawable && scene.actorIndex in actorsFor(action, spec),
            "scene.actorIndex", "cannot take the lead in this action",
        )
    }
    return errors
}
