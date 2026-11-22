package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteSpan
import java.io.File
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A backup of this computer, restored on this computer or on another one. */
class BackupArchiveTest {
    private val dirs = BackupTestDirs()

    @After fun close() = dirs.close()

    @Test
    fun aBackupRestoredOnAnotherComputerGivesTheSameNotes() {
        val source = dirs.storage("a")
        SampleData.fill(source)
        val zip = File(dirs.out, "backup.zip")
        val stats = dirs.archive(source).export(zip)
        assertEquals(23, stats.notes)
        assertEquals(19, stats.attachments)
        assertEquals(0, stats.missingAttachments)

        val target = dirs.storage("b")
        val (result, _) = dirs.archive(target).restore(zip)
        assertEquals(NotesImportResult(inserted = 23, duplicates = 0, corrupted = 0), result)
        // Same notes under the same identities (hidden ones included), same files, same labels
        assertEquals(source.notesById(), target.notesById())
        assertEquals(source.fileContents(), target.fileContents())
        assertEquals(
            source.database.readBlocking { labels() }.map { it.id to it.value },
            target.database.readBlocking { labels() }.map { it.id to it.value },
        )
    }

    @Test
    fun aBackupRestoredAgainAddsNothing() {
        val source = dirs.storage("a")
        SampleData.fill(source)
        val zip = File(dirs.out, "backup.zip")
        dirs.archive(source).export(zip)
        val before = source.notesById()
        val files = source.fileContents()
        val (result, _) = dirs.archive(source).restore(zip)
        assertEquals(NotesImportResult(inserted = 0, duplicates = 23, corrupted = 0), result)
        assertEquals(before, source.notesById())
        assertEquals(files, source.fileContents())
    }

    @Test
    fun aBackupWithAPasswordIsEncryptedAndAsksForIt() {
        val source = dirs.storage("a")
        SampleData.fill(source)
        val zip = File(dirs.out, "backup.zip")
        dirs.archive(source).export(zip, password = "s3cret")
        assertTrue(dirs.archive(source).isEncrypted(zip))
        // Nothing of the notes in clear in the file
        val bytes = String(zip.readBytes(), Charsets.ISO_8859_1)
        assertFalse("Réunion" in bytes)
        assertFalse("SQLite format" in bytes)

        val target = dirs.storage("b")
        assertThrows(WrongBackupPasswordException::class.java) {
            dirs.archive(target).restore(zip, password = "wrong")
        }
        assertThrows(WrongBackupPasswordException::class.java) { dirs.archive(target).restore(zip) }
        assertEquals(0, target.notesById().size)
        val (result, _) = dirs.archive(target).restore(zip, password = "s3cret")
        assertEquals(23, result.inserted)
        assertEquals(source.notesById(), target.notesById())
    }

    @Test
    fun theBackupHasTheNamesOfAndroid() {
        val source = dirs.storage("a")
        SampleData.fill(source)
        val zip = File(dirs.out, "backup.zip")
        dirs.archive(source, appearance = """{"themeMode":1,"accentChoice":2}""").export(zip)
        val names = ZipFile(zip).use { it.fileHeaders.map { header -> header.fileName } }
        assertTrue("NotallyDatabase" in names)
        assertTrue("appearance.json" in names)
        assertTrue("Images/${SampleData.IMAGE_BEACH}" in names)
        assertTrue("Files/${SampleData.FILE_PDF}" in names)
        assertTrue("Audios/${SampleData.AUDIO_MEMO}" in names)
        val (_, appearance) = dirs.archive(dirs.storage("b")).restore(zip)
        assertEquals("""{"themeMode":1,"accentChoice":2}""", appearance)
        // No clear copy left behind
        assertEquals(emptyList<File>(), dirs.temp.directory.listFiles().orEmpty().toList())
        assertEquals(listOf("backup.zip"), dirs.out.list().orEmpty().toList())
    }

    @Test
    fun whatIsNotABackupIsRefused() {
        val storage = dirs.storage("a")
        val text = File(dirs.out, "notes.zip").apply { writeText("not a zip") }
        assertThrows(InvalidBackupException::class.java) { dirs.archive(storage).restore(text) }
        val empty = File(dirs.out, "empty.zip")
        ZipFile(empty).use { it.addFile(text) }
        assertThrows(InvalidBackupException::class.java) { dirs.archive(storage).restore(empty) }
        assertEquals(0, storage.notesById().size)
    }
}

/** What a restore does to the identities, the files and the links of the notes. */
class NotesRestoreTest {
    private val dirs = BackupTestDirs()

    @After fun close() = dirs.close()

    private fun backupOf(storage: com.klaver.notes.desktop.data.NotesStorage): File =
        File(dirs.out, "backup-${dirs.out.list().orEmpty().size}.zip").also {
            dirs.archive(storage).export(it)
        }

