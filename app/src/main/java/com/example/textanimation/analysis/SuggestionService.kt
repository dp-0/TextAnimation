package com.example.textanimation.analysis

import com.example.textanimation.ai.AiClient
import com.example.textanimation.ai.AiConfig
import com.example.textanimation.ai.AiResult
import com.example.textanimation.ai.Reason
import com.example.textanimation.config.LIMITS

enum class Source { RULES, AI }

data class Suggestions(val source: Source, val notice: String?, val items: List<Suggestion>)

class SuggestionService(private val ai: AiClient) {
    suspend fun get(text: String, config: AiConfig?, offlineOnly: Boolean): Suggestions {
        if (text.isBlank() || text.length > LIMITS.MAX_TEXT_CHARS) return Suggestions(Source.RULES, null, emptyList())
        val rules = suggest(text)
        if (offlineOnly) return Suggestions(Source.RULES, "Offline-only mode: using on-device suggestions.", rules)
        if (config == null) return Suggestions(Source.RULES, null, rules)
        return when (val result = ai.suggest(config, text.trim())) {
            is AiResult.Ok -> {
                val pick = Suggestion("ai", "AI pick", "Suggested by your AI provider", result.spec)
                Suggestions(Source.AI, null, listOf(pick) + rules)
            }
            is AiResult.Failed -> Suggestions(Source.RULES, "${result.reason.message()} Showing on-device suggestions.", rules)
        }
    }
}

fun Reason.message(): String = when (this) {
    Reason.NETWORK -> "Could not reach the AI provider (network error)."
    Reason.TIMEOUT -> "The AI provider took too long to answer."
    Reason.HTTP -> "The AI provider rejected the request. Check the key, model and URL."
    Reason.INVALID -> "The AI reply was not a usable animation."
    Reason.BAD_URL -> "The provider URL or key is not allowed. Use an https:// address."
}
