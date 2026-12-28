package com.example.textanimation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.textanimation.ads.ConsentManager
import com.example.textanimation.ads.HomeBanner
import com.example.textanimation.ads.showBanner
import com.example.textanimation.analysis.Suggestion
import com.example.textanimation.config.LIMITS
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize

@Composable
fun HomeScreen(model: EditorViewModel, hasNetwork: () -> Boolean, onSettings: () -> Unit) {
    val text by model.text.collectAsState()
    val message by model.message.collectAsState()
    val suggestions by model.suggestions.collectAsState()
    val busy by model.busy.collectAsState()
    val saved by model.savedPresets.collectAsState(emptyList())
    val recents by model.recents.collectAsState(emptyList())
    val settings by model.appSettings.collectAsState(AppSettings(offlineOnly = true))
    val adsReady by ConsentManager.ready.collectAsState()
    var focused by remember { mutableStateOf(false) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Text Animation", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onSettings) { Text("Settings") }
                }
            }
            item {
                OutlinedTextField(
                    value = text,
                    onValueChange = model::setText,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                    label = { Text("Your text") },
                    isError = message != null,
                    supportingText = { Text("${text.length}/${LIMITS.MAX_TEXT_CHARS}") },
                )
            }
            item {
                Button(
                    enabled = !busy,
                    onClick = {
                        focus.clearFocus()
                        model.suggest()
                    },
                ) { Text(if (busy) "Thinking…" else "Suggest") }
            }
            message?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            suggestions?.let { result ->
                result.notice?.let { item { Text(it) } }
                items(result.items.chunked(2)) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { suggestion ->
                            PreviewCard(suggestion, settings.defaultSize, Modifier.weight(1f)) {
                                focus.clearFocus()
                                model.open(suggestion.spec)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (saved.isNotEmpty()) item { Heading("Saved presets") }
            items(saved) { preset -> Entry(preset.name, "Apply to your text") { model.openPreset(preset) } }
            if (recents.isNotEmpty()) item { Heading("Recent clips") }
            items(recents) { clip -> Entry(clip.text, "Open again") { model.openRecent(clip) } }
        }
        val offline = settings.offlineOnly || !hasNetwork()
        if (adsReady && showBanner(offline, focused, keyboardOpen)) HomeBanner()
    }
}

@Composable
private fun PreviewCard(suggestion: Suggestion, size: ClipSize, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClickLabel = "Edit ${suggestion.name}", onClick = onClick)) {
        Preview(suggestion.spec, size, Modifier.fillMaxWidth())
        Text(suggestion.name, Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Entry(title: String, detail: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(detail)
        }
    }
}
