package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.KeyStorePreference
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.shared.model.Note
import java.io.File
import java.nio.file.Files

/**
 * The data folders of a test of the backups (several computers, each with its key in a file), a
 * folder for the backups written, and the temporary folder of the clear copies; all deleted by
 * [close].
 */
internal class BackupTestDirs : AutoCloseable {
    val root: File = Files.createTempDirectory("notes-backup-test").toFile()
    private val opened = ArrayList<NotesStorage>()

    /** Where the clear copies go (the app: memory of the session). */
    val temp = PrivateTemp(File(root, "tmp"))

    /** A folder to write backups to. */
    val out = File(root, "out").apply { mkdirs() }

    /** The data folder [name], opened (made empty the first time). */
    fun storage(name: String): NotesStorage {
        // A folder of a trial: the commands of the trials are taken there
        check(NotesStorage.markTrialDirectory(File(root, name)))
        return NotesStorage.open(File(root, name), KeyStorePreference.FILE).also { opened.add(it) }
    }

    fun archive(storage: NotesStorage, appearance: String? = null) =
        BackupArchive(storage, temp) { appearance }

    override fun close() {
        opened.forEach { it.close() }
        check(root.deleteRecursively())
    }
}

/** Every note of this computer by its identity, hidden ones included. */
internal fun NotesStorage.notesById(): Map<String, Note> =
    database.readBlocking { allNotes() }.associate { it.id to it.note }

/** The content of every file the notes name, by kind and name. */
internal fun NotesStorage.fileContents(): Map<String, List<Byte>> =
    database
        .readBlocking { allNotes() }
        .flatMap { it.note.attachmentNames() }
        .distinct()
        .associate { (kind, name) -> "$kind/$name" to attachments.readBytes(kind, name).toList() }
