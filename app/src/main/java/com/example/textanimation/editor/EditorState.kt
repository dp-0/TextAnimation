package com.example.textanimation.editor

import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.durationFor
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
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

/**
 * Gives the character at [letterIndex] the animation [animationId], or stops it moving when null.
 * The clip grows or shrinks so that each animation keeps its pace.
 */
fun AnimationSpec.withAct(letterIndex: Int, animationId: String?): AnimationSpec {
    val others = acts.filter { it.letterIndex != letterIndex }
    val changed = (others + listOfNotNull(animationId?.let { Act(letterIndex, it) })).sortedBy { it.letterIndex }
    val duration = when {
        changed.size == acts.size || changed.isEmpty() -> durationMs
        acts.isEmpty() -> durationFor(changed.size)
        else -> (durationMs / acts.size * changed.size).coerceIn(MIN_CLIP_MS, LIMITS.MAX_CLIP_MS)
    }
    return copy(acts = changed, durationMs = duration)
}

val AnimationSpec.hasHiddenText: Boolean
    get() = style.color.equals(style.background, ignoreCase = true)
