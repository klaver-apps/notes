package com.klaver.notes.desktop.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LOCK_SCREEN_TAG
import com.klaver.notes.desktop.lock.LockSettings
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.lock.UNLOCK_BUTTON_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.awaitNoCard
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tabs of the editor in the main window (nouveau design, sous-étape 03), rendered off screen on
 * the sample notes, in French, with the interface of before (one editor over the screen, the one of
 * the tab shown): the editor of a tab goes on while another is shown, the window closed saves every
 * tab, the locks close or keep the tabs.
 */
@OptIn(ExperimentalTestApi::class)
class EditorTabsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private val auth = FakeAuthenticator()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private val meeting = MainTestData.id("Réunion d'équipe")
    private val readings = MainTestData.id("Lectures")
    private val weekend = MainTestData.id("Week-end à la mer")
    private val codes = MainTestData.id("Codes de la maison")

    private fun note(id: String): StoredNote = runBlocking { data.database.note(id) }!!

    private fun lock(settings: LockSettings = LockSettings()) =
        NotesLock(auth, LockSettingsStore.inMemory(settings))

    @Test
    fun theEditorOfATabGoesOnWhileAnotherTabIsShown() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showEditorWindow(data) { it.openNote(note(meeting)) }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithContentDescription("Annuler (Ctrl+Z)").assertIsNotEnabled()
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("1. ")
            val first = model.editors.active.value!!
            // Another note opened: its tab is shown, the first one is saved as it is left
            runOnIdle { model.openNote(note(readings)) }
            awaitText("Lectures")
            waitUntil(timeoutMillis = TIMEOUT) { note(meeting).note.body.startsWith("1. Ordre") }
            assertEquals(listOf(meeting, readings), model.editors.tabs.value.map { it.noteId })
            // The note of the first tab changes meanwhile (the phone, the list)
            runBlocking { data.database.renameLabel("Travail", "Bureau") }
            // Its tab closed, the first one is back as it was left: same editor, what was typed,
            // its "Undo", and what its note received meanwhile
            onNodeWithContentDescription("Retour").performClick()
            awaitTag(EDITOR_LABEL_TAG + "Bureau")
            assertSame(first, model.editors.active.value)
            awaitText("1. Ordre du jour", substring = true)
            onNodeWithContentDescription("Annuler (Ctrl+Z)").assertIsEnabled()
            onNodeWithContentDescription("Retour").performClick()
            waitForIdle()
            assertTrue(model.writes.awaitAll(TIMEOUT))
            awaitCard(meeting)
            assertTrue(model.editors.tabs.value.isEmpty())
            assertTrue(note(meeting).note.body.startsWith("1. Ordre du jour"))
            assertEquals(listOf("Bureau"), note(meeting).note.labels)
        }

    @Test
    fun theWindowClosedSavesEveryTab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            var open by mutableStateOf(true)
            val writes = PendingWrites()
            lateinit var model: MainModel
            setContent {
                // As the app: the model and its scope live as long as the window
                if (open) {
                    val scope = rememberCoroutineScope()
                    val window = remember {
                        MainModel(data.database, scope, clock = { data.now }, writes = writes)
                            .also { model = it }
                    }
                    CompositionLocalProvider(
                        LocalClipboard provides FakeClipboard(),
                        LocalLinkOpener provides FakeLinkOpener(),
                    ) {
                        NotesWindow(darkTheme = false, window, thumbnails = null)
                    }
                }
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.notes.value != null }
            runOnIdle {
                model.openNote(note(meeting))
                model.openNote(note(readings))
            }
            awaitText("Lectures")
            // Typed in the tab shown, and in the other one just as it was left
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("Lu. ")
            runOnIdle {
                val hidden = model.editors.tabOf(meeting)!!.state
                hidden.onBodyChange(TextFieldValue("Vu. " + hidden.body.text, TextRange(4)))
            }
            // The window closed (or the app quit): nothing is on screen any more
            open = false
            waitForIdle()
            onAllNodesWithTag(EDITOR_BODY_TAG).assertCountEquals(0)
            assertTrue(model.editors.tabs.value.isEmpty())
            // What Main.kt waits for before it closes the data
            assertTrue(writes.awaitAll(TIMEOUT))
            assertTrue(note(readings).note.body.startsWith("Lu. 1. Un paragraphe"))
            assertTrue(note(meeting).note.body.startsWith("Vu. Ordre du jour"))
            assertFalse(meeting in data.database.editing)
            assertFalse(readings in data.database.editing)
        }

    @Test
    fun aNoteHiddenByThePhoneWhileOpenClosesItsTabAndItsImagesAreForgotten() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val thumbnails = data.thumbnails()
            val model = showMainWindow(data, lock = lock(), thumbnails = thumbnails)
            awaitCard(weekend)
            runOnIdle { model.openNote(note(weekend)) }
            awaitTag(EDITOR_TITLE_TAG)
            assertEquals(weekend, model.editors.activeNoteId.value)
            assertNotNull(thumbnails.peek(SampleData.IMAGE_BEACH))
            // As the synchronisation writes a note hidden on the phone
            data.database.writeBlocking(origin = "phone000000000000000000000000001") {
                updateNote(weekend) { it.copy(hidden = true) }
            }
            // Nothing of it stays shown while the hidden notes are locked, nor in memory
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.isEmpty() }
            awaitCard(meeting)
            awaitNoCard(weekend)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            waitUntil(timeoutMillis = TIMEOUT) { thumbnails.peek(SampleData.IMAGE_BEACH) == null }
            assertNull(thumbnails.peek(SampleData.IMAGE_MAP))
            assertNull(thumbnails.peek(SampleData.IMAGE_PHOTO))
        }

    @Test
    fun theTabsOfTheHiddenNotesCloseWhenTheyAreLockedAgain() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock()
            val thumbnails = data.thumbnails()
            val model = showMainWindow(data, lock = lock, thumbnails = thumbnails)
            awaitCard(meeting)
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Notes masquées").performClick()
            awaitCard(codes)
            onNodeWithTag(NOTE_CARD_TAG + codes).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("Changé. ")
            // Two minutes without use, the window minimised
            runOnIdle { lock.lockHiddenNotes() }
            awaitCard(meeting)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            assertTrue(model.editors.tabs.value.isEmpty())
            assertTrue(model.writes.awaitAll(TIMEOUT))
            assertTrue(note(codes).note.body.startsWith("Changé. Portail"))
            assertNull(thumbnails.peek(SampleData.IMAGE_HIDDEN))
        }

    @Test
    fun theLockedAppShowsNoTabThenGivesThemBackButThoseOfTheHiddenNotes() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock(LockSettings(appLock = true))
            val model = showMainWindow(data, lock = lock)
            onNodeWithTag(UNLOCK_BUTTON_TAG).performClick()
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("1. ")
            val tab = model.editors.active.value!!
            // A hidden note in another tab
            model.openHiddenNotes()
            waitUntil(timeoutMillis = TIMEOUT) { !lock.hiddenNotesLocked.value }
            runOnIdle { model.openNote(note(codes)) }
            awaitText("Codes de la maison")
            runOnIdle { lock.lockApp() }
            onNodeWithTag(LOCK_SCREEN_TAG).assertIsDisplayed()
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            waitUntil(timeoutMillis = TIMEOUT) { note(meeting).note.body.startsWith("1. Ordre") }
            // Unlocked (the app only): the tab of before, never the hidden note
            onNodeWithTag(UNLOCK_BUTTON_TAG).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitText("1. Ordre du jour", substring = true)
            assertSame(tab, model.editors.active.value)
            assertEquals(listOf(meeting), model.editors.tabs.value.map { it.noteId })
            assertTrue(lock.hiddenNotesLocked.value)
        }
}
