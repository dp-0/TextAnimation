package com.example.textanimation.scene

import com.example.textanimation.spec.AnimationSpec

private const val SHOT_WORDS = 3
private const val SHOT_CHARS = 12
private const val SENTENCE_BREAKS = ".,!?;:"

/** Splits a sentence into the app's own shots: a few short words each, breaking at punctuation. */
fun shotWords(words: List<String>): List<List<String>> {
    val shots = mutableListOf<MutableList<String>>()
    for (word in words) {
        val shot = shots.lastOrNull()
        val fits = shot != null && shot.size < SHOT_WORDS && shot.last().last() !in SENTENCE_BREAKS &&
            shot.sumOf { it.length + 1 } + word.length <= SHOT_CHARS
        if (fits) shot!!.add(word) else shots.add(mutableListOf(word))
    }
    return shots
}

/** The word of a shot that gets the movement: one that names an animation, else the longest. */
fun starWord(words: List<String>): Int {
    val named = words.indexOfFirst { word -> Animation.entries.any { it.namedBy(word) } }
    return if (named >= 0) named else words.indices.maxBy { words[it].length }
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
        val shot = Shot(spec.copy(text = text, acts = acts, durationMs = length, scenes = emptyList()), offset, start)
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
