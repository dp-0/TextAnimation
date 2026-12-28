package com.example.textanimation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.scene.defaultAnimation
import com.example.textanimation.spec.AnimationSpec

/** Switches one character's animation on or off, and picks it from live previews of the whole library. */
@Composable
fun LetterDialog(spec: AnimationSpec, index: Int, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val character = spec.text[index]
    val current = spec.acts.firstOrNull { it.letterIndex == index }?.animationId
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Letter '$character'") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Animate this letter", Modifier.weight(1f))
                    Switch(
                        checked = current != null,
                        onCheckedChange = { on -> onPick(if (on) defaultAnimation(character).id else null) },
                    )
                }
                AnimationTiles(character, current, onPick)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
