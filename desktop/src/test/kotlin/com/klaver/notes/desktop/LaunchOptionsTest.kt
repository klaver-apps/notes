package com.klaver.notes.desktop

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchOptionsTest {
    @Test
    fun noArgumentsGivesDefaults() {
        assertEquals(LaunchOptions(), LaunchOptions.parse(emptyArray()))
    }

    @Test
    fun parsesAllOptions() {
        val options =
            LaunchOptions.parse(
                arrayOf("--data-dir", "/tmp/data", "--capture=/tmp/a.png", "--capture-delay", "10")
            )
        assertEquals(File("/tmp/data"), options.dataDir)
        assertEquals(File("/tmp/a.png"), options.captureFile)
        assertEquals(10L, options.captureDelayMillis)
    }

    @Test
    fun parsesHeadlessAndHelp() {
        val options = LaunchOptions.parse(arrayOf("--headless", "--data-dir=/tmp/d", "--help"))
        assertTrue(options.headless)
        assertTrue(options.help)
        assertEquals(File("/tmp/d"), options.dataDir)
    }

    @Test
    fun parsesTheOptionsOfTheSynchronisation() {
        val defaults = LaunchOptions.parse(emptyArray())
        assertEquals(47231, defaults.syncPort)
        assertTrue(defaults.sync && defaults.discovery && !defaults.showDevices)
        assertEquals(null, defaults.control)

        val options =
            LaunchOptions.parse(
                arrayOf("--sync-port=0", "--no-discovery", "--devices", "--control", "pairing open")
            )
        assertEquals(0, options.syncPort)
        assertTrue(!options.discovery && options.sync && options.showDevices)
        assertEquals("pairing open", options.control)
        assertTrue(!LaunchOptions.parse(arrayOf("--no-sync")).sync)
    }

    @Test
    fun rejectsInvalidArguments() {
        listOf(
                arrayOf("--unknown"),
                arrayOf("--data-dir"),
                arrayOf("--capture-delay", "-1"),
                arrayOf("--capture-delay", "abc"),
                arrayOf("--headless", "--capture", "/tmp/a.png"),
                arrayOf("--headless", "--devices"),
                arrayOf("--sync-port", "70000"),
                arrayOf("--sync-port", "x"),
                arrayOf("--control"),
            )
            .forEach { args ->
                assertThrows(IllegalArgumentException::class.java) { LaunchOptions.parse(args) }
            }
    }
}
