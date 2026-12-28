package com.example.textanimation.spec

import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.canDraw
import com.example.textanimation.scene.wordsOf

private val COLOR = Regex("#[0-9A-Fa-f]{6}")

/** Returns one message per problem, each starting with the field path. Empty means valid. */
fun validateSpec(spec: AnimationSpec): List<String> {
    val errors = mutableListOf<String>()
    fun check(ok: Boolean, path: String, rule: String) {
        if (!ok) errors += "$path: $rule"
    }

    val words = wordsOf(spec.text)
    check(words.isNotEmpty() && spec.text.length <= LIMITS.MAX_TEXT_CHARS, "text", "must have 1..${LIMITS.MAX_TEXT_CHARS} characters")
    check(canDraw(spec.text), "text", "has characters that cannot be drawn")
    check(spec.durationMs in 1..LIMITS.MAX_CLIP_MS, "durationMs", "must be 1..${LIMITS.MAX_CLIP_MS}")

    with(spec.style) {
        check(sizeFraction in 0.02..0.5, "style.sizeFraction", "must be 0.02..0.5")
        check(COLOR.matches(color), "style.color", "must be #RRGGBB")
        check(COLOR.matches(background), "style.background", "must be #RRGGBB")
        check(positionX in 0.0..1.0, "style.positionX", "must be 0..1")
        check(positionY in 0.0..1.0, "style.positionY", "must be 0..1")
    }

    check(spec.acts.size == words.size, "acts", "must have one entry per word")
    spec.acts.zip(words).forEachIndexed { i, (act, word) ->
        check(act.actorIndex in word.indices, "acts[$i].actorIndex", "must point at a letter of the word")
        check(Animation.of(act.animationId) != null, "acts[$i].animationId", "is not in the library")
    }
    return errors
}
