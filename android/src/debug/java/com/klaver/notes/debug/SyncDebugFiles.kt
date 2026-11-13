package com.klaver.notes.debug

import java.io.File

/**
 * The files the debug receiver reads or writes for a script (pushed or pulled by adb): only plain
 * names of its own folder (`files/sync-debug/`). A name with a separator, `..`, an absolute path or
 * the name of the answer of the receiver is refused, so that a command never reads, writes or
 * deletes a file of the app elsewhere (its database, its attachments).
 */
object SyncDebugFiles {
    private val PLAIN_NAME = Regex("[A-Za-z0-9_][A-Za-z0-9._-]*")
    private val RESERVED = setOf("result.json", "result.tmp")

    /** The file [name] of [directory]; [IllegalArgumentException] for any other name. */
    fun resolve(directory: File, name: String): File {
        require(PLAIN_NAME.matches(name) && ".." !in name && name !in RESERVED) {
            "not a plain file name of the folder: \"$name\""
        }
        val file = File(directory, name)
        require(file.canonicalFile.parentFile == directory.canonicalFile) {
            "not a file of the folder: \"$name\""
        }
        return file
    }
}
