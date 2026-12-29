package com.example.textanimation.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.textanimation.ai.Protocol
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.DEFAULT_EXPORT_FOLDER
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.settings.SettingsViewModel

private const val PRIVACY_NOTE =
    "Your text is sent only to the provider address you enter here. When online, the ad service may collect " +
        "device data."

private fun Protocol.title() = if (this == Protocol.ANTHROPIC) "Anthropic Messages" else "OpenAI-compatible"

@Composable
fun SettingsScreen(model: SettingsViewModel) {
    val state by model.state.collectAsState()
    val context = LocalContext.current
    // Keeps the permission to write into the folder after the app restarts.
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            model.setExportFolder(uri.toString())
        }
    }
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    if (showLibrary) {
        BackHandler { showLibrary = false }
        LibraryScreen(onBack = { showLibrary = false })
        return
    }
    Scaffold(topBar = { TopBar("Settings") }) { inner ->
        val draft = state.draft ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Library") {
                OutlinedButton(onClick = { showLibrary = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Character library")
                }
            }
            Section("Animation") {
                Toggle("Typewriter: letters move as they are typed", draft.typewriter) {
                    model.update(draft.copy(typewriter = it))
                }
            }
            Section("AI suggestions") {
                Toggle("Use an AI provider", draft.aiEnabled) { model.update(draft.copy(aiEnabled = it)) }
                if (draft.aiEnabled) {
                    Choices("Protocol", Protocol.entries, draft.protocol, { it.title() }, { null }) {
                        model.update(draft.copy(protocol = it))
                    }
                    OutlinedTextField(
                        draft.baseUrl, { model.update(draft.copy(baseUrl = it)) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Base URL") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        draft.model, { model.update(draft.copy(model = it)) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true,
                    )
                    OutlinedTextField(
                        draft.apiKey, { model.update(draft.copy(apiKey = it)) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedButton(onClick = model::testConnection) { Text("Test connection") }
                }
            }
            Section("Export defaults") {
                Choices("File type", ExportFormat.entries, draft.defaultFormat, { it.title() }, { it.detail() }) {
                    model.update(draft.copy(defaultFormat = it))
                }
                Choices("Shape", ClipSize.entries, draft.defaultSize, { it.title() }, { it.detail() }) {
                    model.update(draft.copy(defaultSize = it))
                }
            }
            Section("Export folder") {
                Text(
                    if (draft.exportFolder == null) "Saved to $DEFAULT_EXPORT_FOLDER"
                    else "Saved to the folder you chose",
                )
                OutlinedButton(onClick = { pickFolder.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Choose folder")
                }
                if (draft.exportFolder != null) {
                    TextButton(onClick = { model.setExportFolder(null) }) { Text("Use $DEFAULT_EXPORT_FOLDER") }
                }
            }
            Text(PRIVACY_NOTE, style = MaterialTheme.typography.bodySmall)
            state.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
            state.status?.let { Text(it) }
            Button(onClick = model::save, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
