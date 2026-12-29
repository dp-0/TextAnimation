package com.example.textanimation.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.textanimation.render.drawSticker
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.id

/** Picks a stick-man to place on the canvas, by its move. */
@Composable
fun AddStickerDialog(onAdd: (Sticker) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add stick-man") },
        text = {
            Column(
                Modifier.height(360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StickMove.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { move ->
                            Card(Modifier.weight(1f).clickable { onAdd(Sticker(move.id)) }) {
                                StickManTile(move)
                                Text(move.title, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
                            }
                        }
                        repeat(3 - row.size) { Column(Modifier.weight(1f)) {} }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StickManTile(move: StickMove) {
    val time by produceState(0L) {
        while (true) withFrameMillis { value = it }
    }
    val color = MaterialTheme.colorScheme.onSurface.toArgb()
    val sticker = remember(move) { Sticker(move.id, y = 0.55, size = 0.7) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        drawIntoCanvas {
            drawSticker(it.nativeCanvas, sticker, time, size.width.toInt(), size.height.toInt(), color)
        }
    }
}

/** Changes or removes a stick-man already on the canvas. */
@Composable
fun StickerDialog(sticker: Sticker, onChange: (Sticker) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stick-man") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StickMove.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { move ->
                            FilterChip(
                                selected = sticker.animation == null && sticker.move == move.id,
                                onClick = { onChange(sticker.copy(move = move.id, animation = null)) },
                                label = { Text(move.title) },
                            )
                        }
                    }
                }
                Text("Or animate it like a letter")
                AnimationTiles(
                    character = 'o',
                    current = sticker.animation,
                    onPick = { onChange(sticker.copy(animation = it)) },
                    // Takes what room is left, so the buttons below stay on screen.
                    modifier = Modifier.weight(1f, fill = false),
                    stickMan = true,
                )
                TextButton(onClick = { onChange(sticker.copy(flipped = !sticker.flipped)) }) { Text("Face the other way") }
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
