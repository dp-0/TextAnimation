package com.example.textanimation.editor

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.textanimation.ads.AdManager
import com.example.textanimation.analysis.SuggestionService
import com.example.textanimation.analysis.Suggestions
import com.example.textanimation.config.LIMITS
import com.example.textanimation.export.ClipExporter
import com.example.textanimation.export.ExportError
import com.example.textanimation.export.ExportResult
import com.example.textanimation.export.FileSaver
import com.example.textanimation.scene.canDraw
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.settings.aiConfig
import com.example.textanimation.spec.AnimationSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

sealed interface ExportUi {
    data object Idle : ExportUi
    data object Ad : ExportUi
    data class Rendering(val progress: Float) : ExportUi
    data class ReadyToSave(val file: File, val mimeType: String) : ExportUi
    data class Error(val message: String) : ExportUi
    data object Saved : ExportUi
}

private const val CANCELLED_MESSAGE = "Export cancelled. Your animation is unchanged."

// Saved instance state crashes the app above about 1 MB, so history is cut to fit.
private const val MAX_STATE_CHARS = 100_000

private const val TEXT = "text"
private const val SPEC = "spec"
private const val SPEC_TEXT = "specText"
private const val PAST = "past"
private const val FUTURE = "future"
private const val FILE = "file"
private const val MIME = "mime"

private val json = Json { ignoreUnknownKeys = true }
private val SPECS = ListSerializer(AnimationSpec.serializer())

