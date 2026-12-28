package com.example.textanimation.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorStateTest {
    private val spec = applyPreset("bounce", "Hello")
    private val state = EditorState("Hello", spec)

    @Test fun editUndoRedo() {
        val edited = state.edit(spec.withDuration(3000))
        assertEquals(3000, edited.spec.durationMs)
        assertEquals(spec, edited.undo().spec)
        assertEquals(3000, edited.undo().redo().spec.durationMs)
    }
    @Test fun newEditClearsRedo() {
        val again = state.edit(spec.withDuration(3000)).undo().edit(spec.withDuration(4000))
        assertEquals(emptyList<Any>(), again.future)
    }
    @Test fun invalidEditIgnored() = assertEquals(state, state.edit(spec.copy(durationMs = 0)))
    @Test fun changesStayValid() {
        val long = applyPreset("typewriter", "a".repeat(200))
        listOf(
            spec.withDuration(1), spec.withDuration(99_999), spec.withStagger(99_999), spec.withStagger(0),
            long.withStagger(99_999), long.withDuration(200), spec.withEasing("linear"),
            spec.withStyle(TextStyle(sizeFraction = 0.3)), spec.withMotion("snap", "Hello"),
        ).forEach { assertEquals(emptyList<String>(), validateSpec(it)) }
    }
    @Test fun changingMotionKeepsStyle() {
        val styled = spec.withStyle(TextStyle(color = "#FF0000"))
        assertEquals("#FF0000", styled.withMotion("snap", "Hello").style.color)
    }
    @Test fun pickingAColorOverridesKeyframeColors() {
        val unit = spec.units.first()
        val colored = spec.copy(units = listOf(unit.copy(keyframes = unit.keyframes.map { it.copy(color = "#000000") })))
        assertTrue(colored.hasHiddenText)
        val recolored = colored.withStyle(colored.style.copy(color = "#FF0000"))
        assertTrue(recolored.units.first().keyframes.all { it.color == null })
        assertFalse(recolored.hasHiddenText)
    }
}
