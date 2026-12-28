package com.example.textanimation.spec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecValidatorTest {
    private val frame = Keyframe(t = 0.0)
    private val unit = AnimUnit("a", false, 0, 500, "linear", listOf(frame, Keyframe(t = 1.0)))
    private val valid = AnimationSpec(motionId = "snap", durationMs = 1000, units = listOf(unit))

    private fun rejects(path: String, spec: AnimationSpec) {
        val errors = validateSpec(spec)
        assertTrue("$path in $errors", errors.any { it.startsWith(path) })
    }
    private fun unit(u: AnimUnit) = valid.copy(units = listOf(u))
    private fun key(k: Keyframe) = unit(unit.copy(keyframes = listOf(k)))
    private fun style(s: TextStyle) = valid.copy(style = s)

    @Test fun validSpec() = assertEquals(emptyList<String>(), validateSpec(valid))
    @Test fun version() = rejects("version", valid.copy(version = 2))
    @Test fun durationZero() = rejects("durationMs", valid.copy(durationMs = 0))
    @Test fun durationTooLong() = rejects("durationMs", valid.copy(durationMs = 10_001))
    @Test fun noUnits() = rejects("units", valid.copy(units = emptyList()))
    @Test fun tooManyUnits() = rejects("units", valid.copy(units = List(201) { unit }))
    @Test fun negativeStart() = rejects("units[0].startMs", unit(unit.copy(startMs = -1)))
    @Test fun zeroUnitDuration() = rejects("units[0].durationMs", unit(unit.copy(durationMs = 0)))
    @Test fun unitPastEnd() = rejects("units[0].durationMs", unit(unit.copy(startMs = 600)))
    @Test fun hugeStartDoesNotOverflow() = rejects("units[0]", unit(unit.copy(startMs = Long.MAX_VALUE)))
    @Test fun easing() = rejects("units[0].easing", unit(unit.copy(easing = "wobble")))
    @Test fun noKeyframes() = rejects("units[0].keyframes", unit(unit.copy(keyframes = emptyList())))
    @Test fun tOutOfRange() = rejects("units[0].keyframes[0].t", key(Keyframe(t = 1.5)))
    @Test fun tOrder() = rejects("units[0].keyframes[1].t", unit(unit.copy(keyframes = listOf(frame, frame))))
    @Test fun opacity() = rejects("units[0].keyframes[0].opacity", key(frame.copy(opacity = 1.5)))
    @Test fun scale() = rejects("units[0].keyframes[0].scale", key(frame.copy(scale = 0.0)))
    @Test fun offsetX() = rejects("units[0].keyframes[0].x", key(frame.copy(x = 3.0)))
    @Test fun offsetY() = rejects("units[0].keyframes[0].y", key(frame.copy(y = -3.0)))
    @Test fun notFinite() = rejects("units[0].keyframes[0].rotation", key(frame.copy(rotation = Double.NaN)))
    @Test fun keyColor() = rejects("units[0].keyframes[0].color", key(frame.copy(color = "red")))
    @Test fun styleColor() = rejects("style.color", style(TextStyle(color = "#FFF")))
    @Test fun background() = rejects("style.background", style(TextStyle(background = "black")))
    @Test fun size() = rejects("style.sizeFraction", style(TextStyle(sizeFraction = 0.6)))
    @Test fun position() = rejects("style.positionX", style(TextStyle(positionX = 2.0)))
}