class EditorViewModel(
    private val service: SuggestionService,
    private val settings: Flow<AppSettings>,
    private val library: Library,
    private val adManager: AdManager,
    private val exporter: ClipExporter,
    private val saver: FileSaver,
    private val state: SavedStateHandle,
    private val images: BackgroundImages,
) : ViewModel() {
    private val _text = MutableStateFlow(state.get<String>(TEXT).orEmpty())
    val text: StateFlow<String> = _text.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _suggestions = MutableStateFlow<Suggestions?>(null)
    val suggestions: StateFlow<Suggestions?> = _suggestions.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _editor = MutableStateFlow(restoreEditor())
    val editor: StateFlow<EditorState?> = _editor.asStateFlow()

    private val _export = MutableStateFlow(restoreExport())
    val export: StateFlow<ExportUi> = _export.asStateFlow()

    val savedPresets: Flow<List<SavedPreset>> = library.presets
    val recents: Flow<List<RecentClip>> = library.recents
    val appSettings: Flow<AppSettings> = settings

    private var exportJob: Job? = null

    init {
        // Pictures left behind by a crash or an older version are removed.
        viewModelScope.launch { sweepPictures() }
    }

    fun setText(value: String) {
        // One past the limit is kept so the user sees why it is refused.
        val kept = value.take(LIMITS.MAX_TEXT_CHARS + 1)
        // Suggestions were built from the old text.
        if (kept != _text.value) _suggestions.value = null
        _text.value = kept
        state[TEXT] = kept
        _message.value = null
    }

    fun suggest() {
        if (_busy.value) return
        val input = usableText() ?: run {
            _suggestions.value = null
            return
        }
        _busy.value = true
        viewModelScope.launch {
            val current = settings.first()
            val result = service.get(input, current.aiConfig())
            // The text may have changed while the provider was answering.
            if (_text.value.trim() == input) _suggestions.value = result
            _busy.value = false
        }
    }

    fun open(spec: AnimationSpec) {
        val input = usableText() ?: return
        setEditor(EditorState(input, spec))
        setExport(ExportUi.Idle)
        viewModelScope.launch {
            library.addRecent(RecentClip(input, spec))
            sweepPictures()
        }
    }

    fun openRecent(clip: RecentClip) {
        setText(clip.text)
        open(clip.spec)
    }

    fun openPreset(preset: SavedPreset) {
        val input = usableText() ?: return
        open(preset.applyTo(input))
    }

    fun close() {
        cancelExport()
        // Keeps the edits, so "Recent clips" reopens what was on screen.
        _editor.value?.let {
            viewModelScope.launch {
                library.addRecent(RecentClip(it.spec.text, it.spec))
                sweepPictures()
            }
        }
        setEditor(null)
        setExport(ExportUi.Idle)
    }

    fun edit(spec: AnimationSpec) = change { it.edit(spec) }
    fun undo() = change { it.undo() }
    fun redo() = change { it.redo() }

    /** Stores the picked picture as a copy and puts it behind the text. */
    fun setBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            val path = images.store(uri)
            if (path == null) {
                _message.value = "Could not read that picture. Try another."
                return@launch
            }
            change { it.edit(it.spec.withBackgroundImage(path)) }
            images.release(path)
            sweepPictures()
        }
    }

    fun removeBackgroundImage() {
        change { it.edit(it.spec.withBackgroundImage(null)) }
        // Undo can still bring the picture back until the history is dropped, so its copy stays until then.
        viewModelScope.launch { sweepPictures() }
    }

    /** Replaces the words being edited, and the typed text to match. */
    fun changeText(input: String) {
        val next = _editor.value?.spec?.withText(input.trim()) ?: return
        edit(next)
        setText(input.trim())
    }

    fun savePreset(name: String) {
        val spec = _editor.value?.spec ?: return
        if (name.isBlank()) return
        viewModelScope.launch { library.savePreset(SavedPreset(name.trim(), spec)) }
    }

    fun deletePreset(name: String) {
        viewModelScope.launch {
            library.deletePreset(name)
            sweepPictures()
        }
    }

    fun deleteRecent(text: String) {
        viewModelScope.launch {
            library.removeRecent(text)
            sweepPictures()
        }
    }

    /** Deletes the copies no saved clip, preset or open edit (with its undo history) still uses. */
    private suspend fun sweepPictures() = images.sweep {
        val editing = _editor.value?.let { listOf(it.spec) + it.past + it.future }.orEmpty()
        val saved = library.presets.first().map { it.spec } + library.recents.first().map { it.spec }
        (editing + saved).mapNotNull { it.style.backgroundImage }.toSet()
    }

    fun export(format: ExportFormat, size: ClipSize) {
        val spec = _editor.value?.spec ?: return
        if (exportJob?.isCompleted == false) return
        setExport(ExportUi.Ad)
        exportJob = viewModelScope.launch {
            adManager.beforeExport()
            setExport(ExportUi.Rendering(0f))
            val job = coroutineContext[Job]!!
            val result = exporter.export(spec, format, size) { progress ->
                if (job.isActive) _export.value = ExportUi.Rendering(progress)
            }
            if (!isActive) return@launch
            when (result) {
                is ExportResult.Ok -> setExport(ExportUi.ReadyToSave(result.file, result.mimeType))
                is ExportResult.Failed -> setExport(ExportUi.Error(result.error.message()))
            }
        }
    }

    fun cancelExport() {
        if (exportJob?.isActive != true) return
        exportJob?.cancel()
        setExport(ExportUi.Error(CANCELLED_MESSAGE))
    }

    /** Writes the ready clip to the export folder from Settings. The clip stays ready if that fails. */
    fun save() {
        val ready = _export.value as? ExportUi.ReadyToSave ?: return
        viewModelScope.launch {
            val folder = settings.first().exportFolder
            if (saver.save(ready.file, ready.mimeType, folder)) {
                setExport(ExportUi.Saved)
            } else {
                _message.value = "Could not save the file. Check the export folder in Settings."
            }
        }
    }

    private fun usableText(): String? {
        val input = _text.value.trim()
        _message.value = when {
            input.isEmpty() -> "Enter some text"
            _text.value.length > LIMITS.MAX_TEXT_CHARS -> "Text is limited to ${LIMITS.MAX_TEXT_CHARS} characters"
            !canDraw(input) -> "Only English letters, numbers and basic punctuation can be animated"
            else -> null
        }
        return input.takeIf { _message.value == null }
    }

    private fun change(action: (EditorState) -> EditorState) {
        val current = _editor.value ?: return
        val next = action(current)
        if (next == current) return
        setEditor(next)
        // A finished clip no longer matches what is on screen.
        if (exportJob?.isActive != true) setExport(ExportUi.Idle)
    }

    private fun setEditor(value: EditorState?) {
        _editor.value = value
        state[SPEC_TEXT] = value?.text
        val spec = value?.let { json.encodeToString(AnimationSpec.serializer(), it.spec) }
        state[SPEC] = spec
        var room = MAX_STATE_CHARS - (spec?.length ?: 0)
        fun fit(specs: List<AnimationSpec>): String {
            val kept = specs.takeWhile {
                room -= json.encodeToString(AnimationSpec.serializer(), it).length
                room >= 0
            }
            return json.encodeToString(SPECS, kept)
        }
        // Nearest history first on both sides.
        state[PAST] = value?.let { fit(it.past.asReversed()) }
        state[FUTURE] = value?.let { fit(it.future) }
    }

    private fun restoreEditor(): EditorState? = runCatching {
        val spec = state.get<String>(SPEC) ?: return null
        fun list(key: String) = state.get<String>(key)?.let { json.decodeFromString(SPECS, it) }.orEmpty()
        EditorState(
            text = state.get<String>(SPEC_TEXT).orEmpty(),
            spec = json.decodeFromString(AnimationSpec.serializer(), spec),
            past = list(PAST).asReversed(),
            future = list(FUTURE),
        )
    }.getOrNull()

    private fun setExport(value: ExportUi) {
        _export.value = value
        val ready = value as? ExportUi.ReadyToSave
        state[FILE] = ready?.file?.path
        state[MIME] = ready?.mimeType
    }

    // The process can be killed while the save picker is open.
    private fun restoreExport(): ExportUi {
        val path = state.get<String>(FILE) ?: return ExportUi.Idle
        val mime = state.get<String>(MIME) ?: return ExportUi.Idle
        val file = File(path)
        return if (file.exists()) ExportUi.ReadyToSave(file, mime) else ExportUi.Idle
    }
}

private fun ExportError.message() = when (this) {
    ExportError.CANCELLED -> CANCELLED_MESSAGE
    ExportError.TOO_LONG -> "The clip is longer than ${LIMITS.MAX_CLIP_MS / 1000} seconds."
    ExportError.ENCODE_FAILED -> "This device could not encode the clip. Try another size or format."
    ExportError.STORAGE -> "Could not write the file. Free some storage and try again."
}
