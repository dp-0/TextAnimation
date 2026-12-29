package com.example.textanimation.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.scene.defaultAnimation
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.id

/** Animates one character from live previews of the library, or swaps it for a stick-man. */
@Composable
fun LetterDialog(
    spec: AnimationSpec,
    index: Int,
    onPick: (String?) -> Unit,
    onFigure: (move: String?, animation: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val character = spec.text[index]
    val current = spec.acts.firstOrNull { it.letterIndex == index }?.animationId
    val figure = spec.figures.firstOrNull { it.letterIndex == index }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Letter '$character'") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // A stick-man has no letter to switch on and off.
                if (figure == null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Animate this letter", Modifier.weight(1f))
                        Switch(
                            checked = current != null,
                            onCheckedChange = { on -> onPick(if (on) defaultAnimation(character).id else null) },
                        )
                    }
                }
                Text("Or swap it for a stick-man")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = figure == null, onClick = { onFigure(null, null) }, label = { Text("Letter") })
                    StickMove.entries.forEach { move ->
                        FilterChip(
                            selected = figure != null && figure.animation == null && figure.move == move.id,
                            onClick = { onFigure(move.id, null) },
                            label = { Text(move.title) },
                        )
                    }
                }
                if (figure == null) {
                    AnimationTiles(character, current, onPick)
                } else {
                    Text("Or animate it like a letter")
                    AnimationTiles(character, figure.animation, { onFigure(figure.move, it) }, stickMan = true)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
