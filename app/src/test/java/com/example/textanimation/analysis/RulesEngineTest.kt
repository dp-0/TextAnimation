package com.example.textanimation.analysis

import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesEngineTest {
    @Test fun theAppsOwnPickComesFirst() {
        val best = suggest("Nepal").first()
        assertEquals("zoom", best.id)
        assertEquals("Big spin: p", best.name)
    }
    @Test fun offersFourDifferentOnes() {
        for (text in listOf("Nepal", "I", "Hi there")) {
            val items = suggest(text)
            assertEquals(text, 4, items.map { it.spec.acts }.distinct().size)
            items.forEach { assertEquals(emptyList<String>(), validateSpec(it.spec)) }
        }
    }
    @Test fun nothingForBlankOrUndrawable() {
        assertTrue(suggest("  ").isEmpty())
        assertTrue(suggest("नेपाल").isEmpty())
    }
}
