package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomItem
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomReminder
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomSpan
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomString
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import java.io.RandomAccessFile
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
 * Fuzzing of the backups: random notes exported to a ZIP (with or without password) and read or
 * imported back unchanged, a truncated or corrupted backup never imported halfway.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupFuzzTest {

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
        workDir = File(application.cacheDir, "backup-fuzz").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun randomNote(random: Random): BaseNote {
        val type = Type.entries.random(random)
        // (a document has a text, as a note)
        val body = if (type != Type.LIST) randomString(random, 300) else ""
        return BaseNote(
            id = 0,
            type = type,
            folder = Folder.entries.random(random),
            color = listOf(BaseNote.COLOR_DEFAULT, "#FFAA00", "#2196F3").random(random),
            title = randomString(random),
            pinned = random.nextBoolean(),
            timestamp = random.nextLong(0, 4_102_444_800_000),
            modifiedTimestamp = random.nextLong(0, 4_102_444_800_000),
            labels = List(random.nextInt(3)) { randomString(random).ifEmpty { "x" } }.distinct(),
            body = body,
            spans =
                if (body.isEmpty()) listOf()
                else
                    List(random.nextInt(3)) {
                        randomSpan(random).let { span ->
                            val start = random.nextInt(body.length)
                            span.copy(start = start, end = random.nextInt(start, body.length + 1))
                        }
                    },
            items =
                if (type == Type.LIST) List(random.nextInt(6)) { randomItem(random) } else listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = List(random.nextInt(3)) { randomReminder(random).copy(id = it.toLong()) },
            viewMode = NoteViewMode.entries.random(random),
            isPinnedToStatus = random.nextBoolean(),
            // A document: its pages, with their files (restored under their names in an app
            // that has neither the document nor the files)
            pages =
                if (type == Type.DOCUMENT) {
                    randomPages(
                        random,
                        application.getCurrentImagesDirectory()!!,
                        application.getCurrentFilesDirectory()!!,
                    )
                } else listOf(),
        )
    }

    private fun clearAttachments() =
        listOfNotNull(
                application.getCurrentImagesDirectory(),
                application.getCurrentFilesDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun BaseNote.comparable() = copy(id = 0)

    private fun exportTo(name: String, password: String): File {
        val zip = File(workDir, name)
        runBlocking { application.exportAsZip(zip.toUri(), password = password) }
        return zip
    }

    private fun readBackup(zip: File, password: String): List<BaseNote> {
        val out = File(workDir, "extracted").apply { deleteRecursively() }
        ZipFile(zip, password.takeIf { it.isNotEmpty() }?.toCharArray())
            .extractFile(NotesDatabase.DATABASE_NAME, out.path)
        return application.readBaseNotes(File(out, NotesDatabase.DATABASE_NAME)).baseNotes
    }

    @Test
    fun `exported notes are read back unchanged`() {
        for (seed in 0 until 15) {
            val random = Random(seed)
            database.clearAllTables()
            val notes = List(random.nextInt(1, 12)) { randomNote(random) }
            runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
            val password = if (random.nextBoolean()) "" else randomString(random).ifBlank { "pw" }

            val backup = readBackup(exportTo("seed$seed.zip", password), password)

            assertEquals("seed $seed", notes.size, backup.size)
            notes.zip(backup).forEach { (note, read) ->
                BaseNote::class
                    .java
                    .declaredFields
                    .filter {
                        it.name != "id" && !java.lang.reflect.Modifier.isStatic(it.modifiers)
                    }
                    .forEach { field ->
                        field.isAccessible = true
                        assertEquals(
                            "seed $seed (password '$password'): ${field.name}",
                            field.get(note),
                            field.get(read),
                        )
                    }
            }
        }
    }

    @Test
    fun `imported backup holds the exported notes`() {
        for (seed in 0 until 3) {
            val random = Random(seed)
            database.clearAllTables()
            val notes = List(random.nextInt(1, 8)) { randomNote(random) }
            runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
            val zip = exportTo("import$seed.zip", "")
            database.clearAllTables()
            clearAttachments()

            runBlocking {
                application.importZip(zip.toUri(), application.getBackupDir(), "", false)
            }

            val imported = database.getBaseNoteDao().getAll().map { it.comparable() }
            assertEquals("seed $seed", notes.map { it.comparable() }.toSet(), imported.toSet())
        }
    }

    @Test
    fun `a corrupted backup imports at most its notes`() {
        val random = Random(7)
        val notes = List(6) { randomNote(random) }
        runBlocking { notes.forEach { database.getBaseNoteDao().insert(it) } }
        val zip = exportTo("valid.zip", "")
        val existing = database.getBaseNoteDao().count()
        for (seed in 0 until 12) {
            val corrupted = File(workDir, "corrupted$seed.zip")
            zip.copyTo(corrupted, overwrite = true)
            val seeded = Random(seed)
            RandomAccessFile(corrupted, "rw").use { file ->
                if (seeded.nextBoolean()) {
                    file.setLength(seeded.nextLong(0, file.length()))
                } else {
                    repeat(20) {
                        file.seek(seeded.nextLong(0, file.length()))
                        file.write(seeded.nextInt(256))
                    }
                }
            }
            val before = database.getBaseNoteDao().count()
            try {
                runBlocking {
                    application.importZip(corrupted.toUri(), application.getBackupDir(), "", false)
                }
            } catch (e: Exception) {
                // Refused: fine, as long as nothing was imported
            }
            val after = database.getBaseNoteDao().count()
            assertTrue(
                "seed $seed: ${after - before} notes imported",
                after - before in 0..existing,
            )
        }
    }

    @Test
    fun `a truncated periodic backup does not push out a valid one`() {
        val preferences = NotesPreferences.getInstance(application)
        preferences.periodicBackups.save(PeriodicBackup(periodInDays = 1, maxBackups = 2))
        runBlocking { database.getBaseNoteDao().insert(randomNote(Random(1))) }
        val folder = application.getExternalBackupsDirectory()
        runBlocking { application.createBackup() }
        val valid = File(folder, "${PERIODIC_BACKUP_FILE_PREFIX}2020-01-01_00_00_00_000.zip")
        folder
            .listFiles()!!
            .single { it.name.startsWith(PERIODIC_BACKUP_FILE_PREFIX) }
            .renameTo(valid)
        // Killed while the next one was written
        val truncated = File(folder, "${PERIODIC_BACKUP_FILE_PREFIX}2021-01-01_00_00_00_000.zip")
        valid.copyTo(truncated)
        RandomAccessFile(truncated, "rw").use { it.setLength(it.length() / 2) }

        runBlocking { application.createBackup() }

        val kept = folder.listFiles()!!.filter { it.name.startsWith(PERIODIC_BACKUP_FILE_PREFIX) }
        val readable = kept.filter {
            runCatching { ZipFile(it).fileHeaders.isNotEmpty() }.getOrDefault(false) &&
                ZipFile(it).isValidZipFile
        }
        assertEquals("kept: ${kept.map { it.name }}", 2, readable.size)
    }

    @Test
    fun `a note with a NUL character is read back whole`() {
        val note =
            randomNote(Random(2))
                .copy(type = Type.NOTE, body = "before\u0000after", spans = listOf())
        runBlocking { database.getBaseNoteDao().insert(note) }

        val backup = readBackup(exportTo("nul.zip", ""), "")

        assertEquals("before\u0000after", backup.single().body)
    }
}
