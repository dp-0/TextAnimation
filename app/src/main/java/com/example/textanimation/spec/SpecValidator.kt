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
        check(zoom in ZOOM_RANGE, "style.zoom", "must be ${ZOOM_RANGE.start}..${ZOOM_RANGE.endInclusive}")
        check(sizeFraction in 0.02..0.5, "style.sizeFraction", "must be 0.02..0.5")
        check(COLOR.matches(color), "style.color", "must be #RRGGBB")
        check(COLOR.matches(background), "style.background", "must be #RRGGBB")
        check(positionX in 0.0..1.0, "style.positionX", "must be 0..1")
        check(positionY in 0.0..1.0, "style.positionY", "must be 0..1")
        check(backgroundImage == null || backgroundImage.startsWith("/") && backgroundImage.endsWith(".jpg"),
            "style.backgroundImage", "must be a stored .jpg path")
    }

    if (spec.scenes.isNotEmpty()) {
        check(spec.scenes.all { it.words > 0 && it.weight > 0 }, "scenes", "need words and time")
        check(spec.scenes.sumOf { it.words } == words.size, "scenes", "must cover every word once")
    }

    val moves = StickMove.entries.map { it.id }
    check(spec.stickers.size <= MAX_STICKERS, "stickers", "at most $MAX_STICKERS")
    spec.stickers.forEachIndexed { i, sticker ->
        val path = "stickers[$i]"
        check(sticker.size in STICKER_SIZE, "$path.size", "must be ${STICKER_SIZE.start}..${STICKER_SIZE.endInclusive}")
        check(sticker.x in 0.0..1.0, "$path.x", "must be 0..1")
        check(sticker.y in 0.0..1.0, "$path.y", "must be 0..1")
        check(sticker.move in moves, "$path.move", "is not a known move")
        check(sticker.animation == null || Animation.of(sticker.animation) != null, "$path.animation", "is not in the library")
    }

    spec.figures.forEachIndexed { i, figure ->
        val path = "figures[$i]"
        check(spec.text.getOrElse(figure.letterIndex) { ' ' } != ' ', "$path.letterIndex", "must point at a character")
        check(i == 0 || figure.letterIndex > spec.figures[i - 1].letterIndex, "$path.letterIndex", "must rise")
        check(figure.move in moves, "$path.move", "is not a known move")
        check(figure.animation == null || Animation.of(figure.animation) != null, "$path.animation", "is not in the library")
    }

    spec.acts.forEachIndexed { i, act ->
        check(spec.text.getOrElse(act.letterIndex) { ' ' } != ' ', "acts[$i].letterIndex", "must point at a character")
        check(i == 0 || act.letterIndex > spec.acts[i - 1].letterIndex, "acts[$i].letterIndex", "must rise")
        check(Animation.of(act.animationId) != null, "acts[$i].animationId", "is not in the library")
    }
    return errors
}
