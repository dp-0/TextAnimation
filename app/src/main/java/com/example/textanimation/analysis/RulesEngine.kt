package com.example.textanimation.analysis

import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.wordsOf
import com.example.textanimation.spec.AnimationSpec

data class Suggestion(val id: String, val name: String, val reason: String, val spec: AnimationSpec)

/** Up to four ways to animate [text], the app's own pick first. Empty if it cannot be drawn. */
fun suggest(text: String): List<Suggestion> = (0..3).mapNotNull { choice ->
    val spec = buildSpec(text, choice = choice) ?: return@mapNotNull null
    val words = wordsOf(spec.text)
    val act = spec.acts.first()
    val animation = requireNotNull(Animation.of(act.animationId))
    val letter = words.first()[act.actorIndex]
    val more = if (words.size > 1) ", and one letter in each other word" else ""
    Suggestion(animation.id, "${animation.title}: $letter", "\"$letter\" in ${words.first()} moves$more", spec)
}.distinctBy { it.spec.acts }
