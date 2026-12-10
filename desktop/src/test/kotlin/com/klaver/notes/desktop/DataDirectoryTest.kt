package com.klaver.notes.desktop

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataDirectoryTest {
    private val home = "/home/test"

    @Test
    fun optionWins() {
        val dir =
            resolveDataDirectory(
                File("/tmp/option"),
                mapOf(DATA_DIR_ENV to "/tmp/env", "XDG_DATA_HOME" to "/tmp/xdg"),
                home,
            )
        assertEquals(File("/tmp/option"), dir)
    }

    @Test
    fun environmentVariableBeforeXdg() {
        val dir =
            resolveDataDirectory(
                null,
                mapOf(DATA_DIR_ENV to "/tmp/env", "XDG_DATA_HOME" to "/tmp/xdg"),
                home,
            )
        assertEquals(File("/tmp/env"), dir)
    }

    @Test
    fun xdgDataHome() {
        val dir = resolveDataDirectory(null, mapOf("XDG_DATA_HOME" to "/tmp/xdg"), home)
        assertEquals(File("/tmp/xdg", DATA_DIR_NAME), dir)
    }

    @Test
    fun defaultUnderLocalShare() {
        assertEquals(
            File("/home/test/.local/share", DATA_DIR_NAME),
            resolveDataDirectory(null, emptyMap(), home),
        )
    }

    @Test
    fun blankAndRelativeValuesAreIgnored() {
        val dir =
            resolveDataDirectory(
                null,
                mapOf(DATA_DIR_ENV to " ", "XDG_DATA_HOME" to "relative/path"),
                home,
            )
        assertEquals(File("/home/test/.local/share", DATA_DIR_NAME), dir)
    }

    /**
     * A8 of the final review of `archive/document-scanning`: the cache of the app (the fonts of
     * PDFBox) is in the cache of the desktop for the data of the user, and in the data folder for
     * any other one (a trial leaves nothing out of its folder).
     */
    @Test
    fun theCacheOfTheUserIsUnderXdgCacheHomeAndTheOtherOnesInTheirDataFolder() {
        val user = File("/home/test/.local/share", DATA_DIR_NAME)
        assertEquals(
            File("/home/test/.cache", DATA_DIR_NAME),
            resolveCacheDirectory(user, emptyMap(), home),
        )
        assertEquals(
            File("/tmp/xdg-cache", DATA_DIR_NAME),
            resolveCacheDirectory(user, mapOf("XDG_CACHE_HOME" to "/tmp/xdg-cache"), home),
        )
        // A relative XDG_CACHE_HOME is ignored, as XDG_DATA_HOME
        assertEquals(
            File("/home/test/.cache", DATA_DIR_NAME),
            resolveCacheDirectory(user, mapOf("XDG_CACHE_HOME" to "relative"), home),
        )
        val trial = File("/tmp/notes-essai")
        assertEquals(File(trial, "cache"), resolveCacheDirectory(trial, emptyMap(), home))
    }

    @Test
    fun pdfBoxKeepsItsFontCacheInTheCacheOfTheApp() {
        val before = System.getProperty(PDFBOX_FONT_CACHE)
        val cache = Files.createTempDirectory("notes-cache").toFile()
        try {
            usePdfBoxFontCache(File(cache, "app"))
            assertEquals(File(cache, "app").absolutePath, System.getProperty(PDFBOX_FONT_CACHE))
            assertTrue(File(cache, "app").isDirectory)
        } finally {
            if (before == null) System.clearProperty(PDFBOX_FONT_CACHE)
            else System.setProperty(PDFBOX_FONT_CACHE, before)
            cache.deleteRecursively()
        }
    }
}
