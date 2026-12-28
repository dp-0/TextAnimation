package com.example.textanimation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.textanimation.ai.Protocol
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.settings.SettingsViewModel

private const val PRIVACY_NOTE =
    "Your text is sent only to the provider address you enter here. In offline-only mode nothing is sent " +
        "and no ads are shown. When online, the ad service may collect device data."

private fun Protocol.title() = if (this == Protocol.ANTHROPIC) "Anthropic Messages" else "OpenAI-compatible"

@Composable
fun SettingsScreen(model: SettingsViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        val draft = state.draft ?: return@Column
        Toggle("AI suggestions", draft.aiEnabled) { model.update(draft.copy(aiEnabled = it)) }
        Picker("Protocol", draft.protocol.title(), Protocol.entries, { it.title() }) {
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
        Picker("Default format", draft.defaultFormat.name, ExportFormat.entries, { it.name }) {
            model.update(draft.copy(defaultFormat = it))
        }
        Picker("Default size", draft.defaultSize.name, ClipSize.entries, { it.name }) {
            model.update(draft.copy(defaultSize = it))
        }
        Toggle("Offline only", draft.offlineOnly) { model.update(draft.copy(offlineOnly = it)) }
        Text(PRIVACY_NOTE, style = MaterialTheme.typography.bodySmall)
        state.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        state.status?.let { Text(it) }
        Button(onClick = model::save) { Text("Save") }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
