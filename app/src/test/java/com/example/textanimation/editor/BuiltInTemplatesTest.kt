package com.example.textanimation.editor

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInTemplatesTest {
    private val all = BUILT_IN_TEMPLATES

    @Test fun thereAreManyWithUniqueNames() {
        assertTrue(all.size >= 40)
        assertEquals(all.size, all.map { it.name }.toSet().size)
        assertTrue(TEMPLATE_CATEGORIES.all { category -> all.count { it.category == category } >= 5 })
    }

    @Test fun everyTemplateCanBeShown() {
        for (template in all) {
            assertEquals(template.name, emptyList<String>(), validateSpec(template.spec))
            assertTrue(template.name, template.spec.acts.isNotEmpty() || template.spec.figures.isNotEmpty())
            assertTrue(template.name, template.spec.typewriter && template.spec.durationMs < LIMITS.MAX_CLIP_MS)
        }
    }

    @Test fun onlyMarkedWordsMove() {
        val spec = template("t", "Love", "Hi~spin my love~man-wave", PAPER).spec
        assertEquals("Hi my love", spec.text)
        assertEquals(listOf("spin"), spec.acts.map { it.animationId })
        // The stick-man stands in for the "o".
        assertEquals(listOf(7), spec.figures.map { it.letterIndex })
    }
}
