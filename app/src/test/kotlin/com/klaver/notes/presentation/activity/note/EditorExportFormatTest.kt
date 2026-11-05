package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * BUG-10-06: the export of a note from its editor (menu, Export, a format) opens the picker of the
 * system for a document, then writes the note in the format chosen when the picker answers. The
 * format was never given to the model of the editor since the model of the main screen was split
 * (it stayed TXT): every export was a text file, a "PDF", "JSON", "HTML" or "Markdown" too. It is
 * kept in the saved state, as the app may be killed while the picker is open (BUG-10-04).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorExportFormatTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private var controller: ActivityController<EditNoteActivity>? = null
    private val handler = Thread.getDefaultUncaughtExceptionHandler()
    private lateinit var output: File

    @Before
    fun setUp() {
        output = File(context.filesDir, "editor-export").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        controller?.let { it.pause().stop().destroy() }
        idle()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        output.deleteRecursively()
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    private fun idle() {
        // The editor reads and saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `a note exported from its editor is written in the format chosen`() {
        val id =
            runBlocking(Dispatchers.IO) {
                database
                    .getBaseNoteDao()
                    .insert(createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait"))
            }
        val opened =
            Robolectric.buildActivity(
                    EditNoteActivity::class.java,
                    Intent(context, EditNoteActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        controller = opened
        idle()
        val activity = opened.get()
        val actionHandler =
            EditActivity::class.java.getDeclaredMethod("getActionHandler").let {
                it.isAccessible = true
                it.invoke(activity) as NoteActionHandler
            }

        // Menu, Export, JSON: the picker of a document is opened
        NoteActionHandler::class.java.getDeclaredMethod("export", ExportMimeType::class.java).let {
            it.isAccessible = true
            it.invoke(actionHandler, ExportMimeType.JSON)
        }
        val picker = shadowOf(activity).nextStartedActivityForResult
        val document = File(output, "Courses.json").apply { createNewFile() }
        shadowOf(activity)
            .receiveResult(
                picker.intent,
                Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(document)),
            )
        val until = System.currentTimeMillis() + 5_000
        while (document.length() == 0L && System.currentTimeMillis() < until) idle()

        val written = document.readText()
        val json = runCatching { JSONObject(written) }.getOrNull()
        assertEquals("not a JSON: '$written'", "Courses", json?.optString("title"))
    }

    @Test
    fun `the format chosen comes back after the app was killed`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val preferences = NotesPreferences.getInstance(application)
        val savedState = SavedStateHandle()
        EditActivityViewModel(application, preferences, savedState).selectedExportMimeType =
            ExportMimeType.PDF

        val restored = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) })

        assertEquals(
            ExportMimeType.PDF,
            EditActivityViewModel(application, preferences, restored).selectedExportMimeType,
        )
    }
}
