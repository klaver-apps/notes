package com.klaver.notes.utils.backup

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.os.Environment
import androidx.core.content.getSystemService
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * A backup cancelled while it runs (its work stopped by WorkManager, its scope cancelled) is not a
 * failure: no notification "Auto backup failed", no backup left half written, and the cancellation
 * goes on to the caller (log of the Pixel 9a: "The copy of the database could not be prepared for
 * the backup", caused by "Job was cancelled", and a backup made a few seconds later).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupCancelledTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var folder: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        val database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        runBlocking { database.getBaseNoteDao().insert(note()) }
        folder = application.getExternalBackupsDirectory()
        // A real failure would be notified
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        folder.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun note() =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Title",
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

    private val notifications
        get() = shadowOf(application.getSystemService<NotificationManager>()).allNotifications

    /** What [backup] throws when the coroutine that runs it is cancelled as it starts. */
    private fun cancelled(backup: suspend () -> Unit): Throwable? = runBlocking {
        var thrown: Throwable? = null
        launch(Dispatchers.IO) {
                // Cancelled before it starts: the backup stops at its first suspension
                coroutineContext.job.cancel()
                thrown = runCatching { backup() }.exceptionOrNull()
            }
            .join()
        thrown
    }

    private fun assertCancelledQuietly(thrown: Throwable?) {
        assertEquals("no notification of a failed backup", 0, notifications.size)
        assertTrue(
            "the cancellation goes on to the caller: $thrown",
            thrown is CancellationException,
        )
        assertEquals(
            "no backup left half written",
            listOf<String>(),
            folder.listFiles()!!.map { it.name }.filter { it.endsWith(".zip") },
        )
    }

    @Test
    fun `a periodic backup cancelled is not notified as failed`() {
        assertCancelledQuietly(cancelled { application.createBackup() })
    }

    @Test
    fun `a backup on save cancelled is not notified as failed`() {
        val path = preferences.backupsFolder.value
        assertCancelledQuietly(cancelled { application.autoBackupOnSave(path, "", null) })
    }

    @Test
    fun `a periodic backup that runs to its end is made`() {
        runBlocking { application.createBackup() }
        assertEquals(0, notifications.size)
        assertEquals(
            1,
            folder.listFiles()!!.count {
                it.name.startsWith(PERIODIC_BACKUP_FILE_PREFIX) && it.name.endsWith(".zip")
            },
        )
    }
}
