package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * Fuzzing of the rotation of the periodic backups ([createBackup]): random previous backups, valid,
 * cut short at a random length (the app killed while writing them) or empty, and a random number of
 * backups to keep. A valid backup is never deleted while fewer than that number of newer valid ones
 * exist, every backup cut short is deleted, and the new one is there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupRotationFuzzTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase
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
        database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        folder = application.getExternalBackupsDirectory()
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        folder.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun note(files: List<FileAttachment> = listOf()) =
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
            files,
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun backups() =
        folder.listFiles()!!.filter { it.name.startsWith(PERIODIC_BACKUP_FILE_PREFIX) }

    private fun File.isReadableZip() = runCatching {
        ZipFile(this).let { it.isValidZipFile && it.fileHeaders.isNotEmpty() }
    }
        .getOrDefault(false)

    /** A valid backup of the current notes, made by the app. */
    private fun validBackup(): ByteArray {
        folder.listFiles()?.forEach { it.delete() }
        runBlocking { application.createBackup() }
        return backups().single().readBytes().also { backups().single().delete() }
    }

    private fun name(day: Int) =
        "${PERIODIC_BACKUP_FILE_PREFIX}2020-01-${"%02d".format(day)}_00_00_00_000.zip"

    // BUG-2-05

    @Ignore(
        "BUG-2-05: a backup cut short just after an attachment that is itself a ZIP (docx, odt, zip) is taken as complete"
    )
    @Test
    fun `a backup cut short after an attached ZIP does not push out a valid one`() {
        preferences.periodicBackups.save(PeriodicBackup(periodInDays = 1, maxBackups = 2))
        // A document attached to the note: an office document is a ZIP
        val document =
            ByteArrayOutputStream().use { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("word/document.xml"))
                    zip.write("<document/>".toByteArray())
                    zip.closeEntry()
                }
                bytes.toByteArray()
            }
        File(application.getCurrentFilesDirectory(), "letter.docx").writeBytes(document)
        val docx = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(note(files = listOf(FileAttachment("letter.docx", "letter.docx", docx))))
        }
        val backup = validBackup()
        File(folder, name(1)).writeBytes(backup)
        // Killed while the next one was written: cut short a few bytes after the attached document
        val documentEnd = backup.indexOf(document) + document.size
        assertTrue(documentEnd > document.size)
        File(folder, name(2)).writeBytes(backup.copyOf(documentEnd + 10))

        runBlocking { application.createBackup() }

        val readable = backups().filter { it.isReadableZip() }
        assertEquals("kept: ${backups().map { it.name }}", 2, readable.size)
    }

    private fun ByteArray.indexOf(part: ByteArray): Int =
        (0..size - part.size).first { start -> part.indices.all { this[start + it] == part[it] } }

    // Fuzzing

    @Test
    fun `the rotation never deletes a valid backup it should keep`() {
        runBlocking { database.getBaseNoteDao().insert(note()) }
        val backup = validBackup()
        var cases = 0
        for (seed in 0 until 40) {
            val random = Random(seed)
            folder.listFiles()?.forEach { it.delete() }
            val maxBackups = 1 + random.nextInt(4)
            preferences.periodicBackups.save(PeriodicBackup(periodInDays = 1, maxBackups))
            // Older first, by day; none, some or all valid
            val previous =
                List(random.nextInt(6)) { index ->
                    val bytes =
                        when (random.nextInt(4)) {
                            0 -> ByteArray(0)
                            1 -> backup.copyOf(random.nextInt(1, backup.size))
                            else -> backup
                        }
                    File(folder, name(index + 1)).apply { writeBytes(bytes) }
                }
            val validNames = previous.filter { it.isReadableZip() }.map { it.name }
            val description =
                "seed $seed, keeping $maxBackups: " +
                    previous.joinToString { "${it.name.takeLast(30)} ${it.length()}" }

            runBlocking { application.createBackup() }

            val left = backups()
            val newOnes = left.filter { it.name !in previous.map { file -> file.name } }
            assertEquals("$description: new backup", 1, newOnes.size)
            assertTrue("$description: new backup unreadable", newOnes.single().isReadableZip())
            assertTrue(
                "$description: backups cut short left: ${left.filter { !it.isReadableZip() }}",
                left.all { it.isReadableZip() },
            )
            val expectedKept = validNames.sortedDescending().take(maxBackups - 1).toSet()
            assertEquals(
                "$description: previous valid backups kept",
                expectedKept,
                (left - newOnes.toSet()).map { it.name }.toSet(),
            )
            cases++
        }
        assertEquals(40, cases)
    }
}
