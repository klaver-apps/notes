package com.klaver.notes.utils.backup

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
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
import io.mockk.every
import io.mockk.mockk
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

    @Test
    fun `a backup cut short exactly at the end of an attached ZIP is incomplete`() {
        val document =
            ByteArrayOutputStream().use { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("content.xml"))
                    zip.write("<document/>".toByteArray())
                    zip.closeEntry()
                }
                bytes.toByteArray()
            }
        File(application.getCurrentFilesDirectory(), "letter.odt").writeBytes(document)
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    note(
                        files =
                            listOf(
                                FileAttachment(
                                    "letter.odt",
                                    "letter.odt",
                                    "application/vnd.oasis.opendocument.text",
                                )
                            )
                    )
                )
        }
        val backup = validBackup()
        val cut =
            File(folder, name(1)).apply {
                writeBytes(backup.copyOf(backup.indexOf(document) + document.size))
            }
        val whole = File(folder, name(2)).apply { writeBytes(backup) }

        assertEquals(false, application.isCompleteZip(DocumentFile.fromFile(cut)))
        assertEquals(true, application.isCompleteZip(DocumentFile.fromFile(whole)))
    }

    // BUG-2-10

    /** A document of a provider that gives [length] as its size, whatever its real size. */
    private fun documentWithLength(file: File, length: Long): DocumentFile =
        mockk<DocumentFile> {
            every { uri } returns Uri.fromFile(file)
            every { length() } returns length
        }

    @Test
    fun `a whole backup whose provider gives no size or an outdated one is complete`() {
        runBlocking { database.getBaseNoteDao().insert(note()) }
        val backup = File(folder, name(1)).apply { writeBytes(validBackup()) }

        for (length in listOf(0L, backup.length() - 100, backup.length() + 100, 10L)) {
            assertEquals(
                "size given: $length",
                true,
                application.isCompleteZip(documentWithLength(backup, length)),
            )
        }
    }

    @Test
    fun `a backup cut short whose provider gives no size is incomplete`() {
        runBlocking { database.getBaseNoteDao().insert(note()) }
        val bytes = validBackup()
        val cut = File(folder, name(1)).apply { writeBytes(bytes.copyOf(bytes.size - 10)) }
        val empty = File(folder, name(2)).apply { writeBytes(ByteArray(0)) }

        assertEquals(false, application.isCompleteZip(documentWithLength(cut, 0L)))
        assertEquals(false, application.isCompleteZip(documentWithLength(empty, 0L)))
    }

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

    // Iteration 5: the rotation keeping the backup just written, with the earlier fixes

    /**
     * Fuzz: a number of backups to keep stored as it is (an older version imported it out of its
     * bounds: -3, 0, 50), previous backups valid, cut short, empty, cut short just after an
     * attached ZIP, or named after the new one (clock set back). The new backup is always kept, the
     * backups cut short or empty are deleted, and the newest valid ones by name are kept up to the
     * number to keep, within its bounds.
     */
    @Test
    fun `the rotation with stored numbers out of bounds and every kind of previous backup`() {
        val document =
            ByteArrayOutputStream().use { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("content.xml"))
                    zip.write("<document/>".toByteArray())
                    zip.closeEntry()
                }
                bytes.toByteArray()
            }
        File(application.getCurrentFilesDirectory(), "letter.odt").writeBytes(document)
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    note(
                        files =
                            listOf(
                                FileAttachment(
                                    "letter.odt",
                                    "letter.odt",
                                    "application/vnd.oasis.opendocument.text",
                                )
                            )
                    )
                )
        }
        val backup = validBackup()
        val documentEnd = backup.indexOf(document) + document.size
        val failures = mutableListOf<String>()
        for (seed in 0 until 40) {
            val random = Random(seed)
            folder.listFiles()?.forEach { it.delete() }
            val stored = listOf(-3, 0, 1, 2, 3, 5, 10, 50).random(random)
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
                .edit()
                .putInt("periodInDays", 1)
                .putInt("maxBackups", stored)
                .commit()
            NotesPreferences.clearInstance()
            val bounded =
                stored.coerceIn(PeriodicBackup.BACKUP_MAX_MIN, PeriodicBackup.BACKUP_MAX_MAX)
            val previous =
                List(random.nextInt(8)) { index ->
                    val bytes =
                        when (random.nextInt(5)) {
                            0 -> ByteArray(0)
                            1 -> backup.copyOf(random.nextInt(1, backup.size))
                            2 -> backup.copyOf(documentEnd + random.nextInt(0, 20))
                            else -> backup
                        }
                    // Some named in the future: written before the clock was set back
                    val name =
                        if (random.nextInt(4) == 0)
                            "${PERIODIC_BACKUP_FILE_PREFIX}2999-01-${"%02d".format(index + 1)}_00_00_00_000.zip"
                        else name(index + 1)
                    File(folder, name).apply { writeBytes(bytes) }
                }
            val validNames = previous.filter { it.isReadableZip() }.map { it.name }
            val description =
                "seed $seed, stored $stored: " +
                    previous.joinToString { "${it.name.takeLast(30)} ${it.length()}" }

            runBlocking { application.createBackup() }

            val left = backups()
            val newOnes = left.filter { it.name !in previous.map { file -> file.name } }
            val expectedKept = validNames.sortedDescending().take(bounded - 1).toSet()
            val kept = (left - newOnes.toSet()).map { it.name }.toSet()
            when {
                newOnes.size != 1 || !newOnes.single().isReadableZip() ->
                    failures += "$description: new backups $newOnes"
                !left.all { it.isReadableZip() } ->
                    failures +=
                        "$description: left cut short ${left.filter { !it.isReadableZip() }}"
                kept != expectedKept ->
                    failures += "$description: kept $kept, expected $expectedKept"
            }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
