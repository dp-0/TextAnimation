package com.example.textanimation.ai

import com.example.textanimation.net.isAllowedBaseUrl
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AiClientTest {
    private val server = MockWebServer()
    private val client = HttpAiClient(OkHttpClient(), debug = true)

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private val specJson = """{"scenes":[{"words":"Hi","letter":0,"animation":"spin","seconds":2}]}"""

    private fun envelope(p: Protocol, content: String): String {
        val c = JsonPrimitive(content).toString()
        return when (p) {
            Protocol.ANTHROPIC -> """{"content":[{"type":"text","text":$c}]}"""
            Protocol.OPENAI -> """{"choices":[{"message":{"content":$c}}]}"""
        }
    }
    private fun config(p: Protocol = Protocol.ANTHROPIC, path: String = "/") =
        AiConfig(p, server.url(path).toString(), "m", "sk-secret")
    private fun reply(body: String, code: Int = 200) =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun suggest(p: Protocol = Protocol.ANTHROPIC, text: String = "Hi") =
        runBlocking { client.suggest(config(p), text) }
    private fun failed(reason: Reason) = AiResult.Failed(reason)

    @Test fun parsesBothProtocols() {
        for (p in Protocol.entries) {
            reply(envelope(p, specJson))
            val result = suggest(p)
            assertEquals("spin", (result as AiResult.Ok).spec.acts.single().animationId)
        }
    }
    @Test fun sendsTheStyleOfEachCharacterInTheText() {
        reply(envelope(Protocol.ANTHROPIC, specJson))
        suggest(text = "Hi")
        val sent = server.takeRequest().body!!.utf8()
        assertTrue(sent.contains("H: jump ("))
        assertTrue(sent.contains("i: stretch ("))
        assertFalse(sent.contains("p: zoom ("))
    }
    @Test fun readsASentenceAsScenes() {
        val two = """{"scenes":[{"words":"Hi","letter":0,"animation":"jump","seconds":2},""" +
            """{"words":"my cat","letter":3,"animation":"walk","seconds":4}]}"""
        reply(envelope(Protocol.ANTHROPIC, two))
        val spec = (suggest(text = "Hi my cat") as AiResult.Ok).spec
        assertEquals(listOf(1, 2), spec.scenes.map { it.words })
        assertEquals(listOf(0, 6), spec.acts.map { it.letterIndex })
        assertEquals(6000, spec.durationMs)
    }
    @Test fun stripsCodeFences() {
        reply(envelope(Protocol.OPENAI, "```json\n$specJson\n```"))
        assertTrue(suggest(Protocol.OPENAI) is AiResult.Ok)
    }
    @Test fun keyOnlyInHeader() {
        for (p in Protocol.entries) {
            reply(envelope(p, specJson))
            suggest(p)
            val sent = server.takeRequest()
            assertFalse(sent.url.toString().contains("sk-secret"))
            assertFalse(sent.body!!.utf8().contains("sk-secret"))
            if (p == Protocol.ANTHROPIC) {
                assertEquals("/v1/messages", sent.url.encodedPath)
                assertEquals("sk-secret", sent.headers["x-api-key"])
                assertEquals("2023-06-01", sent.headers["anthropic-version"])
            } else {
                assertEquals("/v1/chat/completions", sent.url.encodedPath)
                assertEquals("Bearer sk-secret", sent.headers["Authorization"])
            }
        }
    }
    @Test fun trailingV1IsNotDoubled() {
        reply(envelope(Protocol.OPENAI, specJson))
        runBlocking { client.suggest(config(Protocol.OPENAI, "/v1/"), "Hi") }
        assertEquals("/v1/chat/completions", server.takeRequest().url.encodedPath)
    }
    @Test fun plainHttpRefusedBeforeRequest() {
        val result = runBlocking { client.suggest(config().copy(baseUrl = "http://example.com"), "Hi") }
        assertEquals(failed(Reason.BAD_URL), result)
        assertEquals(0, server.requestCount)
    }
    @Test fun unauthorizedIsHttp() {
        reply("no", 401)
        assertEquals(failed(Reason.HTTP), suggest())
    }
    @Test fun redirectIsNotFollowed() {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/other").build())
        assertEquals(failed(Reason.HTTP), suggest())
        assertEquals(1, server.requestCount)
    }
    @Test fun nonJsonIsInvalid() {
        reply("<html>")
        assertEquals(failed(Reason.INVALID), suggest())
    }
    @Test fun letterOutsideTheWordIsInvalid() {
        reply(envelope(Protocol.ANTHROPIC, specJson.replace("\"letter\":0", "\"letter\":5")))
        assertEquals(failed(Reason.INVALID), suggest())
    }
    @Test fun unknownAnimationIsInvalid() {
        reply(envelope(Protocol.ANTHROPIC, specJson.replace("spin", "melt")))
        assertEquals(failed(Reason.INVALID), suggest())
    }
    @Test fun stallIsTimeout() {
        server.enqueue(MockResponse.Builder().headersDelay(2, TimeUnit.SECONDS).build())
        val quick = HttpAiClient(OkHttpClient(), debug = true, timeoutMs = 200)
        assertEquals(failed(Reason.TIMEOUT), runBlocking { quick.suggest(config(), "Hi") })
    }
    @Test fun testConnectionChecksStatusOnly() {
        reply("{}")
        assertNull(runBlocking { client.testConnection(config()) })
        reply("no", 401)
        assertEquals(Reason.HTTP, runBlocking { client.testConnection(config()) })
    }
    @Test fun urlPolicy() {
        assertTrue(isAllowedBaseUrl("https://api.example.com", false))
        assertTrue(isAllowedBaseUrl("http://localhost:8080", false))
        assertTrue(isAllowedBaseUrl("http://127.0.0.1", false))
        assertTrue(isAllowedBaseUrl("http://10.0.2.2:1234", true))
        assertFalse(isAllowedBaseUrl("http://10.0.2.2", false))
        assertFalse(isAllowedBaseUrl("http://localhost.evil.com", true))
        assertFalse(isAllowedBaseUrl("ftp://x", true))
        assertFalse(isAllowedBaseUrl("", true))
    }
    @Test fun everyWordMustBeInAScene() {
        reply(envelope(Protocol.ANTHROPIC, specJson))
        assertEquals(failed(Reason.INVALID), suggest(text = "Hi you"))
    }
}
