package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.shared.model.NoteType
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The documents in the main window, without the interface (sous-étape 17 of
 * `archive/document-scanning`), on the sample notes: the entry of the menu and its count, the list
 * of the documents, the search by the text of their pages, a hidden document listed only among the
 * hidden notes, "Import…" and Ctrl+N, the zones of a drag of files and what a drop does.
 */
class DocumentsModelTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private lateinit var lock: NotesLock
    private lateinit var model: MainModel
    private lateinit var files: File

    @Before
    fun setUp() {
        data = MainTestData()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        lock = NotesLock(FakeAuthenticator(), LockSettingsStore.inMemory())
        model =
            MainModel(
                data.database,
                scope,
                clock = { data.now },
                lock = lock,
                documentImporter = DocumentImporter(data.storage, clock = { data.now }),
                pageTextFiles = data.storage.pageTexts::read,
            )
        files = Files.createTempDirectory("notes-documents-test").toFile()
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
        files.deleteRecursively()
    }

    private fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking {
        withTimeout(TIMEOUT) { flow.first(predicate) }
    }

    private fun awaitTitles(expected: List<String>) {
        await(model.notes) { notes -> notes?.map { it.note.title } == expected }
    }

    private fun image(name: String): File {
        val image = BufferedImage(120, 170, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, 120, 170)
        graphics.dispose()
        return File(files, name).also { ImageIO.write(image, "png", it) }
    }

    private val lease = MainTestData.id("Bail de l'appartement")
    private val meeting = MainTestData.id("Réunion d'équipe")

    /** Waits until [condition] holds (state that no flow tells). */
    private fun poll(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + TIMEOUT
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "Condition still not satisfied" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun theMenuCountsTheDocumentsAndTheirScreenListsThemOnly() {
        val summary = await(model.overview) { it.counts.isNotEmpty() }
        // The hidden one is not counted
        assertEquals(2, summary.counts[NoteType.DOCUMENT])
        model.showType(NoteType.DOCUMENT)
        assertTrue(model.isDocumentsScreen())
        assertEquals(NoteType.DOCUMENT, model.fabType())
        awaitTitles(listOf("Contrat d'assurance", "Bail de l'appartement"))
        // Not among the notes
        model.showType(NoteType.NOTE)
        val notes = await(model.notes) { list -> list.orEmpty().any { it.id == meeting } }!!
        assertTrue(notes.none { it.note.type == NoteType.DOCUMENT })
        assertFalse(model.isDocumentsScreen())
    }

    @Test
    fun theSearchFindsADocumentByTheTextOfItsPagesAmongTheNotes() {
        model.showType(NoteType.NOTE)
        model.setKeyword("garantie")
        awaitTitles(listOf("Bail de l'appartement"))
        // The text of an imported PDF
        model.setKeyword("Exclusions")
        awaitTitles(listOf("Contrat d'assurance"))
        // The hidden document never, locked
        model.setKeyword("Moka")
        awaitTitles(emptyList())
    }

    @Test
    fun theCardOfADocumentShowsTheTextReadFromItsPages() = runBlocking {
        val note = data.database.note(lease)!!.note
        val text = model.documentTexts.of(note)
        assertEquals(SampleData.LEASE_TEXTS.joinToString("\n"), text.all)
        assertEquals(SampleData.LEASE_TEXTS.joinToString("\n"), text.readable)
        assertEquals(text, model.documentTexts.peek(note))
        // A hidden document is read each time, never kept
        val hidden = note.copy(hidden = true)
        assertEquals(text, model.documentTexts.of(hidden))
        assertNull(model.documentTexts.peek(hidden))
        // Without pages, nothing to read
        assertEquals(DocumentCardText.NONE, model.documentTexts.of(note.copy(pages = emptyList())))
    }

    /**
     * The card shows the readable lines of the text read from the pages, never the garbage the OCR
     * wrote for handwriting (told by the words Tesseract was sure of, in the files of the texts);
     * the search keeps the whole text.
     */
    @Test
    fun theCardOfADocumentShowsTheReadableLinesOfItsPagesOnly() = runBlocking {
        val ids = GarbageDocuments.fill(data.storage)
        val invoice = model.documentTexts.of(data.database.note(ids.invoice)!!.note)
        assertEquals(GarbageDocuments.INVOICE_READABLE, invoice.readable)
        assertEquals(GarbageDocuments.INVOICE, invoice.all)
        val titled = model.documentTexts.of(data.database.note(ids.titled)!!.note)
        assertEquals("", titled.readable)
        assertEquals(GarbageDocuments.HANDWRITING, titled.all)
        // Found by a word of a line of garbage
        model.showType(NoteType.NOTE)
        model.setKeyword("Lidox")
        await(model.notes) { notes -> notes?.map { it.id }?.contains(ids.titled) == true }
        Unit
    }

    @Test
    fun aHiddenDocumentIsListedOnlyInTheDocumentsOfTheHiddenNotes() {
        model.showType(NoteType.DOCUMENT)
        awaitTitles(listOf("Contrat d'assurance", "Bail de l'appartement"))
        runBlocking { lock.unlockHiddenNotes() }
        model.openHiddenNotes()
        await(model.screen) { it == Screen.HiddenNotes() }
        model.selectType(NoteType.DOCUMENT)
        assertTrue(model.isDocumentsScreen())
        awaitTitles(listOf("Carnet de santé de Moka"))
        val summary = await(model.hiddenSummary) { it.counts.isNotEmpty() }
        assertEquals(1, summary.counts[NoteType.DOCUMENT])
        // Their search finds it by its text
        model.setKeyword("vaccin")
        awaitTitles(listOf("Carnet de santé de Moka"))
    }

    @Test
    fun importMakesADocumentTitledAfterTheFirstFileAndOpensIt() {
        model.showType(NoteType.DOCUMENT)
        val job = model.importDocument(listOf(image("facture-eau.png"), image("verso.png")))
        runBlocking { job.join() }
        val tab = await(model.editors.active) { it?.noteId != null }!!
        assertEquals("facture-eau", tab.note.title)
        assertEquals(NoteType.DOCUMENT, tab.note.type)
        assertEquals(2, tab.note.pages.size)
        assertFalse(tab.note.hidden)
        assertEquals(0, model.importing.value)
        awaitTitles(listOf("facture-eau", "Contrat d'assurance", "Bail de l'appartement"))
    }

    @Test
    fun aDocumentImportedAmongTheHiddenNotesIsHidden() {
        runBlocking { lock.unlockHiddenNotes() }
        model.openHiddenNotes()
        await(model.screen) { it == Screen.HiddenNotes() }
        model.selectType(NoteType.DOCUMENT)
        runBlocking { model.importDocument(listOf(image("radio.png"))).join() }
        val tab = await(model.editors.active) { it?.noteId != null }!!
        assertTrue(tab.note.hidden)
        awaitTitles(listOf("radio", "Carnet de santé de Moka"))
    }

    @Test
    fun filesThatCantBeImportedAreSaid() {
        model.showType(NoteType.DOCUMENT)
        val text = File(files, "notes.txt").apply { writeText("texte") }
        val broken = File(files, "abime.pdf").apply { writeText("%PDF-1.4 abîmé") }
        val feedback = scope.async { model.feedback.first() }
        Thread.sleep(SHORT_WAIT)
        runBlocking { model.importDocument(listOf(text, broken)).join() }
        val said = runBlocking { withTimeout(TIMEOUT) { feedback.await() } }
        // 21c P2: both in one message
        assertEquals(FeedbackKind.FILES_NOT_IMPORTED to 1, said.kind to said.count)
        assertEquals(FeedbackKind.FILES_LEFT_OUT to 1, said.then?.kind to said.then?.count)
        // No document of files it can't take, no tab
        assertNull(model.editors.active.value)
    }

    @Test
    fun ctrlNOnTheDocumentsAsksForTheImportAndCtrlShiftNMakesANote() {
        model.showType(NoteType.DOCUMENT)
        val request = scope.async { model.importRequests.first() }
        Thread.sleep(SHORT_WAIT)
        model.newNoteFromShortcut(other = false)
        runBlocking { withTimeout(TIMEOUT) { request.await() } }
        assertNull(model.editors.active.value)
        model.newNoteFromShortcut(other = true)
        assertEquals(NoteType.NOTE, model.editors.active.value!!.note.type)
    }

    @Test
    fun theZonesOfADragFollowTheScreenAndTheTabShown() {
        model.showType(NoteType.LIST)
        assertEquals(emptySet<DropZone>(), model.dropZones())
        // Nothing offered: nothing shows
        model.startDrag(model.dropZones(), 2)
        assertNull(model.drag.value)
        // 17.1 of 21e: the column of the notes makes a new document too (the tab chosen before is
        // read back from the settings on another thread meanwhile)
        model.showType(NoteType.NOTE)
        poll { model.dropZones() == setOf(DropZone.NEW_DOCUMENT) }
        model.showType(NoteType.DOCUMENT)
        assertEquals(setOf(DropZone.NEW_DOCUMENT), model.dropZones())
        // In a narrow window where the editor is in front of the list, no column to drop on
        assertEquals(emptySet<DropZone>(), model.dropZones(listShown = false))
        // A document in the tab shown: its pages too
        model.openNote(runBlocking { data.database.note(lease)!! })
        await(model.editors.active) { it?.noteId == lease }
        assertEquals(setOf(DropZone.NEW_DOCUMENT, DropZone.OPEN_DOCUMENT), model.dropZones())
        // A note in the tab shown: not a zone of its own (the editor takes files as attachments)
        model.openNote(runBlocking { data.database.note(MainTestData.id("Réunion d'équipe"))!! })
        await(model.editors.active) { it?.noteId == MainTestData.id("Réunion d'équipe") }
        assertEquals(setOf(DropZone.NEW_DOCUMENT), model.dropZones())
    }

    @Test
    fun theDragShowsItsZonesTheOneUnderThePointerAndEndsWithTheDrop() {
        model.showType(NoteType.DOCUMENT)
        model.openNote(runBlocking { data.database.note(lease)!! })
        await(model.editors.active) { it?.noteId == lease }
        model.startDrag(model.dropZones(), 3)
        assertEquals(
            FileDrag(setOf(DropZone.NEW_DOCUMENT, DropZone.OPEN_DOCUMENT), count = 3),
            model.drag.value,
        )
        model.hoverDrop(DropZone.OPEN_DOCUMENT, true)
        assertEquals(DropZone.OPEN_DOCUMENT, model.drag.value!!.over)
        model.hoverDrop(DropZone.NEW_DOCUMENT, true)
        model.hoverDrop(DropZone.OPEN_DOCUMENT, false)
        // Leaving a zone the pointer is not over any more changes nothing
        assertEquals(DropZone.NEW_DOCUMENT, model.drag.value!!.over)
        model.hoverDrop(DropZone.NEW_DOCUMENT, false)
        assertNull(model.drag.value!!.over)
        model.endDrag()
        assertNull(model.drag.value)
    }

    @Test
    fun aDropOnTheOpenDocumentAddsItsPagesAtTheEnd() {
        model.showType(NoteType.DOCUMENT)
        model.openNote(runBlocking { data.database.note(lease)!! })
        await(model.editors.active) { it?.noteId == lease }
        val before = runBlocking { data.database.note(lease)!! }.note.pages
        model.startDrag(model.dropZones(), 1)
        val feedback = scope.async { model.feedback.first() }
        Thread.sleep(SHORT_WAIT)
        val job = model.drop(DropZone.OPEN_DOCUMENT, listOf(image("annexe.png")))!!
        runBlocking { job.join() }
        assertNull(model.drag.value)
        val after = runBlocking { data.database.note(lease)!! }.note.pages
        assertEquals(before, after.dropLast(1))
        assertEquals("annexe.png", after.last().original!!.originalName)
        val added = runBlocking { withTimeout(TIMEOUT) { feedback.await() } }
        assertEquals(FeedbackKind.PAGES_ADDED, added.kind)
        assertEquals(1, added.count)
        assertEquals("Bail de l'appartement", added.argument)
        // The tab follows its note: the page added is there
        val tab = model.editors.active.value!!
        poll { tab.note.pages.size == after.size }
    }

    /**
     * 21c P2: pages added with a file left out: one message says both (two messages, the last one
     * replacing the first at once, left only "1 page added").
     */
    @Test
    fun aDropWithAFileLeftOutSaysThePagesAddedAndTheFileLeftOutTogether() {
        model.showType(NoteType.DOCUMENT)
        model.openNote(runBlocking { data.database.note(lease)!! })
        await(model.editors.active) { it?.noteId == lease }
        model.startDrag(model.dropZones(), 2)
        val feedback = scope.async { model.feedback.first() }
        Thread.sleep(SHORT_WAIT)
        val text = File(files, "notes.txt").apply { writeText("texte") }
        runBlocking {
            model.drop(DropZone.OPEN_DOCUMENT, listOf(image("annexe.png"), text))!!.join()
        }
        val said = runBlocking { withTimeout(TIMEOUT) { feedback.await() } }
        assertEquals(FeedbackKind.PAGES_ADDED to 1, said.kind to said.count)
        assertEquals(FeedbackKind.FILES_LEFT_OUT to 1, said.then?.kind to said.then?.count)
        assertNull(said.then?.then)
    }

    @Test
    fun aDropOnTheColumnMakesANewDocumentAndAZoneNotOfferedDoesNothing() {
        model.showType(NoteType.LIST)
        model.startDrag(model.dropZones(), 1)
        assertNull(model.drop(DropZone.NEW_DOCUMENT, listOf(image("ici.png"))))
        model.showType(NoteType.DOCUMENT)
        awaitTitles(listOf("Contrat d'assurance", "Bail de l'appartement"))
        model.startDrag(model.dropZones(), 1)
        // No document tab: its zone is not offered
        assertNull(model.drop(DropZone.OPEN_DOCUMENT, listOf(image("la.png"))))
        val job = model.drop(DropZone.NEW_DOCUMENT, listOf(image("depose.png")))!!
        runBlocking { job.join() }
        awaitTitles(listOf("depose", "Contrat d'assurance", "Bail de l'appartement"))
    }

    /**
     * 17.1 of 21e: on the screen Notes, files dropped on the column make a new document, opened in
     * a tab; a note open beside it keeps its own drop (its attachments), not a zone of its pages.
     */
    @Test
    fun aDropOnTheColumnOfTheNotesMakesANewDocument() {
        model.showType(NoteType.NOTE)
        model.openNote(runBlocking { data.database.note(meeting)!! })
        await(model.editors.active) { it?.noteId == meeting }
        assertEquals(setOf(DropZone.NEW_DOCUMENT), model.dropZones())
        model.startDrag(model.dropZones(), 1)
        assertNull(model.drop(DropZone.OPEN_DOCUMENT, listOf(image("la.png"))))
        model.startDrag(model.dropZones(), 1)
        runBlocking { model.drop(DropZone.NEW_DOCUMENT, listOf(image("facture.png")))!!.join() }
        val tab = await(model.editors.active) { it?.note?.title == "facture" }!!
        assertEquals(NoteType.DOCUMENT, tab.note.type)
        assertEquals(1, tab.note.pages.size)
        assertFalse(tab.note.hidden)
        // The notes stay on screen: the document is listed among the documents
        model.showType(NoteType.DOCUMENT)
        awaitTitles(listOf("facture", "Contrat d'assurance", "Bail de l'appartement"))
    }

    /** 17.1 of 21e: the same on the tab Notes of the hidden notes: the document is hidden. */
    @Test
    fun aDropOnTheColumnOfTheHiddenNotesMakesAHiddenDocument() {
        runBlocking { lock.unlockHiddenNotes() }
        model.openHiddenNotes()
        await(model.screen) { it == Screen.HiddenNotes() }
        model.selectType(NoteType.NOTE)
        poll { model.dropZones() == setOf(DropZone.NEW_DOCUMENT) }
        model.selectType(NoteType.LIST)
        poll { model.dropZones().isEmpty() }
        model.selectType(NoteType.NOTE)
        poll { model.dropZones() == setOf(DropZone.NEW_DOCUMENT) }
        model.startDrag(model.dropZones(), 1)
        runBlocking { model.drop(DropZone.NEW_DOCUMENT, listOf(image("ordonnance.png")))!!.join() }
        val tab = await(model.editors.active) { it?.note?.title == "ordonnance" }!!
        assertTrue(tab.note.hidden)
    }

    private companion object {
        /** Long enough for a collection started on another thread to be listening. */
        const val SHORT_WAIT = 200L
        const val POLL_MILLIS = 20L
    }
}
