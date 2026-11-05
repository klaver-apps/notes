package com.klaver.notes.di

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.activity.main.fragment.ArchivedFragment
import com.klaver.notes.presentation.activity.main.fragment.DeletedFragment
import com.klaver.notes.presentation.activity.main.fragment.DisplayLabelFragment
import com.klaver.notes.presentation.activity.main.fragment.LabelsFragment
import com.klaver.notes.presentation.activity.main.fragment.NotesOverviewFragment
import com.klaver.notes.presentation.activity.main.fragment.RemindersFragment
import com.klaver.notes.presentation.activity.main.fragment.UnlabeledFragment
import com.klaver.notes.presentation.activity.main.fragment.settings.SettingsFragment
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.activity.note.NoteActionHandler
import com.klaver.notes.presentation.activity.note.SelectLabelsActivity
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.presentation.viewmodel.main.MainActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.ArchivedViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.DeletedViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.DisplayLabelViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.LabelsViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.RemindersViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.SettingsViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.UnlabeledViewModel
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The screens and the ViewModels created by Koin as the app creates them, with the saved state Koin
 * gives ([androidx.lifecycle.SavedStateHandle], injected since BUG-10-04 and BUG-10-06):
 * - every ViewModel of [viewModelModule] is created, none crashes the screen that asks for it;
 * - every screen of the main activity and the editors open, and are recreated;
 * - the notes and the format chosen for an export, kept in the saved state given by Koin, come back
 *   after the app was killed while the picker of the system was open (the saved state of the
 *   activity written to a Bundle, the activity and its ViewModels destroyed, then created again
 *   from the Bundle, as Android does).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class KoinGraphTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val controllers = mutableListOf<ActivityController<*>>()
    private val handler = Thread.getDefaultUncaughtExceptionHandler()
    private lateinit var output: File

    @Before
    fun setUp() {
        output = File(context.filesDir, "koin-graph").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        controllers.forEach { controller -> runCatching { controller.pause().stop().destroy() } }
        controllers.clear()
        idle()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        // The database of the tests, made the instance of the app by Koin, closed and forgotten:
        // left as the instance, the next tests that clear it (NotesDatabase.clearInstance) would
        // close it under the tests that still use it
        NotesDatabase.clearInstance()
        NotesDatabase::class
            .java
            .getDeclaredField("testInstance")
            .apply { isAccessible = true }
            .set(null, null)
        output.deleteRecursively()
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun idleUntil(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < end) idle()
    }

    private fun <A : Activity> track(controller: ActivityController<A>) = controller.also {
        controllers += it
    }

    @Test
    fun `every ViewModel of the module is created by Koin`() {
        val controller = track(Robolectric.buildActivity(ComponentActivity::class.java).setup())
        val activity = controller.get()
        val created: List<ViewModel> =
            listOf(
                activity.getViewModel<MainActivityViewModel>(),
                activity.getViewModel<NotesFragmentViewModel>(),
                activity.getViewModel<NotesViewModel>(),
                activity.getViewModel<ArchivedViewModel>(),
                activity.getViewModel<DeletedViewModel>(),
                activity.getViewModel<DisplayLabelViewModel>(),
                activity.getViewModel<LabelsViewModel>(),
                activity.getViewModel<RemindersViewModel>(),
                activity.getViewModel<SettingsViewModel>(),
                activity.getViewModel<UnlabeledViewModel>(),
                activity.getViewModel<NoteModel>(),
                activity.getViewModel<EditActivityViewModel>(),
            )
        idle()
        assertEquals(12, created.distinctBy { it::class }.size)
    }

    @Test
    fun `every screen of the main activity opens and is recreated`() {
        val screens =
            listOf(
                R.id.Notes to NotesOverviewFragment::class.java,
                R.id.Archived to ArchivedFragment::class.java,
                R.id.Deleted to DeletedFragment::class.java,
                R.id.Labels to LabelsFragment::class.java,
                R.id.Unlabeled to UnlabeledFragment::class.java,
                R.id.Reminders to RemindersFragment::class.java,
                R.id.Settings to SettingsFragment::class.java,
                R.id.DisplayLabel to DisplayLabelFragment::class.java,
            )
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Courses", labels = listOf("Maison")),
                        createBaseNote(type = Type.LIST, title = "Liste"),
                    )
                )
        }
        for ((destination, fragmentClass) in screens) {
            val intent =
                Intent(context, MainActivity::class.java)
                    .putExtra(EXTRA_FRAGMENT_TO_OPEN, destination)
                    .putExtra(DisplayLabelFragment.EXTRA_DISPLAYED_LABEL, "Maison")
            ActivityScenario.launch<MainActivity>(intent).use { scenario ->
                idle()
                scenario.onActivity { activity ->
                    assertEquals(
                        "screen $destination",
                        fragmentClass,
                        activity.currentFragment()?.javaClass,
                    )
                }
                // Rotation, change of theme: the activity and its fragments are created again
                scenario.recreate()
                idle()
                scenario.onActivity { activity ->
                    assertEquals(
                        "screen $destination recreated",
                        fragmentClass,
                        activity.currentFragment()?.javaClass,
                    )
                }
            }
        }
    }

    private fun MainActivity.currentFragment(): Fragment? =
        (supportFragmentManager.findFragmentById(R.id.NavHostFragment) as NavHostFragment)
            .childFragmentManager
            .primaryNavigationFragment

    @Test
    fun `the editors and the screens of a note open`() {
        val ids =
            runBlocking(Dispatchers.IO) {
                database
                    .getBaseNoteDao()
                    .insert(
                        listOf(
                            createBaseNote(type = Type.NOTE, title = "Note", body = "Lait"),
                            createBaseNote(type = Type.LIST, title = "Liste"),
                        )
                    )
            }
        val screens =
            listOf(
                EditNoteActivity::class.java to ids[0],
                EditListActivity::class.java to ids[1],
                EditNoteActivity::class.java to 0L,
                EditListActivity::class.java to 0L,
                RemindersActivity::class.java to ids[0],
                SelectLabelsActivity::class.java to ids[0],
            )
        for ((activityClass, id) in screens) {
            val intent =
                Intent(context, activityClass)
                    .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
                    .putExtra(RemindersActivity.NOTE_ID, id)
                    .putStringArrayListExtra(
                        SelectLabelsActivity.EXTRA_SELECTED_LABELS,
                        arrayListOf("Maison"),
                    )
            val controller = track(Robolectric.buildActivity(activityClass, intent).setup())
            idle()
            assertTrue("$activityClass not open", !controller.get().isFinishing)
            // Recreated as after a rotation
            controller.recreate()
            idle()
            controllers.remove(controller)
            controller.pause().stop().destroy()
            idle()
        }
    }

    private fun MainActivity.notesModel(): NotesFragmentViewModel {
        val field = MainActivity::class.java.getDeclaredField("notesFragmentModel\$delegate")
        field.isAccessible = true
        return (field.get(this) as Lazy<*>).value as NotesFragmentViewModel
    }

    /**
     * The activity [controller] killed with the app, as Android does: its saved state written, then
     * the activity destroyed with its ViewModels. A new one is created from the saved state.
     */
    private fun <A : Activity> killAndRestore(
        controller: ActivityController<A>,
        activityClass: Class<A>,
        intent: Intent,
    ): ActivityController<A> {
        val saved = Bundle()
        controller.saveInstanceState(saved)
        controllers.remove(controller)
        controller.pause().stop().destroy()
        idle()
        return track(Robolectric.buildActivity(activityClass, intent).setup(saved)).also { idle() }
    }

    @Test
    fun `a note exported from the main screen is written in each format`() {
        val note = createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait et pain")
        val id = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().insert(note) }
        val controller =
            track(
                Robolectric.buildActivity(
                        MainActivity::class.java,
                        Intent(context, MainActivity::class.java),
                    )
                    .setup()
            )
        idle()
        val activity = controller.get()
        for (format in
            listOf(
                ExportMimeType.TXT,
                ExportMimeType.JSON,
                ExportMimeType.MD,
                ExportMimeType.HTML,
            )) {
            activity.notesModel().actionMode.add(id, note.copy(id = id))
            activity.exportSelectedNotes(format)
            val picker = shadowOf(activity).nextStartedActivityForResult
            val document = File(output, "Courses.${format.fileExtension}").apply { createNewFile() }
            shadowOf(activity)
                .receiveResult(
                    picker.intent,
                    Activity.RESULT_OK,
                    Intent().setData(Uri.fromFile(document)),
                )
            idleUntil { document.length() > 0 }

            val written = document.readText()
            assertTrue("$format: '$written'", written.contains("Lait et pain"))
            if (format == ExportMimeType.JSON) {
                assertEquals("Courses", JSONObject(written).optString("title"))
            }
        }
    }

    @Test
    fun `the note chosen for an export on the main screen survives the app killed`() {
        val note = createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait et pain")
        val id = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().insert(note) }
        val intent = Intent(context, MainActivity::class.java)
        val controller = track(Robolectric.buildActivity(MainActivity::class.java, intent).setup())
        idle()
        val before = controller.get()
        val modelBefore = before.notesModel()
        modelBefore.actionMode.add(id, note.copy(id = id))
        before.exportSelectedNotes(ExportMimeType.JSON)
        val requestCode = shadowOf(before).nextStartedActivityForResult.requestCode

        val restored = killAndRestore(controller, MainActivity::class.java, intent)
        val after = restored.get()
        assertNotSame("ViewModel not created again", modelBefore, after.notesModel())
        val document = File(output, "Courses.json").apply { createNewFile() }
        shadowOf(after)
            .callOnActivityResult(
                requestCode,
                Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(document)),
            )
        idleUntil { document.length() > 0 }

        val written = document.readText()
        assertEquals(
            "not the note in JSON: '$written'",
            "Courses",
            runCatching { JSONObject(written).optString("title") }.getOrNull(),
        )
    }

    @Test
    fun `the format chosen for an export in the editor survives the app killed`() {
        val id =
            runBlocking(Dispatchers.IO) {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait"))
            }
        val intent =
            Intent(context, EditNoteActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        val controller =
            track(Robolectric.buildActivity(EditNoteActivity::class.java, intent).setup())
        idle()
        val before = controller.get()
        val actionHandler =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(before) as NoteActionHandler
            }
        NoteActionHandler::class.java.getDeclaredMethod("export", ExportMimeType::class.java).let {
            it.isAccessible = true
            it.invoke(actionHandler, ExportMimeType.JSON)
        }
        val requestCode = shadowOf(before).nextStartedActivityForResult.requestCode

        val restored = killAndRestore(controller, EditNoteActivity::class.java, intent)
        val after = restored.get()
        assertNotSame("ViewModel not created again", before.noteModel, after.noteModel)
        assertEquals(ExportMimeType.JSON, after.noteModel.selectedExportMimeType)
        val document = File(output, "Courses.json").apply { createNewFile() }
        shadowOf(after)
            .callOnActivityResult(
                requestCode,
                Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(document)),
            )
        idleUntil { document.length() > 0 }

        val written = document.readText()
        assertEquals(
            "not the note in JSON: '$written'",
            "Courses",
            runCatching { JSONObject(written).optString("title") }.getOrNull(),
        )
    }
}
