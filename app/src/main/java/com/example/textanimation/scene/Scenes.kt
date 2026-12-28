package com.example.textanimation.scene

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Keyframe
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.UnitMode
import com.example.textanimation.spec.splitPieces

const val STROKE_WIDTH = 0.22f
private const val LETTER_GAP = 0.20f
private const val WORD_GAP = 0.45f
private const val SCENE_MS = 3000L

/** A scene is one line, so longer text would be too small to read. */
private const val MAX_SCENE_LETTERS = 16

/** Scenes start black on off-white. */
val SCENE_STYLE = TextStyle(color = "#000000", background = "#FAFAFA")

/** [width] is the resting width of the text, in cap heights. */
class SceneFrame(val lines: List<Line>, val dots: List<Dot>, val width: Float)

/** The characters of [spec] that can take the lead in [action]. */
fun actorsFor(action: SceneAction, spec: AnimationSpec): List<Int> {
    if (spec.units.isEmpty()) return emptyList()
    // Everything grows together, so there is nobody to choose.
    if (action == SceneAction.GROW) return listOf(0)
    return spec.units.indices.filter { i ->
        val letter = spec.units[i].text.singleOrNull()
        // A kick needs a neighbour in the same word to hit.
        letter != null && (letter.isLetter() || letter.toString() in action.preference) &&
            (action != SceneAction.KICK || (i + 1 < spec.units.size && !spec.units[i + 1].spaceBefore))
    }
}

/** The best actor among [candidates]: by preference, then the earliest. */
private fun cast(action: SceneAction, units: List<AnimUnit>, candidates: List<Int>): Int? {
    if (action == SceneAction.SKIP) {
        candidates.firstOrNull { it + 1 < units.size && !units[it + 1].spaceBefore && units[it + 1].text == units[it].text }
            ?.let { return it }
    }
    return candidates.minByOrNull {
        val rank = action.preference.indexOf(units[it].text)
        if (rank < 0) Int.MAX_VALUE else rank
    }
}

/**
 * A scene for [text], or null if it cannot have one. With no [action] given, the text must
 * contain an action word; the first one found is acted out.
 */
fun buildScene(text: String, style: TextStyle = SCENE_STYLE, action: SceneAction? = null): AnimationSpec? {
    if (text.isBlank() || text.length > LIMITS.MAX_TEXT_CHARS) return null
    val pieces = splitPieces(text, UnitMode.LETTER)
    if (pieces.size > MAX_SCENE_LETTERS || pieces.any { rigFor(it.text) == null }) return null
    val words = text.trim().split(Regex("\\s+"))
    var word = -1
    var chosen = action
    for ((i, candidate) in words.withIndex()) {
        val found = SceneAction.entries.firstOrNull { it.matches(candidate) }
        if (found != null && (action == null || found == action)) {
            word = i
            chosen = found
            break
        }
    }
    val acting = chosen ?: return null

    val rest = listOf(Keyframe(t = 0.0), Keyframe(t = 1.0))
    val spec = AnimationSpec(
        motionId = acting.id,
        durationMs = SCENE_MS,
        style = style,
        units = pieces.map { AnimUnit(it.text, it.spaceBefore, 0, SCENE_MS, "linear", rest) },
    )
    val start = words.take(maxOf(word, 0)).sumOf { it.length }
    val inWord = if (word < 0) spec.units.indices else start until start + words[word].length
    val everyone = actorsFor(acting, spec)
    val actor = cast(acting, spec.units, everyone.filter { it in inWord })
        ?: cast(acting, spec.units, everyone)
        ?: return null
    return spec.copy(scene = Scene(acting.id, actor))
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
    val stage = Stage(rigs, lefts, x, scene.actorIndex, progress)
    stage.play(requireNotNull(SceneAction.of(scene.actionId)))
    return SceneFrame(stage.lines, stage.dots, x)
}
