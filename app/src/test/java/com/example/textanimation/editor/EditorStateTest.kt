package com.example.textanimation.editor

import com.example.textanimation.scene.buildSpec
import com.example.textanimation.spec.Act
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
    @Test fun changingOneWordLeavesTheOthers() {
        val changed = spec.withAct(1, Act(2, "fly"))
        assertEquals(spec.acts[0], changed.acts[0])
        assertEquals(Act(2, "fly"), changed.acts[1])
        assertEquals(emptyList<String>(), validateSpec(changed))
    }
    @Test fun durationStaysInRange() {
        for (ms in listOf(1L, 99_999L)) assertEquals(emptyList<String>(), validateSpec(spec.withDuration(ms)))
    }
    @Test fun hiddenText() {
        assertFalse(spec.hasHiddenText)
        assertTrue(spec.withStyle(TextStyle(color = "#FAFAFA")).hasHiddenText)
    }
}
