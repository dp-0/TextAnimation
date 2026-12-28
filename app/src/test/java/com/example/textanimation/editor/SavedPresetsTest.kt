package com.example.textanimation.editor

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.textanimation.analysis.applyPreset
import com.example.textanimation.spec.validateSpec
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
import java.io.File

class SavedPresetsTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    @After fun stop() = scope.cancel()

    @Test fun appliesToLongerText() {
        for (spec in listOf(applyPreset("snap", "Hi"), applyPreset("snap", "Hi").copy(motionId = "ai"))) {
            val applied = SavedPreset("x", spec).applyTo("a much longer line of text")
            assertEquals(emptyList<String>(), validateSpec(applied))
            assertEquals(6, applied.units.size)
        }
    }
    @Test fun keepsEditedTiming() {
        val saved = SavedPreset("x", applyPreset("snap", "a b").withStagger(400).withEasing("linear"))
        val applied = saved.applyTo("c d")
        assertEquals(400, applied.staggerMs)
        assertEquals("linear", applied.units.first().easing)
    }
    @Test fun keepsTenRecents() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "l.preferences_pb") }
        val library = Library(store)
        repeat(11) { library.addRecent(RecentClip("t$it", applyPreset("snap", "t$it"))) }
        val recents = library.recents.first()
        assertEquals(10, recents.size)
        assertEquals("t10", recents.first().text)
    }
}
