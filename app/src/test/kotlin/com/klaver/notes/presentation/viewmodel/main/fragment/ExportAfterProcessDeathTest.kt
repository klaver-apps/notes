package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import android.net.Uri
import android.view.View
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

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
    private lateinit var output: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        val preferences = NotesPreferences.getInstance(application)
        model =
            ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(
                        modelClass: Class<T>
                    ): T = NotesFragmentViewModel(application, preferences) as T
                },
            )[NotesFragmentViewModel::class.java]
        output = File(application.filesDir, "export-after-death").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        store.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        output.deleteRecursively()
    }

    @Ignore("BUG-10-04: the answer of the picker after the app was killed crashes the app")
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
}
