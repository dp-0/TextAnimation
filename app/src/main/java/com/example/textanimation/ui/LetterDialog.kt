package com.example.textanimation.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.defaultAnimation
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec

/** Switches one character's animation on or off, and picks it from live previews of the whole library. */
@Composable
fun LetterDialog(spec: AnimationSpec, index: Int, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val character = spec.text[index]
    val current = spec.acts.firstOrNull { it.letterIndex == index }?.animationId
    // Each tile shows the character alone, low enough that jumps stay in view.
    val tileStyle = spec.style.copy(sizeFraction = 0.2, zoom = 1.0, positionX = 0.5, positionY = 0.6)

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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(Animation.entries, key = { it.id }) { animation ->
                        val tile = remember(character, tileStyle, animation) {
                            AnimationSpec(character.toString(), listOf(Act(0, animation.id)), 3000, tileStyle)
                        }
                        val outline = if (animation.id == current) MaterialTheme.colorScheme.primary else Color.Transparent
                        Column(
                            Modifier.clickable { onPick(animation.id) }.border(3.dp, outline).padding(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Preview(tile, ClipSize.SQUARE, Modifier.fillMaxWidth())
                            Text(animation.title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
