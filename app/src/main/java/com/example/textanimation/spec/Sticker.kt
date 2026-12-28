package com.example.textanimation.spec

import kotlinx.serialization.Serializable

enum class StickerKind { STICKMAN, EMOJI }

enum class StickMove(val title: String) {
    WAVE("Wave"), DANCE("Dance"), RUN("Run"), JUMP("Jump"), POINT("Point"), CLAP("Clap"), SIT("Sit")
}

enum class EmojiMove(val title: String) {
    STILL("Still"), BOUNCE("Bounce"), SPIN("Spin"), PULSE("Pulse"), SHAKE("Shake")
}

val StickMove.id: String get() = name.lowercase()
val EmojiMove.id: String get() = name.lowercase()

const val MAX_STICKERS = 5
val STICKER_SIZE = 0.08..0.8

/**
 * Something moving on top of the text. [x] and [y] are its centre as fractions of the canvas, [size] a
 * fraction of the canvas's shorter side. [move] is a [StickMove] or [EmojiMove] id, by [kind].
 */
@Serializable
data class Sticker(
    val kind: StickerKind,
    val move: String,
    val emoji: String = "",
    val x: Double = 0.5,
    val y: Double = 0.78,
    val size: Double = 0.25,
    val flipped: Boolean = false,
)
