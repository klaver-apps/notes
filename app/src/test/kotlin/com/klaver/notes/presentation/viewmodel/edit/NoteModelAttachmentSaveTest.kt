package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import io.mockk.coEvery
import io.mockk.spyk
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-2-11: a save of the note ([NoteModel.saveNote], the auto-save while editing or the save when
 * leaving) read the attachments, then wrote the whole note. A file added in between (its import
 * finished and written to the database by [NoteModel.addFiles]) was written over with the former
 * list: the note lost it in the database, its file left behind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NoteModelAttachmentSaveTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private fun NoteModel.setDao(dao: BaseNoteDao) {
        NoteModel::class.java.getDeclaredField("baseNoteDao").apply {
            isAccessible = true
            set(this@setDao, dao)
        }
    }

    private fun filesInDatabase(id: Long) =
        database.getBaseNoteDao().get(id)!!.files.map { it.localName }

    @Test
    fun `a file added while the note is saved stays in the note`() {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { model.setState(0L) }
        val id = model.id
        val document =
            File(application.cacheDir, "letter.pdf").apply { writeText("%PDF-1.4 letter") }
        val dao = spyk(database.getBaseNoteDao())
        var interleaved = false
        // The save is written just after the file was added
        coEvery { dao.insert(any<BaseNote>()) } coAnswers
            {
                if (!interleaved) {
                    interleaved = true
                    model.addFiles(arrayOf(Uri.fromFile(document)))
                    // The import of the file and its writing to the database, if they can run
                    val until = System.currentTimeMillis() + 2_000
                    while (filesInDatabase(id).isEmpty() && System.currentTimeMillis() < until) {
                        Thread.sleep(10)
                    }
                }
                callOriginal()
            }
        model.setDao(dao)
        model.title = "Title"

        runBlocking { model.saveNote(checkBackupOnSave = false) }
        // The adding of the file finished
        val until = System.currentTimeMillis() + 5_000
        while (model.files.value.isEmpty() && System.currentTimeMillis() < until) {
            Thread.sleep(10)
        }
        Thread.sleep(200)

        assertEquals("file not added: ${model.eventBus.value}", 1, model.files.value.size)
        assertEquals(model.files.value.map { it.localName }, filesInDatabase(id))
    }
}
