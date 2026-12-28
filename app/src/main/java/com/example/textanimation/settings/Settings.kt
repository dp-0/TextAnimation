package com.example.textanimation.settings

import com.example.textanimation.ai.AiConfig
import com.example.textanimation.ai.Protocol
import com.example.textanimation.net.isAllowedBaseUrl

enum class ExportFormat { GIF, MP4 }

enum class ClipSize(val width: Int, val height: Int) { SQUARE(720, 720), PORTRAIT(720, 1280), LANDSCAPE(1280, 720) }

data class AppSettings(
    val aiEnabled: Boolean = false,
    val protocol: Protocol = Protocol.ANTHROPIC,
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val defaultFormat: ExportFormat = ExportFormat.MP4,
    val defaultSize: ClipSize = ClipSize.SQUARE,
    val offlineOnly: Boolean = false,
) {
    override fun toString() = "AppSettings(aiEnabled=$aiEnabled, protocol=$protocol, offlineOnly=$offlineOnly)"
}

fun validateSettings(s: AppSettings, debug: Boolean): List<String> {
    if (!s.aiEnabled) return emptyList()
    return buildList {
        if (!isAllowedBaseUrl(s.baseUrl, debug)) add("Enter an https:// provider URL.")
        if (s.model.isBlank()) add("Enter a model name.")
        if (s.apiKey.isBlank()) add("Enter an API key.")
    }
}

fun AppSettings.aiConfig(): AiConfig? =
    if (aiEnabled && baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()) {
        AiConfig(protocol, baseUrl, model, apiKey)
    } else {
        null
    }
