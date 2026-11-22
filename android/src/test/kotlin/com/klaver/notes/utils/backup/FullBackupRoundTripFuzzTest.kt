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
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.flow.first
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
 * A full round trip of the data: notes of every kind with images, files and recordings, labels
 * (used by notes or not, in their order), exported as a ZIP backup ([exportAsZip], with or without
 * password), everything deleted, then the backup imported ([importZip]): the same notes with the
 * same attachments (same contents), the same labels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class FullBackupRoundTripFuzzTest {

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
        workDir = File(application.cacheDir, "round-trip").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        attachmentFolders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        workDir.deleteRecursively()
    }

    private fun attachmentFolders() =
        listOfNotNull(
            application.getCurrentImagesDirectory(),
            application.getCurrentFilesDirectory(),
            application.getCurrentAudioDirectory(),
        )

    /** An attachment written in [folder], with random contents. */
    private fun attachment(random: Random, folder: File, extension: String, mime: String) =
        "${random.nextLong().toULong()}.$extension"
            .let { name ->
                File(folder, name).writeBytes(random.nextBytes(random.nextInt(0, 3000)))
                FileAttachment(name, "original ${randomString(random)}.$extension", mime)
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
            labels = List(random.nextInt(3)) { "L${random.nextInt(6)}" }.distinct(),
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
            images =
                List(random.nextInt(3)) {
                    attachment(
                        random,
                        application.getCurrentImagesDirectory()!!,
                        "jpg",
                        "image/jpeg",
                    )
                },
            files =
                List(random.nextInt(3)) {
                    attachment(
                        random,
                        application.getCurrentFilesDirectory()!!,
                        "pdf",
                        "application/pdf",
                    )
                },
            audios =
                List(random.nextInt(2)) {
                    val name = "${random.nextLong().toULong()}.m4a"
                    File(application.getCurrentAudioDirectory()!!, name)
                        .writeBytes(random.nextBytes(random.nextInt(1, 2000)))
                    Audio(name, random.nextLong(0, 100_000), random.nextLong(0, 4_102_444_800_000))
                },
            reminders = List(random.nextInt(3)) { randomReminder(random).copy(id = it.toLong()) },
            viewMode = NoteViewMode.entries.random(random),
            isPinnedToStatus = random.nextBoolean(),
            // A document: its pages, with their files (the photos, the pages made from them, the
            // PDFs, the texts read)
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

    /** A note as it can be compared after an import: its attachments by contents, not by name. */
    private fun BaseNote.comparable(): String {
        fun contents(folder: File?, name: String) =
            File(folder, name).takeIf { it.exists() }?.readBytes()?.contentHashCode() ?: "missing"
        val images = images.map {
            "${it.originalName} ${it.mimeType} ${contents(application.getCurrentImagesDirectory(), it.localName)}"
        }
        val files = files.map {
            "${it.originalName} ${it.mimeType} ${contents(application.getCurrentFilesDirectory(), it.localName)}"
        }
        val audios = audios.map {
            "${it.duration} ${it.timestamp} ${contents(application.getCurrentAudioDirectory(), it.name)}"
        }
        // The files of the pages by their contents too, and a text by whether it is the text of
        // the page as it is shown
        val pages = pages.map { page ->
            val originals =
                if (page.kind == NotePageKind.PDF) application.getCurrentFilesDirectory()
                else application.getCurrentImagesDirectory()
            page.copy(
                original =
                    page.original?.let {
                        it.copy(localName = "${contents(originals, it.localName)}")
                    },
                processed =
                    page.processed?.let {
                        "${contents(application.getCurrentImagesDirectory(), it)}"
                    },
                text =
                    page.text?.let {
                        it.copy(
                            file = "${contents(application.getCurrentFilesDirectory(), it.file)}",
                            source = if (page.needsText) "to read again" else "read",
                        )
                    },
            )
        }
        return copy(id = 0, images = listOf(), files = listOf(), audios = listOf(), pages = pages)
            .toString() + " images $images files $files audios $audios"
    }

    @Test
    fun `everything exported then imported in an empty app comes back the same`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 6) {
            val random = Random(seed)
            database.clearAllTables()
            val notes = List(random.nextInt(1, 8)) { randomNote(random) }
            val labels =
                (0 until 6).shuffled(random).take(random.nextInt(1, 7)).mapIndexed { order, n ->
                    Label("L$n", order)
                }
            runBlocking {
                notes.forEach { database.getBaseNoteDao().insert(it) }
                database.getLabelDao().insert(labels)
            }
            val expectedNotes = database.getBaseNoteDao().getAll().map { it.comparable() }.sorted()
            val expectedLabels = runBlocking {
                database.getLabelDao().getAll().first()
            }
                .map { it.value to it.order }
            val password = if (random.nextBoolean()) "" else "secret$seed"
            val zip = File(workDir, "backup$seed.zip")
            runBlocking { application.exportAsZip(zip.toUri(), password = password) }

            // Everything deleted, then the backup imported
            database.clearAllTables()
            attachmentFolders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
            runBlocking {
                application.importZip(zip.toUri(), application.getBackupDir(), password, false)
            }

            val importedNotes = database.getBaseNoteDao().getAll().map { it.comparable() }.sorted()
            val importedLabels = runBlocking {
                database.getLabelDao().getAll().first()
            }
                .map { it.value to it.order }
            if (importedNotes != expectedNotes) {
                failures +=
                    "seed $seed: notes\n  " +
                        (expectedNotes - importedNotes.toSet()).joinToString("\n  ") +
                        "\n  became\n  " +
                        (importedNotes - expectedNotes.toSet()).joinToString("\n  ")
            }
            if (importedLabels.toSet() != expectedLabels.toSet()) {
                failures += "seed $seed: labels $expectedLabels became $importedLabels"
            }
            attachmentFolders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}
