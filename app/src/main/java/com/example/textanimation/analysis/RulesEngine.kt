package com.example.textanimation.analysis

import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.spec.AnimationSpec

data class Suggestion(val id: String, val name: String, val reason: String, val spec: AnimationSpec)

/** Up to four ways to animate [text], the app's own pick first. Empty if it cannot be drawn. */
fun suggest(text: String): List<Suggestion> = (0..3).mapNotNull { choice ->
    val spec = buildSpec(text, choice = choice) ?: return@mapNotNull null
    val act = spec.acts.first()
    val animation = requireNotNull(Animation.of(act.animationId))
    val letter = spec.text[act.letterIndex]
    val more = if (spec.scenes.isEmpty()) "" else ", one letter in every word over ${spec.scenes.size} parts"
    Suggestion(animation.id, "${animation.title}: $letter", "\"$letter\" moves$more", spec)
}.distinctBy { it.spec.acts }
