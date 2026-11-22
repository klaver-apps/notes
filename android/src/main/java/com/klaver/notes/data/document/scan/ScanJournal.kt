package com.klaver.notes.data.document.scan

import java.io.File
import java.io.IOException

/**
 * The files the scan is writing among the attachments and that no page names yet (sous-étape 10): a
 * photo written before its page is added, a processed page written before it is set. Kept in a
 * small file of its own, so that what an interrupted scan left (the app stopped between the two) is
 * found again and deleted ([DocumentScanner.cleanUp]); only names, never a content.
 */
class ScanJournal(private val file: File) {

    @Synchronized fun add(name: String) = write(names() + name)

    @Synchronized fun remove(name: String) = write(names() - name)

    @Synchronized
    fun names(): Set<String> =
        try {
            if (file.isFile) file.readLines().filterTo(LinkedHashSet()) { it.isNotBlank() }
            else emptySet()
        } catch (_: IOException) {
            emptySet()
        }

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun write(names: Set<String>) {
        if (names.isEmpty()) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(names.joinToString("\n"))
        if (!temporary.renameTo(file)) {
            temporary.delete()
            throw IOException("Could not write $file")
        }
    }
}
