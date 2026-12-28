package com.example.textanimation.editor

import com.example.textanimation.scene.buildSpec
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.validateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorStateTest {
    private val spec = buildSpec("Hi you")!!
    private val state = EditorState("Hi you", spec)

    @Test fun editUndoRedo() {
        val edited = state.edit(spec.withDuration(4000))
        assertEquals(4000, edited.spec.durationMs)
        assertEquals(spec, edited.undo().spec)
        assertEquals(4000, edited.undo().redo().spec.durationMs)
    }
    @Test fun newEditClearsRedo() {
        val again = state.edit(spec.withDuration(3000)).undo().edit(spec.withDuration(4000))
        assertEquals(emptyList<Any>(), again.future)
    }
    @Test fun invalidEditIgnored() = assertEquals(state, state.edit(spec.copy(durationMs = 0)))
    @Test fun switchingALetterOnAndOff() {
        // "Hi you" starts with two animations over 6 seconds, so 3 seconds each.
        val on = spec.withAct(1, "fly").let { if (spec.acts.any { a -> a.letterIndex == 1 }) spec.withAct(0, "fly") else it }
        assertEquals(3, on.acts.size)
        assertEquals(9000, on.durationMs)
        assertEquals(on.acts.map { it.letterIndex }.sorted(), on.acts.map { it.letterIndex })
        assertEquals(emptyList<String>(), validateSpec(on))
        val off = spec.withAct(spec.acts[0].letterIndex, null)
        assertEquals(listOf(spec.acts[1]), off.acts)
        assertEquals(3000, off.durationMs)
    }
    @Test fun changingAnAnimationKeepsTheDuration() {
        val changed = spec.withAct(spec.acts[0].letterIndex, "fly")
        assertEquals("fly", changed.acts[0].animationId)
        assertEquals(spec.durationMs, changed.durationMs)
    }
    @Test fun durationStaysInRange() {
        for (ms in listOf(1L, 99_999L)) assertEquals(emptyList<String>(), validateSpec(spec.withDuration(ms)))
    }
    @Test fun hiddenText() {
        assertFalse(spec.hasHiddenText)
        assertTrue(spec.withStyle(TextStyle(color = "#FAFAFA")).hasHiddenText)
    }
}
