package com.klaver.notes.desktop.integration

import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The start with the session, in configuration folders of the test. */
class AutostartTest {
    private val dir: File = Files.createTempDirectory("notes-autostart").toFile()
    private val template =
        File(dir, "com.klaver.notes-autostart.desktop").apply {
            writeText(
                "[Desktop Entry]\nType=Application\nExec=/usr/bin/notes-desktop --background\n"
            )
        }

    @After fun cleanUp() = check(dir.deleteRecursively())

    @Test
    fun turnedOnThenOff() {
        val autostart = Autostart(File(dir, "config"), template)
        assertTrue(autostart.isAvailable)
        assertFalse(autostart.isEnabled)
        autostart.setEnabled(true)
        assertTrue(autostart.isEnabled)
        assertEquals(File(dir, "config/autostart/com.klaver.notes.desktop"), autostart.file)
        assertEquals(template.readText(), autostart.file.readText())
        // Nothing else left in the folder
        assertEquals(listOf("com.klaver.notes.desktop"), autostart.file.parentFile.list()?.toList())
        autostart.setEnabled(false)
        assertFalse(autostart.isEnabled)
        assertFalse(autostart.file.exists())
        autostart.setEnabled(false) // already off
    }

    @Test
    fun anEntryDisabledByTheDesktopIsOff() {
        val autostart = Autostart(File(dir, "config"), template)
        autostart.file.parentFile.mkdirs()
        autostart.file.writeText(template.readText() + "Hidden=true\n")
        assertFalse(autostart.isEnabled)
        autostart.setEnabled(true)
        assertTrue(autostart.isEnabled)
    }

    @Test
    fun notInstalledNothingCanBeTurnedOn() {
        val autostart = Autostart(File(dir, "config"), template = null)
        assertFalse(autostart.isAvailable)
        assertThrows(IOException::class.java) { autostart.setEnabled(true) }
        assertFalse(File(dir, "config").exists())
        assertFalse(Autostart(File(dir, "config"), File(dir, "absent")).isAvailable)
    }

    @Test
    fun theFolderOfTheSession() {
        val fromXdg =
            Autostart.fromEnvironment(mapOf("XDG_CONFIG_HOME" to "/tmp/xdg"), template = null)
        assertEquals(File("/tmp/xdg/autostart/com.klaver.notes.desktop"), fromXdg.file)
        // A relative XDG_CONFIG_HOME is ignored (XDG Base Directory)
        val relative = Autostart.fromEnvironment(mapOf("XDG_CONFIG_HOME" to "xdg"), template = "")
        assertEquals(
            File(System.getProperty("user.home"), ".config/autostart/com.klaver.notes.desktop"),
            relative.file,
        )
        assertFalse(relative.isAvailable)
    }
}
