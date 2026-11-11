package com.klaver.notes.desktop

import java.io.File
import org.junit.Assert.assertEquals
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
}
