package com.example.textanimation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.textanimation.ai.AiClient
import com.example.textanimation.analysis.message
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [draft] is null until the stored settings have loaded. */
data class SettingsState(
    val draft: AppSettings? = null,
    val errors: List<String> = emptyList(),
    val status: String? = null,
)

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val ai: AiClient,
    private val debug: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        reload()
    }

    /** Drops unsaved changes. */
    fun reload() {
        viewModelScope.launch { _state.value = SettingsState(draft = repository.settings.first()) }
    }

    fun update(draft: AppSettings) {
        _state.value = SettingsState(draft = draft)
    }

    /** [folder] is a folder the user picked, or null for the default. Kept with the draft until Save. */
    fun setExportFolder(folder: String?) {
        _state.update { it.copy(draft = it.draft?.copy(exportFolder = folder)) }
    }

    fun save() {
        val draft = _state.value.draft ?: return
        val errors = validateSettings(draft, debug)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, status = null) }
            return
        }
        viewModelScope.launch {
            val status = try {
                repository.save(draft)
                "Saved"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keystore and storage failures come in many types.
                "Could not save the settings on this device."
            }
            _state.update { it.copy(errors = emptyList(), status = status) }
        }
    }

    fun testConnection() {
        val draft = _state.value.draft ?: return
        val wanted = draft.copy(aiEnabled = true)
        val errors = validateSettings(wanted, debug)
        val config = wanted.aiConfig()
        if (errors.isNotEmpty() || config == null) {
            _state.update { it.copy(errors = errors, status = null) }
            return
        }
        _state.update { it.copy(errors = emptyList(), status = "Testing…") }
        viewModelScope.launch {
            val failure = ai.testConnection(config)
            _state.update { it.copy(status = failure?.message() ?: "Connection works.") }
        }
    }
}
