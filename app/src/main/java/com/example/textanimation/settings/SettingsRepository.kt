package com.example.textanimation.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.textanimation.ai.Protocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val AI_ENABLED = booleanPreferencesKey("ai_enabled")
private val PROTOCOL = stringPreferencesKey("protocol")
private val BASE_URL = stringPreferencesKey("base_url")
private val MODEL = stringPreferencesKey("model")
private val FORMAT = stringPreferencesKey("default_format")
private val SIZE = stringPreferencesKey("default_size")
private val TYPEWRITER = booleanPreferencesKey("typewriter")
private val EXPORT_FOLDER = stringPreferencesKey("export_folder")

private inline fun <reified T : Enum<T>> named(name: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

class SettingsRepository(private val store: DataStore<Preferences>, private val vault: KeyVault) {

    val settings: Flow<AppSettings> = store.data.map {
        val defaults = AppSettings()
        AppSettings(
            aiEnabled = it[AI_ENABLED] ?: false,
            protocol = named(it[PROTOCOL], Protocol.ANTHROPIC),
            baseUrl = it[BASE_URL].orEmpty(),
            model = it[MODEL].orEmpty(),
            apiKey = vault.get(),
            typewriter = it[TYPEWRITER] ?: true,
            defaultFormat = named(it[FORMAT], defaults.defaultFormat),
            defaultSize = named(it[SIZE], defaults.defaultSize),
            exportFolder = it[EXPORT_FOLDER]?.takeIf { folder -> folder.isNotBlank() },
        )
    }

    suspend fun save(s: AppSettings) {
        // Key first, so the emission caused by the edit below already sees it.
        vault.set(s.apiKey)
        store.edit {
            it[AI_ENABLED] = s.aiEnabled
            it[TYPEWRITER] = s.typewriter
            it[PROTOCOL] = s.protocol.name
            it[BASE_URL] = s.baseUrl.trim()
            it[MODEL] = s.model.trim()
            it[FORMAT] = s.defaultFormat.name
            it[SIZE] = s.defaultSize.name
            val folder = s.exportFolder
            if (folder.isNullOrBlank()) it.remove(EXPORT_FOLDER) else it[EXPORT_FOLDER] = folder
        }
    }
}
