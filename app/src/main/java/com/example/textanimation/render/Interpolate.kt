package com.example.textanimation.render

import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Keyframe
import kotlin.math.roundToInt

data class UnitState(
    val x: Double,
    val y: Double,
    val scale: Double,
    val rotation: Double,
    val opacity: Double,
    val color: String,
)

fun ease(name: String, t: Double): Double = when (name) {
    "easeIn" -> t * t
    "easeOut" -> 1 - (1 - t) * (1 - t)
    "easeInOut" -> t * t * (3 - 2 * t)
    "bounce" -> bounce(t)
    else -> t
}

private fun bounce(t: Double): Double {
    val n = 7.5625
    val d = 2.75
    return when {
        t < 1 / d -> n * t * t
        t < 2 / d -> (t - 1.5 / d).let { n * it * it + 0.75 }
        t < 2.5 / d -> (t - 2.25 / d).let { n * it * it + 0.9375 }
        else -> (t - 2.625 / d).let { n * it * it + 0.984375 }
    }
}

fun stateAt(unit: AnimUnit, timeMs: Long, defaultColor: String): UnitState {
    val progress = ((timeMs - unit.startMs).toDouble() / unit.durationMs).coerceIn(0.0, 1.0)
    val t = ease(unit.easing, progress)
    val keys = unit.keyframes
    val after = keys.indexOfFirst { it.t >= t }
    val to = if (after == -1) keys.last() else keys[after]
    val from = if (after <= 0) to else keys[after - 1]
    val f = if (to.t > from.t) (t - from.t) / (to.t - from.t) else 1.0
    fun mix(value: (Keyframe) -> Double) = value(from) + (value(to) - value(from)) * f
    return UnitState(
        x = mix { it.x },
        y = mix { it.y },
        scale = mix { it.scale },
        rotation = mix { it.rotation },
        opacity = mix { it.opacity },
        color = blend(from.color ?: defaultColor, to.color ?: defaultColor, f),
    )
}

private fun blend(a: String, b: String, f: Double): String = "#" + listOf(1, 3, 5).joinToString("") { i ->
    val from = a.substring(i, i + 2).toInt(16)
    val to = b.substring(i, i + 2).toInt(16)
    (from + (to - from) * f).roundToInt().toString(16).padStart(2, '0').uppercase()
}

fun frameCount(spec: AnimationSpec, fps: Int): Int = ((spec.durationMs * fps + 999) / 1000).toInt()
