package com.example.textanimation.analysis

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Keyframe
import com.example.textanimation.spec.TextPiece
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.UnitMode
import com.example.textanimation.spec.splitPieces

data class Preset(
    val id: String,
    val name: String,
    val mode: UnitMode,
    val build: (List<TextPiece>, TextStyle) -> AnimationSpec,
)

private const val HOLD_MS = 800L

private fun preset(
    id: String,
    name: String,
    mode: UnitMode,
    unitMs: Long,
    staggerMs: Long,
    easing: String,
    keys: (index: Int) -> List<Keyframe>,
) = Preset(id, name, mode) { pieces, style ->
    // Shrink the stagger so the last unit still ends inside the longest allowed clip.
    val gaps = (pieces.size - 1).coerceAtLeast(1)
    val stagger = minOf(staggerMs, (LIMITS.MAX_CLIP_MS - unitMs - HOLD_MS) / gaps)
    val units = pieces.mapIndexed { i, piece ->
        AnimUnit(piece.text, piece.spaceBefore, i * stagger, unitMs, easing, keys(i))
    }
    AnimationSpec(
        motionId = id,
        durationMs = (pieces.size - 1).coerceAtLeast(0) * stagger + unitMs + HOLD_MS,
        style = style,
        units = units,
    )
}

private val REST = Keyframe(t = 1.0)

val PRESETS: List<Preset> = listOf(
    preset("snap", "Snap", UnitMode.WORD, 300, 150, "easeOut") {
        listOf(Keyframe(0.0, scale = 2.5, opacity = 0.0), Keyframe(0.6, scale = 0.9), REST)
    },
    preset("slow-fade", "Slow fade", UnitMode.WORD, 1800, 500, "easeInOut") {
        listOf(Keyframe(0.0, opacity = 0.0), REST)
    },
    preset("bounce", "Bounce", UnitMode.LETTER, 900, 70, "bounce") {
        listOf(Keyframe(0.0, y = -0.4, opacity = 0.0), Keyframe(0.1, y = -0.4), REST)
    },
    preset("slide", "Slide", UnitMode.WORD, 600, 150, "easeOut") {
        listOf(Keyframe(0.0, x = -1.0), REST)
    },
    preset("jump", "Jump", UnitMode.LETTER, 700, 80, "easeInOut") {
        listOf(Keyframe(0.0), Keyframe(0.4, y = -0.15, scale = 1.15), Keyframe(0.7, y = 0.02), REST)
    },
    preset("dive", "Dive", UnitMode.LETTER, 700, 60, "easeIn") {
        listOf(Keyframe(0.0, y = -1.0, rotation = -45.0, opacity = 0.0), REST)
    },
    preset("shake", "Shake", UnitMode.WORD, 800, 100, "linear") {
        listOf(0.0, -0.03, 0.03, -0.03, 0.03, -0.02, 0.02, -0.01, 0.0)
            .mapIndexed { k, x -> Keyframe(t = k / 8.0, x = x) }
    },
    preset("stretch", "Stretch", UnitMode.WORD, 800, 150, "easeOut") {
        listOf(Keyframe(0.0, scale = 0.1, opacity = 0.0), Keyframe(0.6, scale = 1.3), REST)
    },
    preset("split", "Split", UnitMode.LETTER, 700, 30, "easeOut") { i ->
        val side = if (i % 2 == 0) -1.0 else 1.0
        listOf(Keyframe(0.0, y = side * 0.5, rotation = side * 90, opacity = 0.0), REST)
    },
    preset("typewriter", "Typewriter", UnitMode.LETTER, 60, 90, "linear") {
        listOf(Keyframe(0.0, opacity = 0.0), Keyframe(0.01), REST)
    },
)

fun applyPreset(presetId: String, text: String, style: TextStyle = TextStyle()): AnimationSpec {
    val preset = PRESETS.first { it.id == presetId }
    return preset.build(splitPieces(text, preset.mode), style)
}
