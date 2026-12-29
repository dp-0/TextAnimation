package com.example.textanimation.editor

import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.shotsOf
import com.example.textanimation.scene.turns
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.spec.Figure
import com.example.textanimation.spec.MAX_STICKERS
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.id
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
        // "Hi you" moves one letter of each word, 3 seconds each.
        val on = spec.withAct(0, "fly")
        assertEquals(3, on.acts.size)
        assertEquals(9000, on.durationMs)
        assertEquals(emptyList<String>(), validateSpec(on))
        val off = spec.withAct(spec.acts[0].letterIndex, null)
        assertEquals(listOf(spec.acts[1]), off.acts)
        assertEquals(3000, off.durationMs)
    }
    @Test fun aSecondLetterLengthensOnlyItsPart() {
        val sentence = buildSpec("I love my country, Nepal")!!.withTypewriter(false)
        val on = sentence.withAct(2, "fly") // The l of "love", beside the o that already moves.
        assertEquals(listOf(15_000, 3000), on.scenes.map { it.weight })
        assertEquals(18_000, on.durationMs)
        assertEquals(emptyList<String>(), validateSpec(on))
    }
    @Test fun changingAnAnimationKeepsTheDuration() {
        val changed = spec.withAct(spec.acts[0].letterIndex, "fly")
        assertEquals("fly", changed.acts[0].animationId)
        assertEquals(spec.durationMs, changed.durationMs)
    }
    @Test fun newTextKeepsTheLookAndTheUnchangedWords() {
        val styled = spec.withStyle(TextStyle(color = "#F44336")).withAct(0, "fly")
        val changed = styled.withText("Hi there")!!
        assertEquals("Hi there", changed.text)
        assertEquals(styled.style, changed.style)
        assertEquals(styled.acts.filter { it.letterIndex < 2 }, changed.acts.filter { it.letterIndex < 2 })
        assertEquals(1, changed.acts.count { it.letterIndex > 2 })
        assertEquals(emptyList<String>(), validateSpec(changed))
        assertEquals(null, spec.withText("  "))
    }
    @Test fun durationStaysInRange() {
        for (ms in listOf(1L, 99_999L)) assertEquals(emptyList<String>(), validateSpec(spec.withDuration(ms)))
    }
    @Test fun hiddenText() {
        assertFalse(spec.hasHiddenText)
        assertTrue(spec.withStyle(TextStyle(color = "#FAFAFA")).hasHiddenText)
    }

    @Test fun stickerEditsAreClampedAndLimited() {
        val man = Sticker(StickMove.WAVE.id)
        val one = spec.addSticker(man)
        assertEquals(listOf(man), one.stickers)
        val moved = one.withSticker(0, man.copy(x = 2.0, y = -1.0, size = 5.0)).stickers.single()
        assertEquals(listOf(1.0, 0.0, 0.8), listOf(moved.x, moved.y, moved.size))
        val full = (1..MAX_STICKERS).fold(spec) { s, _ -> s.addSticker(man) }
        assertEquals(full, full.addSticker(man))
        assertEquals(listOf(man.copy(flipped = true)), one.addSticker(man.copy(flipped = true)).removeSticker(0).stickers)
        val parts = buildSpec("Hi. Bye")!!.addSticker(man)
        assertEquals(listOf(1, 1), shotsOf(parts).map { it.spec.stickers.size })
    }

    @Test fun newTextKeepsStickers() {
        val one = spec.addSticker(Sticker(StickMove.WAVE.id))
        assertEquals(one.stickers, one.withText("Bye")!!.stickers)
    }

    @Test fun aLetterSwapsForTheStickManAndBack() {
        val start = buildSpec("Hi you")!!
        val animated = start.acts.first().letterIndex
        val swapped = start.withFigure(animated, "wave")
        assertEquals(listOf(Figure(animated, "wave")), swapped.figures)
        assertEquals(emptyList<Int>(), swapped.acts.map { it.letterIndex }.filter { it == animated })
        assertEquals(emptyList<String>(), validateSpec(swapped))
        assertEquals(emptyList<Figure>(), swapped.withFigure(animated, null).figures)
        assertEquals(emptyList<Figure>(), swapped.withAct(animated, "spin").figures)
        assertEquals(swapped.figures, swapped.withText("Hi there")!!.figures)
    }

    @Test fun figuresFollowTheirSentencePart() {
        val spec = buildSpec("Hi. Bye")!!.withFigure(4, "run")
        assertEquals(listOf(emptyList(), listOf(Figure(0, "run"))), shotsOf(spec).map { it.spec.figures })
    }

    @Test fun aStickManAnimationTakesALettersTurn() {
        // "Hi you" moves one letter of each word, 3 seconds each.
        val at = spec.acts.first().letterIndex
        val still = spec.withFigure(at, "wave")
        assertEquals(3000, still.durationMs)
        val spinning = still.withFigure(at, "wave", "spin")
        assertEquals(listOf(Figure(at, "wave", "spin")), spinning.figures)
        assertEquals(listOf("spin", spec.acts[1].animationId), spinning.turns().map { it.animationId })
        assertEquals(6000, spinning.durationMs)
        assertEquals(spinning.figures, spinning.withText("Hi there")!!.figures)
        assertEquals(emptyList<String>(), validateSpec(spinning))
    }
}
