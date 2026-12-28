package com.example.textanimation.scene

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.TextStyle

/** Thickness of a letter stroke, in cap heights. */
const val STROKE_WIDTH = 0.22f
private const val LETTER_STEP = STROKE_WIDTH + 0.20f
private const val WORD_GAP = 0.45f
private const val LINE_STEP = 2.3f
// Text fills less than the canvas, so limbs, jumps and swells have room.
private const val MAX_FILL = 0.7f
private const val SCENE_MS = 3000L

/** Characters phone keyboards type that mean one we have drawn. */
private val SAME_AS = mapOf("’" to "'", "‘" to "'", "“" to "\"", "”" to "\"", "…" to "...", "–" to "-", "—" to "-")

/** The words of [text] in characters we can draw, where there is a plain equivalent. */
fun wordsOf(text: String): List<String> {
    var plain = text
    SAME_AS.forEach { (from, to) -> plain = plain.replace(from, to) }
    return plain.split(Regex("\\s+")).filter { it.isNotEmpty() }
}

fun canDraw(text: String) = wordsOf(text).all { word -> word.all { rigFor(it.toString()) != null } }

/** Letters whose animation shows off best, strongest first. */
private const val RANKING = "PKTVOMASWYZXGCJIRLBDEFHNQU"

private val DEFAULTS = mapOf(
    'A' to Animation.SPLIT, 'B' to Animation.PUFF, 'C' to Animation.CHOMP, 'D' to Animation.WIDE,
    'E' to Animation.STRETCH, 'F' to Animation.HELLO, 'G' to Animation.SPIN, 'H' to Animation.JUMP,
    'I' to Animation.STRETCH, 'J' to Animation.SWING, 'K' to Animation.KICK, 'L' to Animation.SLIDE,
    'M' to Animation.WALK, 'N' to Animation.FLIP, 'O' to Animation.ROLL, 'P' to Animation.ZOOM,
    'Q' to Animation.SHAKE, 'R' to Animation.WALK, 'S' to Animation.SLITHER, 'T' to Animation.HELICOPTER,
    'U' to Animation.SKIP, 'V' to Animation.FLY, 'W' to Animation.WAVE, 'X' to Animation.SPIN,
    'Y' to Animation.CHEER, 'Z' to Animation.SLEEP, '0' to Animation.ROLL,
)

/** The animation a character gets unless the user picks another. */
fun defaultAnimation(character: Char): Animation =
    DEFAULTS[character.uppercaseChar()] ?: if (character.isDigit()) Animation.SPIN else Animation.JUMP

/** Positions in [word], best actor first. */
fun rankedLetters(word: String): List<Int> = word.indices.sortedBy {
    val rank = RANKING.indexOf(word[it].uppercaseChar())
    when {
        rank >= 0 -> rank
        word[it].isDigit() -> RANKING.length
        else -> RANKING.length + 1
    }
}

/**
 * The letter of [word] that moves, and how; the index counts within the word. [choice] 0 is the app's own
 * pick: the animation the word names, if it names one. Higher numbers move to other letters, then other
 * animations.
 */
fun autoAct(word: String, choice: Int = 0): Act {
    val ranked = rankedLetters(word)
    val actor = ranked[choice % ranked.size]
    val named = Animation.entries.firstOrNull { it.namedBy(word) }
    val base = if (choice == 0 && named != null) named else defaultAnimation(word[actor])
    val animation = Animation.entries[(base.ordinal + choice / ranked.size) % Animation.entries.size]
    return Act(actor, animation.id)
}

/** Null when the text is blank, too long, or has characters we have not drawn. One letter of each shot moves. */
fun buildSpec(text: String, style: TextStyle = TextStyle(), choice: Int = 0): AnimationSpec? {
    val words = wordsOf(text)
    val joined = words.joinToString(" ")
    if (words.isEmpty() || joined.length > LIMITS.MAX_TEXT_CHARS || !canDraw(joined)) return null
    val starts = startsOf(words.map { it.length })
    val shots = shotWords(words)
    var first = 0
    val acts = shots.map { shot ->
        val star = first + starWord(shot)
        first += shot.size
        autoAct(words[star], choice).let { it.copy(letterIndex = starts[star] + it.letterIndex) }
    }
    val scenes = if (shots.size == 1) emptyList() else shots.map { Scene(it.size, SCENE_MS.toInt()) }
    return AnimationSpec(joined, acts, durationFor(shots.size), style, scenes)
}

