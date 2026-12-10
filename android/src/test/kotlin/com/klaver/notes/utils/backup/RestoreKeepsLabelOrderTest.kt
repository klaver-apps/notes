package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Label
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * A restored backup keeps the order of its labels (22b, L4 of `archive/document-scanning`): the
 * Pixel 7 made anew and given its own backup back showed its labels in another order. The labels
 * were read from the backup in the order of their rows, not in their own order, and numbered again
 * in that order.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class RestoreKeepsLabelOrderTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        workDir = File(application.cacheDir, "restore-label-order").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        workDir.deleteRecursively()
    }

    private fun labels() = runBlocking { database.getLabelDao().getArrayOfAll().toList() }

    private fun backUp(): File {
        val zip = File(workDir, "backup-${workDir.list().orEmpty().size}.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        return zip
    }

    private fun restore(zip: File) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", true)
    }

    @Test
    fun `a phone made anew gets its labels back in their order`() {
        // Made in this order, then put in another one (as "Edit labels" does)
        runBlocking {
            database
                .getLabelDao()
                .insert(listOf(Label("Courses", 0), Label("Travail", 2), Label("Idées", 1)))
        }
        val shown = labels()
        assertEquals(listOf("Travail", "Idées", "Courses"), shown)
        val zip = backUp()

        database.clearAllTables()
        restore(zip)

        assertEquals(shown, labels())
    }

    @Test
    fun `the labels of a backup come before those of the phone, in their order`() {
        runBlocking {
            database
                .getLabelDao()
                .insert(listOf(Label("Courses", 0), Label("Travail", 2), Label("Idées", 1)))
        }
        val zip = backUp()
        database.clearAllTables()
        runBlocking { database.getLabelDao().insert(Label("Voyage", 0)) }

        restore(zip)

        assertEquals(listOf("Travail", "Idées", "Courses", "Voyage"), labels())
    }
}
