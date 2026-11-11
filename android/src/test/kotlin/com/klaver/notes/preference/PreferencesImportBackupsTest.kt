package com.klaver.notes.preference

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.PERIODIC_BACKUP_FILE_PREFIX
import com.klaver.notes.utils.backup.createBackup
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Settings imported from a file (Réglages › Importer) with numbers out of the bounds the settings
 * screen allows, then a periodic backup: the rotation of the backups must keep the new one, and
 * never delete every backup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class PreferencesImportBackupsTest {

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
        Room.databaseBuilder(application, NotesDatabase::class.java, NotesDatabase.DATABASE_NAME)
            .allowMainThreadQueries()
            .build()
            .also { NotesDatabase.postInstance(it) }
            .getBaseNoteDao()
            .let { dao -> runBlocking { dao.insert(note()) } }
        folder = application.getExternalBackupsDirectory()
        folder.listFiles()?.forEach { it.deleteRecursively() }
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

    private fun import(json: String) {
        val file = File(application.cacheDir, "preferences.json").apply { writeText(json) }
        preferences.import(application, file.toUri())
    }

    private fun backups() =
        folder.listFiles()!!.filter { it.name.startsWith(PERIODIC_BACKUP_FILE_PREFIX) }

    @Test
    fun `backups to keep within the bounds keep that many backups`() {
        for (maxBackups in PeriodicBackup.BACKUP_MAX_MIN..PeriodicBackup.BACKUP_MAX_MAX step 3) {
            folder.listFiles()?.forEach { it.delete() }
            import(
                """{"preferencesSchemaId":4,"autoBackupPeriodDays":1,"maxBackups":$maxBackups}"""
            )
            repeat(maxBackups + 1) {
                runBlocking { application.createBackup() }
                // Distinct names (to the millisecond)
                Thread.sleep(2)
            }
            assertEquals("maxBackups $maxBackups", maxBackups, backups().size)
        }
    }

    // BUG-4-05

    @Test
    fun `imported backups to keep out of the bounds never delete every backup`() {
        val failures = mutableListOf<String>()
        for (maxBackups in listOf(0, -1, -100)) {
            folder.listFiles()?.forEach { it.delete() }
            runBlocking { application.createBackup() }
            import(
                """{"preferencesSchemaId":4,"autoBackupPeriodDays":1,"maxBackups":$maxBackups}"""
            )
            Thread.sleep(2)
            runBlocking { application.createBackup() }
            if (backups().isEmpty()) failures += "maxBackups $maxBackups: no backup left"
            val kept = preferences.periodicBackups.value.maxBackups
            if (kept < PeriodicBackup.BACKUP_MAX_MIN)
                failures += "maxBackups $maxBackups kept: $kept"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `imported numbers out of their bounds are stored and read within them`() {
        import(
            """{"preferencesSchemaId":4,"autoBackupPeriodDays":400,"maxBackups":0,""" +
                """"maxLabelsInNavigation":-3}"""
        )
        val stored = androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
        assertEquals(
            PeriodicBackup.BACKUP_PERIOD_DAYS_MAX,
            stored.getInt("autoBackupPeriodDays", -1),
        )
        assertEquals(PeriodicBackup.BACKUP_MAX_MIN, stored.getInt("maxBackups", -1))
        assertEquals(0, stored.getInt("maxLabelsInNavigation", -1))

        import("""{"preferencesSchemaId":4,"autoBackupPeriodDays":-5,"maxBackups":50}""")
        assertEquals(0, stored.getInt("autoBackupPeriodDays", -1))
        assertEquals(PeriodicBackup.BACKUP_MAX_MAX, stored.getInt("maxBackups", -1))

        // Stored out of the bounds by an older version: read within them
        stored
            .edit()
            .putInt("autoBackupPeriodDays", -2)
            .putInt("maxBackups", -1)
            .putInt("maxLabelsInNavigation", 100_000)
            .commit()
        NotesPreferences.clearInstance()
        val read = NotesPreferences.getInstance(application)
        assertEquals(PeriodicBackup(0, PeriodicBackup.BACKUP_MAX_MIN), read.periodicBackups.value)
        assertEquals(read.maxLabels.max, read.maxLabels.value)
    }

    @Test
    fun `the rotation keeps the backup it has just written whatever the names of the others`() {
        import("""{"preferencesSchemaId":4,"autoBackupPeriodDays":1,"maxBackups":1}""")
        runBlocking { application.createBackup() }
        // A complete backup whose name sorts after the next one (clock set back since)
        val future = File(folder, "${PERIODIC_BACKUP_FILE_PREFIX}2999-01-01_00_00_00_000.zip")
        backups().single().copyTo(future)
        Thread.sleep(2)
        runBlocking { application.createBackup() }
        val left = backups()
        assertEquals(left.map { it.name }.toString(), 1, left.size)
        assertTrue(left.single().name != future.name)
    }
}
