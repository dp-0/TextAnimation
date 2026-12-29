package com.example.textanimation.scene

import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec

private const val SENTENCE_BREAKS = ".,!?;:"

/**
 * Splits [text] into the parts shown one at a time. A part ends at punctuation or a new line and nowhere
 * else, so a long sentence stays whole unless its writer breaks it.
 */
fun partsOf(text: String): List<List<String>> = text.split('\n').flatMap { line ->
    val parts = mutableListOf<MutableList<String>>()
    for (word in wordsOf(line)) {
        val part = parts.lastOrNull()
        if (part != null && part.last().last() !in SENTENCE_BREAKS) part.add(word) else parts.add(mutableListOf(word))
    }
    parts
}

/** Everything that takes a turn: the moving letters, and the stick-men playing a letter animation. */
fun AnimationSpec.turns(): List<Act> {
    val replaced = figures.map { it.letterIndex }.toSet()
    val men = figures.mapNotNull { figure -> figure.animation?.let { Act(figure.letterIndex, it) } }
    return (acts.filter { it.letterIndex !in replaced } + men).sortedBy { it.letterIndex }
}

/** One scene as a spec of its own. [offset] is where its text begins in the whole text. */
class Shot(val spec: AnimationSpec, val offset: Int, val startMs: Long)

fun shotsOf(spec: AnimationSpec): List<Shot> {
    if (spec.scenes.isEmpty()) return listOf(Shot(spec, 0, 0))
    val words = wordsOf(spec.text)
    val total = spec.scenes.sumOf { it.weight.toLong() }
    var word = 0
    var offset = 0
    var before = 0L
    return spec.scenes.map { scene ->
        val text = words.subList(word, word + scene.words).joinToString(" ")
        val start = spec.durationMs * before / total
        before += scene.weight
        val end = spec.durationMs * before / total
        val acts = spec.acts.filter { it.letterIndex in offset until offset + text.length }
            .map { it.copy(letterIndex = it.letterIndex - offset) }
        val length = (end - start).coerceAtLeast(1)
        val figures = spec.figures.filter { it.letterIndex in offset until offset + text.length }
            .map { it.copy(letterIndex = it.letterIndex - offset) }
        val part = spec.copy(text = text, acts = acts, figures = figures, durationMs = length, scenes = emptyList())
        val shot = Shot(part, offset, start)
        word += scene.words
        offset += text.length + 1
        shot
    }
}

/** The shot on screen at [timeMs]; the last one stays up after the clip ends. */
fun shotAt(spec: AnimationSpec, timeMs: Long): Shot {
    val shots = shotsOf(spec)
    return shots.lastOrNull { it.startMs <= timeMs } ?: shots.first()
}
