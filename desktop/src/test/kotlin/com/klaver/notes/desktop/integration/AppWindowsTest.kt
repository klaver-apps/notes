package com.klaver.notes.desktop.integration

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The requests of the tray and of a second launch, taken in order by the window or the app. */
class AppWindowsTest {
    @Test
    fun requestsAreTakenInOrderOnce() {
        val windows = AppWindows()
        windows.request(AppRequest.SHOW)
        windows.request(AppRequest.NEW_NOTE)
        // The window takes the first one, the app the next: none is lost or taken twice
        assertEquals(AppRequest.SHOW, runBlocking { windows.receive() })
        assertEquals(AppRequest.NEW_NOTE, windows.next())
        assertFalse(windows.quitting)
        windows.request(AppRequest.QUIT)
        assertTrue(windows.quitting)
        assertEquals(AppRequest.QUIT, windows.next())
    }

    @Test
    fun saysWhetherAWindowIsShown() {
        val windows = AppWindows()
        assertFalse(windows.windowOpen.value)
        windows.setWindowOpen(true)
        assertTrue(windows.windowOpen.value)
    }
}
