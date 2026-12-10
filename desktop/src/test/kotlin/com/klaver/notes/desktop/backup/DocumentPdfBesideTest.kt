package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The PDF of a document beside its export as a text on the computer (D29, sous-étape 18 of
 * `archive/document-scanning`, as Android since 15): `<name>.pdf` next to `<name>.md`, in the
 * default quality, its text the one read by the phone; a free name for both; a document whose pages
 * are not here has its text exported and no PDF, counted; a note has none.
 */
class DocumentPdfBesideTest {
    private val data = MainTestData()
    private val dirs = BackupTestDirs()
    private val settings = SettingsStore.inMemory()
    private val service =
        BackupService(
            data.storage,
            settings,
            dirs.temp,
            BackupPasswordStore.InMemory(),
            { data.now },
        )
    private val folder: File = Files.createTempDirectory("notes-export-beside").toFile()

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    @After
    fun tearDown() {
        service.close()
        dirs.close()
        data.close()
        folder.deleteRecursively()
    }

    private fun note(id: String): Note = runBlocking { data.database.note(id)!!.note }

    private fun pdf(file: File): Pair<Int, String> =
        PDDocument.load(file).use { it.numberOfPages to PDFTextStripper().getText(it) }

    @Test
    fun markdownOfSeveralNotesPutsThePdfOfEachDocumentBesideItsFile() {
        val notes = listOf(note(lease), note(insurance), Note(title = "Courses", body = "Pain"))
        val result = runBlocking { service.exportNotes(notes, ExportFormat.MD, folder, "Note") }
        assertEquals(NotesExportResult(3, pdfsMissing = 0), result)
        assertEquals(
            listOf(
                "Bail de l'appartement.md",
                "Bail de l'appartement.pdf",
                "Contrat d'assurance.md",
                "Contrat d'assurance.pdf",
                "Courses.md",
            ),
            folder.list()!!.sorted(),
        )
        val (pages, text) = pdf(File(folder, "Bail de l'appartement.pdf"))
        assertEquals(2, pages)
        assertTrue(text, "garantie" in text)
        // The Markdown holds the text of the pages as before (05)
        assertTrue(File(folder, "Bail de l'appartement.md").readText().contains("## Page 2"))
        assertEquals(4, pdf(File(folder, "Contrat d'assurance.pdf")).first)

        // Again in the same folder: free names for both files
        runBlocking { service.exportNotes(listOf(note(lease)), ExportFormat.MD, folder, "Note") }
        assertTrue(File(folder, "Bail de l'appartement (1).md").isFile)
        assertTrue(File(folder, "Bail de l'appartement (1).pdf").isFile)
    }

    @Test
    fun aDocumentAloneGetsItsPdfBesideTheFileChosenInTheDefaultQuality() {
        settings.set(DocumentSettings.ExportQuality, ScanQuality.LOW)
        val low = File(folder, "bail.txt")
        assertEquals(
            NotesExportResult(1),
            runBlocking { service.exportNote(note(lease), ExportFormat.TXT, low) },
        )
        settings.set(DocumentSettings.ExportQuality, ScanQuality.HIGH)
        val high = File(folder, "bail-haute.txt")
        runBlocking { service.exportNote(note(lease), ExportFormat.TXT, high) }
        val lowPdf = File(folder, "bail.pdf")
        val highPdf = File(folder, "bail-haute.pdf")
        assertTrue(lowPdf.isFile && highPdf.isFile)
        assertTrue("${lowPdf.length()} < ${highPdf.length()}", lowPdf.length() < highPdf.length())
    }

    @Test
    fun aDocumentWhosePagesAreNotHereHasItsTextAndNoPdf() {
        val waiting =
            Note(
                type = NoteType.DOCUMENT,
                title = "Reçu",
                body = "Payé",
                pages =
                    listOf(
                        NotePage(
                            id = "a".repeat(32),
                            original = NoteFile("absent.jpg", "absent.jpg", "image/jpeg"),
                        )
                    ),
            )
        val result = runBlocking {
            service.exportNotes(listOf(waiting), ExportFormat.MD, folder, "Note")
        }
        assertEquals(NotesExportResult(1, pdfsMissing = 1), result)
        assertEquals(listOf("Reçu.md"), folder.list()!!.toList())
        assertFalse(File(folder, "Reçu.pdf").exists())
    }
}
