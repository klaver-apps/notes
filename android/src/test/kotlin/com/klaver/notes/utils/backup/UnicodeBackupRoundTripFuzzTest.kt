package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.hasLoneSurrogate
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.randomNote
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.visible
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.toBaseNote
import com.klaver.notes.data.model.toJson
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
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
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowEnvironment

/**
 * Random Unicode in every text of the notes (lone surrogates, NUL, control characters, separators,
 * noncharacters, emoji, JSON escapes), through the whole export and import: the ZIP backup (the
 * database file copied, read back by [readBaseNotes], which reads the text of a note as bytes), and
 * a note exported alone as JSON (another serializer, written as a file in UTF-8).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class UnicodeBackupRoundTripFuzzTest {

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
        workDir = File(application.cacheDir, "unicode-round-trip").apply { mkdirs() }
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
        )

    /** A note of [randomNote], with real attachments (named by the app) and no recording. */
    private fun note(random: Random): BaseNote {
        fun attachment(folder: File, original: FileAttachment) =
            "${random.nextLong().toULong()}.bin"
                .let { name ->
                    File(folder, name).writeBytes(random.nextBytes(random.nextInt(1, 500)))
                    FileAttachment(name, original.originalName, "application/octet-stream")
                }
        val note = randomNote(random, RESTORED_TYPES)
        return note.copy(
            images = note.images.map { attachment(application.getCurrentImagesDirectory()!!, it) },
            files = note.files.map { attachment(application.getCurrentFilesDirectory()!!, it) },
            audios = listOf(),
        )
    }

    /** A note as it can be compared after an import: its attachments by contents, not by name. */
    private fun BaseNote.comparable(): String {
        fun contents(folder: File?, name: String) =
            File(folder, name).takeIf { it.exists() }?.readBytes()?.contentHashCode() ?: "missing"
        val images = images.map {
            "${it.originalName} ${contents(application.getCurrentImagesDirectory(), it.localName)}"
        }
        val files = files.map {
            "${it.originalName} ${contents(application.getCurrentFilesDirectory(), it.localName)}"
        }
        // The text of a note is read by the import as bytes, decoded in Kotlin: a lone surrogate
        // SQLite kept at its end (the only place it keeps one) is read as U+FFFD, of the same
        // length. A change of this one invalid character, left as is
        val body = body.replace(Regex("[\\uD800-\\uDFFF]$"), "\uFFFD")
        return (copy(id = 0, body = body, images = listOf(), files = listOf()).toString() +
                " images $images files $files")
            .visible()
    }

    /**
     * What the database has before the export (texts of plain columns as SQLite keeps them) comes
     * back exactly after the import, labels included.
     */
    @Test
    fun `random unicode notes exported as a backup then imported come back the same`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 12) {
            val random = Random(1000 + seed)
            database.clearAllTables()
            val notes = List(random.nextInt(1, 10)) { note(random) }
            val labels =
                notes
                    .flatMap { it.labels }
                    .distinct()
                    .filterNot { it.startsWith('﻿') || it.startsWith('￾') }
                    .mapIndexed { order, value -> Label(value, order) }
            runBlocking {
                notes.forEach { database.getBaseNoteDao().insert(it) }
                database.getLabelDao().insert(labels)
            }
            val expectedNotes = database.getBaseNoteDao().getAll().map { it.comparable() }.sorted()
            val expectedLabels = runBlocking {
                database.getLabelDao().getAll().first()
            }
                .map { it.value to it.order }
                .toSet()
            val password = if (random.nextBoolean()) "" else "secret$seed"
            val zip = File(workDir, "backup$seed.zip")
            runBlocking { application.exportAsZip(zip.toUri(), password = password) }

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
                .toSet()
            if (importedNotes != expectedNotes) {
                failures +=
                    "seed $seed: notes\n  " +
                        (expectedNotes - importedNotes.toSet()).joinToString("\n  ") +
                        "\n  became\n  " +
                        (importedNotes - expectedNotes.toSet()).joinToString("\n  ")
            }
            if (importedLabels != expectedLabels) {
                failures += "seed $seed: labels $expectedLabels became $importedLabels"
            }
            attachmentFolders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /** A lone surrogate written in UTF-8 by [OutputStreamWriter] becomes '?', and nothing else. */
    private fun String.asWrittenInUtf8() = buildString {
        var index = 0
        val text = this@asWrittenInUtf8
        while (index < text.length) {
            val c = text[index]
            if (
                c.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()
            ) {
                append(c).append(text[index + 1])
                index += 2
                continue
            }
            append(if (c.isSurrogate()) '?' else c)
            index++
        }
    }

    /**
     * A note exported alone as JSON (Exporter › JSON: [toJson] written by an [OutputStreamWriter])
     * then imported (JsonImporter: [toBaseNote] of the file read by an [InputStreamReader]). Every
     * text comes back, a lone surrogate written as '?' (UTF-8 can't hold it), nothing else lost.
     */
    @Test
    fun `random unicode notes exported as JSON then imported come back the same`() {
        val failures = mutableListOf<String>()
        var withLoneSurrogate = 0
        for (seed in 0 until 400) {
            val random = Random(2000 + seed)
            val note =
                randomNote(random, RESTORED_TYPES)
                    .copy(images = listOf(), files = listOf(), audios = listOf())
            val bytes =
                ByteArrayOutputStream()
                    .also { stream -> OutputStreamWriter(stream).use { it.write(note.toJson()) } }
                    .toByteArray()
            val read =
                InputStreamReader(ByteArrayInputStream(bytes)).use { it.readText() }.toBaseNote()
            val expected =
                note.copy(
                    title = note.title.asWrittenInUtf8(),
                    body = note.body.asWrittenInUtf8(),
                    labels = note.labels.map { it.asWrittenInUtf8() },
                    items = note.items.map { it.copy(body = it.body.asWrittenInUtf8()) },
                    spans = note.spans.map { it.copy(linkData = it.linkData?.asWrittenInUtf8()) },
                )
            if (hasLoneSurrogate(note.toString())) withLoneSurrogate++
            listOf(
                    "title" to (expected.title to read.title),
                    "body" to (expected.body to read.body),
                    "labels" to (expected.labels to read.labels),
                    "items" to (expected.items to read.items),
                    "spans" to (expected.spans to read.spans),
                )
                .forEach { (name, pair) ->
                    if (pair.first != pair.second) {
                        failures +=
                            "seed ${2000 + seed} $name: ${pair.first.toString().visible()} -> " +
                                pair.second.toString().visible()
                    }
                }
            if (failures.size > 5) break
        }
        println("UnicodeBackupRoundTripFuzzTest: $withLoneSurrogate notes with lone surrogates")
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}

/**
 * Not a document: a restore leaves the documents out until the backups hold their files (sous-étape
 * 07 of `feat/document-scanning`).
 */
private val RESTORED_TYPES =
    listOf(com.klaver.notes.data.model.Type.NOTE, com.klaver.notes.data.model.Type.LIST)
