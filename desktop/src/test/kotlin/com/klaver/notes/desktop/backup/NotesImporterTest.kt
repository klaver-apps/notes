package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The imports from other apps, on the files the tests of Notes Android import
 * (`android/src/test/resources/imports`): the same exports give the same notes.
 */
class NotesImporterTest {
    private val dirs = BackupTestDirs()
    private val storage: NotesStorage = dirs.storage("pc")
    private val importer = NotesImporter(storage, dirs.temp) { NOW }
    private val fixtures = File("../android/src/test/resources/imports")

    @After fun close() = dirs.close()

    private fun notes(): Map<String, Note> = storage.notesById().values.associateBy { it.title }

    private fun contentOf(kind: AttachmentKind, name: String) =
        storage.attachments.readBytes(kind, name)

    @Test
    fun googleKeep() {
        val takeout = File(fixtures, "google_keep/Takeout.zip")
        val result = importer.import(ImportSource.GOOGLE_KEEP, listOf(takeout))
        assertEquals(NotesImportResult(inserted = 8, duplicates = 0, corrupted = 0), result)
        val notes = notes()
        assertEquals(
            setOf(
                "Archived",
                "Audio",
                "Deleted",
                "File",
                "Image",
                "Normal Note",
                "Pinned List",
                "Text formatting",
            ),
            notes.keys,
        )
        assertEquals(NoteFolder.ARCHIVED, notes.getValue("Archived").folder)
        assertEquals(NoteFolder.DELETED, notes.getValue("Deleted").folder)
        val normal = notes.getValue("Normal Note")
        assertEquals("This is some note, nothing special", normal.body)
        assertEquals(1_500L, normal.timestamp)
        assertEquals(1_501L, normal.modifiedTimestamp)
        val list = notes.getValue("Pinned List")
        assertTrue(list.pinned)
        assertEquals(NoteType.LIST, list.type)
        assertTrue(list.items.isNotEmpty())
        // The image of the Takeout, kept encrypted under a new name, byte for byte
        val image = notes.getValue("Image").images.single()
        assertEquals("image.jpg", image.originalName)
        assertEquals("image/jpeg", image.mimeType)
        assertTrue(image.localName.endsWith(".jpg") && image.localName != "image.jpg")
        assertEquals(99_579, contentOf(AttachmentKind.IMAGE, image.localName).size)
        val audio = notes.getValue("Audio").audios.single()
        assertEquals(7_174, contentOf(AttachmentKind.AUDIO, audio.name).size)
        // Formatting read from the HTML of Keep (bold, italic, a link…)
        val formatted = notes.getValue("Text formatting")
        assertTrue(formatted.spans.any { it.bold })
        assertTrue(formatted.spans.any { it.italic })
        assertTrue(formatted.spans.all { it.end <= formatted.body.length })
        // The labels of the notes are labels of the app
        val labels = storage.database.readBlocking { labels() }.map { it.value }.toSet()
        assertEquals(notes.values.flatMap { it.labels }.toSet(), labels)
        assertTrue(labels.isNotEmpty())
    }

    @Test
    fun importedAgainItAddsNothingAndLeavesNoFile() {
        val takeout = File(fixtures, "google_keep/Takeout.zip")
        importer.import(ImportSource.GOOGLE_KEEP, listOf(takeout))
        val files = File(storage.dataDir, "attachments").walkTopDown().filter { it.isFile }.count()
        val again = importer.import(ImportSource.GOOGLE_KEEP, listOf(takeout))
        assertEquals(NotesImportResult(inserted = 0, duplicates = 8, corrupted = 0), again)
        assertEquals(8, storage.notesById().size)
        assertEquals(
            files,
            File(storage.dataDir, "attachments").walkTopDown().filter { it.isFile }.count(),
        )
        // Nothing of the export in clear on the way
        assertEquals(emptyList<File>(), dirs.temp.directory.listFiles().orEmpty().toList())
    }

    @Test
    fun googleKeepNoteAsAndroidReadsIt() {
        val json =
            """
            {
              "isTrashed": false,
              "isPinned": true,
              "title": "List Note",
              "listContent": [
                {"text": "Task1", "isChecked": false},
                {"text": "Task2", "isChecked": true},
              ],
              "labels": [{"name": "Label1"}],
              "attachments": [
                {"filePath": "a.png", "mimetype": "image/png"},
                {"filePath": "b.3gp", "mimetype": "audio/3gp"},
                {"filePath": "c.pdf", "mimetype": "application/pdf"},
              ],
            }
            """
                .trimIndent()
        val element =
            kotlinx.serialization.json
                .Json {
                    isLenient = true
                    allowTrailingComma = true
                }
                .parseToJsonElement(json) as kotlinx.serialization.json.JsonObject
        val note = importer.googleKeepNote(element, "Takeout/Keep")
        assertEquals(NoteType.LIST, note.type)
        assertTrue(note.pinned)
        assertEquals(listOf(NoteItem("Task1"), NoteItem("Task2", checked = true)), note.items)
        assertEquals(listOf("Label1"), note.labels)
        assertEquals("Takeout/Keep/a.png", note.images.single().localName)
        assertEquals("Takeout/Keep/b.3gp", note.audios.single().name)
        assertEquals("c.pdf", note.files.single().originalName)
        assertEquals(NOW, note.timestamp)
    }

