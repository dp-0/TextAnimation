package com.example.textanimation.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.textanimation.editor.withSticker
import com.example.textanimation.render.drawFrame
import com.example.textanimation.scene.letterAt
import com.example.textanimation.scene.shotAt
import com.example.textanimation.scene.stickerAt
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.ZOOM_RANGE

private const val LOOP_PAUSE_MS = 500L
private const val HOLD_MS = 1000L
// A resting finger wobbles, so it may wander this many touch slops and still count as holding.
private const val HOLD_WOBBLE = 3f

/** What a touch turned out to be before the hold time ran out. */
private enum class Touch { TAP, OTHER }

/**
 * Loops the clip using the same drawing code as export. With the callbacks set, the canvas is also the
 * editor: tap a letter, pinch to resize, hold to start arranging. While arranging the animation stands still
 * and one finger drags the text.
 */
@Composable
fun Preview(
    spec: AnimationSpec,
    size: ClipSize,
    modifier: Modifier = Modifier,
    /** False leaves whatever is behind the preview showing. */
    background: Boolean = true,
    onLetterTap: ((Int) -> Unit)? = null,
    /** Given the new size and position once the fingers lift, so one gesture is one undo step. */
    onRestyle: ((TextStyle) -> Unit)? = null,
    onStickerTap: ((Int) -> Unit)? = null,
    /** The same as [onRestyle], for the sticker that was under the finger. */
    onStickerChange: ((Int, Sticker) -> Unit)? = null,
    arranging: Boolean = false,
    /** Called once a finger has rested on the canvas long enough. */
    onHold: (() -> Unit)? = null,
) {
    var time by remember { mutableLongStateOf(0L) }
    var grabbed by remember { mutableStateOf(false) }
    val arrangingNow by rememberUpdatedState(arranging)
    LaunchedEffect(spec) {
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis {
                // The clock stops while the text is being arranged, so the same part stays on screen.
                if (!grabbed && !arrangingNow) time = (it - start) % (spec.durationMs + LOOP_PAUSE_MS)
            }
        }
    }

    // The gesture handler outlives a change of scene, so it must see the latest values.
    val latest by rememberUpdatedState(spec)
    val tapped by rememberUpdatedState(onLetterTap)
    val restyled by rememberUpdatedState(onRestyle)
    val held by rememberUpdatedState(onHold)
    val stickerTapped by rememberUpdatedState(onStickerTap)
    val restickered by rememberUpdatedState(onStickerChange)
    val haptics = LocalHapticFeedback.current

    // The change in progress, not yet given to the caller.
    var pinch by remember { mutableFloatStateOf(1f) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    // The sticker the gesture started on; null means it acts on the text.
    var target by remember { mutableStateOf<Int?>(null) }
    // Standing still, the part on screen is shown at its end, where every letter is at rest.
    fun restTime() = shotAt(latest, time).let { it.startMs + it.spec.durationMs - 1 }
    fun adjusted(style: TextStyle, width: Float, height: Float) = style.copy(
        zoom = (style.zoom * pinch).coerceIn(ZOOM_RANGE.start, ZOOM_RANGE.endInclusive),
        positionX = (style.positionX + drag.x / width).coerceIn(0.0, 1.0),
        positionY = (style.positionY + drag.y / height).coerceIn(0.0, 1.0),
    )

    fun resized(sticker: Sticker, width: Float, height: Float) = sticker.copy(
        size = sticker.size * pinch,
        x = sticker.x + drag.x / width,
        y = sticker.y + drag.y / height,
    )

    /** [spec] as it looks with the gesture in progress applied. */
    fun changed(spec: AnimationSpec, width: Float, height: Float): AnimationSpec {
        val index = target ?: return spec.copy(style = adjusted(spec.style, width, height))
        val sticker = spec.stickers.getOrNull(index) ?: return spec
        return spec.withSticker(index, resized(sticker, width, height))
    }

    val editable = onLetterTap != null || onRestyle != null || onHold != null
    val gestures = if (!editable) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            target = if (restickered == null) null else {
                stickerAt(latest.stickers, down.position.x, down.position.y, this.size.width, this.size.height)
            }
            // A null result means one finger stayed put for the whole hold time.
            val first = withTimeoutOrNull(HOLD_MS) {
                var touch: Touch? = null
                while (touch == null) {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    val strayed = finger != null &&
                        (finger.position - down.position).getDistance() > viewConfiguration.touchSlop * HOLD_WOBBLE
                    touch = when {
                        event.changes.count { it.pressed } >= 2 || strayed -> Touch.OTHER
                        event.changes.none { it.pressed } -> Touch.TAP
                        else -> null
                    }
                }
                touch
            }
            if (first == Touch.TAP) {
                val width = this.size.width
                val height = this.size.height
                // A sticker is drawn on top, so it takes the tap.
                target?.let {
                    stickerTapped?.invoke(it)
                    return@awaitEachGesture
                }
                val shownAt = if (arrangingNow) restTime() else time
                letterAt(latest, down.position.x, down.position.y, width, height, shownAt)?.let { tapped?.invoke(it) }
                return@awaitEachGesture
            }

            if (first == null && !arrangingNow) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                held?.invoke()
            }
            val holding = first == null || arrangingNow
            grabbed = holding
            do {
                val event = awaitPointerEvent()
                val pressed = event.changes.count { it.pressed }
                if (pressed >= 2) {
                    pinch *= event.calculateZoom()
                    event.changes.forEach { it.consume() }
                } else if (holding) {
                    drag += event.calculatePan()
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })

            val moved = drag.getDistance() > viewConfiguration.touchSlop
            if (!moved) drag = Offset.Zero
            if (moved || pinch != 1f) {
                val result = changed(latest, this.size.width.toFloat(), this.size.height.toFloat())
                val index = target
                if (index == null) restyled?.invoke(result.style)
                else result.stickers.getOrNull(index)?.let { restickered?.invoke(index, it) }
            }
            pinch = 1f
            drag = Offset.Zero
            grabbed = false
        }
    }

    val outline = MaterialTheme.colorScheme.primary
    val shape = modifier.aspectRatio(size.width.toFloat() / size.height).clipToBounds()
    Canvas(shape.then(gestures)) {
        val changing = pinch != 1f || drag != Offset.Zero
        val drawn = if (!changing) spec else changed(spec, this.size.width, this.size.height)
        val still = arranging || grabbed
        val shownAt = if (still) restTime() else time
        drawIntoCanvas {
            drawFrame(it.nativeCanvas, drawn, shownAt, this.size.width.toInt(), this.size.height.toInt(), background)
        }
        // Shows that the text can be moved.
        if (still) drawRect(outline, style = Stroke(4.dp.toPx()))
    }
}
