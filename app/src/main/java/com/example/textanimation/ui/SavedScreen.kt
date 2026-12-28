package com.example.textanimation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.editor.applyTo
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.validateSpec

private class Saved(val key: String, val spec: AnimationSpec, val open: () -> Unit, val delete: () -> Unit)

/** Saved templates, shown with the typed text where there is some. */
@Composable
fun TemplatesScreen(model: EditorViewModel, onBack: () -> Unit) {
    val presets by model.savedPresets.collectAsState(emptyList())
    val text by model.text.collectAsState()
    val usable = remember(text) { buildSpec(text) != null }
    val items = presets.filter { validateSpec(it.spec).isEmpty() }.map { preset ->
        Saved(
            key = preset.name,
            spec = if (usable) preset.applyTo(text) else preset.spec,
            open = {
                if (!usable) model.setText(preset.spec.text)
                model.openPreset(preset)
            },
            delete = { model.deletePreset(preset.name) },
        )
    }
    SavedGrid("Saved templates", "No templates yet. In the editor, choose Save template.", items, onBack)
}

@Composable
fun RecentsScreen(model: EditorViewModel, onBack: () -> Unit) {
    val recents by model.recents.collectAsState(emptyList())
    val items = recents.filter { validateSpec(it.spec).isEmpty() }.map { clip ->
        Saved(clip.text, clip.spec, open = { model.openRecent(clip) }, delete = { model.deleteRecent(clip.text) })
    }
    SavedGrid("Recent clips", "Clips you open appear here.", items, onBack)
}

@Composable
private fun SavedGrid(title: String, empty: String, items: List<Saved>, onBack: () -> Unit) {
    var deleting by remember { mutableStateOf<Saved?>(null) }

    Scaffold(topBar = { TopBar(title, onBack) }) { inner ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(inner).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(empty)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.key }) { item ->
                    PreviewCard(
                        item.key,
                        item.spec,
                        ClipSize.SQUARE,
                        footer = { SymbolButton("✕", "Delete ${item.key}") { deleting = item } },
                        onClick = item.open,
                    )
                }
            }
        }
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete?") },
            text = { Text("\"${item.key}\" will be removed. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    item.delete()
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
