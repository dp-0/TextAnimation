package com.example.textanimation.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.textanimation.config.LIMITS
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.editor.ExportUi
import com.example.textanimation.editor.addSticker
import com.example.textanimation.editor.hasHiddenText
import com.example.textanimation.editor.removeSticker
import com.example.textanimation.editor.withAct
import com.example.textanimation.editor.withDuration
import com.example.textanimation.editor.withFigure
import com.example.textanimation.editor.withSticker
import com.example.textanimation.editor.withStyle
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.shotsOf
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.spec.MAX_STICKERS
import com.example.textanimation.spec.TextStyle
import kotlin.math.roundToInt

private val SWATCHES = listOf(
    "#FFFFFF", "#000000", "#F44336", "#FF9800", "#FFEB3B",
    "#4CAF50", "#00BCD4", "#2196F3", "#9C27B0", "#E91E63",
    "#FAFAFA", "#1A1A2E", "#3D1A78", "#0D47A1", "#0B3D2E", "#C8F7DC", "#3E2723", "#FFE0B2",
)

@OptIn(ExperimentalMaterial3Api::class)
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
    // What the next finished clip is for: the share sheet or a file.
    var sharing by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var naming by rememberSaveable { mutableStateOf(false) }
    var tapped by rememberSaveable { mutableStateOf<Int?>(null) }
    // Holding the canvas pauses it for moving and editing, until Done or Back.
    var arranging by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = arranging) { arranging = false }
    var editingText by rememberSaveable { mutableStateOf(false) }
    var addingSticker by rememberSaveable { mutableStateOf(false) }
    var tappedSticker by rememberSaveable { mutableStateOf<Int?>(null) }
    // Null plays the whole clip; a number loops that scene alone, so its letters are easy to tap.
    var chosenScene by rememberSaveable { mutableStateOf<Int?>(null) }
    val shots = shotsOf(spec)
    val shot = chosenScene?.let { shots.getOrNull(it) }

    val saveVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) {
        model.save(it?.toString())
    }
    val saveGif = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/gif")) {
        model.save(it?.toString())
    }
    fun pickDestination(ready: ExportUi.ReadyToSave) {
        if (ready.mimeType == "image/gif") saveGif.launch("animation.gif") else saveVideo.launch("animation.mp4")
    }
    fun share(ready: ExportUi.ReadyToSave) = shareClip(context, ready.file, ready.mimeType)
    // Open the picker or share sheet once per finished clip, not again after rotation.
    var offered by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = export as? ExportUi.ReadyToSave
    LaunchedEffect(ready) {
        if (ready != null && offered != ready.file.path) {
            offered = ready.file.path
            if (sharing) share(ready) else pickDestination(ready)
        }
    }

    Scaffold(
        topBar = {
            TopBar("Edit", onBack = model::close) {
                SymbolButton("↶", "Undo", enabled = state.past.isNotEmpty(), onClick = model::undo)
                SymbolButton("↷", "Redo", enabled = state.future.isNotEmpty(), onClick = model::redo)
                TextButton(onClick = { naming = true }) { Text("Save template") }
            }
        },
        bottomBar = {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                ExportStatus(export, onCancel = model::cancelExport, onSave = ::pickDestination, onShare = ::share)
                val idle = export != ExportUi.Ad && export !is ExportUi.Rendering
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            sharing = true
                            exporting = true
                        },
                        enabled = idle,
                        modifier = Modifier.weight(1f),
                    ) { Text("Share") }
                    Button(
                        onClick = {
                            sharing = false
                            exporting = true
                        },
                        enabled = idle,
                        modifier = Modifier.weight(1f),
                    ) { Text("Export") }
                }
            }
        },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
            val wide = maxWidth > maxHeight
            // Edge to edge; a tall clip stops here so the controls stay reachable.
            val tallest = maxHeight * if (wide) 0.75f else 0.6f
            val preview: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    Preview(
                        shot?.spec ?: spec,
                        size,
                        Modifier.heightIn(max = tallest),
                        onLetterTap = { tapped = (shot?.offset ?: 0) + it },
                        onRestyle = { model.edit(spec.withStyle(it)) },
                        onStickerTap = { tappedSticker = it },
                        onStickerChange = { i, sticker -> model.edit(spec.withSticker(i, sticker)) },
                        arranging = arranging,
                        onHold = { arranging = true },
                    )
                    if (shots.size > 1) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(selected = shot == null, onClick = { chosenScene = null }, label = { Text("All") })
                            shots.forEachIndexed { i, scene ->
                                FilterChip(
                                    selected = chosenScene == i,
                                    onClick = { chosenScene = i },
                                    label = {
                                        Text(
                                            "${i + 1}. ${scene.spec.text}",
                                            Modifier.widthIn(max = 160.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    if (arranging) {
                        Text("Paused. Drag to move, pinch to resize.", Modifier.padding(top = 8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { editingText = true }) { Text("Edit text") }
                            TextButton(onClick = {
                                val start = TextStyle()
                                val reset = style.copy(
                                    zoom = start.zoom,
                                    positionX = start.positionX,
                                    positionY = start.positionY,
                                )
                                model.edit(spec.withStyle(reset))
                            }) { Text("Reset") }
                            TextButton(onClick = { arranging = false }) { Text("Done") }
                        }
                    } else {
                        Text("Tap a letter or stick-man to change it. Hold to move.", Modifier.padding(top = 8.dp))
                        TextButton(enabled = spec.stickers.size < MAX_STICKERS, onClick = { addingSticker = true }) {
                            Text("+ Add stick-man")
                        }
                    }
                }
            }
            val controls: @Composable (Modifier) -> Unit = { modifier ->
                Column(
                    modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (spec.hasHiddenText) {
                        Text("Text and background are the same color", color = MaterialTheme.colorScheme.error)
                    }
                    Section("Timing") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Typewriter: letters move as they are typed", Modifier.weight(1f))
                            Switch(spec.typewriter, onCheckedChange = { model.edit(spec.withTypewriter(it)) })
                        }
                        CommitSlider("Length: %.1f s".format(spec.durationMs / 1000f), spec.durationMs.toFloat(), 1000f..LIMITS.MAX_CLIP_MS.toFloat()) {
                            model.edit(spec.withDuration(it.toLong()))
                        }
                    }
                    Section("Colors") {
                        Swatches("Text", style.color) { model.edit(spec.withStyle(style.copy(color = it))) }
                        Swatches("Background", style.background) { model.edit(spec.withStyle(style.copy(background = it))) }
                    }
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column {
                    preview(Modifier.fillMaxWidth())
                    controls(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    tapped?.takeIf { it < spec.text.length }?.let { index ->
        LetterDialog(
            spec = spec,
            index = index,
            onPick = { model.edit(spec.withAct(index, it)) },
            onFigure = { move, animation -> model.edit(spec.withFigure(index, move, animation)) },
            onDismiss = { tapped = null },
        )
    }

    if (addingSticker) {
        AddStickerDialog(
            onAdd = {
                // Side by side, so a new sticker does not hide the one before.
                val across = listOf(0.5, 0.25, 0.75, 0.35, 0.65)[spec.stickers.size % MAX_STICKERS]
                model.edit(spec.addSticker(it.copy(x = across)))
                addingSticker = false
            },
            onDismiss = { addingSticker = false },
        )
    }

    tappedSticker?.let { index ->
        spec.stickers.getOrNull(index)?.let { sticker ->
            StickerDialog(
                sticker = sticker,
                onChange = { model.edit(spec.withSticker(index, it)) },
                onDelete = {
                    model.edit(spec.removeSticker(index))
                    tappedSticker = null
                },
                onDismiss = { tappedSticker = null },
            )
        }
    }

    if (exporting) {
        ExportDialog(
            format = format,
            size = size,
            onFormat = { chosenFormat = it },
            onSize = { chosenSize = it },
            sharing = sharing,
            onConfirm = {
                exporting = false
                model.export(format, size)
            },
            onDismiss = { exporting = false },
        )
    }

    if (editingText) {
        // One line for each part, as a new line starts a new part.
        var draft by rememberSaveable { mutableStateOf(shots.joinToString("\n") { it.spec.text }) }
        val usable = buildSpec(draft) != null
        AlertDialog(
            onDismissRequest = { editingText = false },
            title = { Text("Edit text") },
            text = {
                OutlinedTextField(
                    draft,
                    { draft = it },
                    label = { Text("Text") },
                    isError = !usable,
                    maxLines = 6,
                    supportingText = {
                        if (!usable) Text("Use up to ${LIMITS.MAX_TEXT_CHARS} English letters, numbers or basic punctuation")
                    },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = usable,
                    onClick = {
                        model.changeText(draft)
                        editingText = false
                        chosenScene = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingText = false }) { Text("Cancel") } },
        )
    }

    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save as template") },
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SWATCHES.forEach { hex ->
                val chosen = hex.equals(selected, ignoreCase = true)
                val fill = Color(android.graphics.Color.parseColor(hex))
                Box(
                    Modifier
                        .size(44.dp)
                        .background(fill, CircleShape)
                        .border(
                            if (chosen) 3.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            CircleShape,
                        )
                        .clickable { onPick(hex) }
                        .semantics { contentDescription = "$label $hex" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen) Text("✓", color = if (fill.luminance() > 0.5f) Color.Black else Color.White)
                }
            }
        }
    }
}
