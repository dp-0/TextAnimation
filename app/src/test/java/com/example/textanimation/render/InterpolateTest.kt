package com.example.textanimation.render

import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.EASINGS
import com.example.textanimation.spec.Keyframe
import org.junit.Assert.assertEquals
import org.junit.Test

class InterpolateTest {
    private val unit = AnimUnit(
        "a", false, 1000, 1000, "linear",
        listOf(Keyframe(0.0, x = 0.0, color = "#000000"), Keyframe(1.0, x = 1.0)),
    )
    private fun at(ms: Long) = stateAt(unit, ms, "#FFFFFF")

    @Test fun midpoint() = assertEquals(0.5, at(1500).x, 1e-9)
    @Test fun beforeStartShowsFirst() = assertEquals(0.0, at(0).x, 1e-9)
    @Test fun afterEndShowsLast() = assertEquals(1.0, at(9000).x, 1e-9)
    @Test fun colorBlendsTowardStyleColor() = assertEquals("#808080", at(1500).color)
    @Test fun everyEasingRunsZeroToOne() = EASINGS.forEach {
        assertEquals(it, 0.0, ease(it, 0.0), 1e-9)
        assertEquals(it, 1.0, ease(it, 1.0), 1e-9)
    }
    @Test fun frames() {
        val spec = AnimationSpec(motionId = "snap", durationMs = 1000, units = listOf(unit))
        assertEquals(10, frameCount(spec, 10))
        assertEquals(11, frameCount(spec.copy(durationMs = 1001), 10))
    }
}
