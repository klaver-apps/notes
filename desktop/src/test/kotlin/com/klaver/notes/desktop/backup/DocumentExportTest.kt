package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A document in the exports of the computer (D29: its text and the text read from its pages, as
 * Android writes them), its JSON imported back, and the check for duplicates of a restore.
 */
class DocumentExportTest {
    private val dirs = BackupTestDirs()
    private val storage: NotesStorage = dirs.storage("pc")
    private val store = storage.attachments
    private val service =
        BackupService(
            storage,
            SettingsStore.inMemory(),
            dirs.temp,
            BackupPasswordStore.InMemory(),
            { 1_790_000_000_000 },
        )

    @After
    fun close() {
        service.close()
        dirs.close()
    }

    private fun put(kind: AttachmentKind, name: String, content: String) =
        store.add(kind, name, content.byteInputStream())

    private fun page(number: Int, prefix: String = ""): NotePage {
        put(AttachmentKind.IMAGE, "${prefix}original$number.jpg", "photo $number")
        put(AttachmentKind.IMAGE, "${prefix}processed$number.jpg", "page $number")
        return NotePage(
            id = "${prefix}page$number".padEnd(32, '0'),
            original = NoteFile("${prefix}original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "${prefix}processed$number.jpg",
            settings = PageSettings(rotation = 90),
        )
    }

    private fun text(vararg pages: String) =
        PageTextFile(engine = "test", pages = pages.map { PageTextContent(text = it) })

    /** "Facture": a text, two pages and an imported PDF of two pages, all read but the page 2. */
    private fun invoice(prefix: String = ""): Note {
        put(AttachmentKind.FILE, "${prefix}contract.pdf", "%PDF contract")
        put(AttachmentKind.FILE, "${prefix}text1.json", text("EDF\nMars 2026").encode())
        put(AttachmentKind.FILE, "${prefix}contract.json", text("Article 1", "Article 2").encode())
        val first = page(1, prefix)
        val pdf =
            NotePage(
                id = "${prefix}pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("${prefix}contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 2,
                text = PageTextRef("${prefix}contract.json", "${prefix}contract.pdf"),
            )
        return Note(
            type = NoteType.DOCUMENT,
            title = "Facture",
            body = "À payer avant le 30",
            timestamp = 1_790_000_000_000,
            modifiedTimestamp = 1_790_000_000_000,
            pages =
                listOf(
                    first.copy(text = PageTextRef("${prefix}text1.json", first.fingerprint)),
                    page(2, prefix),
                    pdf,
                ),
        )
    }

    private val txt =
        "À payer avant le 30\n\n--- Page 1 ---\nEDF\nMars 2026\n\n" +
            "--- Page 3 ---\nArticle 1\n\n--- Page 4 ---\nArticle 2"

    private fun exported(note: Note, format: ExportFormat): String {
        val target = File(dirs.out, "one.${format.extension}")
        runBlocking { service.exportNote(note, format, target) }
        return target.readText()
    }

    @Test
    fun theExportsOfADocumentHoldItsTextAndTheTextOfItsPagesAsAndroid() {
        val document = invoice()
        assertEquals(txt, exported(document, ExportFormat.TXT))
        val markdown = exported(document, ExportFormat.MD)
        assertTrue(
            markdown,
            markdown.startsWith("À payer avant le 30\n\n## Page 1\n\nEDF\nMars 2026"),
        )
        assertTrue(markdown, "## Page 4\n\nArticle 2" in markdown)
        val html = exported(document, ExportFormat.HTML)
        assertTrue(html, "<h3>Page 1</h3><p>EDF<br>\nMars 2026</p>" in html)
        assertTrue(html, "<h3>Page 4</h3><p>Article 2</p>" in html)
        assertFalse(html, "Page 2" in html)

        val json = Json.parseToJsonElement(exported(document, ExportFormat.JSON)).jsonObject
        assertEquals(
            listOf("type", "color", "title", "pinned", "timestamp", "modifiedTimestamp", "labels") +
                listOf("body", "spans", "pageTexts", "reminders", "viewMode"),
            json.keys.toList(),
        )
        assertEquals("DOCUMENT", json["type"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("EDF\nMars 2026", "", "Article 1", "Article 2"),
            json["pageTexts"]!!.jsonArray.map { it.jsonPrimitive.content },
        )
        // A note is exported as before
        assertEquals("Pain", exported(Note(title = "Courses", body = "Pain"), ExportFormat.TXT))
    }

    @Test
    fun severalNotesToAFolderGiveEachDocumentItsPagesAndAPlaceForItsPdf() {
        val folder = File(dirs.out, "many").apply { mkdirs() }
        val beside = ArrayList<Pair<String, String>>()
        val written =
            NoteExport.exportToFolder(
                listOf(invoice(), Note(title = "Courses", body = "Pain")),
                ExportFormat.TXT,
                folder,
                "Sans titre",
                pageTexts = service::pageTexts,
                besideDocument = { note, file -> beside += note.title to file.name },
            )
        assertEquals(listOf("Facture.txt", "Courses.txt"), written.map { it.name })
        assertEquals(txt, written[0].readText())
        assertEquals("Pain", written[1].readText())
        // The PDF of the document goes there (sous-étape 18), for the document only
        assertEquals(listOf("Facture" to "Facture.txt"), beside)

        val count = runBlocking {
            service.exportNotes(listOf(invoice()), ExportFormat.TXT, folder, "Sans titre")
        }
        assertEquals(NotesExportResult(1, pdfsMissing = 1), count)
        assertEquals(txt, File(folder, "Facture (1).txt").readText())
    }

    @Test
    fun theJsonOfADocumentIsImportedBackAsANoteThatKeepsAllItsText() {
        val file =
            File(dirs.out, "Facture.json").apply {
                writeText(exported(invoice(), ExportFormat.JSON))
            }
        val result = runBlocking { service.import(ImportSource.JSON, listOf(file)) }
        assertEquals(1, result.inserted)
        val imported = storage.notesById().values.single()
        assertEquals(NoteType.NOTE, imported.type)
        assertEquals(txt, imported.body)
        assertTrue(imported.pages.isEmpty())
        // Imported again: the same note, a duplicate
        assertEquals(0, runBlocking { service.import(ImportSource.JSON, listOf(file)) }.inserted)
    }

    @Test
    fun aDocumentRestoredAgainIsADuplicateOneWithAnotherPageIsNot() {
        val original = runBlocking { storage.database.createNote(invoice()) }
        // The same contents under other names, as a restore puts them
        val restored = invoice(prefix = "r-")

        fun check() =
            NoteDuplicates(storage).apply { load(storage.database.readBlocking { allNotes() }) }

        val duplicates = check()
        assertEquals(original.id, duplicates.claim(restored))
        assertNull(duplicates.claim(restored))

        // Another processed page of the same size, another text, a page less
        put(AttachmentKind.IMAGE, "reworked.jpg", "page 9")
        put(AttachmentKind.FILE, "other.json", text("EDF\nAvril").encode())
        val pages = restored.pages
        assertNull(
            check()
                .claim(
                    restored.copy(
                        pages =
                            listOf(
                                pages[0].copy(
                                    processed = "reworked.jpg",
                                    text = pages[0].text!!.copy(source = "reworked.jpg"),
                                )
                            ) + pages.drop(1)
                    )
                )
        )
        assertNull(
            check()
                .claim(
                    restored.copy(
                        pages =
                            listOf(
                                pages[0].copy(text = pages[0].text!!.copy(file = "other.json"))
                            ) + pages.drop(1)
                    )
                )
        )
        assertNull(check().claim(restored.copy(pages = pages.drop(1))))
        assertEquals(original.id, check().claim(restored))
    }
}
