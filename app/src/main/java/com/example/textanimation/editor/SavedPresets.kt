package com.example.textanimation.editor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.textanimation.analysis.PRESETS
import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.SceneAction
import com.example.textanimation.scene.buildScene
import com.example.textanimation.spec.AnimUnit
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.UnitMode
import com.example.textanimation.spec.splitPieces
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val MAX_RECENTS = 10
private val PRESET_KEY = stringPreferencesKey("presets")
private val RECENT_KEY = stringPreferencesKey("recents")

@Serializable
data class SavedPreset(val name: String, val spec: AnimationSpec)

@Serializable
data class RecentClip(val text: String, val spec: AnimationSpec)

/** The saved look and timing, applied to other text. [text] must not be blank. */
fun SavedPreset.applyTo(text: String): AnimationSpec {
    // A scene is rebuilt for the new text, or swapped for a plain motion if the text has no scene.
    spec.scene?.let { saved ->
        return buildScene(text, spec.style, SceneAction.of(saved.actionId)) ?: applyPreset("snap", text, spec.style)
    }
    val source = spec.units
    val preset = PRESETS.firstOrNull { it.id == spec.motionId }
    if (preset != null) {
        val fresh = applyPreset(preset.id, text, spec.style)
        val timed = fresh.units.map {
            it.copy(easing = source.first().easing, durationMs = source.first().durationMs)
        }
        val end = timed.maxOf { it.startMs + it.durationMs }
        return fresh.copy(units = timed, durationMs = end.coerceAtMost(LIMITS.MAX_CLIP_MS))
            .withStagger(spec.staggerMs)
            .fitted()
    }
    // AI motion has no generator: copy unit by unit, repeating the last one.
    val letters = source.all { splitPieces(it.text, UnitMode.LETTER).size == 1 }
    val pieces = splitPieces(text, if (letters) UnitMode.LETTER else UnitMode.WORD)
    val units = pieces.mapIndexed { i, piece ->
        val from = source.getOrElse(i) { source.last() }
        AnimUnit(piece.text, piece.spaceBefore, from.startMs, from.durationMs, from.easing, from.keyframes)
    }
    return spec.copy(units = units)
}

/** Adds the usual end pause where there is room, and keeps every unit inside the clip. */
private fun AnimationSpec.fitted(): AnimationSpec {
    val end = units.maxOf { it.startMs + it.durationMs }
    val total = (end + 800).coerceAtMost(LIMITS.MAX_CLIP_MS)
    return copy(
        durationMs = total,
        units = units.map { it.copy(durationMs = it.durationMs.coerceIn(1, (total - it.startMs).coerceAtLeast(1))) },
    )
}

private val json = Json { ignoreUnknownKeys = true }

class Library(private val store: DataStore<Preferences>) {
    val presets: Flow<List<SavedPreset>> = store.data.map { presetsIn(it) }
    val recents: Flow<List<RecentClip>> = store.data.map { recentsIn(it) }

    suspend fun savePreset(preset: SavedPreset) {
        store.edit { prefs ->
            val all = listOf(preset) + presetsIn(prefs).filter { it.name != preset.name }
            prefs[PRESET_KEY] = json.encodeToString(ListSerializer(SavedPreset.serializer()), all)
        }
    }

    suspend fun addRecent(clip: RecentClip) {
        store.edit { prefs ->
            val all = (listOf(clip) + recentsIn(prefs).filter { it.text != clip.text }).take(MAX_RECENTS)
            prefs[RECENT_KEY] = json.encodeToString(ListSerializer(RecentClip.serializer()), all)
        }
    }

    // Stored data that no longer parses is treated as empty.
    private fun presetsIn(prefs: Preferences): List<SavedPreset> = prefs[PRESET_KEY]?.let {
        runCatching { json.decodeFromString(ListSerializer(SavedPreset.serializer()), it) }.getOrNull()
    }.orEmpty()

    private fun recentsIn(prefs: Preferences): List<RecentClip> = prefs[RECENT_KEY]?.let {
        runCatching { json.decodeFromString(ListSerializer(RecentClip.serializer()), it) }.getOrNull()
    }.orEmpty()
}
