package com.klaver.notes.presentation.activity.main

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * A5 of 21f (the user: "sur PC la corbeille est "Bin" mais sur téléphone "Deleted" ; corrige l'UI
 * et les messages pour remplacer delete par bin"): what moves notes to the bin, and the bin itself,
 * say "Bin" as the Linux app; deleting for good keeps "Delete". In English, as the tests run.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class BinWordingTest {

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

    private fun texts(view: View): List<String> =
        when (view) {
            is TextView -> listOf(view.text.toString())
            is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
            else -> emptyList()
        }

    private fun MenuBuilder.titles() = (0 until size()).map { getItem(it).title.toString() }

    private fun insertNote(folder: Folder) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    BaseNote(
                        0,
                        Type.NOTE,
                        folder,
                        BaseNote.COLOR_DEFAULT,
                        "Courses",
                        false,
                        1L,
                        1L,
                        listOf(),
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
                )
        }

    @Test
    fun `the menu opens the bin as "Bin"`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                val menu = MenuBuilder(activity)
                activity.onCreateOptionsMenu(menu)
                activity.onPrepareOptionsMenu(menu)
                val titles = menu.titles()
                assertTrue("no \"Bin\" in $titles", "Bin" in titles)
                assertTrue("\"Deleted\" in $titles", "Deleted" !in titles)
            }
        }
    }

    @Test
    fun `moving notes to the bin says so, from the selection as from the editor`() {
        val id = insertNote(Folder.NOTES)
        assertEquals("Move to bin", EditAction.DELETE.getText(context))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                val model = activity.notesModel()
                model.actionMode.add(
                    runBlocking(Dispatchers.IO) {
                        database.getBaseNoteDao().getByIds(longArrayOf(id))
                    }
                )
                val menu = MenuBuilder(activity)
                ModelFolderObserver(activity, menu, model).onChanged(Folder.NOTES, hidden = false)
                val titles = menu.titles()
                assertTrue("no \"Move to bin\" in $titles", "Move to bin" in titles)
                menu.performItemAction(menu.getItem(titles.indexOf("Move to bin")), 0)
            }
            idle()
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            val shown = texts(dialog.window!!.decorView)
            assertTrue("no question about the bin in $shown", "Move this note to the bin?" in shown)
            assertTrue(
                "no consequence about the bin in $shown",
                "Notes stay in the bin until you empty it." in shown,
            )
            assertEquals(
                "Move to bin",
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString(),
            )
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            idle()
            scenario.onActivity { activity ->
                val snackbar =
                    activity.window.decorView.findViewById<TextView>(
                        com.google.android.material.R.id.snackbar_text
                    )
                assertEquals("Moved 1 note to the bin", snackbar.text.toString())
            }
        }
        assertEquals(
            Folder.DELETED,
            runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!!.folder },
        )
    }

    @Test
    fun `the bin empty says what it keeps, and deleting for good keeps "Delete"`() {
        assertEquals(
            "Notes moved to the bin stay here until you empty it.",
            context.getString(com.klaver.notes.R.string.empty_deleted_message),
        )
        assertEquals("Delete forever", EditAction.DELETE_FOREVER.getText(context))
    }
}