/**
 * [text] with one letter of each scene playing [animation]. [turn] steps through the scene's letters, so
 * neighbouring suggestions move different ones. Null if the text cannot be drawn.
 */
fun specWith(text: String, animation: Animation, style: TextStyle = TextStyle(), turn: Int = 0): AnimationSpec? {
    val spec = buildSpec(text, style) ?: return null
    val acts = shotsOf(spec).map { shot ->
        val words = shot.spec.text
        val letters = words.indices.filter { words[it].isLetterOrDigit() }
            .ifEmpty { words.indices.filter { words[it] != ' ' } }
        Act(shot.offset + letters[turn.mod(letters.size)], animation.id)
    }
    return spec.copy(acts = acts)
}

/** Where each word begins in the joined text. */
fun startsOf(lengths: List<Int>): List<Int> = lengths.runningFold(0) { start, length -> start + length + 1 }.dropLast(1)

fun durationFor(animated: Int): Long = (animated.coerceAtLeast(1) * SCENE_MS).coerceAtMost(LIMITS.MAX_CLIP_MS)

/** One frame in canvas pixels. [cap] is the height of a capital. */
class SceneFrame(val lines: List<Line>, val dots: List<Dot>, val cap: Float)

/** Where a word sits, in cap heights: x from the text's centre line, y from the top of the first line. */
private class Placed(val rigs: List<Rig>, val lefts: List<Float>, val row: Int)

private fun wordWidth(rigs: List<Rig>) = rigs.sumOf { it.width.toDouble() }.toFloat() + LETTER_STEP * (rigs.size - 1)

private fun wrap(words: List<List<Rig>>, widest: Float): List<Placed> {
    val rows = mutableListOf(mutableListOf<List<Rig>>())
    var used = 0f
    for (rigs in words) {
        val width = wordWidth(rigs)
        val extra = if (rows.last().isEmpty()) width else LETTER_STEP + WORD_GAP + width
        if (rows.last().isNotEmpty() && used + extra > widest) {
            rows.add(mutableListOf(rigs))
            used = width
        } else {
            rows.last().add(rigs)
            used += extra
        }
    }
    return rows.flatMapIndexed { row, rowWords ->
        val total = rowWords.sumOf { wordWidth(it).toDouble() }.toFloat() + (LETTER_STEP + WORD_GAP) * (rowWords.size - 1)
        var x = -total / 2
        rowWords.map { rigs ->
            val lefts = rigs.map { rig -> x.also { x += rig.width + LETTER_STEP } }
            x += WORD_GAP
            Placed(rigs, lefts, row)
        }
    }
}

/** The text at rest: pixel size of a capital, where its centre line is, and every word's place. */
private class TextLayout(val cap: Float, val originX: Float, val originY: Float, val words: List<Placed>) {
    val starts = startsOf(words.map { it.rigs.size })
}

private fun layout(spec: AnimationSpec, width: Int, height: Int): TextLayout {
    val words = wordsOf(spec.text).map { word -> word.map { requireNotNull(rigFor(it.toString())) } }

    // The largest size up to the chosen one at which everything fits.
    var cap = (spec.style.sizeFraction * height * 1.5).toFloat()
    var placed: List<Placed>
    while (true) {
        val widest = MAX_FILL * width / cap
        placed = wrap(words, widest)
        val rows = placed.last().row + 1
        val fits = words.all { wordWidth(it) <= widest } && ((rows - 1) * LINE_STEP + 1) * cap <= MAX_FILL * height
        if (fits || cap <= 2f) break
        cap *= 0.9f
    }
    cap *= spec.style.zoom.toFloat()
    val rows = placed.last().row + 1
    val originX = (spec.style.positionX * width).toFloat()
    val originY = (spec.style.positionY * height).toFloat() - ((rows - 1) * LINE_STEP + 1) * cap / 2
    return TextLayout(cap, originX, originY, placed)
}

