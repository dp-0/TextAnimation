package com.example.textanimation.editor

import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.validateSpec

private const val MAX_HISTORY = 50
private const val MIN_CLIP_MS = 200L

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

/** Delay between one unit starting and the next. */
val AnimationSpec.staggerMs: Long
    get() = if (units.size < 2) 0 else (units[1].startMs - units[0].startMs).coerceAtLeast(0)

/** Stretches or squeezes the whole timeline. */
fun AnimationSpec.withDuration(ms: Long): AnimationSpec {
    val total = ms.coerceIn(MIN_CLIP_MS, LIMITS.MAX_CLIP_MS)
    return copy(
        durationMs = total,
        units = units.map {
            val start = (it.startMs * total / durationMs).coerceIn(0, total - 1)
            val length = (it.durationMs * total / durationMs).coerceIn(1, total - start)
            it.copy(startMs = start, durationMs = length)
        },
    )
}

/** Restarts units [ms] apart, keeping their lengths and the pause at the end. */
fun AnimationSpec.withStagger(ms: Long): AnimationSpec {
    val longest = units.maxOf { it.durationMs }
    val gaps = (units.size - 1).coerceAtLeast(1)
    val stagger = ms.coerceIn(0, (LIMITS.MAX_CLIP_MS - longest) / gaps)
    val hold = (durationMs - units.maxOf { it.startMs + it.durationMs }).coerceAtLeast(0)
    val moved = units.mapIndexed { i, unit -> unit.copy(startMs = i * stagger) }
    val end = moved.maxOf { it.startMs + it.durationMs }
    return copy(units = moved, durationMs = (end + hold).coerceAtMost(LIMITS.MAX_CLIP_MS))
}

fun AnimationSpec.withEasing(name: String): AnimationSpec = copy(units = units.map { it.copy(easing = name) })

/** Picking a new text color also drops per-keyframe colors, which would otherwise hide the choice. */
fun AnimationSpec.withStyle(style: TextStyle): AnimationSpec {
    if (style.color == this.style.color) return copy(style = style)
    return copy(style = style, units = units.map { unit ->
        unit.copy(keyframes = unit.keyframes.map { it.copy(color = null) })
    })
}

/** Rebuilds the motion from a preset, keeping the look. */
fun AnimationSpec.withMotion(presetId: String, text: String): AnimationSpec = applyPreset(presetId, text, style)

/** True when some unit comes to rest in the background's own color. */
val AnimationSpec.hasHiddenText: Boolean
    get() = units.any { (it.keyframes.last().color ?: style.color).equals(style.background, ignoreCase = true) }
