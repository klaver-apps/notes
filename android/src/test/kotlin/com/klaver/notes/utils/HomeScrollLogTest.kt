package com.klaver.notes.utils

import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The logs of the scroll of the home screen are written in the debug builds only: in a release
 * build (`enabled` false) nothing is written, the lines are not even built, and nothing is
 * installed on the list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class HomeScrollLogTest {
    private val lines = mutableListOf<String>()
    private val enabledBefore = HomeScrollLog.enabled
    private val sinkBefore = HomeScrollLog.sink

    @After
    fun tearDown() {
        HomeScrollLog.enabled = enabledBefore
        HomeScrollLog.sink = sinkBefore
    }

    private fun capture(enabled: Boolean) {
        HomeScrollLog.enabled = enabled
        HomeScrollLog.sink = { lines += it }
    }

    @Test
    fun `nothing is written nor built in a release build`() {
        capture(enabled = false)
        var built = false
        HomeScrollLog.log {
            built = true
            "line"
        }
        assertTrue(lines.isEmpty())
        assertEquals(false, built)
    }

    @Test
    fun `nothing is installed on the list in a release build`() {
        capture(enabled = false)
        val list = newList()
        HomeScrollLog.attachList(list, "list") { true }
        assertNull(list.onFlingListener)
        assertTrue(lines.isEmpty())
    }

    @Test
    fun `a debug build writes one line per event, prefixed by the uptime in milliseconds`() {
        capture(enabled = true)
        HomeScrollLog.log { "touch DOWN y=10" }
        assertEquals(1, lines.size)
        assertTrue(lines[0], Regex("""\d+\.\d{3} touch DOWN y=10""").matches(lines[0]))
    }

    @Test
    fun `a debug build follows the flings of the list without taking them`() {
        capture(enabled = true)
        val list = newList()
        HomeScrollLog.attachList(list, "list") { true }
        val listener = list.onFlingListener
        assertNotNull(listener)
        // the list flings as without the logs
        assertEquals(false, listener!!.onFling(0, 5000))
        assertTrue(lines.any { "FLING by list vx=0 vy=5000" in it })
    }

    private fun newList() =
        RecyclerView(ApplicationProvider.getApplicationContext()).apply {
            layoutManager = LinearLayoutManager(context)
        }
}
