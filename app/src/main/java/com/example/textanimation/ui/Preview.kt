package com.example.textanimation.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.textanimation.render.drawFrame
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec

private const val LOOP_PAUSE_MS = 500L

/** Loops the clip using the same drawing code as export. */
@Composable
fun Preview(spec: AnimationSpec, size: ClipSize, modifier: Modifier = Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(spec) {
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { time = (it - start) % (spec.durationMs + LOOP_PAUSE_MS) }
        }
    }
    Canvas(modifier.aspectRatio(size.width.toFloat() / size.height).clipToBounds()) {
        drawIntoCanvas {
            drawFrame(it.nativeCanvas, spec, time, this.size.width.toInt(), this.size.height.toInt())
        }
    }
}
