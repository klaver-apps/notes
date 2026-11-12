package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A backup made by Notes Android restored by the Linux app, and the backup the Linux app makes of
 * it, which the tests of Android restore in their turn (Android → PC → Android):
 * - `android/src/test/resources/backup/android-backup.zip` is made by the test of Android
 *   `DesktopBackupCompatibilityTest` from its dataset (every kind of note);
 * - `desktop/src/test/resources/backup/desktop-backup.zip` is made here, from the first one.
 *
 * To make them again (both committed), see `DesktopBackupCompatibilityTest`.
 */
class AndroidBackupFixtureTest {
    private val dirs = BackupTestDirs()
    private val androidBackup = File("../android/src/test/resources/backup/android-backup.zip")
    private val desktopBackup = File("src/test/resources/backup/desktop-backup.zip")

    @After fun close() = dirs.close()

    private fun restored(zip: File, name: String = "pc"): NotesStorage =
        dirs.storage(name).also { dirs.archive(it).restore(zip) }

    private fun NotesStorage.byTitle(): Map<String, Note> =
        notesById().values.associateBy { it.title }

    @Test
    fun theBackupOfAndroidIsRestoredWhole() {
        val storage = dirs.storage("pc")
        val (result, appearance) = dirs.archive(storage).restore(androidBackup)
        assertEquals(NotesImportResult(inserted = 13, duplicates = 0, corrupted = 0), result)
        assertNotNull(appearance)
        val notes = storage.byTitle()

        val formatted = notes.getValue("Mise en forme")
        assertEquals("#FAAFA9", formatted.color)
        assertTrue(formatted.pinned)
        assertEquals(listOf("Travail", "Maison/Jardin"), formatted.labels)
        assertEquals(
            listOf("Gras", "italique", "chasse fixe", "barré", "un lien"),
            formatted.spans.map { formatted.body.substring(it.start, it.end) },
        )
        assertEquals("https://example.org/a?b=c", formatted.spans.last().linkData)
        assertTrue(formatted.spans[0].bold && formatted.spans[1].italic)
        assertTrue(formatted.spans[2].monospace && formatted.spans[3].strikethrough)

        // The list in the order of the list, wherever Android keeps its checked tasks
        val list = notes.getValue("Liste à sous-tâches")
        assertEquals(NoteType.LIST, list.type)
        assertEquals(
            listOf("Fruits", "Pommes", "Poires", "Lait", "Pain"),
            list.items.map { it.body },
        )
        assertEquals(listOf(false, true, true, false, false), list.items.map { it.isChild })
        assertEquals(listOf(false, false, true, true, false), list.items.map { it.checked })
        assertTrue(list.items[0].collapsed)
        assertNotNull(list.items[3].checkedTimestamp)

        assertEquals(NoteFolder.ARCHIVED, notes.getValue("Archivée").folder)
        assertEquals(NoteFolder.DELETED, notes.getValue("À la corbeille").folder)
        // The hidden notes are restored, and stay hidden
        assertTrue(notes.getValue("Masquée").hidden)
        assertTrue(notes.getValue("Masquée et archivée").hidden)
        assertEquals(2, notes.values.count { it.hidden })

        val attached = notes.getValue("Pièces jointes")
        assertEquals(
            listOf("Plage (été).png", "photo.jpg"),
            attached.images.map { it.originalName },
        )
        assertEquals("Facture n°12.pdf", attached.files.single().originalName)
        assertEquals(12_345L, attached.audios.single().duration)
        // The files keep their names (the same on every device) and their content
        assertEquals("0a0a0a0a-1111-4111-8111-000000000002.jpg", attached.images[1].localName)
        assertEquals(
            70_000,
            storage.attachments.readBytes(AttachmentKind.IMAGE, attached.images[1].localName).size,
        )
        assertEquals(
            9_000,
            storage.attachments.readBytes(AttachmentKind.AUDIO, attached.audios[0].name).size,
        )

        val reminders = notes.getValue("Rappels").reminders
        assertEquals(3, reminders.size)
        assertEquals(RepetitionUnit.WEEKS, reminders[1].repetition?.unit)
        assertEquals(-1, reminders[2].repetition?.occurrence)
        assertEquals(6, reminders[2].repetition?.dayOfWeek)

        val unicode = notes.getValue("Écritures 日本語 العربية 😀")
        assertEquals(NoteViewMode.READ_ONLY, unicode.viewMode)
        assertTrue("👩‍👩‍👧‍👦" in unicode.body && "\\ et / et \"" in unicode.body)
        assertEquals(120_000, notes.getValue("Longue").body.length)
        assertEquals(NoteType.LIST, notes.getValue("Liste vide").type)

        // The link between two notes names its note by its identity on every device
        val target = storage.notesById().entries.single { it.value.title == "Mise en forme" }.key
        assertEquals(
            "note://$target/NOTE",
            notes.getValue("Lien vers une note").spans.single().linkData,
        )
        assertEquals(
            setOf("Travail", "Maison/Jardin", "Courses \"bio\"", "日本語", "À trier"),
            storage.database.readBlocking { labels() }.map { it.value }.toSet(),
        )
        // Nothing of the backup is left in clear
        assertEquals(emptyList<File>(), dirs.temp.directory.listFiles().orEmpty().toList())
    }

    @Test
    fun theBackupMadeFromItIsTheFileAndroidIsTestedWith() {
        val first = restored(androidBackup)
        if (System.getenv("NOTES_RECORD_FIXTURES") == "1") {
            desktopBackup.parentFile.mkdirs()
            dirs
                .archive(first, appearance = """{"themeMode":0,"accentChoice":0}""")
                .export(desktopBackup)
        }
        val second = restored(desktopBackup, "pc2")
        assertEquals(first.notesById(), second.notesById())
        assertEquals(first.fileContents(), second.fileContents())
        assertEquals(13, second.notesById().size)
        assertFalse(dirs.archive(second).isEncrypted(desktopBackup))
    }

    @Test
    fun restoredAgainOnTheSameComputerItAddsNothing() {
        val storage = restored(androidBackup)
        val before = storage.notesById()
        val (result, _) = dirs.archive(storage).restore(androidBackup)
        assertEquals(NotesImportResult(inserted = 0, duplicates = 13, corrupted = 0), result)
        assertEquals(before, storage.notesById())
    }
}
