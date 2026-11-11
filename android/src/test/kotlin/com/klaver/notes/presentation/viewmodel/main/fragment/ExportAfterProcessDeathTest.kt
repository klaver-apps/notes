package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import android.net.Uri
import android.view.View
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * BUG-10-04: exporting the notes selected opens a picker of the system (a document to create for
 * one note, a folder for several); the notes exported are read from the selection when the picker
 * gives its answer. The selection ([NotesFragmentViewModel.actionMode]) and the format
 * ([NotesFragmentViewModel.selectedExportMimeType]) live in the ViewModel only, never in the saved
 * state: when the app is killed while the picker is open (memory needed by the picker or another
 * app, "Don't keep activities"), MainActivity comes back with a new ViewModel, empty, and receives
 * the answer of the picker. For one note, `actionMode.selectedNotes.values.first()` throws
 * [NoSuchElementException] in the callback of the result, on the main thread: the app crashes.
 *
 * A new ViewModel is exactly the state after the process was killed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ExportAfterProcessDeathTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val store = ViewModelStore()
    private lateinit var model: NotesFragmentViewModel
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase
    private lateinit var output: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        model = model(SavedStateHandle())
        output = File(application.filesDir, "export-after-death").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        store.clear()
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        output.deleteRecursively()
    }

    @Test
    fun `the document chosen after the app was killed does not crash`() {
        val document = Uri.fromFile(File(output, "Note.pdf"))

        val thrown = runCatching {
            model.exportSelectedNoteToFile(document, View(application))
        }
            .exceptionOrNull()
        ShadowLooper.idleMainLooper()

        assertNull("thrown in the callback of the picker (crash): $thrown", thrown)
    }

    @Test
    fun `the folder chosen after the app was killed ends the progress`() {
        val folder = Uri.fromFile(output)

        val thrown = runCatching {
            model.exportSelectedNotesToFolder(folder, View(application))
        }
            .exceptionOrNull()
        ShadowLooper.idleMainLooper()

        assertNull(thrown)
        assertEquals("dialog left open", false, model.progress.value?.inProgress ?: false)
    }

    private fun model(savedState: SavedStateHandle, key: String = "model") =
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    NotesFragmentViewModel(application, preferences, savedState) as T
            },
        )[key, NotesFragmentViewModel::class.java]

    /** The saved state of [savedState] as it comes back after the app was killed. */
    private fun afterDeath(savedState: SavedStateHandle) =
        SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) })

    private fun idle(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!until() && System.currentTimeMillis() < end) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        ShadowLooper.idleMainLooper()
    }

    /**
     * BUG-10-04, the fix: the notes to export and their format are kept in the saved state before
     * the picker is opened. After the app was killed, the note chosen is exported, read again from
     * the database.
     */
    @Test
    fun `the note chosen before the app was killed is exported`() {
        val dao = database.getBaseNoteDao()
        val note = createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait et pain")
        val id = runBlocking { dao.insert(note) }
        val savedState = SavedStateHandle()
        val before = model(savedState, "before")
        before.actionMode.add(id, note.copy(id = id))
        before.prepareExport(ExportMimeType.TXT)
        val document = File(output, "Courses.txt").apply { createNewFile() }

        model(afterDeath(savedState), "after")
            .exportSelectedNoteToFile(Uri.fromFile(document), View(application))
        idle { document.length() > 0 }

        assertEquals("Lait et pain", document.readText().trim())
    }

    /** BUG-10-04: the note chosen deleted meanwhile: nothing exported, and the user is told. */
    @Test
    fun `the note chosen deleted meanwhile is told`() {
        val dao = database.getBaseNoteDao()
        val note = createBaseNote(type = Type.NOTE, title = "Courses", body = "Lait")
        val id = runBlocking { dao.insert(note) }
        val savedState = SavedStateHandle()
        val before = model(savedState, "before")
        before.actionMode.add(id, note.copy(id = id))
        before.prepareExport(ExportMimeType.TXT)
        runBlocking { dao.delete(id) }
        val document = File(output, "Courses.txt").apply { createNewFile() }

        model(afterDeath(savedState), "after")
            .exportSelectedNoteToFile(Uri.fromFile(document), View(application))
        idle { ShadowToast.getLatestToast() != null }

        assertEquals(
            application.getString(R.string.cant_find_note),
            ShadowToast.getTextOfLatestToast(),
        )
        assertEquals("written", 0L, document.length())
    }
}
