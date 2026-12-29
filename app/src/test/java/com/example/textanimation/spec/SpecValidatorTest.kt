package com.example.textanimation.spec

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecValidatorTest {
    private val valid = AnimationSpec("Hi", listOf(Act(0, "spin")), 1000)

    private fun rejects(path: String, spec: AnimationSpec) {
        val errors = validateSpec(spec)
        assertTrue("$path in $errors", errors.any { it.startsWith(path) })
    }
    private fun act(a: Act) = valid.copy(acts = listOf(a))
    private fun style(s: TextStyle) = valid.copy(style = s)

    private val man = Sticker(StickMove.WAVE.id)
    private fun stickers(vararg s: Sticker) = valid.copy(stickers = s.toList())

    @Test fun tooManyOrBadStickersAreRejected() {
        assertEquals(emptyList<String>(), validateSpec(stickers(man)))
        rejects("stickers", valid.copy(stickers = List(MAX_STICKERS + 1) { man }))
        rejects("stickers[0].size", stickers(man.copy(size = 0.9)))
        rejects("stickers[0].x", stickers(man.copy(x = 1.2)))
        rejects("stickers[0].move", stickers(man.copy(move = "fly")))
    }

    @Test fun badFiguresAreRejected() {
        val wave = StickMove.WAVE.id
        assertEquals(emptyList<String>(), validateSpec(valid.copy(acts = emptyList(), figures = listOf(Figure(1, wave)))))
        rejects("figures[0].letterIndex", valid.copy(figures = listOf(Figure(2, wave))))
        rejects("figures[0].move", valid.copy(figures = listOf(Figure(0, "fly"))))
        rejects("figures[1].letterIndex", valid.copy(figures = listOf(Figure(1, wave), Figure(0, wave))))
    }

    @Test fun backgroundPictureMustBeAStoredJpeg() {
        assertEquals(emptyList<String>(), validateSpec(style(TextStyle())))
        assertEquals(emptyList<String>(), validateSpec(style(TextStyle(backgroundImage = "/data/x/backgrounds/a.jpg"))))
        rejects("style.backgroundImage", style(TextStyle(backgroundImage = "content://media/1")))
        rejects("style.backgroundImage", style(TextStyle(backgroundImage = "/data/x/a.png")))
    }

    @Test fun oldSavedSpecHasNoStickers() {
        val old = Json.decodeFromString(AnimationSpec.serializer(), """{"text":"Hi","acts":[],"durationMs":3000}""")
        assertEquals(emptyList<Sticker>(), old.stickers)
    }

    @Test fun validSpec() = assertEquals(emptyList<String>(), validateSpec(valid))
    @Test fun blankText() = rejects("text", valid.copy(text = " ", acts = emptyList()))
    @Test fun undrawableText() = rejects("text", valid.copy(text = "é"))
    @Test fun tooLongText() = rejects("text", valid.copy(text = "a".repeat(201)))
    @Test fun durationZero() = rejects("durationMs", valid.copy(durationMs = 0))
    @Test fun durationTooLong() = rejects("durationMs", valid.copy(durationMs = 30_001))
    @Test fun noAnimationAtAllIsAllowed() = assertEquals(emptyList<String>(), validateSpec(valid.copy(acts = emptyList())))
    @Test fun actorPastTheEnd() = rejects("acts[0].letterIndex", act(Act(2, "spin")))
    @Test fun actorOnASpace() = rejects("acts[0].letterIndex", valid.copy(text = "a b", acts = listOf(Act(1, "spin"))))
    @Test fun actorsMustRise() = rejects("acts[1].letterIndex", valid.copy(acts = listOf(Act(1, "spin"), Act(0, "spin"))))
    @Test fun scenesMustCoverEveryWord() = rejects("scenes", valid.copy(scenes = listOf(Scene(2, 1000))))
    @Test fun scenesNeedTime() = rejects("scenes", valid.copy(scenes = listOf(Scene(1, 0))))
    @Test fun unknownAnimation() = rejects("acts[0].animationId", act(Act(0, "melt")))
    @Test fun styleColor() = rejects("style.color", style(TextStyle(color = "#FFF")))
    @Test fun background() = rejects("style.background", style(TextStyle(background = "black")))
    @Test fun zoom() = rejects("style.zoom", style(TextStyle(zoom = 3.0)))
    @Test fun size() = rejects("style.sizeFraction", style(TextStyle(sizeFraction = 0.6)))
    @Test fun position() = rejects("style.positionX", style(TextStyle(positionX = 2.0)))

    @Test fun stickManAnimationsMustBeInTheLibrary() {
        val wave = StickMove.WAVE.id
        assertEquals(emptyList<String>(), validateSpec(stickers(man.copy(animation = "spin"))))
        rejects("stickers[0].animation", stickers(man.copy(animation = "melt")))
        rejects("figures[0].animation", valid.copy(acts = emptyList(), figures = listOf(Figure(0, wave, "melt"))))
    }
}
