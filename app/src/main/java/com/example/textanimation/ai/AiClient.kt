package com.example.textanimation.ai

import com.example.textanimation.config.LIMITS
import com.example.textanimation.net.isAllowedBaseUrl
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.wordsOf
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Scene
import com.example.textanimation.spec.validateSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

private val json = Json { ignoreUnknownKeys = true }
private val JSON_TYPE = "application/json".toMediaType()
private const val MAX_REPLY_BYTES = 2_000_000L

@Serializable
private data class Reply(val scenes: List<ReplyScene>)

@Serializable
private data class ReplyScene(val words: String, val letter: Int, val animation: String, val seconds: Double = 3.0)

/** Nothing here is logged: requests, keys and replies stay private. */
class HttpAiClient(
    http: OkHttpClient,
    private val debug: Boolean,
    timeoutMs: Long = 20_000,
) : AiClient {
    // Redirects stay off so the key is never forwarded to another host.
    private val http = http.newBuilder()
        .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun suggest(config: AiConfig, text: String): AiResult {
        val (failure, body) = send(config, userPrompt(text), maxTokens = 8000, system = SYSTEM_PROMPT)
        if (failure != null) return AiResult.Failed(failure)
        val spec = parse(config.protocol, body, text) ?: return AiResult.Failed(Reason.INVALID)
        return AiResult.Ok(spec)
    }

    override suspend fun testConnection(config: AiConfig): Reason? =
        send(config, "Hi", maxTokens = 1, system = null).first

    private suspend fun send(config: AiConfig, text: String, maxTokens: Int, system: String?): Pair<Reason?, String> {
        if (!isAllowedBaseUrl(config.baseUrl, debug)) return Reason.BAD_URL to ""
        return withContext(Dispatchers.IO) {
            try {
                http.newCall(request(config, text, maxTokens, system)).execute().use { response ->
                    if (!response.isSuccessful) Reason.HTTP to ""
                    else null to response.peekBody(MAX_REPLY_BYTES).string()
                }
            } catch (e: InterruptedIOException) {
                Reason.TIMEOUT to ""
            } catch (e: IOException) {
                Reason.NETWORK to ""
            } catch (e: IllegalArgumentException) {
                // A key or URL with characters that cannot go in a request.
                Reason.BAD_URL to ""
            }
        }
    }

    private fun request(config: AiConfig, text: String, maxTokens: Int, system: String?): Request {
        val base = config.baseUrl.trim().trimEnd('/').removeSuffix("/v1")
        val anthropic = config.protocol == Protocol.ANTHROPIC
        val body = buildJsonObject {
            put("model", config.model.trim())
            // OpenAI-compatible servers disagree on the token-limit field, so only the test sends one.
            if (anthropic || system == null) put("max_tokens", maxTokens)
            if (anthropic && system != null) put("system", system)
            putJsonArray("messages") {
                if (!anthropic && system != null) add(message("system", system))
                add(message("user", text))
            }
        }
        val builder = Request.Builder()
            .url(base + if (anthropic) "/v1/messages" else "/v1/chat/completions")
            .post(body.toString().toRequestBody(JSON_TYPE))
        if (anthropic) {
            builder.header("x-api-key", config.apiKey.trim()).header("anthropic-version", "2023-06-01")
        } else {
            builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }
        return builder.build()
    }

    private fun message(role: String, content: String): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    private fun parse(protocol: Protocol, body: String, text: String): AnimationSpec? = try {
        val root = json.parseToJsonElement(body).jsonObject
        val reply = when (protocol) {
            Protocol.ANTHROPIC -> root.getValue("content").jsonArray.map { it.jsonObject }
                .first { it["type"]?.jsonPrimitive?.content == "text" }
                .getValue("text").jsonPrimitive.content
            Protocol.OPENAI -> root.getValue("choices").jsonArray.first().jsonObject
                .getValue("message").jsonObject.getValue("content").jsonPrimitive.content
        }
        buildSpec(text)?.let { planned(it, json.decodeFromString<Reply>(stripFences(reply)).scenes) }
    } catch (e: IllegalArgumentException) {
        null // Covers malformed JSON and wrong element types.
    } catch (e: NoSuchElementException) {
        null
    }

    /** Null unless the scenes use every word of the text once, in order, with a real letter and animation. */
    private fun planned(base: AnimationSpec, scenes: List<ReplyScene>): AnimationSpec? {
        val parts = scenes.map { wordsOf(it.words) }
        if (parts.isEmpty() || parts.any { it.isEmpty() } || parts.flatten() != wordsOf(base.text)) return null
        var offset = 0
        val acts = scenes.zip(parts) { scene, words ->
            val text = words.joinToString(" ")
            if (scene.letter !in text.indices) return null
            val act = Act(offset + scene.letter, scene.animation)
            offset += text.length + 1
            act
        }
        val timed = scenes.zip(parts) { scene, words ->
            Scene(words.size, (scene.seconds.coerceIn(1.0, 6.0) * 1000).toInt())
        }
        return base.copy(
            acts = acts,
            durationMs = timed.sumOf { it.weight.toLong() }.coerceAtMost(LIMITS.MAX_CLIP_MS),
            scenes = if (timed.size == 1) emptyList() else timed,
        ).takeIf { validateSpec(it).isEmpty() }
    }

    private fun stripFences(reply: String): String {
        val trimmed = reply.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed.substringAfter('\n').substringBeforeLast("```")
    }
}