/**
 * The position in the text of the character resting at pixel ([x], [y]) in the shot on screen at [timeMs],
 * or null if there is none there.
 */
fun letterAt(spec: AnimationSpec, x: Float, y: Float, width: Int, height: Int, timeMs: Long = 0): Int? {
    val shot = shotAt(spec, timeMs)
    return restingLetter(shot.spec, x, y, width, height)?.plus(shot.offset)
}

private fun restingLetter(spec: AnimationSpec, x: Float, y: Float, width: Int, height: Int): Int? {
    val text = layout(spec, width, height)
    val atX = (x - text.originX) / text.cap
    val atY = (y - text.originY) / text.cap
    text.words.forEachIndexed { w, word ->
        val top = word.row * LINE_STEP
        if (atY < top - 0.45f || atY > top + 1.5f) return@forEachIndexed
        word.rigs.forEachIndexed { i, rig ->
            // Narrow letters like I still get a finger-sized target, up to half way to their neighbours.
            if (atX >= word.lefts[i] - LETTER_STEP / 2 && atX <= word.lefts[i] + rig.width + LETTER_STEP / 2) {
                return text.starts[w] + i
            }
        }
    }
    return null
}

/** What to draw at [timeMs] on a canvas of [width] by [height] pixels. The spec must be valid. */
fun sceneFrame(spec: AnimationSpec, timeMs: Long, width: Int, height: Int): SceneFrame {
    val shot = shotAt(spec, timeMs)
    return shotFrame(shot.spec, timeMs - shot.startMs, width, height)
}

private fun shotFrame(spec: AnimationSpec, timeMs: Long, width: Int, height: Int): SceneFrame {
    val text = layout(spec, width, height)
    val cap = text.cap

    // One animated character at a time, each in an equal share of the clip.
    val slot = spec.durationMs.toFloat() / spec.acts.size.coerceAtLeast(1)
    val active = (timeMs / slot).toInt().coerceIn(0, (spec.acts.size - 1).coerceAtLeast(0))
    val act = spec.acts.getOrNull(active)
    var actor: Actor? = null
    var w = -1
    var index = -1
    var left = 0f
    var top = 0f
    if (act != null) {
        w = text.starts.indexOfLast { it <= act.letterIndex }
        index = act.letterIndex - text.starts[w]
        val star = text.words[w]
        left = star.lefts[index]
        top = star.row * LINE_STEP
        actor = Actor(
            rig = star.rigs[index],
            viewCentre = Pt((width / 2f - text.originX) / cap - left, (height / 2f - text.originY) / cap - top),
            viewWidth = width / cap,
            viewHeight = height / cap,
        )
        val progress = ((timeMs - active * slot) / slot).coerceIn(0f, 1f)
        requireNotNull(Animation.of(act.animationId)).play(actor, progress)
    }

    val moving = actor
    val lines = mutableListOf<Line>()
    val dots = mutableListOf<Dot>()
    fun pixel(x: Float, y: Float) = Pt(text.originX + x * cap, text.originY + y * cap)

    text.words.forEachIndexed { j, word ->
        word.rigs.forEachIndexed letters@{ i, rig ->
            if (j == w && i == index) return@letters
            val x = word.lefts[i]
            val y = word.row * LINE_STEP
            var dx = 0f
            var nudge = Nudge()
            if (moving != null) {
                val after = x > left
                if (y == top) dx += if (after) moving.roomRight else -moving.roomLeft
                dx += (if (after) 1 else -1) * moving.viewWidth * moving.clear
                if (j == w && i == index + 1) nudge = moving.next
            }
            val still = Actor(rig, Pt(0f, 0f), 0f, 0f)
            still.draw(change = still.transform(dx = dx + nudge.dx, dy = nudge.dy, degrees = nudge.degrees))
            still.lines.forEach { line -> lines += Line(line.points.map { pixel(x + it.x, y + it.y) }) }
        }
    }
    // The animated character goes on top.
    moving?.lines?.forEach { line -> lines += Line(line.points.map { pixel(left + it.x, top + it.y) }, line.weight) }
    moving?.dots?.forEach { dots += Dot(pixel(left + it.centre.x, top + it.centre.y), it.radius * cap) }
    return SceneFrame(lines, dots, cap)
}
