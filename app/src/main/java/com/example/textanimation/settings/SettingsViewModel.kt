package com.example.textanimation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.textanimation.ai.AiClient
import com.example.textanimation.analysis.message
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

    fun save() {
        val draft = _state.value.draft ?: return
        val errors = validateSettings(draft, debug)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, status = null) }
            return
        }
        viewModelScope.launch {
            repository.save(draft)
            _state.update { it.copy(errors = emptyList(), status = "Saved") }
        }
    }

    fun testConnection() {
        val draft = _state.value.draft ?: return
        if (draft.offlineOnly) {
            _state.update { it.copy(status = "Offline-only mode is on, so nothing was sent.") }
            return
        }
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
