package com.example.textanimation.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.textanimation.ai.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    @After fun stop() = scope.cancel()

    private class FakeVault(var value: String = "") : KeyVault {
        override suspend fun get() = value
        override suspend fun set(value: String) { this.value = value }
    }
    private val ai = AppSettings(aiEnabled = true, baseUrl = "https://x", model = "m", apiKey = "sk-secret")
    private fun errors(s: AppSettings) = validateSettings(s, debug = false)

    @Test fun aiOffNeedsNothing() = assertTrue(errors(AppSettings()).isEmpty())
    @Test fun completeAiIsValid() = assertTrue(errors(ai).isEmpty())
    @Test fun plainHttpRejected() = assertEquals(1, errors(ai.copy(baseUrl = "http://example.com")).size)
    @Test fun blankModelRejected() = assertEquals(1, errors(ai.copy(model = " ")).size)
    @Test fun blankKeyRejected() = assertEquals(1, errors(ai.copy(apiKey = "")).size)
    @Test fun noConfigWhenOff() {
        assertNull(ai.copy(aiEnabled = false).aiConfig())
        assertEquals("m", ai.aiConfig()!!.model)
    }
    @Test fun roundTripKeepsKeyOutOfPreferences() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "s.preferences_pb") }
        val vault = FakeVault()
        val repo = SettingsRepository(store, vault)
        val saved = ai.copy(protocol = Protocol.OPENAI, defaultFormat = ExportFormat.GIF,
            defaultSize = ClipSize.PORTRAIT, offlineOnly = true)
        repo.save(saved)
        assertEquals(saved, repo.settings.first())
        assertFalse(store.data.first().asMap().values.any { it.toString().contains("sk-secret") })
        vault.value = ""
        assertEquals("", repo.settings.first().apiKey)
    }
}
