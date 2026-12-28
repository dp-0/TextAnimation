package com.example.textanimation.analysis

import com.example.textanimation.scene.SceneAction
import com.example.textanimation.scene.buildScene
import com.example.textanimation.spec.AnimationSpec

data class Suggestion(val presetId: String, val name: String, val reason: String, val spec: AnimationSpec)

private val WORD_PRESETS = mapOf(
    "stop" to "snap", "wait" to "slow-fade", "jump" to "jump", "bounce" to "bounce",
    "dive" to "dive", "slide" to "slide", "shake" to "shake",
)

/** Up to four presets for [text], best first. Empty for blank text. */
fun suggest(text: String): List<Suggestion> {
    if (text.isBlank()) return emptyList()
    val scores = mutableMapOf<String, Int>()
    val reasons = mutableMapOf<String, Pair<Int, String>>()
    fun favor(id: String, points: Int, reason: String) {
        scores[id] = (scores[id] ?: 0) + points
        if (points > (reasons[id]?.first ?: 0)) reasons[id] = points to reason
    }

    val words = text.trim().split(Regex("\\s+"))
    words.map { w -> w.lowercase().filter { it.isLetter() } }.distinct().forEach { w ->
        WORD_PRESETS[w]?.let { favor(it, 4, "Matches the word \"$w\"") }
    }
    if (text.any { it.isUpperCase() } && text.none { it.isLowerCase() }) {
        favor("snap", 2, "All capitals reads as a shout")
        favor("split", 2, "All capitals suits a bold entrance")
    }
    if ('!' in text) {
        favor("snap", 2, "The exclamation mark calls for impact")
        favor("split", 1, "The exclamation mark calls for energy")
    }
    if ("..." in text || "…" in text) {
        favor("slow-fade", 3, "The ellipsis suggests a slow reveal")
        favor("typewriter", 2, "The ellipsis suggests suspense")
    }
    if ('?' in text) favor("stretch", 1, "A question suits a growing reveal")
    if (words.size > 6) favor("typewriter", 3, "Longer text is easier to read as it types")

    val scene = buildScene(text)?.let { built ->
        val action = requireNotNull(SceneAction.of(built.motionId))
        val letter = built.units[requireNotNull(built.scene).actorIndex].text
        Suggestion(action.id, "${action.title} scene", "\"$letter\" ${action.reason}, acting out your word", built)
    }
    val motions = PRESETS.sortedByDescending { scores[it.id] ?: 0 }.take(if (scene == null) 4 else 3).map {
        Suggestion(it.id, it.name, reasons[it.id]?.second ?: "Works well with most text", applyPreset(it.id, text))
    }
    return listOfNotNull(scene) + motions
}
