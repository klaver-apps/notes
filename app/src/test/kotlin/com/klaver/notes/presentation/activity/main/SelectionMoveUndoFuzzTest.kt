package com.klaver.notes.presentation.activity.main

import android.view.View
import androidx.appcompat.view.menu.MenuBuilder
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Notes selected on the main screen and moved (archive, delete, unarchive, restore) with the real
 * action of the selection bar ([ModelFolderObserver.moveNotes]), then "Annuler" in its snackbar:
 * every note goes back to the folder it was in. The view of a label shows the notes and the
 * archived notes of this label together, so a selection can mix both folders.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class SelectionMoveUndoFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun note(title: String, folder: Folder) =
        BaseNote(
            0,
            Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            1L,
            1L,
            listOf("L"),
            "Body",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun MainActivity.notesModel(): NotesFragmentViewModel {
        val field = MainActivity::class.java.getDeclaredField("notesFragmentModel\$delegate")
        field.isAccessible = true
        return (field.get(this) as Lazy<*>).value as NotesFragmentViewModel
    }

    private fun folders(ids: List<Long>) =
        runBlocking(Dispatchers.IO) {
            database.getBaseNoteDao().getByIds(ids.toLongArray()).associate { it.id to it.folder }
        }

    /**
     * Selects [ids], moves them to [to] with the selection bar, then "Annuler". The folders of the
     * notes after the undo.
     */
    private fun moveAndUndo(ids: List<Long>, to: Folder): Map<Long, Folder> {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                val model = activity.notesModel()
                val notes =
                    runBlocking(Dispatchers.IO) {
                        database.getBaseNoteDao().getByIds(ids.toLongArray())
                    }
                model.actionMode.add(notes)
                ModelFolderObserver(activity, MenuBuilder(activity), model).moveNotes(to)
            }
            idle()
            scenario.onActivity { activity ->
                activity.window.decorView
                    .findViewById<View>(com.google.android.material.R.id.snackbar_action)
                    .performClick()
            }
            idle()
        }
        return folders(ids)
    }

    @Test
    fun `undoing the move of notes of one folder gives them back their folder`() {
        for ((from, to) in
            listOf(
                Folder.NOTES to Folder.ARCHIVED,
                Folder.NOTES to Folder.DELETED,
                Folder.ARCHIVED to Folder.DELETED,
                Folder.DELETED to Folder.NOTES,
            )) {
            val ids =
                runBlocking(Dispatchers.IO) {
                    database.getBaseNoteDao().insert(listOf(note("A", from), note("B", from)))
                }
            assertEquals("$from -> $to", ids.associateWith { from }, moveAndUndo(ids, to))
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
    }

    // BUG-4-06

    @Ignore(
        "BUG-4-06: dans la vue d'un libellé, annuler la suppression (ou l'archivage) d'une " +
            "sélection de notes actives et archivées les remet toutes dans le dossier de la " +
            "première note : une note archivée revient dans les notes, ou l'inverse"
    )
    @Test
    fun `undoing the move of active and archived notes gives each one back its folder`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 4) {
            val random = Random(seed)
            val folders =
                List(random.nextInt(2, 5)) { if (it % 2 == 0) Folder.NOTES else Folder.ARCHIVED }
                    .shuffled(random)
            val ids =
                runBlocking(Dispatchers.IO) {
                    database.getBaseNoteDao().insert(folders.mapIndexed { i, f -> note("N$i", f) })
                }
            val to = if (random.nextBoolean()) Folder.DELETED else Folder.ARCHIVED
            val expected = ids.zip(folders).toMap()
            val after = moveAndUndo(ids, to)
            if (after != expected) failures += "seed $seed, $folders -> $to: $after"
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(listOf<String>(), failures)
    }
}
