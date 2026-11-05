package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.Intent
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.moveBaseNoteBack
import com.klaver.notes.data.dao.moveBaseNotes
import com.klaver.notes.data.dao.moveBaseNotesBack
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A note moved from its editor (archive, trash, restore) and the "Annuler" of the list it goes back
 * to (NotesFragment: the note is moved back to the folder it came from). As for a selection moved
 * (BUG-5-07), the note keeps its date of modification: a move is not a modification. Then the
 * saving of a note not created yet in the database (NoteModel.saveNote), several at a time.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorMoveUndoTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val A_YEAR_AGO = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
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

    /**
     * Opens the note [id] in its editor and does [action] from it (the sheet "more options"), as
     * the user does without changing anything else (or after typing [typed]): the note saved as the
     * editor closes. The result given to the list (NotesFragment).
     */
    private fun moveFromEditor(id: Long, action: EditAction, typed: String? = null): Intent {
        val controller =
            Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    Intent(context, EditNoteActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        idle()
        typed?.let { controller.get().findViewById<EditText>(R.id.EnterBody).text.append(it) }
        val handler =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(controller.get()) as NoteActionHandler
            }
        handler.handleAction(action)
        idle()
        val result = shadowOf(controller.get()).resultIntent
        controller.close()
        idle()
        return result
    }

    /**
     * "Annuler" of NotesFragment (openNoteActivityResultLauncher), from the [result] of the editor.
     */
    private fun undo(result: Intent) {
        runBlocking(Dispatchers.IO) {
            context.moveBaseNoteBack(
                database.getBaseNoteDao(),
                result.getLongExtra(EditActivity.EXTRA_NOTE_ID, -1),
                Folder.valueOf(result.getStringExtra(EditActivity.EXTRA_FOLDER_FROM)!!),
                Folder.valueOf(result.getStringExtra(EditActivity.EXTRA_FOLDER_TO)!!),
                if (result.hasExtra(EditActivity.EXTRA_MODIFIED_TIMESTAMP)) {
                    result.getLongExtra(EditActivity.EXTRA_MODIFIED_TIMESTAMP, 0L)
                } else null,
            )
        }
    }

    private fun insert(folder: Folder) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.NOTE,
                        folder = folder,
                        body = "Texte",
                        timestamp = A_YEAR_AGO,
                        modifiedTimestamp = A_YEAR_AGO,
                    )
                )
        }

    // BUG-6-05

    @Test
    fun `a note archived from its editor keeps its date of modification`() {
        val id = insert(Folder.NOTES)

        moveFromEditor(id, EditAction.ARCHIVE)

        val note = note(id)
        assertEquals(Folder.ARCHIVED to A_YEAR_AGO, note.folder to note.modifiedTimestamp)
    }

    /**
     * "Annuler" after a note was put in the trash from its editor: the note comes back with its
     * date, not as modified now (at the top of a sort by date of modification).
     */
    @Test
    fun `undoing a note put in the trash from its editor gives back its date`() {
        val id = insert(Folder.NOTES)

        undo(moveFromEditor(id, EditAction.DELETE))

        val note = note(id)
        assertEquals(Folder.NOTES to A_YEAR_AGO, note.folder to note.modifiedTimestamp)
    }

    /**
     * Restored from its editor, a note keeps its date (the date it was put in the trash), as a
     * selection restored does; "Annuler" puts it back in the trash with it: its delay before being
     * removed for good does not start again.
     */
    @Test
    fun `undoing a note restored from its editor gives back its date of deletion`() {
        val id = insert(Folder.DELETED)

        val result = moveFromEditor(id, EditAction.RESTORE)
        val restored = note(id)
        undo(result)

        val note = note(id)
        assertEquals(Folder.NOTES to A_YEAR_AGO, restored.folder to restored.modifiedTimestamp)
        assertEquals(Folder.DELETED to A_YEAR_AGO, note.folder to note.modifiedTimestamp)
    }

    /**
     * Changed, then put in the trash from its editor: the note is dated of now, and "Annuler" gives
     * it back with its change and the date of it, not its date before.
     */
    @Test
    fun `undoing a note changed then put in the trash from its editor keeps the change`() {
        val id = insert(Folder.NOTES)
        val before = System.currentTimeMillis()

        undo(moveFromEditor(id, EditAction.DELETE, typed = " changé"))

        val note = note(id)
        assertEquals(Folder.NOTES to "Texte changé", note.folder to note.body)
        assertEquals(true, note.modifiedTimestamp >= before)
    }

    /**
     * Control: put in the trash from the editor, the note is dated of its deletion (its delay
     * before being removed for good starts then).
     */
    @Test
    fun `a note put in the trash from its editor is dated of its deletion`() {
        val id = insert(Folder.NOTES)
        val before = System.currentTimeMillis()

        moveFromEditor(id, EditAction.DELETE)

        val note = note(id)
        assertEquals(Folder.DELETED, note.folder)
        assertEquals(true, note.modifiedTimestamp >= before)
    }

    /**
     * "Annuler" of a selection put in the trash, a note changed in the meantime (from another
     * window): the note comes back with what it has now, only its folder and date given back.
     */
    @Test
    fun `undoing a trash move keeps what a note got in the meantime`() {
        val id = insert(Folder.NOTES)
        val dao = database.getBaseNoteDao()
        val before = note(id)
        runBlocking(Dispatchers.IO) {
            context.moveBaseNotes(dao, longArrayOf(id), Folder.DELETED)
            dao.insert(note(id).copy(body = "Texte changé", title = "Titre"))
            context.moveBaseNotesBack(dao, listOf(before), Folder.DELETED)
        }

        val note = note(id)
        assertEquals(
            listOf<Any>(Folder.NOTES, A_YEAR_AGO, "Texte changé", "Titre"),
            listOf(note.folder, note.modifiedTimestamp, note.body, note.title),
        )
    }

    /**
     * NoteModel.saveNote of a note not created yet in the database (the plain text editor, before
     * "Convert to note"), called several times at once (the handler of a crash during a
     * conversion): one note.
     */
    @Test
    fun `a new note saved several times at once is one note`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val duplicates = mutableListOf<Int>()
        repeat(60) { round ->
            val model = EditActivityViewModel(app, NotesPreferences.getInstance(app))
            runBlocking { model.setState(0L, createInDb = false) }
            model.title = "Note $round"
            runBlocking {
                (0 until 4)
                    .map { async(Dispatchers.IO) { model.saveNote(checkBackupOnSave = false) } }
                    .awaitAll()
            }
            val count =
                runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
                    .count { it.title == "Note $round" }
            if (count != 1) duplicates += count
        }
        assertEquals(listOf<Int>(), duplicates)
    }
}
