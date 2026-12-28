package com.example.textanimation.analysis

import com.example.textanimation.ai.AiClient
import com.example.textanimation.ai.AiConfig
import com.example.textanimation.ai.AiResult
import com.example.textanimation.ai.Protocol
import com.example.textanimation.ai.Reason
import com.example.textanimation.scene.buildSpec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionServiceTest {
    private class Fake(var result: AiResult) : AiClient {
        var calls = 0
        override suspend fun suggest(config: AiConfig, text: String) = result.also { calls++ }
        override suspend fun testConnection(config: AiConfig): Reason? = null
    }
    private val config = AiConfig(Protocol.ANTHROPIC, "https://x", "m", "k")
    private val fake = Fake(AiResult.Failed(Reason.NETWORK))
    private val service = SuggestionService(fake)

    @Test fun offlineNeverCalls() = runTest {
        val result = service.get("Hi", config, offlineOnly = true)
        assertEquals(Source.RULES, result.source)
        assertNotNull(result.notice)
        assertEquals(0, fake.calls)
    }
    @Test fun noConfigNeverCalls() = runTest {
        assertNull(service.get("Hi", null, false).notice)
        assertEquals(0, fake.calls)
    }
    @Test fun blankOrTooLongGivesNothing() = runTest {
        assertTrue(service.get(" ", config, false).items.isEmpty())
        assertTrue(service.get("a".repeat(201), config, false).items.isEmpty())
        assertEquals(0, fake.calls)
    }
    @Test fun failureFallsBackWithNotice() = runTest {
        val result = service.get("Hi", config, false)
        assertEquals(Source.RULES, result.source)
        assertTrue(result.notice!!.contains("network", ignoreCase = true))
        assertTrue(result.items.isNotEmpty())
    }
    @Test fun aiPickComesFirst() = runTest {
        fake.result = AiResult.Ok(buildSpec("Hi")!!)
        val result = service.get("Hi", config, false)
        assertEquals(Source.AI, result.source)
        assertEquals("ai", result.items.first().id)
        assertTrue(result.items.size > 1)
    }
}
