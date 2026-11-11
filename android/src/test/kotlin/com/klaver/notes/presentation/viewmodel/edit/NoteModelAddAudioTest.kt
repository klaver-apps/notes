package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.content.ContextWrapper
import android.os.Environment
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.importAudio
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getTempAudioFile
import io.mockk.coEvery
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.util.Collections
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * BUG-9-04: once a recording ends, the editor adds it ([NoteModel.addAudio]): the recording
 * ("Temp.m4a" of the external cache) is copied to the audios, then read for its duration, in a
 * coroutine of the view model without any exception handler. A recording missing (the cache cleared
 * from the system settings while recording, external storage gone) or unreadable makes the
 * coroutine fail, which crashes the app (uncaught exception of a thread of [Dispatchers.IO]), and
 * the note being edited loses what was not saved yet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NoteModelAddAudioTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val uncaught: MutableList<Throwable> = Collections.synchronizedList(mutableListOf())

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        // On Android, an uncaught exception kills the app
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaught += throwable }
    }

    @After
    fun tearDown() {
        unmockkAll()
        application.getTempAudioFile().delete()
        application.getCurrentAudioDirectory()?.listFiles()?.forEach { it.delete() }
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    @Test
    fun `a recording missing is not added, without crash`() {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { model.setState(0L) }
        application.getTempAudioFile().delete()
        assertFalse(application.getTempAudioFile().exists())

        model.addAudio()
        // The adding is done on Dispatchers.IO: generous wait
        val until = System.currentTimeMillis() + 5_000
        while (uncaught.isEmpty() && System.currentTimeMillis() < until) {
            Thread.sleep(20)
        }

        assertEquals("uncaught (crash): $uncaught", emptyList<Throwable>(), uncaught.toList())
        assertEquals(emptyList<Any>(), model.audios.value)
        assertEquals(
            "file left in the audios",
            emptyList<String>(),
            application.getCurrentAudioDirectory()?.list()?.toList() ?: emptyList<String>(),
        )
    }

    /**
     * BUG-10-07: the editor closed (its model cleared) while a recording is added, just after the
     * copy to the audios: the recording ("Temp.m4a") was deleted, then the coroutine, cancelled,
     * stopped before the note had its copy. The copy stayed without a note, the recording was lost.
     */
    @Test
    fun `a recording added while the editor closes stays in the note`() {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        val dao = database.getBaseNoteDao()
        val id = runBlocking { dao.insert(createBaseNote(type = Type.NOTE, body = "Réunion")) }
        runBlocking { model.setState(id) }
        application.getTempAudioFile().apply { parentFile!!.mkdirs() }.writeText("a recording")
        mockkStatic("com.klaver.notes.utils.backup.ImportExtensionsKt")
        coEvery { any<ContextWrapper>().importAudio(any(), any()) } coAnswers
            {
                val audio = callOriginal()
                // The editor closed right after the copy
                model.viewModelScope.cancel()
                audio
            }

        model.addAudio()
        val until = System.currentTimeMillis() + 5_000
        while (dao.get(id)!!.audios.isEmpty() && System.currentTimeMillis() < until) {
            Thread.sleep(20)
        }

        assertEquals("uncaught (crash): $uncaught", emptyList<Throwable>(), uncaught.toList())
        val audios = dao.get(id)!!.audios
        assertEquals("recording lost: not in the note", 1, audios.size)
        assertEquals(
            "a recording",
            File(application.getCurrentAudioDirectory(), audios.single().name).readText(),
        )
        assertFalse("recording left", application.getTempAudioFile().exists())
    }
}
