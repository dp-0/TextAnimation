package com.example.textanimation.analysis

import com.example.textanimation.config.LIMITS
import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesEngineTest {
    @Test fun shoutedStopSnaps() {
        val best = suggest("STOP!").first()
        assertEquals("snap", best.presetId)
        assertTrue(best.reason.isNotBlank())
    }
    @Test fun ellipsisFadesSlowly() = assertEquals(listOf("wait", "slow-fade"), suggest("wait...").take(2).map { it.presetId })
    @Test fun namedWordPicksItsPreset() = assertEquals("jump", suggest("jump").first().presetId)
    @Test fun manyWordsType() =
        assertEquals("typewriter", suggest("one two three four five six seven").first().presetId)
    @Test fun blankGivesNothing() = assertTrue(suggest("  ").isEmpty())
    @Test fun atMostFour() = assertTrue(suggest("STOP! wait... jump").size == 4)
    @Test fun allTenPresetsExist() = assertEquals(
        listOf("snap", "slow-fade", "bounce", "slide", "jump", "dive", "shake", "stretch", "split", "typewriter"),
        PRESETS.map { it.id },
    )
    @Test fun everyPresetIsValidForShortAndLongestText() {
        for (preset in PRESETS) for (text in listOf("Hi", "a".repeat(LIMITS.MAX_TEXT_CHARS))) {
            assertEquals(preset.id, emptyList<String>(), validateSpec(applyPreset(preset.id, text)))
        }
    }
}
