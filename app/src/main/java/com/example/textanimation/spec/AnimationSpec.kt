package com.example.textanimation.spec

import kotlinx.serialization.Serializable

val ZOOM_RANGE = 0.3..2.5

@Serializable
data class TextStyle(
    val sizeFraction: Double = 0.12,
    val color: String = "#000000",
    val background: String = "#FAFAFA",
    val positionX: Double = 0.5,
    val positionY: Double = 0.5,
    /** The user's own scaling of the fitted text; above 1 it may run off the canvas. */
    val zoom: Double = 1.0,
    /** Absolute path of the app's own copy of a picture behind the text; null for the plain [background] colour. */
    val backgroundImage: String? = null,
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
    /** Words type in like a subtitle, each before its letter moves, instead of all showing at once. */
    val typewriter: Boolean = false,
    val stickers: List<Sticker> = emptyList(),
    /** In reading order; these characters are not drawn as letters. */
    val figures: List<Figure> = emptyList(),
)