    /**
     * Restored next to the notes it was made from, without the check for duplicates: every note is
     * added as another note, with its own files; no note is written over.
     */
    @Test
    fun aNoteThisComputerKnowsIsRestoredAsAnotherNote() {
        val storage = dirs.storage("a")
        SampleData.fill(storage)
        val zip = backupOf(storage)
        val before = storage.notesById()
        val files = storage.fileContents()
        val (result, _) = dirs.archive(storage).restore(zip, checkDuplicates = false)
        assertEquals(23, result.inserted)
        val after = storage.notesById()
        assertEquals(46, after.size)
        // The notes there were are untouched, under their identities
        assertEquals(before, after.filterKeys { it in before })
        // The copies have their own files, with the same content: no file is shared by two notes
        val names =
            storage.database.readBlocking { allNotes() }.flatMap { it.note.attachmentNames() }
        assertEquals(names.size, names.toSet().size)
        assertEquals(38, names.size)
        assertEquals(
            files.values.sortedBy { it.hashCode() },
            storage.fileContents().filterKeys { it !in files }.values.sortedBy { it.hashCode() },
        )
    }

    /** A note deleted for good, then restored, comes back as a new note: never its old identity. */
    @Test
    fun aNoteDeletedHereComesBackUnderANewIdentity() {
        val storage = dirs.storage("a")
        SampleData.fill(storage)
        val zip = backupOf(storage)
        val deleted = SampleData.noteId(1)
        val changed = SampleData.noteId(2)
        storage.database.writeBlocking {
            deleteNote(deleted)
            updateNote(changed) { it.copy(body = it.body + "\nchangée depuis la sauvegarde") }
        }
        val current = storage.notesById()
        val (result, _) = dirs.archive(storage).restore(zip)
        // The 21 notes unchanged are duplicates; the note deleted and the note changed are added
        assertEquals(NotesImportResult(inserted = 2, duplicates = 21, corrupted = 0), result)
        val after = storage.notesById()
        assertEquals(current, after.filterKeys { it in current })
        assertFalse(deleted in after)
        // The trace of the deletion stays: the other devices still delete the note they have
        assertTrue(storage.database.readBlocking { deletedNote(deleted) } != null)
        assertEquals(2, (after.keys - current.keys).size)
    }

    @Test
    fun theLinksBetweenNotesFollowTheNotesRestored() {
        val source = dirs.storage("a")
        val (target, linking) =
            source.database.writeBlocking {
                val target = createNote(Note(title = "Cible", body = "x")).id
                val body = "voir la cible"
                val linking =
                    createNote(
                        Note(
                            title = "Lien",
                            body = body,
                            spans =
                                listOf(
                                    NoteSpan(8, 13, link = true, linkData = "note://$target/NOTE"),
                                    NoteSpan(
                                        0,
                                        4,
                                        link = true,
                                        linkData = "note://${"f".repeat(32)}/LIST",
                                    ),
                                ),
                        )
                    )
                target to linking.id
            }
        val zip = backupOf(source)
        // On a computer made anew: same identities, same links
        val fresh = dirs.storage("b")
        dirs.archive(fresh).restore(zip)
        assertEquals(source.notesById(), fresh.notesById())
        // Next to the notes: the copy of the note links to the copy of its target
        dirs.archive(source).restore(zip, checkDuplicates = false)
        val copies = source.notesById().filterKeys { it != target && it != linking }
        val targetCopy = copies.entries.single { it.value.title == "Cible" }.key
        val spans = copies.values.single { it.title == "Lien" }.spans
        assertEquals("note://$targetCopy/NOTE", spans[0].linkData)
        // A link to a note that is not in the backup is kept as it is
        assertEquals("note://${"f".repeat(32)}/LIST", spans[1].linkData)
    }

    @Test
    fun anAttachmentWithoutItsFileOrWithANameThatIsNotOneIsLeftOut() {
        val source = dirs.storage("a")
        SampleData.fill(source)
        val zip = backupOf(source)
        // A backup someone took files out of, and whose database names a file outside of it
        val broken = File(dirs.out, "broken.zip")
        zip.copyTo(broken)
        ZipFile(broken).use { it.removeFile("Images/${SampleData.IMAGE_BEACH}") }
        val database = File(dirs.out, "NotallyDatabase")
        ZipFile(broken).use { it.extractFile("NotallyDatabase", dirs.out.path) }
        com.klaver.notes.desktop.data.Sql.openPlain(database).use { sql ->
            sql.execute(
                "UPDATE BaseNote SET files = ? WHERE files != '[]'",
                """[{"localName":"../../master.key","originalName":"clé","mimeType":"text/plain"}]""",
            )
        }
        ZipFile(broken).use {
            it.removeFile("NotallyDatabase")
            it.addFile(database)
        }
        database.delete()
        val target = dirs.storage("b")
        val (result, _) = dirs.archive(target).restore(broken)
        assertEquals(23, result.inserted)
        val names =
            target.notesById().values.flatMap { it.attachmentNames().map { name -> name.second } }
        assertFalse(SampleData.IMAGE_BEACH in names)
        assertTrue(names.none { "/" in it })
        assertTrue(SampleData.IMAGE_MAP in names)
        assertEquals(0, target.notesById().values.sumOf { it.files.size })
    }
}
