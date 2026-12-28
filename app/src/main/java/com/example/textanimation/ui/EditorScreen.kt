package com.example.textanimation.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.textanimation.analysis.PRESETS
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.editor.ExportUi
import com.example.textanimation.editor.hasHiddenText
import com.example.textanimation.editor.staggerMs
import com.example.textanimation.editor.withDuration
import com.example.textanimation.editor.withEasing
import com.example.textanimation.editor.withMotion
import com.example.textanimation.editor.withStagger
import com.example.textanimation.editor.withStyle
import com.example.textanimation.scene.SCENE_STYLE
import com.example.textanimation.scene.SceneAction
import com.example.textanimation.scene.actorsFor
import com.example.textanimation.scene.buildScene
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.spec.EASINGS
import com.example.textanimation.spec.FontChoice

private val SWATCHES = listOf(
    "#FFFFFF", "#000000", "#F44336", "#FF9800", "#FFEB3B",
    "#4CAF50", "#00BCD4", "#2196F3", "#9C27B0", "#E91E63",
)

private fun String.label() = lowercase().replaceFirstChar { it.uppercase() }

@Composable
fun EditorScreen(model: EditorViewModel) {
    val current by model.editor.collectAsState()
    val export by model.export.collectAsState()
    val message by model.message.collectAsState()
    val settings by model.appSettings.collectAsState(AppSettings())
    val state = current ?: return
    val spec = state.spec
    val style = spec.style

    var chosenSize by rememberSaveable { mutableStateOf<ClipSize?>(null) }
    var chosenFormat by rememberSaveable { mutableStateOf<ExportFormat?>(null) }
    val size = chosenSize ?: settings.defaultSize
    val format = chosenFormat ?: settings.defaultFormat
    var exporting by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }

    val saveVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) {
        model.save(it?.toString())
    }
    val saveGif = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/gif")) {
        model.save(it?.toString())
    }
    fun pickDestination(ready: ExportUi.ReadyToSave) {
        if (ready.mimeType == "image/gif") saveGif.launch("animation.gif") else saveVideo.launch("animation.mp4")
    }
    // Open the picker once per finished clip, not again after rotation.
    var offered by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = export as? ExportUi.ReadyToSave
    LaunchedEffect(ready) {
        if (ready != null && offered != ready.file.path) {
            offered = ready.file.path
            pickDestination(ready)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        val wide = maxWidth > maxHeight
        val panel: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = model::close) { Text("Back") }
                    TextButton(onClick = model::undo, enabled = state.past.isNotEmpty()) { Text("Undo") }
                    TextButton(onClick = model::redo, enabled = state.future.isNotEmpty()) { Text("Redo") }
                }
                if (spec.hasHiddenText) {
                    Text("Text and background are the same color", color = MaterialTheme.colorScheme.error)
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                when (val step = export) {
                    ExportUi.Idle -> Unit
                    ExportUi.Ad -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Preparing export…")
                        TextButton(onClick = model::cancelExport) { Text("Cancel") }
                    }
                    is ExportUi.Rendering -> Column {
                        LinearProgressIndicator(progress = { step.progress }, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = model::cancelExport) { Text("Cancel") }
                    }
                    is ExportUi.ReadyToSave -> Button(onClick = { pickDestination(step) }) { Text("Save file") }
                    is ExportUi.Error -> Text(step.message, color = MaterialTheme.colorScheme.error)
                    ExportUi.Saved -> Text("Saved")
                }

                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Picker(
                        "Motion",
                        if (spec.scene != null) "Off" else PRESETS.firstOrNull { it.id == spec.motionId }?.name ?: "AI",
                        PRESETS,
                        { it.name },
                    ) { model.edit(spec.withMotion(it.id, state.text)) }
                    CommitSlider("Duration: %.1f s".format(spec.durationMs / 1000f), spec.durationMs.toFloat(), 500f..10_000f) {
                        model.edit(spec.withDuration(it.toLong()))
                    }
                    val acting = spec.scene?.let { SceneAction.of(it.actionId) }
                    val look = if (spec.scene != null) spec.style else SCENE_STYLE.copy(sizeFraction = spec.style.sizeFraction)
                    val scenes = remember(state.text, look) {
                        SceneAction.entries.mapNotNull { action -> buildScene(state.text, look, action)?.let { action to it } }
                    }
                    if (scenes.isNotEmpty()) {
                        Picker("Act out", acting?.title ?: "Off", scenes, { it.first.title }) { model.edit(it.second) }
                    }
                    val scene = spec.scene
                    if (scene != null && acting != null && acting != SceneAction.GROW) {
                        fun title(i: Int) = "${spec.units[i].text} (letter ${i + 1})"
                        Picker("Who acts", title(scene.actorIndex), actorsFor(acting, spec), ::title) {
                            model.edit(spec.copy(scene = scene.copy(actorIndex = it)))
                        }
                    }
                    // A scene times itself and draws its own letters.
                    if (spec.scene == null) {
                        CommitSlider("Delay between units: ${spec.staggerMs} ms", spec.staggerMs.toFloat(), 0f..1000f) {
                            model.edit(spec.withStagger(it.toLong()))
                        }
                        Picker("Easing", spec.units.first().easing, EASINGS.toList(), { it }) { model.edit(spec.withEasing(it)) }
                        Picker("Font", style.font.name.label(), FontChoice.entries, { it.name.label() }) {
                            model.edit(spec.withStyle(style.copy(font = it)))
                        }
                    }
                    CommitSlider("Text size", style.sizeFraction.toFloat(), 0.04f..0.4f) {
                        model.edit(spec.withStyle(style.copy(sizeFraction = it.toDouble())))
                    }
                    CommitSlider("Position left to right", style.positionX.toFloat(), 0f..1f) {
                        model.edit(spec.withStyle(style.copy(positionX = it.toDouble())))
                    }
                    CommitSlider("Position top to bottom", style.positionY.toFloat(), 0f..1f) {
                        model.edit(spec.withStyle(style.copy(positionY = it.toDouble())))
                    }
                    Swatches("Text color", style.color) { model.edit(spec.withStyle(style.copy(color = it))) }
                    Swatches("Background", style.background) { model.edit(spec.withStyle(style.copy(background = it))) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { naming = true }) { Text("Save as preset") }
                    Button(
                        onClick = { exporting = true },
                        enabled = export != ExportUi.Ad && export !is ExportUi.Rendering,
                    ) { Text("Export") }
                }
            }
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { Preview(spec, size) }
                panel(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column {
                Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) { Preview(spec, size) }
                panel(Modifier.weight(1f))
            }
        }
    }

    if (exporting) {
        AlertDialog(
            onDismissRequest = { exporting = false },
            title = { Text("Export") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picker("Format", format.name, ExportFormat.entries, { it.name }) { chosenFormat = it }
                    Picker("Size", size.name.label(), ClipSize.entries, { it.name.label() }) { chosenSize = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exporting = false
                    model.export(format, size)
                }) { Text("Export") }
            },
            dismissButton = { TextButton(onClick = { exporting = false }) { Text("Cancel") } },
        )
    }

    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save as preset") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        model.savePreset(name)
                        naming = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Swatches(label: String, selected: String, onPick: (String) -> Unit) {
    Column {
        Text(label)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SWATCHES.forEach { hex ->
                val chosen = hex.equals(selected, ignoreCase = true)
                Box(
                    Modifier
                        .size(40.dp)
                        .background(Color(android.graphics.Color.parseColor(hex)))
                        .border(
                            if (chosen) 4.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        )
                        .clickable { onPick(hex) }
                        .semantics { contentDescription = "$label $hex" },
                )
            }
        }
    }
}
