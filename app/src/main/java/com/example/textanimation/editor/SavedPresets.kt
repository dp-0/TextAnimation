package com.example.textanimation.editor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.textanimation.config.LIMITS
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.startsOf
import com.example.textanimation.scene.turns
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.scene.wordsOf
import com.example.textanimation.spec.AnimationSpec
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

/** The saved look, animations and pace, applied to other text. [text] must be drawable. */
fun SavedPreset.applyTo(text: String): AnimationSpec {
    val fresh = requireNotNull(buildSpec(text, spec.style))
    // The saved animations repeat over the new words; each word picks its own letter.
    val acts = if (spec.acts.isEmpty()) emptyList() else {
        fresh.acts.mapIndexed { i, act -> act.copy(animationId = spec.acts[i % spec.acts.size].animationId) }
    }
    val fitted = fresh.copy(acts = acts, stickers = spec.stickers).withStickMenOf(spec).withTypewriter(spec.typewriter)
    if (spec.typewriter) return fitted
    val pace = spec.durationMs / spec.turns().size.coerceAtLeast(1)
    return fitted.copy(durationMs = (pace * fitted.turns().size.coerceAtLeast(1)).coerceAtMost(LIMITS.MAX_CLIP_MS))
}

/** A word gets a stick-man where the word in its turn of [saved] had one. */
private fun AnimationSpec.withStickMenOf(saved: AnimationSpec): AnimationSpec {
    if (saved.figures.isEmpty()) return this
    val savedWords = wordsOf(saved.text)
    val savedStarts = startsOf(savedWords.map { it.length })
    val words = wordsOf(text)
    val starts = startsOf(words.map { it.length })
    var result = this
    words.forEachIndexed { i, word ->
        val from = i % savedWords.size
        val there = savedStarts[from] until savedStarts[from] + savedWords[from].length
        val figure = saved.figures.firstOrNull { it.letterIndex in there } ?: return@forEachIndexed
        val here = starts[i] until starts[i] + word.length
        val animated = result.acts.firstOrNull { it.letterIndex in here }?.letterIndex
        // It takes the word's moving letter, unless the saved word had a moving letter as well.
        val position = if (saved.turns().any { it.letterIndex in there && it.letterIndex != figure.letterIndex }) {
            here.firstOrNull { it != animated } ?: here.first
        } else {
            animated ?: here.first
        }
        result = result.copy(
            acts = result.acts.filter { it.letterIndex != position },
            figures = result.figures + figure.copy(letterIndex = position),
        )
    }
    return result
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

    suspend fun deletePreset(name: String) {
        store.edit { prefs ->
            val left = presetsIn(prefs).filter { it.name != name }
            prefs[PRESET_KEY] = json.encodeToString(ListSerializer(SavedPreset.serializer()), left)
        }
    }

    suspend fun removeRecent(text: String) {
        store.edit { prefs ->
            val left = recentsIn(prefs).filter { it.text != text }
            prefs[RECENT_KEY] = json.encodeToString(ListSerializer(RecentClip.serializer()), left)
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
