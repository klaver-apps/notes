package com.klaver.notes.utils.backup

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the reading of the notes of a backup ([readBaseNotes]): long bodies, up to the limit
 * of the app in characters ([MAX_BODY_CHAR_LENGTH]), of characters of 1 to 4 bytes in UTF-8, with
 * NUL characters, are read back whole.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ReadBaseNotesFuzzTest {

    private lateinit var application: Application
    private lateinit var databaseFile: File

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        databaseFile = File(application.cacheDir, "read-fuzz/${NotesDatabase.DATABASE_NAME}")
        databaseFile.parentFile!!.mkdirs()
    }

    @After
    fun tearDown() {
        databaseFile.parentFile!!.deleteRecursively()
    }

    private fun note(body: String) =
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
            body,
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** A backup database holding [bodies], read back as a restoration does. */
    private fun writeAndRead(bodies: List<String>): List<String> {
        databaseFile.parentFile!!.listFiles()!!.forEach { it.delete() }
        Room.databaseBuilder(application, NotesDatabase::class.java, databaseFile.path)
            .allowMainThreadQueries()
            .build()
            .apply {
                runBlocking { bodies.forEach { getBaseNoteDao().insert(note(it)) } }
                checkpoint()
                close()
            }
        return application.readBaseNotes(databaseFile).baseNotes.map { it.body }
    }

    private fun String.utf8Size() = toByteArray(Charsets.UTF_8).size

    // BUG-2-04

    @Test
    fun `a long note of accented text with a NUL character is read back whole`() {
        // 200 000 characters, 400 000 bytes: fewer characters than the limit of the app
        val body = "é".repeat(100_000) + "\u0000" + "é".repeat(99_999)
        assertTrue(body.length < MAX_BODY_CHAR_LENGTH)

        assertEquals(body.length, writeAndRead(listOf(body)).single().length)
    }

    @Test
    fun `a long note of CJK text with a NUL character, read by parts, is read back whole`() {
        // 3 bytes a character: more than a part read with the note
        val body = "日".repeat(200_000) + "\u0000" + "本".repeat(190_000)
        assertTrue(body.utf8Size() > 1024 * 1024)

        assertEquals(body, writeAndRead(listOf(body)).single())
    }

    @Test
    fun `a note longer than the limit with a NUL character is cut at the limit`() {
        val body = "a".repeat(1000) + "\u0000" + "é".repeat(MAX_BODY_CHAR_LENGTH)

        val read = writeAndRead(listOf("before", body, "after"))

        assertEquals(listOf("before", body.take(MAX_BODY_CHAR_LENGTH), "after"), read)
    }

    @Test
    fun `a note longer than the limit is not cut in the middle of an emoji`() {
        val body = "a" + "😀".repeat(MAX_BODY_CHAR_LENGTH / 2 + 10)

        val read = writeAndRead(listOf(body)).single()

        assertEquals(body.take(MAX_BODY_CHAR_LENGTH - 1), read)
    }

    // Fuzzing

    private val alphabets =
        listOf(
            ('a'..'z').map { it.toString() }, // 1 byte
            listOf("é", "ü", "ß", "Ж", "λ"), // 2 bytes
            listOf("日", "本", "語", "€", "✓"), // 3 bytes
            listOf("😀", "👍", "🎉"), // 4 bytes, surrogate pairs
        )

    private fun randomBody(random: Random): String {
        val length =
            when (random.nextInt(4)) {
                0 -> random.nextInt(0, 2_000)
                1 -> random.nextInt(MAX_BODY_CHAR_LENGTH / 4, MAX_BODY_CHAR_LENGTH / 3)
                else -> random.nextInt(MAX_BODY_CHAR_LENGTH - 2_000, MAX_BODY_CHAR_LENGTH - 1)
            }
        val alphabet = alphabets.random(random)
        val nulChance = if (random.nextBoolean()) 0 else 1 + random.nextInt(50_000)
        return buildString(length) {
            while (this.length < length) {
                if (nulChance > 0 && random.nextInt(nulChance) == 0) append('\u0000')
                else append(alphabet.random(random))
            }
            if (this.length > length) setLength(length)
            // Not ending with half an emoji
            if (isNotEmpty() && Character.isHighSurrogate(last())) setLength(this.length - 1)
        }
    }

    @Test
    fun `long notes of any characters are read back whole`() {
        var notes = 0
        for (seed in 0 until 30) {
            val random = Random(seed)
            val bodies = List(1 + random.nextInt(2)) { randomBody(random) }
            val read = writeAndRead(bodies)
            assertEquals("seed $seed", bodies.size, read.size)
            bodies.zip(read).forEach { (body, readBody) ->
                notes++
                if (readBody != body) {
                    fail(
                        "seed $seed: ${body.length} characters (${body.utf8Size()} bytes) read as ${readBody.length}"
                    )
                }
            }
        }
        println("Read $notes long notes")
        assertTrue(notes >= 30)
    }
}
