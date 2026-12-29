package com.example.textanimation.editor

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.example.textanimation.ads.AdManager
import com.example.textanimation.ads.AdOutcome
import com.example.textanimation.ads.InterstitialLoader
import com.example.textanimation.ai.AiClient
import com.example.textanimation.ai.AiConfig
import com.example.textanimation.ai.AiResult
import com.example.textanimation.ai.Reason
import com.example.textanimation.analysis.Source
import com.example.textanimation.analysis.SuggestionService
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.export.ClipExporter
import com.example.textanimation.export.FileSaver
import com.example.textanimation.export.FrameWriter
import com.example.textanimation.settings.AppSettings
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.settings.ExportFormat
import com.example.textanimation.spec.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() {
        Dispatchers.resetMain()
        scope.cancel()
    }

    private var onFrame: () -> Unit = {}
    private var saveWorks = true
    private val handle = SavedStateHandle()
    private var files = 0
    private var chosenFolder: String? = null
    private val savedInto = mutableListOf<String?>()

    private fun model(
        state: SavedStateHandle = handle,
        images: BackgroundImages = BackgroundImages(File(folder.root, "pictures")) { null },
    ): EditorViewModel {
        val ai = object : AiClient {
            override suspend fun suggest(config: AiConfig, text: String) = AiResult.Failed(Reason.HTTP)
            override suspend fun testConnection(config: AiConfig): Reason? = null
        }
        val loader = object : InterstitialLoader {
            override suspend fun load() = false
            override suspend fun showAndWait() = AdOutcome.FAILED
        }
        val number = files++
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "$number.preferences_pb") }
        val exporter = ClipExporter(File(folder.root, "clips")) { _, _, _, _ ->
            object : FrameWriter {
                override fun add(timeMs: Long) = onFrame()
                override fun finish() {}
                override fun close() {}
            }
        }
        val settings = AppSettings(
            aiEnabled = true, baseUrl = "https://x", model = "m", apiKey = "k", exportFolder = chosenFolder,
        )
        val saver = object : FileSaver {
            override suspend fun save(file: File, mimeType: String, folder: String?) =
                saveWorks.also { savedInto += folder }
        }
        return EditorViewModel(
            SuggestionService(ai), flowOf(settings), Library(store),
            AdManager(loader, { false }), exporter, saver, state, images,
        )
    }

    @Test fun unusedPicturesAreDeletedAndUsedOnesKept() {
        val folderOfPictures = File(folder.root, "pictures").apply { mkdirs() }
        val used = File(folderOfPictures, "used.jpg").apply { writeText("a") }
        val unused = File(folderOfPictures, "unused.jpg").apply { writeText("b") }
        val images = BackgroundImages(folderOfPictures) { null }
        val model = model(images = images)

        model.setText("Hi")
        model.open(buildSpec("Hi")!!.copy(style = TextStyle(backgroundImage = used.absolutePath)))

        runBlocking { withTimeout(5000) { while (unused.exists()) kotlinx.coroutines.delay(20) } }
        assertTrue(used.exists())
        assertTrue(!unused.exists())
    }

    private fun opened() = model().apply {
        setText("Hi")
        open(buildSpec("Hi")!!)
    }
    private fun EditorViewModel.finishExport(): ExportUi = runBlocking {
        export(ExportFormat.GIF, ClipSize.SQUARE)
        withTimeout(5000) { export.first { it !is ExportUi.Ad && it !is ExportUi.Rendering } }
    }

    @Test fun undrawableTextIsRefused() {
        val model = model()
        model.setText("नेपाल")
        model.suggest()
        assertEquals("Only English letters, numbers and basic punctuation can be animated", model.message.value)
    }
    @Test fun blankTextAsksForText() {
        val model = model()
        model.suggest()
        assertEquals("Enter some text", model.message.value)
    }
    @Test fun longTextIsRefused() {
        val model = model()
        model.setText("a".repeat(500))
        model.suggest()
        assertEquals("Text is limited to 200 characters", model.message.value)
        assertNull(model.suggestions.value)
    }
    @Test fun aiFailureShowsRules() = runBlocking {
        val model = model()
        model.setText("Hi")
        model.suggest()
        val result = withTimeout(5000) { model.suggestions.first { it != null } }!!
        assertEquals(Source.RULES, result.source)
        assertTrue(result.notice != null)
    }
    @Test fun failedAdStillExports() = assertTrue(opened().finishExport() is ExportUi.ReadyToSave)
    @Test fun storageFailureKeepsSpec() {
        onFrame = { throw IOException() }
        val model = opened()
        val before = model.editor.value
        assertTrue(model.finishExport() is ExportUi.Error)
        assertEquals(before, model.editor.value)
    }
    @Test fun cancelKeepsSpecAndSaysSo() {
        onFrame = { Thread.sleep(50) }
        val model = opened()
        val before = model.editor.value
        model.export(ExportFormat.GIF, ClipSize.SQUARE)
        model.export(ExportFormat.GIF, ClipSize.SQUARE) // Ignored while one is running.
        model.cancelExport()
        assertTrue(model.export.value is ExportUi.Error)
        assertEquals(before, model.editor.value)
    }
    @Test fun failedSaveKeepsClip() {
        saveWorks = false
        val model = opened()
        model.finishExport()
        model.save()
        assertTrue(model.export.value is ExportUi.ReadyToSave)
        assertTrue(model.message.value != null)
    }
    @Test fun savesIntoTheChosenFolderWithoutAsking() {
        chosenFolder = "content://tree/chosen"
        val model = opened()
        model.finishExport()
        model.save()
        assertEquals(listOf<String?>("content://tree/chosen"), savedInto)
        assertTrue(model.export.value is ExportUi.Saved)
    }
    @Test fun savesToTheDefaultFolderWhenNoneChosen() {
        val model = opened()
        model.finishExport()
        model.save()
        assertEquals(listOf<String?>(null), savedInto)
    }
    @Test fun stateSurvivesRecreation() {
        val model = opened()
        model.edit(model.editor.value!!.spec.withDuration(4000))
        val restored = model(handle)
        assertEquals("Hi", restored.text.value)
        assertEquals(model.editor.value, restored.editor.value)
    }
    @Test fun matchingColorsStillEditable() {
        val model = opened()
        model.edit(model.editor.value!!.spec.withStyle(TextStyle(color = "#FAFAFA")))
        assertTrue(model.editor.value!!.spec.hasHiddenText)
    }
    @Test fun changingTextDropsOldSuggestions() = runBlocking {
        val model = model()
        model.setText("Hi")
        model.suggest()
        withTimeout(5000) { model.suggestions.first { it != null } }
        model.setText("Bye")
        assertNull(model.suggestions.value)
    }
    @Test fun closingKeepsEditsInRecents() = runBlocking {
        val model = opened()
        model.edit(model.editor.value!!.spec.withDuration(4000))
        model.close()
        val clip = withTimeout(5000) { model.recents.first { it.firstOrNull()?.spec?.durationMs == 4000L } }
        assertEquals("Hi", clip.first().text)
    }
}
