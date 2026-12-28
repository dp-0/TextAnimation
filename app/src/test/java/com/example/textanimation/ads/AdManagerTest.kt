package com.example.textanimation.ads

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdManagerTest {
    private class Fake(val onLoad: suspend () -> Boolean = { true }) : InterstitialLoader {
        var calls = 0
        override suspend fun load(): Boolean {
            calls++
            return onLoad()
        }
        override suspend fun showAndWait() = AdOutcome.SHOWN
    }
    private fun manager(loader: Fake, offline: Boolean = false) = AdManager(loader, { offline })

    @Test fun shown() = runTest { assertEquals(AdOutcome.SHOWN, manager(Fake()).beforeExport()) }
    @Test fun throwingLoaderFails() = runTest {
        assertEquals(AdOutcome.FAILED, manager(Fake { error("sdk") }).beforeExport())
    }
    @Test fun neverLoadingTimesOut() = runTest {
        assertEquals(AdOutcome.FAILED, manager(Fake { awaitCancellation() }).beforeExport())
    }
    @Test fun offlineSkips() = runTest {
        val loader = Fake()
        assertEquals(AdOutcome.SKIPPED, manager(loader, offline = true).beforeExport())
        assertEquals(0, loader.calls)
    }
    @Test fun bannerRule() {
        assertTrue(showBanner(offline = false, textFocused = false, keyboardOpen = false))
        assertFalse(showBanner(true, false, false))
        assertFalse(showBanner(false, true, false))
        assertFalse(showBanner(false, false, true))
    }
}
