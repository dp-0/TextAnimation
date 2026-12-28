package com.example.textanimation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.textanimation.ads.ConsentManager
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.settings.SettingsViewModel
import com.example.textanimation.ui.AppTheme
import com.example.textanimation.ui.EditorScreen
import com.example.textanimation.ui.HomeScreen
import com.example.textanimation.ui.RecentsScreen
import com.example.textanimation.ui.SettingsScreen
import com.example.textanimation.ui.TemplatesScreen
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The tabs of the bottom bar. The symbols avoid an icon library. */
private enum class Screen(val title: String, val symbol: String) {
    CREATE("Create", "✎"),
    TEMPLATES("Templates", "★"),
    RECENTS("Recent", "↺"),
    SETTINGS("Settings", "⚙"),
}

class MainActivity : ComponentActivity() {
    private val app get() = application as TextAnimationApp

    private val editorModel: EditorViewModel by viewModels {
        viewModelFactory {
            initializer {
                EditorViewModel(
                    app.suggestions, app.settings.settings, app.library,
                    app.adManager, app.exporter, app.saver, createSavedStateHandle(),
                )
            }
        }
    }

    private val settingsModel: SettingsViewModel by viewModels {
        viewModelFactory { initializer { SettingsViewModel(app.settings, app.ai, BuildConfig.DEBUG) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.activity = WeakReference(this)
        // Offline-only users are never contacted by the consent or ad services.
        lifecycleScope.launch {
            app.settings.settings.first { !it.offlineOnly }
            if (app.hasNetwork()) ConsentManager.ensureConsent(this@MainActivity)
        }
        setContent {
            AppTheme {
                Surface {
                    var screen by rememberSaveable { mutableStateOf(Screen.CREATE) }
                    val editor by editorModel.editor.collectAsState()
                    // The editor covers the tabs, and closing it returns to the one it was opened from.
                    if (editor != null) {
                        BackHandler { editorModel.close() }
                        EditorScreen(editorModel)
                    } else {
                        BackHandler(enabled = screen != Screen.CREATE) { screen = Screen.CREATE }
                        Tabs(screen) { picked ->
                            if (picked == Screen.SETTINGS && screen != picked) settingsModel.reload()
                            screen = picked
                        }
                    }
                }
            }
        }
    }
}

    @Composable
    private fun Tabs(screen: Screen, onPick: (Screen) -> Unit) {
        // The bar makes way for the keyboard.
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Column(Modifier.fillMaxSize()) {
            val below = if (keyboardOpen) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars)
            Box(Modifier.weight(1f).then(below)) {
                when (screen) {
                    Screen.CREATE -> HomeScreen(editorModel, hasNetwork = app::hasNetwork)
                    Screen.TEMPLATES -> TemplatesScreen(editorModel)
                    Screen.RECENTS -> RecentsScreen(editorModel)
                    Screen.SETTINGS -> SettingsScreen(settingsModel)
                }
            }
            if (!keyboardOpen) {
                NavigationBar {
                    Screen.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == screen,
                            onClick = { onPick(tab) },
                            icon = { Text(tab.symbol, Modifier.clearAndSetSemantics {}, fontSize = 20.sp) },
                            label = { Text(tab.title) },
                        )
                    }
                }
            }
        }
    }
}
