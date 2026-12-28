package com.example.textanimation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.scene.defaultAnimation

private val GROUPS = listOf(
    "Capital letters" to ('A'..'Z').toList(),
    "Small letters" to ('a'..'z').toList(),
    "Numbers" to ('0'..'9').toList(),
    "Punctuation" to "!?.,'-\":;()".toList(),
)

/** Every character the app can draw, each in its own style; tap one to see it in all the animations. */
@Composable
fun LibraryScreen(onBack: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopBar("Character library", onBack) }) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 96.dp),
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GROUPS.forEach { (title, characters) ->
                item(key = title, span = { GridItemSpan(maxLineSpan) }) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                items(characters, key = { it.toString() }) { character ->
                    val style = defaultAnimation(character)
                    Column(
                        Modifier.clickable { opened = character.toString() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CharacterPreview(character, style)
                        Text("$character · ${style.title}", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }

    opened?.let { text ->
        val character = text.single()
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text("'$character' in every animation") },
            text = { AnimationTiles(character, defaultAnimation(character).id) },
            confirmButton = { TextButton(onClick = { opened = null }) { Text("Close") } },
        )
    }
}
