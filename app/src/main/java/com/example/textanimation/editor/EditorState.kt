package com.example.textanimation.editor

import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.shotsOf
import com.example.textanimation.scene.startsOf
import com.example.textanimation.scene.turns
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.scene.wordsOf
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Figure
import com.example.textanimation.spec.MAX_STICKERS
import com.example.textanimation.spec.STICKER_SIZE
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.validateSpec

private const val MAX_HISTORY = 50
private const val MIN_CLIP_MS = 1000L

data class EditorState(
    val text: String,
    val spec: AnimationSpec,
    val past: List<AnimationSpec> = emptyList(),
    val future: List<AnimationSpec> = emptyList(),
) {
    /** Invalid or unchanged specs are ignored. */
    fun edit(newSpec: AnimationSpec): EditorState =
        if (newSpec == spec || validateSpec(newSpec).isNotEmpty()) this
        else copy(spec = newSpec, past = (past + spec).takeLast(MAX_HISTORY), future = emptyList())

    fun undo(): EditorState =
        if (past.isEmpty()) this
        else copy(spec = past.last(), past = past.dropLast(1), future = listOf(spec) + future)

    fun redo(): EditorState =
        if (future.isEmpty()) this
        else copy(spec = future.first(), past = past + spec, future = future.drop(1))
}

fun AnimationSpec.withDuration(ms: Long): AnimationSpec = copy(durationMs = ms.coerceIn(MIN_CLIP_MS, LIMITS.MAX_CLIP_MS))

fun AnimationSpec.withStyle(style: TextStyle): AnimationSpec = copy(style = style)

/** Sets or clears (null) the stored picture behind the text. */
fun AnimationSpec.withBackgroundImage(path: String?): AnimationSpec = copy(style = style.copy(backgroundImage = path))

/**
 * Gives the character at [letterIndex] the animation [animationId], or stops it moving when null.
 * Its scene grows or shrinks so that each animation keeps its pace.
 */
fun AnimationSpec.withAct(letterIndex: Int, animationId: String?): AnimationSpec {
    val others = acts.filter { it.letterIndex != letterIndex }
    val changed = (others + listOfNotNull(animationId?.let { Act(letterIndex, it) })).sortedBy { it.letterIndex }
    // An animated character is a letter again.
    val kept = if (animationId == null) figures else figures.filter { it.letterIndex != letterIndex }
    return retimed(copy(acts = changed, figures = kept), letterIndex)
}

/** [changed], with the scene holding [letterIndex] resized to its new number of turns. */
private fun AnimationSpec.retimed(changed: AnimationSpec, letterIndex: Int): AnimationSpec {
    // A typewriter's pace follows the text, not the number of letters that move.
    if (typewriter) return changed
    val shots = shotsOf(this)
    val index = shots.indexOfLast { it.offset <= letterIndex }
    val before = shots[index].spec.turns().size
    val slotsBefore = before.coerceAtLeast(1)
    val slotsAfter = (before + changed.turns().size - turns().size).coerceAtLeast(1)
    if (slotsBefore == slotsAfter) return changed

    val whole = scenes.ifEmpty { listOf(Scene(wordsOf(text).size, durationMs.toInt())) }
    val resized = whole.mapIndexed { i, scene ->
        if (i == index) scene.copy(weight = scene.weight / slotsBefore * slotsAfter) else scene
    }
    val duration = durationMs * resized.sumOf { it.weight.toLong() } / whole.sumOf { it.weight.toLong() }
    return changed.copy(
        durationMs = duration.coerceIn(MIN_CLIP_MS, LIMITS.MAX_CLIP_MS),
        scenes = if (scenes.isEmpty()) scenes else resized,
    )
}

/**
 * Replaces the character at [letterIndex] with the stick-man doing [move], or playing the letter animation
 * [animation] when given. A null [move] restores the character.
 */
fun AnimationSpec.withFigure(letterIndex: Int, move: String?, animation: String? = null): AnimationSpec {
    val others = figures.filter { it.letterIndex != letterIndex }
    val figure = move?.let { Figure(letterIndex, it, animation) }
    val changed = copy(
        acts = if (figure == null) acts else acts.filter { it.letterIndex != letterIndex },
        figures = (others + listOfNotNull(figure)).sortedBy { it.letterIndex },
    )
    return retimed(changed, letterIndex)
}

/** New words in the same look. A word left where it was keeps what its letters do. */
fun AnimationSpec.withText(input: String): AnimationSpec? {
    val fresh = buildSpec(input, style) ?: return null
    val before = wordsOf(text)
    val after = wordsOf(fresh.text)
    val beforeStarts = startsOf(before.map { it.length })
    val afterStarts = startsOf(after.map { it.length })
    val kept = after.indices.flatMap { i ->
        val here = afterStarts[i] until afterStarts[i] + after[i].length
        if (before.getOrNull(i) != after[i]) {
            fresh.acts.filter { it.letterIndex in here }
        } else {
            val there = beforeStarts[i] until beforeStarts[i] + before[i].length
            acts.filter { it.letterIndex in there }
                .map { it.copy(letterIndex = it.letterIndex - beforeStarts[i] + afterStarts[i]) }
        }
    }
    val stickMen = after.indices.filter { before.getOrNull(it) == after[it] }.flatMap { i ->
        val there = beforeStarts[i] until beforeStarts[i] + before[i].length
        figures.filter { it.letterIndex in there }
            .map { it.copy(letterIndex = it.letterIndex - beforeStarts[i] + afterStarts[i]) }
    }
    return fresh.copy(acts = kept, figures = stickMen, stickers = stickers).withTypewriter(typewriter)
}

fun AnimationSpec.addSticker(sticker: Sticker): AnimationSpec =
    if (stickers.size >= MAX_STICKERS) this else copy(stickers = stickers + sticker)

/** Keeps the sticker on the canvas and within its size limits. */
fun AnimationSpec.withSticker(index: Int, sticker: Sticker): AnimationSpec {
    val fitted = sticker.copy(
        x = sticker.x.coerceIn(0.0, 1.0),
        y = sticker.y.coerceIn(0.0, 1.0),
        size = sticker.size.coerceIn(STICKER_SIZE.start, STICKER_SIZE.endInclusive),
    )
    return copy(stickers = stickers.mapIndexed { i, old -> if (i == index) fitted else old })
}

fun AnimationSpec.removeSticker(index: Int): AnimationSpec =
    copy(stickers = stickers.filterIndexed { i, _ -> i != index })

val AnimationSpec.hasHiddenText: Boolean
    get() = style.color.equals(style.background, ignoreCase = true)
