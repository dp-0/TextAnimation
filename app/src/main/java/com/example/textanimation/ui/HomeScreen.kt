@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.textanimation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.textanimation.ads.ConsentManager
import com.example.textanimation.ads.HomeBanner
import com.example.textanimation.ads.showBanner
import com.example.textanimation.config.LIMITS
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.specWith
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec

private const val SAMPLE = "Hello"

/** Type at the top; below, the typed text in every animation of the library. */
@Composable
fun HomeScreen(
    model: EditorViewModel,
    hasNetwork: () -> Boolean,
    onTemplates: () -> Unit,
    onRecents: () -> Unit,
    onSettings: () -> Unit,
) {
    val text by model.text.collectAsState()
    val message by model.message.collectAsState()
    val suggestions by model.suggestions.collectAsState()
    val busy by model.busy.collectAsState()
    val settings by model.appSettings.collectAsState(AppSettings(offlineOnly = true))
    val adsReady by ConsentManager.ready.collectAsState()
    var focused by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focus = LocalFocusManager.current

    val usable = remember(text) { buildSpec(text) != null }
    // The grid always has something to show, even before anything is typed.
    val shown = if (usable) text else SAMPLE
    val auto = remember(shown) { buildSpec(shown) }
    val ai = suggestions?.items?.firstOrNull { it.id == "ai" }

    fun open(spec: AnimationSpec) {
        focus.clearFocus()
        if (text.isBlank()) model.setText(SAMPLE)
        model.open(spec)
    }

    Scaffold(
        topBar = {
            TopBar("Text Animation") {
                SymbolButton("⋮", "Menu") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf("Saved templates" to onTemplates, "Recent clips" to onRecents, "Settings" to onSettings)
                        .forEach { (label, action) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    menu = false
                                    action()
                                },
                            )
                        }
                }
            }
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()) {
            OutlinedTextField(
                value = text,
                onValueChange = model::setText,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).onFocusChanged { focused = it.isFocused },
                label = { Text("Type your text") },
                placeholder = { Text("Nepal") },
                isError = message != null || (text.isNotBlank() && !usable),
                supportingText = {
                    val problem = message ?: if (text.isNotBlank() && !usable) {
                        "Use up to ${LIMITS.MAX_TEXT_CHARS} English letters, numbers or basic punctuation"
                    } else {
                        null
                    }
                    Text(problem ?: "${text.length}/${LIMITS.MAX_TEXT_CHARS}")
                },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pick an animation", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (settings.aiEnabled && !settings.offlineOnly) {
                    TextButton(
                        enabled = !busy && usable,
                        onClick = {
                            focus.clearFocus()
                            model.suggest()
                        },
                    ) { Text(if (busy) "Thinking…" else "Ask AI") }
                }
            }
            suggestions?.notice?.let { Text(it, Modifier.padding(horizontal = 16.dp)) }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (ai != null) {
                    item(key = "ai") { PreviewCard("AI pick", ai.spec, ClipSize.SQUARE) { open(ai.spec) } }
                }
                if (auto != null) {
                    item(key = "auto") { PreviewCard("Best match", auto, ClipSize.SQUARE) { open(auto) } }
                }
                item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
                    Text("All animations", style = MaterialTheme.typography.titleSmall)
                }
                items(Animation.entries, key = { it.id }) { animation ->
                    val spec = remember(shown, animation) { specWith(shown, animation) }
                    if (spec != null) PreviewCard(animation.title, spec, ClipSize.SQUARE) { open(spec) }
                }
            }
            val offline = settings.offlineOnly || !hasNetwork()
            if (adsReady && showBanner(offline, focused, keyboardOpen)) HomeBanner()
        }
    }
}

/** A looping preview with its name; used by every grid. */
@Composable
fun PreviewCard(
    title: String,
    spec: AnimationSpec,
    size: ClipSize,
    footer: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit $title", onClick = onClick)) {
        Preview(spec, size, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            footer()
        }
    }
}
