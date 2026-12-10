package com.klaver.notes.desktop.main

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.lock.APP_LOCK_SWITCH_TAG
import com.klaver.notes.desktop.lock.AuthAvailability
import com.klaver.notes.desktop.lock.AuthPurpose
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LOCK_DELAY_OPTION_TAG
import com.klaver.notes.desktop.lock.LOCK_DELAY_TAG
import com.klaver.notes.desktop.lock.LOCK_PROBLEM_TAG
import com.klaver.notes.desktop.lock.LOCK_SCREEN_TAG
import com.klaver.notes.desktop.lock.LockDelay
import com.klaver.notes.desktop.lock.LockSettings
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.lock.UNLOCK_BUTTON_TAG
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The hidden notes and the lock of the app in the main window, with the mouse and the keyboard,
 * rendered off screen with a fake password of the session (sous-étape 13).
 */
@OptIn(ExperimentalTestApi::class)
class HiddenNotesScreenTest {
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
    private val codes = MainTestData.id("Codes de la maison")

    private fun lock(settings: LockSettings = LockSettings()) =
        NotesLock(auth, LockSettingsStore.inMemory(settings))

    @Test
    fun theMenuOpensThemWithThePasswordAndLeavingThemLocksThem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock()
            showMainWindow(data, lock = lock)
            awaitCard(meeting)
            onAllNodesWithTag(NOTE_CARD_TAG + codes).assertCountEquals(0)
            onNodeWithTag(NavigationTags.HIDDEN_NOTES).performClick()
            awaitCard(codes)
            onNodeWithTag(HIDDEN_NOTES_BAR_TAG).assertIsDisplayed()
            onNodeWithTag(NavigationTags.HIDDEN_NOTES).assertIsSelected()
            onAllNodesWithTag(NOTE_CARD_TAG + meeting).assertCountEquals(0)
            assertEquals(listOf(AuthPurpose.HIDDEN_NOTES), auth.asked)
            // Their archived notes and their bin, by their chips; touched again, their notes
            onNodeWithTag(HIDDEN_FOLDER_CHIP_TAG + "ARCHIVED").performClick()
            awaitCard(MainTestData.id("Journal de mai"))
            onNodeWithTag(HIDDEN_FOLDER_CHIP_TAG + "ARCHIVED").performClick()
            awaitCard(codes)
            // Another entry of the menu: locked again
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitCard(meeting)
            assertTrue(lock.hiddenNotesLocked.value)
            onAllNodesWithTag(NOTE_CARD_TAG + codes).assertCountEquals(0)
            // Opened again: the password again
            onNodeWithTag(NavigationTags.HIDDEN_NOTES).performClick()
            awaitCard(codes)
            assertEquals(listOf(AuthPurpose.HIDDEN_NOTES, AuthPurpose.HIDDEN_NOTES), auth.asked)
        }

    /**
     * The images of the hidden notes, decrypted for their cards, don't stay in memory once they are
     * locked again (review of the sous-étape 20, remark 9): the cache of the thumbnails never keeps
     * them, only their cards do while they are shown.
     */
    @Test
    fun theirImagesAreForgottenWhenTheyAreLockedAgain() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock()
            val thumbnails = data.thumbnails()
            showMainWindow(data, lock = lock, thumbnails = thumbnails)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.HIDDEN_NOTES).performClick()
            awaitCard(codes)
            // Shown on its card (the only image of their screen), not kept by the cache
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(CARD_IMAGE_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertNull(thumbnails.peek(SampleData.IMAGE_HIDDEN))
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitCard(meeting)
            assertTrue(lock.hiddenNotesLocked.value)
            assertNull(thumbnails.peek(SampleData.IMAGE_HIDDEN))
        }

    /**
     * Sous-étape 23 (revue 22, remarque 9): the thumbnail of a note read while it was shown among
     * the other notes stayed in the cache once the note was hidden, until other images pushed it
     * out. Hidden by anything (a screen, the editor, the synchronisation), its images are
     * forgotten.
     */
    @Test
    fun theImagesOfANoteHiddenAfterItWasShownAreForgotten() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val weekend = MainTestData.id("Week-end à la mer")
            val thumbnails = data.thumbnails()
            showMainWindow(data, lock = lock(), thumbnails = thumbnails)
            awaitCard(weekend)
            assertNotNull(thumbnails.peek(SampleData.IMAGE_BEACH))
            // As the synchronisation writes a note hidden on the phone
            data.database.writeBlocking(origin = "phone000000000000000000000000001") {
                updateNote(weekend) { it.copy(hidden = true) }
            }
            awaitNoCard(weekend)
            waitUntil(timeoutMillis = TIMEOUT) { thumbnails.peek(SampleData.IMAGE_BEACH) == null }
            assertNull(thumbnails.peek(SampleData.IMAGE_MAP))
            assertNull(thumbnails.peek(SampleData.IMAGE_PHOTO))
        }

    @Test
    fun hideFromTheSelectionWithUndo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data, lock = lock())
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performMouseInput { rightClick() }
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Masquer").performClick()
            awaitNoCard(meeting)
            awaitText("1 note masquée")
            assertTrue(runBlocking { data.database.note(meeting)!!.note.hidden })
            onNodeWithText("Annuler").performClick()
            awaitCard(meeting)
            assertFalse(runBlocking { data.database.note(meeting)!!.note.hidden })
        }

    @Test
    fun withoutTheActionOfNotesADialogSaysWhy() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            auth.availability = AuthAvailability.NOT_INSTALLED
            showMainWindow(data, lock = lock())
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performMouseInput { rightClick() }
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Masquer").performClick()
            awaitText("Mot de passe de session indisponible")
            onNodeWithTag(LOCK_PROBLEM_TAG).assertExists()
            onNodeWithText("L'action polkit de Notes n'est pas installée", substring = true)
                .assertIsDisplayed()
            onNodeWithText("OK").performClick()
            assertFalse(runBlocking { data.database.note(meeting)!!.note.hidden })
        }

    @Test
    fun hideFromTheEditor() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data, lock = lock())
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(EDITOR_TITLE_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Masquer").performClick()
            awaitCard(MainTestData.id("Lectures"))
            awaitText("1 note masquée")
            awaitNoCard(meeting)
            waitUntil(timeoutMillis = TIMEOUT) {
                runBlocking { data.database.note(meeting)!!.note.hidden }
            }
        }

    @Test
    fun theLockedAppShowsNothingOfTheNotesUntilUnlocked() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock(LockSettings(appLock = true))
            val model = showMainWindow(data, lock = lock)
            onNodeWithTag(LOCK_SCREEN_TAG).assertIsDisplayed()
            onNodeWithText("Notes est verrouillée").assertIsDisplayed()
            onAllNodesWithTag(NOTE_CARD_TAG + meeting).assertCountEquals(0)
            onAllNodesWithTag(NEW_NOTE_TAG).assertCountEquals(0)
            // Nothing of the app answers the keyboard
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.N) }
            }
            assertEquals(Screen.Overview, model.screen.value)
            assertNull(model.editors.active.value)
            onNodeWithTag(UNLOCK_BUTTON_TAG).performClick()
            awaitCard(meeting)
            assertEquals(listOf(AuthPurpose.APP), auth.asked)
            // Locked again: the hidden notes left with it
            model.openHiddenNotes()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value is Screen.HiddenNotes }
            runOnIdle { lock.lockApp() }
            onNodeWithTag(LOCK_SCREEN_TAG).assertIsDisplayed()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
        }

    @Test
    fun theSettingsTurnTheLockOnOnceThePasswordIsTyped() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val lock = lock()
            showMainWindow(data, lock = lock)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            onNodeWithText("Sécurité", ignoreCase = true).assertIsDisplayed()
            onNodeWithTag(APP_LOCK_SWITCH_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { lock.settings.value.appLock }
            onNodeWithTag(APP_LOCK_SWITCH_TAG).assertIsOn()
            assertEquals(listOf(AuthPurpose.APP), auth.asked)
            // Turned on while used: the app stays open
            assertFalse(lock.appLocked.value)
            onNodeWithTag(LOCK_DELAY_TAG).performClick()
            onNodeWithTag(LOCK_DELAY_OPTION_TAG + LockDelay.IMMEDIATELY.name).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                lock.settings.value.delay == LockDelay.IMMEDIATELY
            }
            onNodeWithText("Dès que la fenêtre est quittée").assertIsDisplayed()
        }

    /**
     * A5 of the final review of `archive/document-scanning`: the empty tabs of the hidden notes say
     * that documents can be hidden too (the text of Android cites them), the tab of the documents
     * first.
     */
    @Test
    fun theEmptyHiddenNotesSayThatDocumentsCanBeHiddenToo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            runBlocking {
                val all = setOf(NoteFolder.NOTES, NoteFolder.ARCHIVED, NoteFolder.DELETED)
                val hidden = data.database.read { notes(NoteQuery(folders = all, hidden = true)) }
                data.database.updateNotes(hidden.map { it.id }) { it.copy(hidden = false) }
            }
            val model =
                showMainWindow(
                    data,
                    lock = lock(),
                    setUp = { it.settings.set(AppSettings.HiddenOverviewTab, NoteType.DOCUMENT) },
                )
            awaitCard(meeting)
            runOnIdle { model.openHiddenNotes() }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.HiddenNotes() }
            for (type in listOf(NoteType.DOCUMENT, NoteType.LIST, NoteType.NOTE)) {
                runOnIdle { model.selectType(type) }
                awaitText(
                    "Les notes, listes et documents que vous masquez apparaissent ici. Ils " +
                        "s'ouvrent avec le mot de passe de votre session."
                )
            }
        }
}
