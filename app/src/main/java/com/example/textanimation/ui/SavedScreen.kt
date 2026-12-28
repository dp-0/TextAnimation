package com.example.textanimation.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.editor.BUILT_IN_TEMPLATES
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.editor.RecentClip
import com.example.textanimation.editor.TEMPLATE_CATEGORIES
import com.example.textanimation.editor.applyTo
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.validateSpec

private const val MINE = "My templates"

/** [delete] is null for what ships with the app. */
private class Saved(val key: String, val spec: AnimationSpec, val open: () -> Unit, val delete: (() -> Unit)? = null)

/** The built-in posts by category, with their own words, and the user's saved templates on the typed text. */
@Composable
fun TemplatesScreen(model: EditorViewModel) {
    val presets by model.savedPresets.collectAsState(emptyList())
    val text by model.text.collectAsState()
    val usable = remember(text) { buildSpec(text) != null }
    var category by rememberSaveable { mutableStateOf(TEMPLATE_CATEGORIES.first()) }
    val mine = presets.filter { validateSpec(it.spec).isEmpty() }.map { preset ->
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
    val builtIn = remember(category) {
        BUILT_IN_TEMPLATES.filter { it.category == category }.map { template ->
            Saved(template.name, template.spec, open = { model.openRecent(RecentClip(template.spec.text, template.spec)) })
        }
    }
    SavedGrid(
        "Templates",
        "No templates yet. In the editor, choose Save template.",
        if (category == MINE) mine else builtIn,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (TEMPLATE_CATEGORIES + MINE).forEach {
                FilterChip(selected = category == it, onClick = { category = it }, label = { Text(it) })
            }
        }
    }
}

@Composable
fun RecentsScreen(model: EditorViewModel) {
    val recents by model.recents.collectAsState(emptyList())
    val items = recents.filter { validateSpec(it.spec).isEmpty() }.map { clip ->
        Saved(clip.text, clip.spec, open = { model.openRecent(clip) }, delete = { model.deleteRecent(clip.text) })
    }
    SavedGrid("Recent clips", "Clips you open appear here.", items)
}

@Composable
private fun SavedGrid(title: String, empty: String, items: List<Saved>, header: @Composable () -> Unit = {}) {
    var deleting by remember { mutableStateOf<Saved?>(null) }

    Scaffold(topBar = { TopBar(title) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            header()
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(empty)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items, key = { it.key }) { item ->
                        PreviewCard(
                            item.key,
                            item.spec,
                            ClipSize.SQUARE,
                            footer = {
                                if (item.delete != null) SymbolButton("✕", "Delete ${item.key}") { deleting = item }
                            },
                            onClick = item.open,
                        )
                    }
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
                    item.delete?.invoke()
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