    @Test
    fun evernote() {
        val enex = File(fixtures, "evernote/Notebook.enex")
        val result = importer.import(ImportSource.EVERNOTE, listOf(enex))
        assertEquals(6, result.inserted)
        val notes = notes()
        val list = notes.getValue("Pinned List")
        assertEquals(NoteType.LIST, list.type)
        assertTrue(list.items.map { it.body }.containsAll(listOf("Parent1", "Child1", "Parent4")))
        val formatted = notes.getValue("Text formatting")
        assertTrue(formatted.spans.any { it.bold })
        // Each resource of a note, decoded from the file, in the kind its type tells
        val audio = notes.getValue("Audio").audios.single()
        assertTrue(contentOf(AttachmentKind.AUDIO, audio.name).isNotEmpty())
        val withFile = notes.values.single { it.files.isNotEmpty() }
        assertEquals("document.doc", withFile.files.single().originalName)
        assertEquals("application/msword", withFile.files.single().mimeType)
        val withImage = notes.values.single { it.images.isNotEmpty() }
        assertEquals("image/jpeg", withImage.images.single().mimeType)
        assertTrue(notes.values.any { it.labels == listOf("Label 1", "Label 2") })
        assertTrue(notes.values.all { it.timestamp in 1_600_000_000_000..NOW })

        val notEnex = File(dirs.out, "notes.txt").apply { writeText("<en-export/>") }
        assertThrows(InvalidImportException::class.java) {
            importer.import(ImportSource.EVERNOTE, listOf(notEnex))
        }
        val notExport = File(dirs.out, "other.enex").apply { writeText("<html><note/></html>") }
        assertThrows(InvalidImportException::class.java) {
            importer.import(ImportSource.EVERNOTE, listOf(notExport))
        }
    }

    @Test
    fun quillpad() {
        val backup = File(fixtures, "quillpad/quillpad_backup.zip")
        val result = importer.import(ImportSource.QUILLPAD, listOf(backup))
        assertTrue(result.inserted > 0)
        val notes = notes()
        val list = notes.getValue("Pinned List")
        assertTrue(list.pinned)
        assertEquals(
            listOf("Parent1", "Parent2", "Parent3", "Parent4"),
            list.items.map { it.body },
        )
        val reminder = notes.getValue("Reminder")
        assertEquals("This has a reminder", reminder.body)
        assertEquals(1, reminder.reminders.size)
        assertTrue("Tag1" in reminder.labels && reminder.labels.size == 2)
        assertEquals(NoteFolder.ARCHIVED, notes.getValue("Archive").folder)
        assertEquals(NoteFolder.DELETED, notes.getValue("Deleted").folder)
        // Seconds in the backup, milliseconds in a note
        assertEquals(1_775_997_909_000, list.timestamp)
        // The media of this backup are not under the names its notes give (the ZIP of the tests
        // of Android was edited by hand): an attachment without its file is left out of its note,
        // as on Android, and no file is kept for nothing
        assertEquals(0, notes.values.sumOf { it.attachmentNames().size })
        assertEquals(
            0,
            File(storage.dataDir, "attachments").walkTopDown().count { it.isFile },
        )

        assertThrows(InvalidImportException::class.java) {
            importer.import(
                ImportSource.QUILLPAD,
                listOf(File(fixtures, "google_keep/Takeout.zip")),
            )
        }
        assertThrows(InvalidImportException::class.java) {
            importer.import(ImportSource.QUILLPAD, listOf(File(fixtures, "evernote/Notebook.enex")))
        }
    }

    @Test
    fun textAndMarkdownFiles() {
        val folder = File(dirs.out, "texts").apply { mkdirs() }
        File(folder, "Courses.txt").writeText("[ ] Pain\n[✓] Lait\n    [ ] Demi-écrémé\n")
        File(folder, "Liste markdown.md").writeText("# Titre\n- [x] Fait\n- [ ] À faire\n* Puce\n")
        File(folder, "Texte.txt").writeText("-5 °C ce matin\nrien d'une liste")
        File(folder, "sous").mkdirs()
        File(folder, "sous/Mise en forme.md")
            .writeText("Du **gras** et un [lien](https://example.org).")
        File(folder, "image.png").writeBytes(byteArrayOf(1, 2, 3))
        val result = importer.import(ImportSource.PLAIN_TEXT, listOf(folder))
        assertEquals(4, result.inserted)
        val notes = notes()
        assertEquals(
            listOf(
                NoteItem("Pain"),
                NoteItem("Lait", checked = true),
                NoteItem("Demi-écrémé", isChild = true),
            ),
            notes.getValue("Courses").items,
        )
        assertEquals(
            listOf(NoteItem("Fait", checked = true), NoteItem("À faire"), NoteItem("Puce")),
            notes.getValue("Liste markdown").items,
        )
        assertEquals(NoteType.NOTE, notes.getValue("Texte").type)
        assertEquals("-5 °C ce matin\nrien d'une liste", notes.getValue("Texte").body)
        val formatted = notes.getValue("Mise en forme")
        assertEquals("Du gras et un lien.", formatted.body)
        assertEquals(
            listOf(
                NoteSpan(3, 7, bold = true),
                NoteSpan(14, 18, link = true, linkData = "https://example.org"),
            ),
            formatted.spans,
        )
    }

