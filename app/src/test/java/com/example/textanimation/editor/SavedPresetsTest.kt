package com.example.textanimation.editor

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.textanimation.scene.buildSpec
import com.example.textanimation.scene.withTypewriter
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.Sticker
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.id
import com.example.textanimation.spec.validateSpec
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SavedPresetsTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    @After fun stop() = scope.cancel()

    @Test fun templateGivesNewWordsItsStickMen() {
        val applied = SavedPreset("x", buildSpec("Nepal")!!.withFigure(0, "run")).applyTo("my cat")
        assertEquals(listOf("run", "run"), applied.figures.map { it.move })
        assertEquals(emptyList<String>(), validateSpec(applied))
    }

    @Test fun templateKeepsStickers() {
        val man = Sticker(StickMove.WAVE.id)
        assertEquals(listOf(man), SavedPreset("x", buildSpec("Nepal")!!.addSticker(man)).applyTo("my cat").stickers)
    }

    @Test fun keepsLookAnimationAndPace() {
        val style = TextStyle(color = "#F44336")
        val saved = SavedPreset("x", buildSpec("Nepal", style)!!.withDuration(2000))
        val applied = saved.applyTo("my cat")
        assertEquals(emptyList<String>(), validateSpec(applied))
        assertEquals(style, applied.style)
        assertEquals(listOf("zoom", "zoom"), applied.acts.map { it.animationId })
        assertEquals(4000, applied.durationMs)
    }
    @Test fun keepsTheTypewriter() {
        val applied = SavedPreset("x", buildSpec("Nepal")!!.withTypewriter(true)).applyTo("my cat")
        assertEquals(true, applied.typewriter)
        assertEquals(2900, applied.durationMs)
    }
    @Test fun deletesWhatIsAskedOnly() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "d.preferences_pb") }
        val library = Library(store)
        for (name in listOf("a", "b")) {
            library.savePreset(SavedPreset(name, buildSpec(name)!!))
            library.addRecent(RecentClip(name, buildSpec(name)!!))
        }
        library.deletePreset("a")
        library.removeRecent("b")
        assertEquals(listOf("b"), library.presets.first().map { it.name })
        assertEquals(listOf("a"), library.recents.first().map { it.text })
    }
    @Test fun keepsTenRecents() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "l.preferences_pb") }
        val library = Library(store)
        repeat(11) { library.addRecent(RecentClip("t$it", buildSpec("t$it")!!)) }
        val recents = library.recents.first()
        assertEquals(10, recents.size)
        assertEquals("t10", recents.first().text)
    }

    @Test fun templateKeepsAStickMansAnimation() {
        val applied = SavedPreset("x", buildSpec("Nepal")!!.withFigure(0, "run", "spin")).applyTo("my cat")
        assertEquals(listOf("spin", "spin"), applied.figures.map { it.animation })
        assertEquals(emptyList<String>(), validateSpec(applied))
    }
}
