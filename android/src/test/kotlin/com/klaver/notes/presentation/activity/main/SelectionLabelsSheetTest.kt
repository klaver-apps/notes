package com.klaver.notes.presentation.activity.main

import androidx.appcompat.view.menu.MenuBuilder
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.action.LabelsBottomSheet
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The labels sheet opened from the selection of the main screen: it survives a rotation with the
 * selection, a label of only some of the notes is partial, touching it gives it to every note at
 * once, and the selection closes with the sheet.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class SelectionLabelsSheetTest {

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

    private fun note(title: String, labels: List<String>) =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            1L,
            1L,
            labels,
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

    private fun MainActivity.sheet() =
        supportFragmentManager.findFragmentByTag(LabelsBottomSheet.TAG) as LabelsBottomSheet?

    private fun MainActivity.chip(label: String): Chip {
        val chips = requireNotNull(sheet()?.dialog).findViewById<ChipGroup>(R.id.Chips)
        return (0 until chips.childCount)
            .map { chips.getChildAt(it) as Chip }
            .first { it.text.toString() == label }
    }

    @Test
    fun `a partial label touched is given to every selected note`() {
        val ids =
            runBlocking(Dispatchers.IO) {
                database.getLabelDao().insert(Label("Perso", 0))
                database.getLabelDao().insert(Label("Travail", 1))
                database
                    .getBaseNoteDao()
                    .insert(listOf(note("A", listOf("Perso")), note("B", listOf())))
            }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                val model = activity.notesModel()
                val notes =
                    runBlocking(Dispatchers.IO) {
                        database.getBaseNoteDao().getByIds(ids.toLongArray())
                    }
                model.actionMode.add(notes)
                ModelFolderObserver(activity, MenuBuilder(activity), model).label()
            }
            idle()
            // Rotated with the sheet open, on the Notes page: the selection stays (ViewPager2
            // selects the first page again at its first layout, it is not a change of tab)
            scenario.recreate()
            idle()
            scenario.onActivity { activity ->
                assertEquals(2, activity.notesModel().actionMode.selectedNotes.size)
            }
            scenario.onActivity { activity ->
                val perso = activity.chip("Perso")
                assertFalse(perso.isChecked)
                assertTrue("Perso is partial", perso.isChipIconVisible)
                assertFalse(activity.chip("Travail").isChipIconVisible)
                perso.performClick()
            }
            idle()
            val labels =
                runBlocking(Dispatchers.IO) {
                    database.getBaseNoteDao().getByIds(ids.toLongArray()).map { it.labels }
                }
            assertEquals(listOf(listOf("Perso"), listOf("Perso")), labels)

            scenario.onActivity { activity ->
                assertTrue(activity.notesModel().actionMode.isEnabled())
                requireNotNull(activity.sheet()).dismiss()
            }
            idle()
            scenario.onActivity { activity ->
                assertFalse(activity.notesModel().actionMode.isEnabled())
            }
        }
    }
}