    /** A note exported to JSON by one of the apps comes back the same, but its dates and files. */
    @Test
    fun jsonFilesExportedByNotes() {
        val source = dirs.storage("source")
        com.klaver.notes.desktop.data.SampleData.fill(source)
        val folder = File(dirs.out, "json").apply { mkdirs() }
        val exported = source.notesById().values.filter { it.title.isNotBlank() }
        NoteExport.exportToFolder(exported, ExportFormat.JSON, folder, "Note")
        File(folder, "pas du json.json").writeText("{ not json")
        val result = importer.import(ImportSource.JSON, listOf(folder))
        assertEquals(exported.size, result.inserted)
        assertEquals(1, result.corrupted)
        val imported = notes()
        for (note in exported) {
            val back =
                imported.getValue(
                    NoteExport.fileName(note, ExportFormat.JSON, "Note").removeSuffix(".json")
                )
            if (note.type == NoteType.DOCUMENT) {
                // A document comes back as a note holding its text (05: `importedFromJson`), never
                // as a document without its pages
                assertEquals(NoteType.NOTE, back.type)
                assertTrue(back.pages.isEmpty())
                assertTrue(back.body.startsWith(note.body))
                continue
            }
            // The folder is not in the JSON of Android; the files don't come with a JSON file
            assertEquals(
                note.copy(
                    title = back.title,
                    folder = NoteFolder.NOTES,
                    images = emptyList(),
                    files = emptyList(),
                    audios = emptyList(),
                ),
                back,
            )
            assertTrue(back.attachmentNames().isEmpty())
        }
        assertEquals(5, imported.values.count { it.hidden })
    }

    @Test
    fun anOldXmlBackupOfNotally() {
        val xml =
            """
            <?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
            <exported-notes>
              <notes>
                <note><color>CORAL</color><date-created>1600000000000</date-created><pinned>true</pinned>
                  <title>Note XML</title><body>Un texte &amp; plus</body>
                  <span start="0" end="2" bold="true" /><label>Perso</label></note>
                <list><date-created>1600000000001</date-created><pinned>false</pinned><title>Liste XML</title>
                  <item><text>Un</text><checked>true</checked></item>
                  <item><text>Deux</text><checked>false</checked><isChild>true</isChild></item></list>
              </notes>
              <deleted-notes><note><date-created>5</date-created><title>Supprimée</title><body></body></note></deleted-notes>
              <archived-notes><note><date-created>6</date-created><title>Archivée</title><body>x</body></note></archived-notes>
              <label>Perso</label><label>Vide</label>
            </exported-notes>
            """
                .trimIndent()
        val file = File(dirs.out, "Notally Backup.xml").apply { writeText(xml) }
        assertEquals(BackupKind.XML, BackupKind.of(file))
        val result = importer.importXmlBackup(file)
        assertEquals(4, result.inserted)
        val notes = notes()
        val note = notes.getValue("Note XML")
        assertEquals("Un texte & plus", note.body)
        assertEquals("#FAAFA9", note.color)
        assertTrue(note.pinned && note.spans.single().bold)
        assertEquals(listOf("Perso"), note.labels)
        assertEquals(1_600_000_000_000, note.modifiedTimestamp)
        assertEquals(
            listOf(NoteItem("Un", checked = true), NoteItem("Deux", isChild = true)),
            notes.getValue("Liste XML").items,
        )
        assertEquals(NoteFolder.DELETED, notes.getValue("Supprimée").folder)
        assertEquals(NoteFolder.ARCHIVED, notes.getValue("Archivée").folder)
        assertEquals(
            setOf("Perso", "Vide"),
            storage.database.readBlocking { labels() }.map { it.value }.toSet(),
        )
        val other = File(dirs.out, "other.xml").apply { writeText("<html><body/></html>") }
        assertThrows(InvalidBackupException::class.java) { importer.importXmlBackup(other) }
        assertFalse(notes().containsKey("other"))
    }

    private companion object {
        const val NOW = 1_794_000_000_000L
    }
}
