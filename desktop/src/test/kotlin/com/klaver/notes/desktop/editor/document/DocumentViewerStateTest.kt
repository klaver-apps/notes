package com.klaver.notes.desktop.editor.document

import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.editor.FakeFileOpener
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The viewer of a document without the interface (sous-étape 18 of `archive/document-scanning`), on
 * the sample documents: its pages (a PDF counts each of its pages), its mode, its zoom, and its
 * exports with the fakes of the file dialogs and of the default application: the PDF opened is a
 * file of the private folder only, "Export as PDF" asks the quality (or not), the PDF written holds
 * the pages and the text read, the JPEG of the pages, files missing said.
 */
class DocumentViewerStateTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private lateinit var temp: PrivateTemp
    private lateinit var exports: DocumentExports
    private lateinit var out: File
    private lateinit var defaultLocale: Locale
    private val messages = mutableListOf<Pair<FeedbackKind, String>>()

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        temp = PrivateTemp(File(data.storage.dataDir, "private-temp"))
        exports = DocumentExports(data.storage, temp)
        out = Files.createTempDirectory("notes-viewer-test").toFile()
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
        out.deleteRecursively()
        Locale.setDefault(defaultLocale)
    }

    private fun note(id: String): Note = runBlocking { data.database.note(id)!!.note }

    private fun viewer(
        note: Note,
        settings: SettingsStore = SettingsStore.inMemory(),
    ): DocumentViewerState =
        DocumentViewerState(
            { note },
            scope,
            exports,
            settings,
            message = { kind, text -> synchronized(messages) { messages += kind to text } },
        )

    private fun Job?.await() = runBlocking { withTimeout(TIMEOUT) { this@await?.join() } }

    private fun pdf(file: File): Pair<Int, String> =
        PDDocument.load(file).use { it.numberOfPages to PDFTextStripper().getText(it) }

    @Test
    fun thePagesAreThoseOfThePdfEachPageOfAnImportedPdfApart() {
        val pages = note(insurance).pages.viewerPages()
        assertEquals(listOf(1, 2, 3, 4), pages.map { it.number })
        assertEquals(
            listOf(NotePageKind.PDF, NotePageKind.PDF, NotePageKind.PDF, NotePageKind.IMAGE),
            pages.map { it.kind },
        )
        assertEquals(listOf(0, 1, 2, 0), pages.map { it.pdfIndex })
        assertEquals(4, pages.map { it.key }.toSet().size)
        // The strip: the PDF, then the page scanned after it
        assertEquals(
            listOf(NotePageKind.PDF to 3, NotePageKind.IMAGE to 1),
            pages.groups().map { it.kind to it.pages.size },
        )
        assertEquals(listOf(1, 2), note(lease).pages.viewerPages().map { it.number })
    }

    @Test
    fun aDocumentOpensToReadAndOneWithoutPagesHasNoEditionMode() {
        val viewer = viewer(note(lease))
        assertEquals(ViewerMode.READ, viewer.shownMode)
        assertTrue(viewer.canEdit)
        viewer.zoomIn(100)
        viewer.startEditing()
        assertEquals(ViewerMode.EDIT, viewer.shownMode)
        // The page fits the stage again
        assertNull(viewer.zoom)
        viewer.select(5)
        assertEquals(1, viewer.selected)
        viewer.selectNext(-3)
        assertEquals(0, viewer.selected)
        viewer.finishEditing()
        assertEquals(ViewerMode.READ, viewer.shownMode)

        val empty = viewer(Note(type = NoteType.DOCUMENT, title = "Vide"))
        assertFalse(empty.canEdit)
        empty.startEditing()
        assertEquals(ViewerMode.READ, empty.shownMode)
    }

    @Test
    fun theZoomGoesByStepsAndAClickOnItsValueFitsTheWidth() {
        val viewer = viewer(note(lease))
        assertNull(viewer.zoom)
        // From the fit (45 %), the next steps
        viewer.zoomIn(45)
        assertEquals(50, viewer.zoom)
        viewer.zoomOut(45)
        assertEquals(33, viewer.zoom)
        viewer.zoomIn(400)
        assertEquals(400, viewer.zoom)
        viewer.zoomOut(10)
        assertEquals(25, viewer.zoom)
        viewer.fitWidth()
        assertNull(viewer.zoom)
    }

    @Test
    fun openWithTheDefaultAppMakesThePdfInThePrivateFolderOnly() {
        val opener = FakeFileOpener()
        val viewer = viewer(note(lease))
        viewer.openWithDefaultApp(opener).await()
        val (name, bytes) = opener.opened.single()
        assertEquals("Bail de l'appartement.pdf", name)
        assertTrue(String(bytes, 0, 5) == "%PDF-")
        // The file given to the application lies in the private folder, nowhere else
        val made = temp.directory.walkTopDown().filter { it.isFile }.toList()
        assertEquals(listOf("Bail de l'appartement.pdf"), made.map { it.name })
        val (pages, text) = pdf(made.single())
        assertEquals(2, pages)
        // The text read by the phone is in the PDF (searchable)
        assertTrue(text, "garantie" in text)
        assertFalse(viewer.busy)
        assertTrue(messages.isEmpty())

        // No application for a PDF: said
        viewer.openWithDefaultApp(FakeFileOpener(opens = false)).await()
        assertEquals(FeedbackKind.NO_APP_FOUND, messages.single().first)
    }

    @Test
    fun exportAsPdfAsksTheQualityThenTheFile() {
        val picker = FakeFilePicker()
        val viewer = viewer(note(insurance))
        assertNull(viewer.requestExport(picker, "Exporter en PDF"))
        val request = viewer.exportRequest!!
        // The default quality first, then its size and the two others, measured meanwhile
        assertEquals(ScanQuality.BALANCED, request.quality)
        runBlocking {
            withTimeout(TIMEOUT) { while (request.sizes.size < 3) kotlinx.coroutines.delay(20) }
        }
        assertTrue(request.sizes.toString(), request.sizes.values.all { it > 0 })

        viewer.chooseQuality(ScanQuality.HIGH)
        val target = File(out, "contrat.pdf")
        picker.save += target
        viewer.confirmExport(picker, "Exporter en PDF").await()
        assertNull(viewer.exportRequest)
        assertEquals("Contrat d'assurance.pdf" to null, picker.asked.single())
        assertEquals(request.sizes.getValue(ScanQuality.HIGH), target.length())
        // The pages of the PDF imported, then the page scanned
        assertEquals(4, pdf(target).first)
        assertEquals(FeedbackKind.TEXT to "Exporté dans « contrat.pdf »", messages.single())
    }

    @Test
    fun withoutTheQuestionTheDefaultQualityIsUsedAtOnce() {
        val picker = FakeFilePicker()
        val settings =
            SettingsStore.inMemory(
                DocumentSettings.AskQuality to false,
                DocumentSettings.ExportQuality to ScanQuality.LOW,
            )
        val viewer = viewer(note(lease), settings)
        val low = File(out, "low.pdf")
        picker.save += low
        viewer.requestExport(picker, "Exporter en PDF").await()
        assertNull(viewer.exportRequest)
        assertTrue(low.isFile)
        settings.set(DocumentSettings.ExportQuality, ScanQuality.HIGH)
        val high = File(out, "high.pdf")
        picker.save += high
        viewer.requestExport(picker, "Exporter en PDF").await()
        assertTrue("${low.length()} < ${high.length()}", low.length() < high.length())

        // The file dialog cancelled: nothing
        viewer.requestExport(picker, "Exporter en PDF").await()
        assertEquals(2, messages.size)
    }

    @Test
    fun thePagesAsJpegOneFileAPageNeverOverAFileThere() {
        val picker = FakeFilePicker()
        val viewer = viewer(note(insurance))
        picker.folders += out
        viewer.exportJpegs(picker, "Enregistrer les pages en JPEG").await()
        val names = (1..4).map { "Contrat d'assurance - 0$it.jpg" }
        assertEquals(names, out.list()!!.sorted())
        names.forEach { assertNotNull(it, ImageIO.read(File(out, it))) }
        assertEquals("4 images enregistrées", messages.single().second)

        picker.folders += out
        viewer.exportJpegs(picker, "Enregistrer les pages en JPEG").await()
        assertTrue(File(out, "Contrat d'assurance (1) - 04.jpg").isFile)
        assertEquals(8, out.list()!!.size)
    }

    @Test
    fun pagesNotOnThisComputerYetAreSaidAndNothingIsLeft() {
        val waiting =
            Note(
                type = NoteType.DOCUMENT,
                title = "Reçu",
                pages =
                    listOf(
                        NotePage(
                            id = "a".repeat(32),
                            original = NoteFile("absent.jpg", "absent.jpg", "image/jpeg"),
                        )
                    ),
            )
        val picker = FakeFilePicker()
        val settings = SettingsStore.inMemory(DocumentSettings.AskQuality to false)
        val viewer = viewer(waiting, settings)
        val target = File(out, "recu.pdf")
        picker.save += target
        viewer.requestExport(picker, "Exporter en PDF").await()
        assertFalse(target.exists())
        assertEquals(
            "Des pages ne sont pas encore sur ce PC : elles arrivent avec la synchronisation.",
            messages.single().second,
        )
        val opener = FakeFileOpener()
        viewer.openWithDefaultApp(opener).await()
        assertTrue(opener.opened.isEmpty())
        assertTrue(temp.directory.walkTopDown().none { it.isFile })
    }

    @Test
    fun theDefaultQualityIsTheSettingOfAndroid() {
        // A file of settings exported by the phone (NotesPreferences.documentExportQuality)
        val settings = SettingsStore.inMemory()
        assertTrue(
            settings.import(
                """{"documentExportQuality": "high", "preferencesSchemaId": 4}""",
                DocumentSettings.exported,
            )
        )
        assertEquals(ScanQuality.HIGH, settings[DocumentSettings.ExportQuality])
        val viewer = viewer(note(lease), settings)
        viewer.openExportDialog()
        assertEquals(ScanQuality.HIGH, viewer.exportRequest!!.quality)
        viewer.dismissExport()
        // Written back as Android writes it
        settings.set(DocumentSettings.ExportQuality, ScanQuality.LOW)
        assertTrue(
            settings.export(DocumentSettings.exported),
            "\"documentExportQuality\": \"low\"" in settings.export(DocumentSettings.exported) ||
                "\"documentExportQuality\":\"low\"" in settings.export(DocumentSettings.exported),
        )
        // Balanced by default, as Android
        assertEquals(ScanQuality.BALANCED, SettingsStore.inMemory()[DocumentSettings.ExportQuality])
    }

    private companion object {
        const val TIMEOUT = 30_000L
    }
}
