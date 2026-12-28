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

/** What one word does: the letter at [actorIndex] plays the animation [animationId] from the library. */
@Serializable
data class Act(val actorIndex: Int, val animationId: String)

/** [text] is words separated by single spaces; [acts] has one entry per word, played in order. */
@Serializable
data class AnimationSpec(
    val text: String,
    val acts: List<Act>,
    val durationMs: Long,
    val style: TextStyle = TextStyle(),
)
