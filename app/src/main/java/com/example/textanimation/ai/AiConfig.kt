package com.example.textanimation.ai

import com.example.textanimation.spec.AnimationSpec

enum class Protocol { ANTHROPIC, OPENAI }

data class AiConfig(val protocol: Protocol, val baseUrl: String, val model: String, val apiKey: String) {
    // The key must not reach logs through a stray toString().
    override fun toString() = "AiConfig($protocol, $baseUrl, $model)"
}

enum class Reason { NETWORK, TIMEOUT, HTTP, INVALID, BAD_URL }

sealed interface AiResult {
    data class Ok(val spec: AnimationSpec) : AiResult
    data class Failed(val reason: Reason) : AiResult
}

interface AiClient {
    suspend fun suggest(config: AiConfig, text: String): AiResult

    /** Null means the provider answered successfully. */
    suspend fun testConnection(config: AiConfig): Reason?
}
