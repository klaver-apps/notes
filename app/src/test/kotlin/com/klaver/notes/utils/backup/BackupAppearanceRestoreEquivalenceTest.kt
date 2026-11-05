package com.klaver.notes.utils.backup

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.commons.extensions.baseConfig
import com.klaver.commons.helpers.ACCENT_AMBER
import com.klaver.commons.helpers.ACCENT_CORAL
import com.klaver.commons.helpers.ACCENT_OCEAN
import com.klaver.commons.helpers.ACCENT_SYSTEM
import com.klaver.commons.helpers.THEME_MODE_AUTO
import com.klaver.commons.helpers.THEME_MODE_DARK
import com.klaver.commons.helpers.THEME_MODE_LIGHT
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Since BUG-8-03 the appearance (theme, accent) is written straight into the ZIP of a backup
 * (`addStream`), where the versions before added a file of the cache (`addFile`). Both kinds of
 * backup, with or without password, must restore the same appearance and the same notes; a backup
 * without appearance (older still) leaves the appearance as it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupAppearanceRestoreEquivalenceTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        // Created at the start of the app, before any change of the appearance: created later, in
        // a backup, its migration of a fresh install would set the theme back to automatic, and
        // the result depended on the tests run before in the same JVM
        NotesPreferences.getInstance(application)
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
        workDir = File(application.filesDir, "appearance-equivalence").apply { mkdirs() }
        runBlocking { database.getBaseNoteDao().insert(note("Kept in every backup")) }
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        workDir.deleteRecursively()
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun note(title: String) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "Body",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    /** [zip] as the versions before BUG-8-03 wrote it: the appearance added from a file. */
    private fun asBefore(zip: File, password: String, into: File): File {
        zip.copyTo(into, overwrite = true)
        val zipFile = ZipFile(into, password.takeIf { it.isNotEmpty() }?.toCharArray())
        val json =
            zipFile.getInputStream(zipFile.getFileHeader(APPEARANCE_FILE_NAME)).use {
                it.readBytes()
            }
        zipFile.removeFile(APPEARANCE_FILE_NAME)
        val file = File(workDir, APPEARANCE_FILE_NAME).apply { writeBytes(json) }
        zipFile.addFile(
            file,
            ZipParameters().apply {
                isEncryptFiles = password.isNotEmpty()
                compressionLevel = CompressionLevel.NO_COMPRESSION
                if (isEncryptFiles) encryptionMethod = EncryptionMethod.AES
                fileNameInZip = APPEARANCE_FILE_NAME
            },
        )
        file.delete()
        return into
    }

    private fun withoutAppearance(zip: File, password: String, into: File): File {
        zip.copyTo(into, overwrite = true)
        ZipFile(into, password.takeIf { it.isNotEmpty() }?.toCharArray())
            .removeFile(APPEARANCE_FILE_NAME)
        return into
    }

    /** Restores [zip] with the appearance set to another one first: the appearance after it. */
    private fun restore(zip: File, password: String): Triple<Int, Int, Int> {
        application.baseConfig.themeMode = THEME_MODE_LIGHT
        application.baseConfig.accentChoice = ACCENT_CORAL
        val notesBefore = database.getBaseNoteDao().count()
        runBlocking {
            application.importZip(
                Uri.fromFile(zip),
                application.getBackupDir(),
                password,
                checkDuplicates = false,
            )
        }
        return Triple(
            application.baseConfig.themeMode,
            application.baseConfig.accentChoice,
            database.getBaseNoteDao().count() - notesBefore,
        )
    }

    @Test
    fun `old and new backups restore the same appearance and notes`() {
        val appearances = listOf(THEME_MODE_DARK to ACCENT_OCEAN, THEME_MODE_AUTO to ACCENT_SYSTEM)
        for (password in listOf("", "secret")) {
            for ((theme, accent) in appearances) {
                application.baseConfig.themeMode = theme
                application.baseConfig.accentChoice = accent
                val zip = File(workDir, "new.zip")
                val notes = database.getBaseNoteDao().count()
                runBlocking { application.exportAsZip(zip.toUri(), password = password) }
                val old = asBefore(zip, password, File(workDir, "old.zip"))
                val older = withoutAppearance(zip, password, File(workDir, "older.zip"))
                val case = "password '$password', theme $theme, accent $accent"

                assertEquals(case, Triple(theme, accent, notes), restore(zip, password))
                assertEquals(case, Triple(theme, accent, notes), restore(old, password))
                assertEquals(
                    case,
                    Triple(THEME_MODE_LIGHT, ACCENT_CORAL, notes),
                    restore(older, password),
                )
            }
        }
    }

    /**
     * BUG-9-05: the backup on note save is full (exportAsZip, with the appearance of now) when the
     * attachments of the note changed, else partial: the previous backup, with the database and the
     * files of the note written over it. The partial one keeps the appearance of the previous
     * backup: after a change of theme, every backup made while editing texts restores the theme of
     * before, where a full backup of the same moment restores the new one.
     */
    @Test
    fun `a partial backup on save holds the same appearance as a full one`() {
        val preferences = NotesPreferences.getInstance(application)
        val folder = preferences.backupsFolder.value
        application.baseConfig.themeMode = THEME_MODE_DARK
        application.baseConfig.accentChoice = ACCENT_OCEAN
        runBlocking { application.autoBackupOnSave(folder, "", null) }
        // The theme changed in Settings, then a note edited (text only): a partial backup
        application.baseConfig.themeMode = THEME_MODE_LIGHT
        application.baseConfig.accentChoice = ACCENT_AMBER
        val note = runBlocking {
            val edited = note("Edited after the change of theme")
            edited.copy(id = database.getBaseNoteDao().insert(edited))
        }
        runBlocking { application.autoBackupOnSave(folder, "", note) }

        val zip =
            ZipFile(File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip"))
        val json =
            zip.getInputStream(zip.getFileHeader(APPEARANCE_FILE_NAME)).use {
                JSONObject(it.bufferedReader().readText())
            }
        assertEquals(
            "database in the backup",
            true,
            zip.getFileHeader(NotesDatabase.DATABASE_NAME) != null,
        )
        assertEquals(
            THEME_MODE_LIGHT to ACCENT_AMBER,
            json.getInt(NotesPreferences.THEME_MODE_KEY) to
                json.getInt(NotesPreferences.ACCENT_CHOICE_KEY),
        )
    }
}
