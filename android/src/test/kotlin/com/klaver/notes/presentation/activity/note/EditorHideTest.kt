package com.klaver.notes.presentation.activity.note

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.hideBaseNotes
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.action.MoreNoteBottomSheet
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A note hidden from its editor ("Masquer" of the sheet "more options"), or shown again: it leaves
 * the list it was opened from, which offers to undo it (NotesFragment). Like a move, it keeps its
 * date of modification. A hidden note opens once the screen lock of the phone is given.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorHideTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val A_YEAR_AGO = 1_700_000_000_000L
    }

    private val authenticator = FakeBiometricAuthenticator()

    @Before
    fun setUp() {
        AuthenticatorProvider.instance = authenticator
        HiddenNotes.lock()
    }

    @After
    fun tearDown() {
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun note(id: Long) = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }

    private fun insert(hidden: Boolean) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                            type = Type.NOTE,
                            body = "Texte",
                            timestamp = A_YEAR_AGO,
                            modifiedTimestamp = A_YEAR_AGO,
                        )
                        .copy(hidden = hidden, isPinnedToStatus = !hidden)
                )
        }

    private fun open(id: Long) =
        Robolectric.buildActivity(
                EditNoteActivity::class.java,
                Intent(context, EditNoteActivity::class.java)
                    .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
            )
            .setup()
            .also { idle() }

    /** Opens the note [id] and hides it, or shows it again, from its editor. */
    private fun hideFromEditor(id: Long): Intent {
        val controller = open(id)
        val handler =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(controller.get()) as NoteActionHandler
            }
        handler.handleAction(EditAction.HIDE)
        idle()
        val result = shadowOf(controller.get()).resultIntent
        controller.close()
        idle()
        return result
    }

    @Test
    fun `a note hidden from its editor keeps its date and tells the list`() {
        val id = insert(hidden = false)

        val result = hideFromEditor(id)

        val note = note(id)
        assertEquals(true to A_YEAR_AGO, note.hidden to note.modifiedTimestamp)
        assertEquals(id, result.getLongExtra(EditActivity.EXTRA_NOTE_ID, -1))
        assertTrue(result.getBooleanExtra(EditActivity.EXTRA_HIDDEN_TO, false))
        // Nothing else to undo than hiding it: not a move of folder
        assertFalse(result.hasExtra(EditActivity.EXTRA_FOLDER_TO))
    }

    /** "Annuler" of the list (NotesFragment): the note is shown again, pinned as it was. */
    @Test
    fun `undoing a note hidden from its editor shows it again`() {
        val id = insert(hidden = false)

        hideFromEditor(id)
        runBlocking(Dispatchers.IO) {
            context.hideBaseNotes(database.getBaseNoteDao(), longArrayOf(id), false)
        }

        val note = note(id)
        assertEquals(
            listOf<Any>(false, true, A_YEAR_AGO),
            listOf(note.hidden, note.isPinnedToStatus, note.modifiedTimestamp),
        )
    }

    @Test
    fun `a hidden note shown again from its editor`() {
        val id = insert(hidden = true)

        val result = hideFromEditor(id)

        assertFalse(note(id).hidden)
        assertFalse(result.getBooleanExtra(EditActivity.EXTRA_HIDDEN_TO, true))
    }

    /** Not unlocked with the screen lock of the phone: the editor of a hidden note closes. */
    @Test
    fun `a hidden note is not opened without the screen lock`() {
        val id = insert(hidden = true)
        authenticator.shouldSucceed = false

        val controller = open(id)

        assertTrue(controller.get().isFinishing)
        assertTrue(HiddenNotes.locked.value)
        controller.close()
        idle()
    }

    @Test
    fun `a hidden note is opened with the screen lock`() {
        val id = insert(hidden = true)

        val controller = open(id)

        assertFalse(controller.get().isFinishing)
        assertFalse(HiddenNotes.locked.value)
        controller.close()
        idle()
    }

    /** A hidden note is never pinned in the notifications: its content would be shown there. */
    @Test
    fun `the sheet of a hidden note has no pin in the notifications`() {
        val actions =
            MoreNoteBottomSheet.actionGroups(
                com.klaver.notes.data.model.Folder.NOTES,
                hidden = true,
            )
        assertFalse(actions.flatten().contains(EditAction.PIN_TO_STATUS))
        assertTrue(actions.flatten().contains(EditAction.HIDE))
    }
}
