package com.example.textanimation.spec

import kotlinx.serialization.Serializable

@Serializable
data class TextStyle(
    val sizeFraction: Double = 0.12,
    val color: String = "#000000",
    val background: String = "#FAFAFA",
    val positionX: Double = 0.5,
    val positionY: Double = 0.5,
)

/** The character at [letterIndex] of the text plays the animation [animationId] from the library. */
@Serializable
data class Act(val letterIndex: Int, val animationId: String)

/** [text] is words separated by single spaces; [acts] are the animated characters, played in reading order. */
@Serializable
data class AnimationSpec(
    val text: String,
    val acts: List<Act>,
    val durationMs: Long,
    val style: TextStyle = TextStyle(),
)
