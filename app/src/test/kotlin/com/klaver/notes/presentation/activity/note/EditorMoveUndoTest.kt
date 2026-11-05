package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.data.ShadowContextImplMedia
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
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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
     * the user does without changing anything else: the note saved as the editor closes.
     */
    private fun moveFromEditor(id: Long, action: EditAction) {
        val controller =
            Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    Intent(context, EditNoteActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        idle()
        val handler =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(controller.get()) as NoteActionHandler
            }
        handler.handleAction(action)
        idle()
        controller.close()
        idle()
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

    @Ignore("BUG-6-05: archiver une note depuis son éditeur change sa date de modification")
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
    @Ignore(
        "BUG-6-05: « Annuler » après une mise à la corbeille depuis l'éditeur ne rend pas la date"
    )
    @Test
    fun `undoing a note put in the trash from its editor gives back its date`() {
        val id = insert(Folder.NOTES)

        moveFromEditor(id, EditAction.DELETE)
        // "Annuler" of NotesFragment (openNoteActivityResultLauncher)
        runBlocking(Dispatchers.IO) {
            context.moveBaseNotes(database.getBaseNoteDao(), longArrayOf(id), Folder.NOTES)
        }

        val note = note(id)
        assertEquals(Folder.NOTES to A_YEAR_AGO, note.folder to note.modifiedTimestamp)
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
