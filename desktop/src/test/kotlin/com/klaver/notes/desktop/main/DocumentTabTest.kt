package com.klaver.notes.desktop.main

import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.document.ViewerMode
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tab of a document in the main window, without the interface (sous-étape 18 of
 * `archive/document-scanning`): it opens to read with its viewer, keeps the rules of the editor (a
 * save merges with pages written meanwhile, a version received is shown at once, the tab of a
 * hidden document closes when the hidden notes lock again), and a note has no viewer.
 */
class DocumentTabTest {
    private companion object {
        const val WAIT_MILLIS = 30_000L
    }

    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private lateinit var lock: NotesLock
    private lateinit var model: MainModel

    private val lease = MainTestData.id("Bail de l'appartement")
    private val health = MainTestData.id("Carnet de santé de Moka")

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
                documentExports =
                    DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "t"))),
            )
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
    }

    /** Waits for [condition] (the tests of the whole module load the machine: a long wait). */
    private fun until(what: () -> String = { "" }, condition: () -> Boolean) {
        val done = runBlocking {
            withTimeoutOrNull(WAIT_MILLIS) {
                while (!condition()) delay(20)
                true
            }
        }
        assertTrue("Not reached: ${what()}", done == true)
    }

    private fun open(id: String) = runBlocking {
        assertTrue(model.openNote(id))
        model.editors.active.value!!
    }

    private fun stored(id: String) = runBlocking { data.database.note(id)!!.note }

    @Test
    fun aDocumentOpensToReadWithItsViewerANoteHasNone() {
        val tab = open(lease)
        val viewer = tab.viewer!!
        assertEquals(ViewerMode.READ, viewer.shownMode)
        assertEquals(2, viewer.pages.size)
        viewer.startEditing()
        model.editors.close(tab)
        // Opened again: to read
        assertEquals(ViewerMode.READ, open(lease).viewer!!.shownMode)

        val note = SampleData.notes().first { it.second.pages.isEmpty() && !it.second.hidden }.first
        assertNull(open(note).viewer)
    }

    @Test
    fun aSaveMergesWithThePagesWrittenMeanwhileAndTheTabShowsThem() {
        val tab = open(lease)
        val state = tab.state
        // Typed in the panel: the note is held until it is saved
        state.onTitleChange(TextFieldValue("Bail signé"))
        assertTrue(lease in data.database.editing)
        // Meanwhile, pages added (a drop on the tab, "Add pages…")
        val added =
            NotePage(
                id = "c".repeat(32),
                original = NoteFile(SampleData.PAGE_HEALTH_DONE, "scan.jpg", "image/jpeg"),
            )
        assertTrue(data.storage.documents.add(lease, listOf(added)))
        runBlocking { state.save() }
        val saved = stored(lease)
        assertEquals("Bail signé", saved.title)
        assertEquals(3, saved.pages.size)
        until { tab.viewer!!.pages.size == 3 }
        assertFalse(lease in data.database.editing)
    }

    @Test
    fun aVersionReceivedIsShownAtOnce() {
        val tab = open(lease)
        val pages = stored(lease).pages
        // The phone removed the first page and changed the text (a version received)
        runBlocking {
            data.database.write {
                updateNote(lease) { it.copy(body = "Reçu du téléphone", pages = pages.drop(1)) }
            }
        }
        until({
            "${tab.viewer!!.pages.size} pages, « ${tab.state.body.text} », ${stored(lease).body}"
        }) {
            tab.viewer!!.pages.size == 1 && tab.state.body.text == "Reçu du téléphone"
        }
        assertEquals(1, tab.viewer!!.pages.single().number)
    }

    @Test
    fun theTabOfAHiddenDocumentClosesWhenTheHiddenNotesLockAgain() {
        runBlocking { model.openHiddenNotes().join() }
        until { model.screen.value == Screen.HiddenNotes() }
        val tab = open(health)
        assertNotNull(tab.viewer)
        lock.lockHiddenNotes()
        until { model.editors.tabs.value.none { it.noteId == health } }
        assertNull(model.editors.active.value)
    }
}
