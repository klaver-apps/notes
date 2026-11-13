package com.klaver.notes.desktop.data

import java.io.File
import java.nio.file.Files

/** A data folder of a test, with its key in a file; deleted by [delete]. */
internal class TestDataDir(prefix: String = "notes-data-test") {
    /** A folder of a trial: the commands of the trials are taken there (`--control`). */
    val dir: File =
        Files.createTempDirectory(prefix).toFile().also {
            check(NotesStorage.markTrialDirectory(it))
        }

    /** A clock that the test moves by hand. */
    var now = 1_000_000L

    fun open(): NotesStorage = NotesStorage.open(dir, KeyStorePreference.FILE, clock = { now })

    fun delete() = check(dir.deleteRecursively())
}

internal val TEST_KEY = ByteArray(MasterKey.SIZE) { (it * 7 + 1).toByte() }

/** Whether [text] is written as it is (UTF-8 or UTF-16) somewhere in the files under [root]. */
internal fun containsPlainText(root: File, text: String): Boolean {
    val needles =
        listOf(text.toByteArray(Charsets.UTF_8), text.toByteArray(Charsets.UTF_16LE)).map {
            String(it, Charsets.ISO_8859_1)
        }
    return root
        .walkTopDown()
        .filter { it.isFile }
        .any { file ->
            val content = String(file.readBytes(), Charsets.ISO_8859_1)
            needles.any { it in content }
        }
}
