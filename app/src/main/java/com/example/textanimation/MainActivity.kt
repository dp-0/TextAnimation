package com.example.textanimation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.textanimation.ads.ConsentManager
import com.example.textanimation.editor.EditorViewModel
import com.example.textanimation.settings.SettingsViewModel
import com.example.textanimation.ui.EditorScreen
import com.example.textanimation.ui.HomeScreen
import com.example.textanimation.ui.SettingsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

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
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface {
                    var showSettings by rememberSaveable { mutableStateOf(false) }
                    val editor by editorModel.editor.collectAsState()
                    when {
                        showSettings -> {
                            BackHandler { showSettings = false }
                            SettingsScreen(settingsModel, onBack = { showSettings = false })
                        }
                        editor != null -> {
                            BackHandler { editorModel.close() }
                            EditorScreen(editorModel)
                        }
                        else -> HomeScreen(
                            editorModel,
                            hasNetwork = app::hasNetwork,
                            onSettings = {
                                settingsModel.reload()
                                showSettings = true
                            },
                        )
                    }
                }
            }
        }
    }
}
