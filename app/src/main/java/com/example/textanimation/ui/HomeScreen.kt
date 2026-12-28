@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.textanimation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.textanimation.ads.ConsentManager
import com.example.textanimation.ads.HomeBanner
import com.example.textanimation.ads.showBanner
import com.example.textanimation.config.LIMITS
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.editor.applyTo
import com.example.textanimation.scene.Animation
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.specWith
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.validateSpec
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val SAMPLE = "Hello"
private const val TOP_TEMPLATES = 4

/** Text on background; the grid takes them in turn, and a picked card keeps its colors. */
private val LOOKS = listOf(
    "#000000" to "#FAFAFA",
    "#FFFFFF" to "#1A1A2E",
    "#FFEB3B" to "#3D1A78",
    "#FFFFFF" to "#E91E63",
    "#0B3D2E" to "#C8F7DC",
    "#FFFFFF" to "#0D47A1",
    "#3E2723" to "#FFE0B2",
    "#00BCD4" to "#000000",
).map { (color, background) -> TextStyle(color = color, background = background) }

/** Type at the top; below, the typed text in every animation of the library. */
@Composable
fun HomeScreen(
    model: EditorViewModel,
    hasNetwork: () -> Boolean,
) {
    val text by model.text.collectAsState()
    val message by model.message.collectAsState()
    val suggestions by model.suggestions.collectAsState()
    val busy by model.busy.collectAsState()
    val settings by model.appSettings.collectAsState(AppSettings())
    val adsReady by ConsentManager.ready.collectAsState()
    // Decides which letter and colors each card gets. Kept across rotation so the cards do not jump.
    var design by rememberSaveable { mutableStateOf(Random.nextInt(1000)) }
    var refreshing by remember { mutableStateOf(false) }
    val presets by model.savedPresets.collectAsState(emptyList())
    var allTemplates by rememberSaveable { mutableStateOf(false) }
    // The new cards are instant; the spinner stays briefly so the refresh is seen.
    LaunchedEffect(refreshing) {
        if (refreshing) {
            delay(400)
            refreshing = false
        }
    }
    fun refresh() {
        // Never a multiple of the number of looks, so every card changes color.
        design += 1 + Random.nextInt(LOOKS.size - 1)
        refreshing = true
    }
    var focused by remember { mutableStateOf(false) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focus = LocalFocusManager.current

    val usable = remember(text) { buildSpec(text) != null }
    // The grid always has something to show, even before anything is typed.
    val shown = if (usable) text else SAMPLE
    val typed = settings.typewriter
    val templates = presets.filter { validateSpec(it.spec).isEmpty() }
    val ai = suggestions?.items?.firstOrNull { it.id == "ai" }

    fun open(spec: AnimationSpec) {
        focus.clearFocus()
        if (text.isBlank()) model.setText(SAMPLE)
        model.open(spec)
    }

    Scaffold(
        topBar = { TopBar("Text Animation") },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding()) {
            val problem = message ?: if (text.isNotBlank() && !usable) {
                "Use up to ${LIMITS.MAX_TEXT_CHARS} English letters, numbers or basic punctuation"
            } else {
                null
            }
            // No label, so the placeholder shows before the box is tapped.
            OutlinedTextField(
                value = text,
                onValueChange = model::setText,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .semantics { contentDescription = "Your text" }
                    .onFocusChanged { focused = it.isFocused },
                textStyle = MaterialTheme.typography.headlineSmall,
                placeholder = { Text(SAMPLE, style = MaterialTheme.typography.headlineSmall) },
                trailingIcon = if (text.isEmpty()) null else {
                    { SymbolButton("✕", "Clear text") { model.setText("") } }
                },
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 4,
                isError = problem != null,
                supportingText = {
                    Row(Modifier.fillMaxWidth()) {
                        Text(problem ?: "A full stop, comma or new line starts a new part", Modifier.weight(1f))
                        Text("${text.length}/${LIMITS.MAX_TEXT_CHARS}", Modifier.padding(start = 8.dp))
                    }
                },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pick an animation", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                SymbolButton("⟳", "New designs", onClick = ::refresh)
                if (settings.aiEnabled) {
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

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = ::refresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (templates.isNotEmpty()) {
                        item(key = "templates", span = { GridItemSpan(maxLineSpan) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Your templates", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                if (templates.size > TOP_TEMPLATES) {
                                    TextButton(onClick = { allTemplates = !allTemplates }) {
                                        Text(if (allTemplates) "Show less" else "Show all (${templates.size})")
                                    }
                                }
                            }
                        }
                        val visible = if (allTemplates) templates else templates.take(TOP_TEMPLATES)
                        items(visible, key = { "template:${it.name}" }) { preset ->
                            // A template keeps its own look and typing, on the text above.
                            val spec = remember(shown, preset) { preset.applyTo(shown) }
                            PreviewCard(preset.name, spec, ClipSize.SQUARE) { open(spec) }
                        }
                        item(key = "suggestions", span = { GridItemSpan(maxLineSpan) }) {
                            Text("Suggestions", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    if (ai != null) {
                        item(key = "ai") {
                            val spec = ai.spec.withTypewriter(typed)
                            PreviewCard("AI pick", spec, ClipSize.SQUARE) { open(spec) }
                        }
                    }
                    items(Animation.entries, key = { it.id }) { animation ->
                        val spec = remember(shown, animation, design, typed) {
                            val look = LOOKS[(animation.ordinal + design) % LOOKS.size]
                            specWith(shown, animation, look, animation.ordinal + design)?.withTypewriter(typed)
                        }
                        if (spec != null) PreviewCard(animation.title, spec, ClipSize.SQUARE) { open(spec) }
                    }
                }
            }
            // Kept clear of the navigation bar, so a tap meant for a tab does not open an ad.
            if (adsReady && showBanner(!hasNetwork(), focused, keyboardOpen)) Box(Modifier.padding(bottom = 8.dp)) { HomeBanner() }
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
