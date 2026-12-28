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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.example.textanimation.render.drawSticker
import com.example.textanimation.spec.EmojiMove
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.StickerKind
import com.example.textanimation.spec.id

/** Picks a new sticker: a stick-man by its move, or an emoji. */
@Composable
fun AddStickerDialog(onAdd: (Sticker) -> Unit, onDismiss: () -> Unit) {
    var emoji by rememberSaveable { mutableStateOf(false) }
    val add by rememberUpdatedState(onAdd)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add sticker") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !emoji, onClick = { emoji = false }, label = { Text("Stick-man") })
                    FilterChip(selected = emoji, onClick = { emoji = true }, label = { Text("Emoji") })
                }
                if (emoji) {
                    AndroidView(
                        factory = { context ->
                            EmojiPickerView(context).apply {
                                setOnEmojiPickedListener { picked ->
                                    add(Sticker(StickerKind.EMOJI, EmojiMove.BOUNCE.id, picked.emoji))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(360.dp),
                    )
                } else {
                    Column(
                        Modifier.height(360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StickMove.entries.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { move ->
                                    Card(Modifier.weight(1f).clickable { add(Sticker(StickerKind.STICKMAN, move.id)) }) {
                                        StickManTile(move)
                                        Text(move.title, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
                                    }
                                }
                                repeat(3 - row.size) { Column(Modifier.weight(1f)) {} }
                            }
                        }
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
    val sticker = remember(move) { Sticker(StickerKind.STICKMAN, move.id, y = 0.55, size = 0.7) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        drawIntoCanvas {
            drawSticker(it.nativeCanvas, sticker, time, size.width.toInt(), size.height.toInt(), color)
        }
    }
}

/** Changes or removes a sticker already on the canvas. */
@Composable
fun StickerDialog(sticker: Sticker, onChange: (Sticker) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val moves = when (sticker.kind) {
        StickerKind.STICKMAN -> StickMove.entries.map { it.id to it.title }
        StickerKind.EMOJI -> EmojiMove.entries.map { it.id to it.title }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sticker.kind == StickerKind.EMOJI) "${sticker.emoji} Sticker" else "Stick-man") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                moves.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (id, title) ->
                            FilterChip(
                                selected = sticker.move == id,
                                onClick = { onChange(sticker.copy(move = id)) },
                                label = { Text(title) },
                            )
                        }
                    }
                }
                if (sticker.kind == StickerKind.STICKMAN) {
                    TextButton(onClick = { onChange(sticker.copy(flipped = !sticker.flipped)) }) { Text("Face the other way") }
                }
                TextButton(onClick = onDelete) { Text("Delete sticker", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
