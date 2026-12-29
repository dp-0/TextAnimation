package com.example.textanimation.spec

import kotlinx.serialization.Serializable

enum class StickMove(val title: String) {
    WAVE("Wave"), DANCE("Dance"), RUN("Run"), JUMP("Jump"), POINT("Point"), CLAP("Clap"), SIT("Sit")
}

val StickMove.id: String get() = name.lowercase()

const val MAX_STICKERS = 5
val STICKER_SIZE = 0.08..0.8

/**
 * The character at [letterIndex] of the text is replaced by the stick-man doing [move]. With an [animation]
 * (a letter animation's id) it takes a turn like a letter and plays that instead.
 */
@Serializable
data class Figure(val letterIndex: Int, val move: String, val animation: String? = null)

/** A stick-man placed on the canvas. [x] and [y] are its centre, [size] a fraction of the canvas's shorter side. */
@Serializable
data class Sticker(
    /** A [StickMove] id. */
    val move: String,
    val x: Double = 0.5,
    val y: Double = 0.78,
    val size: Double = 0.25,
    val flipped: Boolean = false,
    /** A letter animation's id, repeated instead of [move] when set. */
    val animation: String? = null,
)
