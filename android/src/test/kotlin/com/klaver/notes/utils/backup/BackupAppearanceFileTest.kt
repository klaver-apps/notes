package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.commons.extensions.baseConfig
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.json.JSONObject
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
 * BUG-8-03: every backup wrote the theme and the accent to the same file of the cache,
 * "appearance.json", added it to its ZIP, then deleted it. The backups can run at the same time
 * (periodic backup, backup on note save, export from Settings: each one has its own lock, or none):
 * one deleted or emptied the file of the other, which then failed ("does not exist", error
 * notification, no backup) or saved an empty appearance.
 *
 * The file of another backup is stood for by a file of that name in the cache: an export must not
 * touch it. The appearance is written in the ZIP itself, readable with or without password.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupAppearanceFileTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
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
        workDir = File(application.filesDir, "appearance-backup").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        workDir.deleteRecursively()
        File(application.cacheDir, APPEARANCE_FILE_NAME).delete()
    }

    private fun export(password: String) {
        val anotherBackup = File(application.cacheDir, APPEARANCE_FILE_NAME)
        anotherBackup.writeText("""{"of":"another backup, being added to its ZIP"}""")
        val zip = File(workDir, "backup-${password.length}.zip")

        runBlocking { application.exportAsZip(zip.toUri(), password = password) }

        assertTrue("the file of another backup deleted", anotherBackup.exists())
        assertEquals(
            """{"of":"another backup, being added to its ZIP"}""",
            anotherBackup.readText(),
        )
        val zipFile = ZipFile(zip, password.takeIf { it.isNotEmpty() }?.toCharArray())
        val header = zipFile.getFileHeader(APPEARANCE_FILE_NAME)!!
        val appearance =
            zipFile.getInputStream(header).use { JSONObject(it.bufferedReader().readText()) }
        assertEquals(
            application.baseConfig.themeMode,
            appearance.getInt(NotesPreferences.THEME_MODE_KEY),
        )
        assertEquals(
            application.baseConfig.accentChoice,
            appearance.getInt(NotesPreferences.ACCENT_CHOICE_KEY),
        )
    }

    @Test
    fun `a backup leaves the files of another backup alone, without password`() {
        export(password = "")
    }

    @Test
    fun `a backup leaves the files of another backup alone, with a password`() {
        export(password = "secret")
    }
}
