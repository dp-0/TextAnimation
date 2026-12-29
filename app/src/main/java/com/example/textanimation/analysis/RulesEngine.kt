package com.example.textanimation.analysis

import com.example.textanimation.editor.withFigure
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.rigFor
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.id

data class Suggestion(val id: String, val name: String, val reason: String, val spec: AnimationSpec)

/**
 * Up to four ways to animate [text], the app's own pick first, then one stick-man swap for its first drawn
 * character. Empty if it cannot be drawn.
 */
fun suggest(text: String): List<Suggestion> {
    val animated = (0..3).mapNotNull { choice ->
        val spec = buildSpec(text, choice = choice) ?: return@mapNotNull null
        val act = spec.acts.first()
        val animation = requireNotNull(Animation.of(act.animationId))
        val letter = spec.text[act.letterIndex]
        val more = if (spec.scenes.isEmpty()) "" else ", one letter in every word over ${spec.scenes.size} parts"
        Suggestion(animation.id, "${animation.title}: $letter", "\"$letter\" moves$more", spec)
    }.distinctBy { it.spec.acts }
    return animated + listOfNotNull(stickManSwap(text))
}

/**
 * The first character of [text] that has a drawn shape, swapped for a waving stick-man. Null if there is none
 * or the text cannot be drawn.
 */
private fun stickManSwap(text: String): Suggestion? {
    val index = text.indexOfFirst { rigFor(it.toString()) != null }
    if (index < 0) return null
    val spec = buildSpec(text)?.withFigure(index, StickMove.WAVE.id) ?: return null
    val letter = text[index]
    return Suggestion("stickman-${StickMove.WAVE.id}", "Stick-man: $letter", "\"$letter\" becomes a stick-man", spec)
}
