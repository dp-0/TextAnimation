package com.example.textanimation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.textanimation.editor.ExportUi
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import kotlin.math.roundToInt

fun ExportFormat.title() = if (this == ExportFormat.MP4) "Video (MP4)" else "Animated GIF"

fun ExportFormat.detail() =
    if (this == ExportFormat.MP4) "Sharp and small. Best for sharing." else "Loops by itself. Half the size in pixels."

fun ClipSize.title() = when (this) {
    ClipSize.SQUARE -> "Square"
    ClipSize.PORTRAIT -> "Portrait (tall)"
    ClipSize.LANDSCAPE -> "Landscape (wide)"
}

fun ClipSize.detail() = when (this) {
    ClipSize.SQUARE -> "$width × $height, for posts"
    ClipSize.PORTRAIT -> "$width × $height, for stories and reels"
    ClipSize.LANDSCAPE -> "$width × $height, for video sites"
}

/** Asks what kind of file to make. */
@Composable
fun ExportDialog(
    format: ExportFormat,
    size: ClipSize,
    onFormat: (ExportFormat) -> Unit,
    onSize: (ClipSize) -> Unit,
    sharing: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (sharing) "Share animation" else "Export animation") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Choices("File type", ExportFormat.entries, format, { it.title() }, { it.detail() }, onFormat)
                Choices("Shape", ClipSize.entries, size, { it.title() }, { it.detail() }, onSize)
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text(if (sharing) "Share" else "Create file") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Says what the export is doing and what to do next. Shows nothing when idle. */
@Composable
fun ExportStatus(
    step: ExportUi,
    onCancel: () -> Unit,
    onSave: (ExportUi.ReadyToSave) -> Unit,
    onShare: (ExportUi.ReadyToSave) -> Unit,
) {
    if (step == ExportUi.Idle) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                ExportUi.Idle -> Unit
                ExportUi.Ad -> Working("Getting ready…", onCancel)
                is ExportUi.Rendering -> {
                    Working("Creating your file… ${(step.progress * 100).roundToInt()}%", onCancel)
                    LinearProgressIndicator(progress = { step.progress }, modifier = Modifier.fillMaxWidth())
                }
                is ExportUi.ReadyToSave -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your file is ready", Modifier.weight(1f))
                    TextButton(onClick = { onShare(step) }) { Text("Share") }
                    Button(onClick = { onSave(step) }) { Text("Save") }
                }
                is ExportUi.Error -> Text(step.message, color = MaterialTheme.colorScheme.error)
                ExportUi.Saved -> Text("✓ Saved to your device")
            }
        }
    }
}

@Composable
private fun Working(label: String, onCancel: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}
