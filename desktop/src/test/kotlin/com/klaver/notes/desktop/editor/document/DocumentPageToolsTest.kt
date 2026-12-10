package com.klaver.notes.desktop.editor.document

import androidx.compose.runtime.mutableStateOf
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.sync.AttachmentKind
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.apache.pdfbox.pdmodel.PDDocument
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tools of the pages of the tab of a document, without the interface (sous-étape 19 of
 * `archive/document-scanning`, design P2 É, P3 A): rotation, colour, "Rework the page" (cancelled,
 * applied), deletion asked first (an imported PDF whole), "Move to first", the drop of the strip,
 * Alt+arrows; the page chosen follows its page; nothing on a page of a PDF but its deletion,
 * nothing in the bin.
 */
class DocumentPageToolsTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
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
    }

    @After
    fun tearDown() {
        // Every coroutine of the test ended before the database closes
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        data.close()
        Locale.setDefault(defaultLocale)
    }

    private fun note(id: String): Note = runBlocking { data.database.note(id)!!.note }

    private fun pages(id: String): List<NotePage> = note(id).pages

    /**
     * A viewer that follows the note in the database, as the tab does through its editor (whose
     * note is a state of Compose, read again at each change of the database).
     */
    private fun viewer(id: String): DocumentViewerState {
        val current = mutableStateOf(note(id))
        scope.launch { data.database.changes.collect { current.value = note(id) } }
        return DocumentViewerState(
            { current.value },
            scope,
            settings = SettingsStore.inMemory(),
            message = { kind, text -> synchronized(messages) { messages += kind to text } },
            noteId = { id },
            reworks = DocumentReworks(data.storage),
        )
    }

    private fun Job?.await() = runBlocking { withTimeout(TIMEOUT) { this@await?.join() } }

    private fun await(what: String, condition: () -> Boolean) = runBlocking {
        withTimeout(TIMEOUT) { while (!condition()) delay(10) }
        assertTrue(what, condition())
    }

    @Test
    fun rotateAndColourMakeThePageAgainAndKeepItsText() {
        val viewer = viewer(lease)
        viewer.startEditing()
        val page = viewer.pages[0]
        val before = pages(lease)[0]
        assertTrue(viewer.canRework(page))

        viewer.rotate(page, clockwise = true).await()
        viewer.rotate(page, clockwise = true).await()
        assertEquals(180, pages(lease)[0].settings!!.rotation)
        viewer.setColorMode(page, PageColorMode.GRAYSCALE).await()
        val after = pages(lease)[0]
        assertEquals(PageColorMode.GRAYSCALE, after.settings!!.colorMode)
        assertEquals(PageColorMode.GRAYSCALE, viewer.colorModeOf(page))
        assertNotEquals(before.processed, after.processed)
        assertEquals(before.text, after.text)
        assertTrue(after.needsText)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun reworkCancelledChangesNothingAndAppliedWritesTheFrameTheTurnAndTheColour() {
        val viewer = viewer(lease)
        viewer.startEditing()
        val page = viewer.pages[1]
        viewer.select(1)
        val before = pages(lease)[1]

        viewer.startRework(page)
        assertNotNull(viewer.rework)
        val rework = viewer.rework!!
        await("photo") { rework.photo != null }
        rework.rotate(clockwise = false)
        viewer.cancelRework()
        assertNull(viewer.rework)
        assertEquals(before, pages(lease)[1])

        viewer.startRework(page)
        val again = viewer.rework!!
        await("photo") { again.photo != null }
        again.detect()
        await("detected") { !again.frame.detecting && again.frame.quad != WHOLE_IMAGE }
        val frame = again.settings.quad
        again.rotate(clockwise = false)
        again.chooseColor(PageColorMode.BLACK_AND_WHITE)
        viewer.applyRework().await()
        assertNull(viewer.rework)
        val after = pages(lease)[1]
        val corners = { quad: com.klaver.notes.shared.model.PageQuad? ->
            listOf(quad!!.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        }
        corners(frame).zip(corners(after.settings!!.quad)).forEach { (a, b) ->
            assertEquals(a.x, b.x, 1e-9)
            assertEquals(a.y, b.y, 1e-9)
        }
        assertEquals(270, after.settings!!.rotation)
        assertEquals(PageColorMode.BLACK_AND_WHITE, after.settings!!.colorMode)
        assertTrue(after.processed!!.endsWith(".png"))
        // Still the page chosen
        assertEquals(1, viewer.selected)
    }

    @Test
    fun applyWithoutAChangeWritesNothing() {
        val viewer = viewer(lease)
        viewer.startEditing()
        val before = pages(lease)
        viewer.startRework(viewer.pages[0])
        await("photo") { viewer.rework!!.photo != null }
        assertNull(viewer.applyRework())
        assertEquals(before, pages(lease))
    }

    @Test
    fun aPageIsDeletedOnlyOnceConfirmed() {
        val viewer = viewer(lease)
        viewer.startEditing()
        val page = viewer.pages[0]

        viewer.requestDelete(page)
        assertEquals(page, viewer.deleteRequest)
        viewer.dismissDelete()
        assertEquals(2, pages(lease).size)

        viewer.requestDelete(page)
        viewer.confirmDelete().await()
        assertNull(viewer.deleteRequest)
        assertEquals(listOf(viewer.pages.last().entryId), pages(lease).map { it.id })
    }

    /**
     * P9 of 21c (the user): "Delete" on a page of an imported PDF deleted the whole PDF, after
     * "Delete the PDF and its 3 pages?", and left a document without pages. That page only goes
     * now: the PDF is written again without it, its text loses the text of that page; the last page
     * of the PDF takes it with it, the pages scanned stay.
     */
    @Test
    fun aPageOfAPdfIsDeletedAloneAndItsLastPageTakesThePdf() {
        val viewer = viewer(insurance)
        viewer.startEditing()
        val pdf = pages(insurance)[0]
        assertEquals(3, pdf.pageCount)
        val texts = data.storage.pageTexts.read(pdf.text!!.file)!!.pages.map { it.text }
        assertEquals(listOf(pdf.id, pdf.id, pdf.id), viewer.pages.take(3).map { it.entryId })
        // A page of the PDF can't be turned, cropped nor coloured (D4), only deleted
        val second = viewer.pages[1]
        assertEquals(NotePageKind.PDF, second.kind)
        assertFalse(viewer.canRework(second))
        assertNull(viewer.rotate(second, clockwise = true))
        viewer.startRework(second)
        assertNull(viewer.rework)
        assertEquals(listOf("Contrat d'assurance"), found("exclusions"))

        viewer.select(1)
        viewer.requestDelete(second)
        viewer.confirmDelete().await()

        val entry = pages(insurance)[0]
        assertEquals("only its page 2 goes", pdf.id, entry.id)
        assertEquals(2, entry.pageCount)
        val file = entry.original!!
        assertNotEquals(pdf.original!!.localName, file.localName)
        assertEquals("contrat-assurance.pdf", file.originalName)
        PDDocument.load(data.storage.attachments.readBytes(AttachmentKind.FILE, file.localName))
            .use { assertEquals(2, it.numberOfPages) }
        // Its text: those of its pages 1 and 3, read from the new PDF; the page 3 has none yet
        val text = entry.text!!
        assertEquals(file.localName, text.source)
        assertTrue(text.partial)
        assertEquals(
            listOf(texts[0], texts[2]),
            data.storage.pageTexts.read(text.file)!!.pages.map { it.text },
        )
        assertEquals(emptyList<String>(), found("exclusions"))
        assertEquals(listOf("Contrat d'assurance"), found("conditions"))
        // The PDF and the text of before are gone
        assertFalse(data.storage.attachments.exists(AttachmentKind.FILE, pdf.original!!.localName))
        assertFalse(data.storage.attachments.exists(AttachmentKind.FILE, pdf.text!!.file))
        // The page scanned after it stays; the page chosen is the one now at its place
        assertEquals(listOf(NotePageKind.PDF, NotePageKind.IMAGE), pages(insurance).map { it.kind })
        await("pages followed") { viewer.pages.size == 3 }
        assertEquals(1, viewer.selected)
        assertTrue(messages.isEmpty())

        // Its page 3, without text: the text left is whole now
        viewer.requestDelete(viewer.pages[1])
        viewer.confirmDelete().await()
        assertEquals(1, pages(insurance)[0].pageCount)
        assertFalse(pages(insurance)[0].needsText)
        await("pages followed") { viewer.pages.size == 2 }
        // Its only page: the PDF goes, the page scanned stays
        viewer.requestDelete(viewer.pages[0])
        viewer.confirmDelete().await()
        assertEquals(listOf(NotePageKind.IMAGE), pages(insurance).map { it.kind })
        await("pages followed") { viewer.pages.size == 1 }
    }

    /**
     * P9 of 21c: a document whose only pages are those of a PDF is still a document when they are
     * all deleted: no pages, the state "No pages" of its tab (reading mode, "Import…").
     */
    @Test
    fun aDocumentLeftWithoutPagesIsADocumentWithoutPages() {
        val single =
            note(insurance).let { it.copy(pages = listOf(it.pages[0].copy(pageCount = 1))) }
        runBlocking { data.database.write { putNote(insurance, single) } }
        val viewer = viewer(insurance)
        viewer.startEditing()
        assertEquals(ViewerMode.EDIT, viewer.shownMode)

        viewer.requestDelete(viewer.pages[0])
        viewer.confirmDelete().await()

        val document = note(insurance)
        assertEquals(NoteType.DOCUMENT, document.type)
        assertEquals(emptyList<NotePage>(), document.pages)
        await("no pages") { viewer.pages.isEmpty() }
        assertFalse(viewer.canEdit)
        assertEquals(ViewerMode.READ, viewer.shownMode)
    }

    private fun found(word: String): List<String> =
        data.database.readBlocking { notes(NoteQuery(keyword = word)) }.map { it.note.title }

    @Test
    fun theOrderChangesAndThePageChosenFollowsItsPage() {
        val viewer = viewer(insurance)
        viewer.startEditing()
        val scanned = viewer.pages[3]
        val pdf = viewer.pages[0]
        viewer.select(3)

        viewer.moveToFirst(scanned).await()
        assertEquals(listOf(NotePageKind.IMAGE, NotePageKind.PDF), pages(insurance).map { it.kind })
        await("moved") { viewer.pages[0].entryId == scanned.entryId }
        assertEquals(0, viewer.selected)
        assertNull(viewer.moveToFirst(viewer.pages[0]))

        // Dropped before the second page of the PDF: after the PDF, which nothing goes into (Q5)
        viewer.drop(viewer.pages[0], before = viewer.pages[2]).await()
        assertEquals(listOf(NotePageKind.PDF, NotePageKind.IMAGE), pages(insurance).map { it.kind })
        await("moved") { viewer.pages[3].entryId == scanned.entryId }
        // Dropped before the first page of the PDF: before it
        viewer.drop(viewer.pages[3], before = viewer.pages[0]).await()
        assertEquals(scanned.entryId, pages(insurance)[0].id)
        // Alt+↓ on the page scanned: after the PDF again
        await("moved") { viewer.pages[0].entryId == scanned.entryId }
        viewer.moveBy(viewer.pages[0], 1).await()
        assertEquals(listOf(pdf.entryId, scanned.entryId), pages(insurance).map { it.id })
        // Dropped after the last one, where it is: nothing
        await("moved") { viewer.pages[3].entryId == scanned.entryId }
        assertNull(viewer.drop(viewer.pages[3], before = null))
    }

    @Test
    fun inTheBinThePagesAreLeftAsTheyAre() {
        val deleted = note(lease).copy(folder = NoteFolder.DELETED)
        runBlocking { data.database.write { putNote(lease, deleted) } }
        val viewer = viewer(lease)
        viewer.startEditing()
        val page = viewer.pages[0]
        assertFalse(viewer.canRework(page))
        assertFalse(viewer.canChangePages)
        viewer.requestDelete(page)
        assertNull(viewer.deleteRequest)
        assertNull(viewer.moveToFirst(viewer.pages[1]))
    }

    @Test
    fun aPagePhotoNotOnThisComputerIsSaid() {
        val page = pages(lease)[0]
        data.storage.documents.add(
            lease,
            listOf(
                page.copy(
                    id = "c".repeat(32),
                    original = page.original!!.copy(localName = "missing.jpg"),
                    text = null,
                )
            ),
        )
        val viewer = viewer(lease)
        viewer.startEditing()
        viewer.rotate(viewer.pages.last(), clockwise = true).await()
        assertEquals(FeedbackKind.TEXT, messages.single().first)
        assertTrue(messages.single().second, "pas encore sur ce PC" in messages.single().second)
    }
}
