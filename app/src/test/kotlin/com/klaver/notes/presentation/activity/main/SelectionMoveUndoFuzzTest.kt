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

    // BUG-5-07

    /**
     * Fuzz: notes of every folder, pinned or not, modified at random dates, selected together and
     * moved to another folder, then "Annuler": each note is back as it was, its date of
     * modification included (the sort by date of modification, the delay before a note in the
     * deleted notes is removed for good).
     */
    @Ignore("BUG-5-07: annuler la mise à la corbeille change la date de modification des notes")
    @Test
    fun `undoing a move gives back each note as it was`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 6) {
            val random = Random(seed)
            val from = listOf(Folder.NOTES, Folder.ARCHIVED, Folder.DELETED).random(random)
            val to = (Folder.entries - from).random(random)
            val notes =
                List(random.nextInt(1, 4)) { index ->
                    note("N$index", from)
                        .copy(
                            pinned = random.nextBoolean(),
                            modifiedTimestamp = 1_000_000L + random.nextInt(1_000_000),
                        )
                }
            val ids = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().insert(notes) }
            val before =
                runBlocking(Dispatchers.IO) {
                    database.getBaseNoteDao().getByIds(ids.toLongArray())
                }
            moveAndUndo(ids, to)
            val after =
                runBlocking(Dispatchers.IO) {
                    database.getBaseNoteDao().getByIds(ids.toLongArray())
                }
            val describe = { list: List<BaseNote> ->
                list
                    .sortedBy { it.id }
                    .map { "${it.title} ${it.folder} ${it.pinned} ${it.modifiedTimestamp}" }
            }
            if (describe(after) != describe(before)) {
                failures +=
                    "seed $seed, $from -> $to: ${describe(before)} became ${describe(after)}"
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
