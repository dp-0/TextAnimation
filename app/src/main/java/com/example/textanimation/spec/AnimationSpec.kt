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

/** A shot: the next [words] words of the text, alone on screen. [weight] is its share of the clip's time. */
@Serializable
data class Scene(val words: Int, val weight: Int)

/**
 * [text] is words separated by single spaces; [acts] are the animated characters, played in reading order.
 * [scenes] split the words into shots shown one after another; empty means all the text is one shot.
 */
@Serializable
data class AnimationSpec(
    val text: String,
    val acts: List<Act>,
    val durationMs: Long,
    val style: TextStyle = TextStyle(),
    val scenes: List<Scene> = emptyList(),
)
