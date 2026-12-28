package com.example.textanimation.ui

import androidx.compose.foundation.Canvas
import com.example.textanimation.spec.ZOOM_RANGE
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.example.textanimation.render.drawFrame
import com.example.textanimation.scene.letterAt
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec

private const val LOOP_PAUSE_MS = 500L

/** Loops the clip using the same drawing code as export. */
@Composable
fun Preview(
    spec: AnimationSpec,
    size: ClipSize,
    modifier: Modifier = Modifier,
    /** False leaves whatever is behind the preview showing. */
    background: Boolean = true,
    onLetterTap: ((Int) -> Unit)? = null,
    /** Given the new text zoom when two fingers lift. */
    onZoom: ((Double) -> Unit)? = null,
) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(spec) {
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { time = (it - start) % (spec.durationMs + LOOP_PAUSE_MS) }
        }
    }
    // The gesture handler outlives a change of scene, so it must see the latest callback.
    val tapped by rememberUpdatedState(onLetterTap)
    val tappable = if (onLetterTap == null) Modifier else Modifier.pointerInput(spec) {
        detectTapGestures { tap ->
            letterAt(spec, tap.x, tap.y, this.size.width, this.size.height, time)?.let { tapped?.invoke(it) }
        }
    }
    var pinch by remember { mutableFloatStateOf(1f) }
    val zoomed by rememberUpdatedState(spec.style.zoom)
    val resized by rememberUpdatedState(onZoom)
    fun zoomFor(factor: Float) = (zoomed * factor).coerceIn(ZOOM_RANGE.start, ZOOM_RANGE.endInclusive)
    // One finger is left alone, so tapping and scrolling still work.
    val pinchable = if (onZoom == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    pinch *= event.calculateZoom()
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
            if (pinch != 1f) resized?.invoke(zoomFor(pinch))
            pinch = 1f
        }
    }
    val canvas = modifier.aspectRatio(size.width.toFloat() / size.height).clipToBounds()
    Canvas(canvas.then(tappable).then(pinchable)) {
        val drawn = if (pinch == 1f) spec else spec.copy(style = spec.style.copy(zoom = zoomFor(pinch)))
        drawIntoCanvas {
            drawFrame(it.nativeCanvas, drawn, time, this.size.width.toInt(), this.size.height.toInt(), background)
        }
    }
}
