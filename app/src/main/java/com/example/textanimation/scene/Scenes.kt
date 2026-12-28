package com.example.textanimation.scene

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Keyframe
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.UnitMode
import com.example.textanimation.spec.splitPieces

const val KICK = "kick"
const val STROKE_WIDTH = 0.22f
const val THIN_WIDTH = 0.04f
private const val LETTER_GAP = 0.20f
private const val WORD_GAP = 0.45f
private const val SCENE_MS = 3000L

/** A scene is one line, so longer text would be too small to read. */
private const val MAX_SCENE_LETTERS = 16
private val KICK_WORD = Regex("kick(s|ed|ing)?[!?.,]*", RegexOption.IGNORE_CASE)

/** The letters that can kick: each needs a neighbour in the same word to hit. */
fun kickActors(spec: AnimationSpec): List<Int> = (0 until spec.units.size - 1).filter {
    spec.units[it].text.single().isLetter() && !spec.units[it + 1].spaceBefore
}

/** Scenes start black on off-white. */
val SCENE_STYLE = TextStyle(color = "#000000", background = "#FAFAFA")

class Line(val points: List<Pt>, val thin: Boolean = false)

class Dot(val centre: Pt, val radius: Float)

/** [width] is the resting width of the text, in cap heights. */
class SceneFrame(val lines: List<Line>, val dots: List<Dot>, val width: Float)

/** Null unless the text is short, has a form of "kick", and we can draw every character of it. */
fun buildScene(text: String, style: TextStyle = SCENE_STYLE): AnimationSpec? {
    if (text.length > LIMITS.MAX_TEXT_CHARS) return null
    val pieces = splitPieces(text, UnitMode.LETTER)
    if (pieces.size > MAX_SCENE_LETTERS || pieces.any { rigFor(it.text) == null }) return null
    val words = text.trim().split(Regex("\\s+"))
    val word = words.indexOfFirst { KICK_WORD.matches(it) }
    if (word < 0) return null
    // The word's first letter is its K.
    val actor = words.take(word).sumOf { it.length }
    val rest = listOf(Keyframe(t = 0.0), Keyframe(t = 1.0))
    return AnimationSpec(
        motionId = KICK,
        durationMs = SCENE_MS,
        style = style,
        units = pieces.map { AnimUnit(it.text, it.spaceBefore, 0, SCENE_MS, "linear", rest) },
        scene = Scene(KICK, actor),
    )
}

/** What to draw at [timeMs]. The spec must have a valid scene. */
fun sceneFrame(spec: AnimationSpec, timeMs: Long): SceneFrame {
    val scene = requireNotNull(spec.scene)
    val rigs = spec.units.map { requireNotNull(rigFor(it.text)) }
    var x = 0f
    val lefts = rigs.mapIndexed { i, rig ->
        if (i > 0) x += STROKE_WIDTH + LETTER_GAP + if (spec.units[i].spaceBefore) WORD_GAP else 0f
        val left = x
        x += rig.width
        left
    }
    val progress = (timeMs.toFloat() / spec.durationMs).coerceIn(0f, 1f)
    val (lines, dots) = kickFrame(rigs, lefts, scene.actorIndex, progress)
    return SceneFrame(lines, dots, x)
}
