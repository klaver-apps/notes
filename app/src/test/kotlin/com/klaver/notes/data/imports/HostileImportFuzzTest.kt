package com.klaver.notes.data.imports

import android.app.Application
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Imports of Google Keep Takeouts that are broken or hostile: entries that leave the extraction
 * folder (zip slip), attachments whose path leaves it, attachments missing (a Takeout split in
 * several ZIPs), random JSON. Nothing is written outside the folders of the app, no private file of
 * the app ends up in a note, and the readable notes are imported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowContextImplMedia::class])
class HostileImportFuzzTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        workDir = File(application.filesDir, "hostile-import").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        workDir.deleteRecursively()
    }

    private fun keepNote(title: String, attachments: List<Pair<String, String>> = listOf()) =
        JSONObject()
            .put("color", "DEFAULT")
            .put("isTrashed", false)
            .put("isPinned", false)
            .put("isArchived", false)
            .put("textContent", "Body of $title")
            .put("textContentHtml", "<p>Body of $title</p>")
            .put("title", title)
            .put("userEditedTimestampUsec", 1_000_000)
            .put("createdTimestampUsec", 1_000_000)
            .put(
                "attachments",
                JSONArray(
                    attachments.map { (path, mime) ->
                        JSONObject().put("filePath", path).put("mimetype", mime)
                    }
                ),
            )
            .toString()

    /** A Takeout ZIP of [entries] (name to content). */
    private fun takeout(name: String, entries: List<Pair<String, ByteArray>>): File {
        val zip = File(workDir, name)
        ZipOutputStream(zip.outputStream()).use { out ->
            entries.forEach { (entry, bytes) ->
                out.putNextEntry(ZipEntry(entry))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return zip
    }

    private fun import(zip: File): Exception? =
        try {
            runBlocking {
                NotesImporter(application, database).import(zip.toUri(), ImportSource.GOOGLE_KEEP)
            }
            null
        } catch (e: Exception) {
            e
        }

    private val notes
        get() = database.getBaseNoteDao().getAll()

    /** The contents of every attachment file of the imported notes. */
    private fun attachmentContents(): List<String> =
        notes
            .flatMap { note ->
                note.images.map { File(application.getCurrentImagesDirectory(), it.localName) } +
                    note.files.map { File(application.getCurrentFilesDirectory(), it.localName) } +
                    note.audios.map { File(application.getCurrentAudioDirectory(), it.name) }
            }
            .filter { it.exists() }
            .map { it.readText() }

    @Test
    fun `entries leaving the extraction folder are not written`() {
        val outside = File(application.cacheDir, "evil.txt")
        outside.delete()
        val zip =
            takeout(
                "slip.zip",
                listOf(
                    "Takeout/Keep/Note.json" to keepNote("Note").toByteArray(),
                    "../evil.txt" to "evil".toByteArray(),
                    "Takeout/../../evil.txt" to "evil".toByteArray(),
                ),
            )

        import(zip)

        assertFalse("written outside the extraction folder", outside.exists())
    }

    // BUG-2-07

    @Ignore(
        "BUG-2-07: an attachment path with '../' in a Takeout copies a private file of the app into a note"
    )
    @Test
    fun `an attachment path leaving the extraction folder does not copy a private file of the app`() {
        val secret = File(application.filesDir, "secret.txt").apply { writeText("SECRET") }
        // Takeout/Keep is extracted in cache/imports_<uuid>/: up to the data folder of the app
        val path = "../../../../files/${secret.name}"
        val zip =
            takeout(
                "path.zip",
                listOf(
                    "Takeout/Keep/Note.json" to
                        keepNote("Note", listOf(path to "application/pdf")).toByteArray()
                ),
            )

        import(zip)

        assertEquals(1, notes.size)
        assertFalse(
            "a private file of the app is attached to the imported note",
            attachmentContents().contains("SECRET"),
        )
    }

    // BUG-2-08

    @Ignore(
        "BUG-2-08: one audio attachment missing from a Takeout (split in several ZIPs) makes the whole import fail"
    )
    @Test
    fun `a missing audio attachment does not prevent the import of the notes`() {
        val zip =
            takeout(
                "missing.zip",
                listOf(
                    "Takeout/Keep/Audio.json" to
                        keepNote("Audio", listOf("audio.3gp" to "audio/3gp")).toByteArray(),
                    "Takeout/Keep/Note.json" to keepNote("Note").toByteArray(),
                ),
            )

        val failure = import(zip)

        assertEquals("import failed: $failure", 2, notes.size)
    }

    @Test
    fun `a missing image or file attachment does not prevent the import of the notes`() {
        val zip =
            takeout(
                "missing-image.zip",
                listOf(
                    "Takeout/Keep/Image.json" to
                        keepNote("Image", listOf("image.jpg" to "image/jpeg")).toByteArray(),
                    "Takeout/Keep/File.json" to
                        keepNote("File", listOf("doc.pdf" to "application/pdf")).toByteArray(),
                    "Takeout/Keep/Note.json" to keepNote("Note").toByteArray(),
                ),
            )

        val failure = import(zip)

        assertEquals("import failed: $failure", 3, notes.size)
    }

    // Fuzzing

    /** A JSON text broken at random: cut, characters changed, or random. */
    private fun mutate(random: Random, json: String): String =
        when (random.nextInt(4)) {
            0 -> json.take(random.nextInt(json.length))
            1 ->
                json
                    .toCharArray()
                    .also { chars ->
                        repeat(1 + random.nextInt(5)) {
                            chars[random.nextInt(chars.size)] = "{}[]\",:0a\\ ".random(random)
                        }
                    }
                    .concatToString()
            2 -> String(CharArray(random.nextInt(200)) { Char(random.nextInt(0x20, 0x7F)) })
            else -> json
        }

    @Test
    fun `random broken notes never stop the import of the valid ones`() {
        var cases = 0
        for (seed in 0 until 60) {
            val random = Random(seed)
            database.clearAllTables()
            val entries = mutableListOf<Pair<String, ByteArray>>()
            var valid = 0
            repeat(1 + random.nextInt(8)) { index ->
                val json = keepNote("Note $index")
                val text = mutate(random, json)
                if (text == json) valid++
                entries += "Takeout/Keep/Note $index.json" to text.toByteArray()
            }
            val failure = import(takeout("fuzz$seed.zip", entries))

            assertTrue(
                "seed $seed: $failure, ${notes.size} imported of $valid valid",
                notes.size >= valid,
            )
            cases++
        }
        assertEquals(60, cases)
    }
}
