package com.example.textanimation.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.textanimation.ai.AiClient
import com.example.textanimation.ai.AiConfig
import com.example.textanimation.ai.AiResult
import com.example.textanimation.ai.Reason
import com.example.textanimation.analysis.message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() {
        Dispatchers.resetMain()
        scope.cancel()
    }

    private var calls = 0
    private val vault = object : KeyVault {
        var value = ""
        override suspend fun get() = value
        override suspend fun set(value: String) { this.value = value }
    }
    private val repository by lazy {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "s.preferences_pb") }
        SettingsRepository(store, vault)
    }
    private val ai = object : AiClient {
        override suspend fun suggest(config: AiConfig, text: String) = AiResult.Failed(Reason.HTTP)
        override suspend fun testConnection(config: AiConfig): Reason? = null.also { calls++ }
    }
    private fun model() = SettingsViewModel(repository, ai, debug = false).also { model ->
        runBlocking { withTimeout(5000) { model.state.first { it.draft != null } } }
    }
    private val good = AppSettings(aiEnabled = true, baseUrl = "https://x", model = "m", apiKey = "k")

    @Test fun invalidIsNotSaved() = runBlocking {
        val model = model()
        model.update(good.copy(model = ""))
        model.save()
        assertTrue(model.state.value.errors.isNotEmpty())
        assertEquals("", repository.settings.first().baseUrl)
    }
    @Test fun validIsSaved() = runBlocking {
        val model = model()
        model.update(good)
        model.save()
        withTimeout(5000) { model.state.first { it.status == "Saved" } }
        assertEquals(good, repository.settings.first())
    }
    @Test fun offlineTestSendsNothing() {
        val model = model()
        model.update(good.copy(offlineOnly = true))
        model.testConnection()
        assertEquals(0, calls)
        assertTrue(model.state.value.status!!.contains("Offline"))
    }
    @Test fun everyReasonReadsDifferently() =
        assertEquals(Reason.entries.size, Reason.entries.map { it.message() }.toSet().size)
}
