package com.example.textanimation.spec

import kotlinx.serialization.Serializable

@Serializable
enum class FontChoice { SANS, SERIF, MONO, CONDENSED }

@Serializable
data class TextStyle(
    val font: FontChoice = FontChoice.SANS,
    val sizeFraction: Double = 0.12,
    val color: String = "#FFFFFF",
    val background: String = "#000000",
    val positionX: Double = 0.5,
    val positionY: Double = 0.5,
)

/** [color] null means the style's color. */
@Serializable
data class Keyframe(
    val t: Double,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val scale: Double = 1.0,
    val rotation: Double = 0.0,
    val opacity: Double = 1.0,
    val color: String? = null,
)

@Serializable
data class AnimUnit(
    val text: String,
    val spaceBefore: Boolean,
    val startMs: Long,
    val durationMs: Long,
    val easing: String,
    val keyframes: List<Keyframe>,
)

@Serializable
data class Scene(val actionId: String, val actorIndex: Int)

@Serializable
data class AnimationSpec(
    val version: Int = 1,
    val motionId: String,
    val durationMs: Long,
    val style: TextStyle = TextStyle(),
    val units: List<AnimUnit>,
    /** When set, the letters act out a word and per-unit keyframes are not used. */
    val scene: Scene? = null,
)

val EASINGS = setOf("linear", "easeIn", "easeOut", "easeInOut", "bounce")
