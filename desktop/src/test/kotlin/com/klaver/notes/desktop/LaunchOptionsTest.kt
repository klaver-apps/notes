package com.klaver.notes.desktop

import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.KeyStorePreference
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
                arrayOf("--headless", "--settings"),
                arrayOf("--theme", "sepia"),
                arrayOf("--headless", "--open-note", "5a3b1e00000000000000000000000001"),
                arrayOf("--open-note"),
                arrayOf("--sync-port", "70000"),
                arrayOf("--sync-port", "x"),
                arrayOf("--control"),
            )
            .forEach { args ->
                assertThrows(IllegalArgumentException::class.java) { LaunchOptions.parse(args) }
            }
    }

    @Test
    fun parsesTheOptionsOfTheData() {
        val defaults = LaunchOptions.parse(emptyArray(), environment = emptyMap())
        assertEquals(KeyStorePreference.AUTO, defaults.keyStore)
        assertTrue(!defaults.sampleData)

        assertTrue(!defaults.trial)

        val options =
            LaunchOptions.parse(arrayOf("--key-store", "file", "--sample-data", "--trial"))
        assertEquals(KeyStorePreference.FILE, options.keyStore)
        assertTrue(options.sampleData)
        assertTrue(options.trial)
        assertEquals(
            KeyStorePreference.WALLET,
            LaunchOptions.parse(arrayOf("--key-store=wallet")).keyStore,
        )
        // The environment gives the default, the option wins
        val environment = mapOf(KeyStorePreference.ENV to "file")
        assertEquals(
            KeyStorePreference.FILE,
            LaunchOptions.parse(emptyArray(), environment).keyStore,
        )
        assertEquals(
            KeyStorePreference.AUTO,
            LaunchOptions.parse(arrayOf("--key-store", "auto"), environment).keyStore,
        )
        assertThrows(IllegalArgumentException::class.java) {
            LaunchOptions.parse(arrayOf("--key-store", "keyring"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LaunchOptions.parse(emptyArray(), mapOf(KeyStorePreference.ENV to "nowhere"))
        }
    }

    @Test
    fun parsesTheNoteToOpen() {
        assertEquals(null, LaunchOptions.parse(emptyArray()).openNote)
        assertEquals(
            "5a3b1e00000000000000000000000001",
            LaunchOptions.parse(arrayOf("--open-note=5a3b1e00000000000000000000000001")).openNote,
        )
    }

    /** The theme of the settings, unless `--theme` forces one; the settings opened at start. */
    @Test
    fun parsesTheThemeAndTheSettingsScreen() {
        val defaults = LaunchOptions.parse(emptyArray())
        assertEquals(null, defaults.theme)
        assertTrue(!defaults.showSettings)
        val options = LaunchOptions.parse(arrayOf("--theme", "dark", "--settings"))
        assertEquals(ArdoiseThemeMode.Dark, options.theme)
        assertTrue(options.showSettings)
        assertEquals(ArdoiseThemeMode.System, LaunchOptions.parse(arrayOf("--theme=system")).theme)
    }

    /** Sous-étape 16: started in the system tray, or on a new note. */
    @Test
    fun parsesTheOptionsOfTheDesktop() {
        val defaults = LaunchOptions.parse(emptyArray())
        assertTrue(!defaults.background && !defaults.newNote)
        assertTrue(LaunchOptions.parse(arrayOf("--background")).background)
        assertTrue(LaunchOptions.parse(arrayOf("--new-note")).newNote)
        listOf(
                arrayOf("--headless", "--background"),
                arrayOf("--headless", "--new-note"),
                arrayOf("--background", "--capture", "/tmp/a.png"),
            )
            .forEach { args ->
                assertThrows(args.joinToString(" "), IllegalArgumentException::class.java) {
                    LaunchOptions.parse(args)
                }
            }
    }
}
