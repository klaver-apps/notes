package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A note deleted forever elsewhere (the main screen of the app in another task, after opening the
 * note from a widget) while it is open in its editor, then edited and saved there: it is written
 * back as the editor shows it, with its id. Deliberate: the editor never loses what the user sees
 * and types (see the report of the iteration 3). The ids are never reused (AUTOINCREMENT): the save
 * can't write over another note.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NoteDeletedWhileEditedTest {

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

    @Test
    fun `a note deleted forever while open in its editor is written back as the editor shows it`() {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { model.setState(0L) }
        model.title = "Open"
        runBlocking { model.saveNote(checkBackupOnSave = false) }
        val id = model.id

        // Deleted forever elsewhere, then a new note written there
        runBlocking { database.getBaseNoteDao().delete(id) }
        val other =
            EditActivityViewModel(application, NotesPreferences.getInstance(application)).run {
                runBlocking { setState(0L) }
                title = "Other"
                runBlocking { saveNote(checkBackupOnSave = false) }
            }
        model.title = "Open, edited"
        runBlocking { model.saveNote(checkBackupOnSave = false) }

        assertNotEquals(id, other)
        val notes = database.getBaseNoteDao().getAll().associate { it.id to it.title }
        assertEquals(mapOf(id to "Open, edited", other to "Other"), notes)
    }
}
