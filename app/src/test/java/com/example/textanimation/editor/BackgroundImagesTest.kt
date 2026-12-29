package com.example.textanimation.editor

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackgroundImagesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun pictures(): Pair<File, BackgroundImages> {
        val dir = File(folder.root, "backgrounds").apply { mkdirs() }
        return dir to BackgroundImages(dir) { null }
    }

    @Test fun sweepDeletesCopiesNobodyNamesAndKeepsTheRest() {
        val (dir, images) = pictures()
        val kept = File(dir, "kept.jpg").apply { writeText("k") }
        val dropped = File(dir, "dropped.jpg").apply { writeText("d") }

        runBlocking { images.sweep { setOf(kept.absolutePath) } }

        assertTrue(kept.exists())
        assertFalse(dropped.exists())
    }

    @Test fun sweepKeepsACopyThatTwoClipsShareUntilTheLastOneGoes() {
        val (dir, images) = pictures()
        val shared = File(dir, "shared.jpg").apply { writeText("s") }

        // One clip deleted, the other still names the copy.
        runBlocking { images.sweep { setOf(shared.absolutePath) } }
        assertTrue(shared.exists())

        // Both gone: the copy goes.
        runBlocking { images.sweep { emptySet() } }
        assertFalse(shared.exists())
    }

    @Test fun sweepLeavesTheFolderAloneWhenItIsMissing() {
        val (dir, images) = pictures()
        dir.deleteRecursively()
        runBlocking { images.sweep { emptySet() } }
        assertFalse(dir.exists())
    }
}
