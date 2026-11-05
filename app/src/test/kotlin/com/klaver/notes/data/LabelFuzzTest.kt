package com.klaver.notes.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import kotlin.random.Random
import kotlinx.coroutines.flow.first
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
 * Fuzzing of the labels: random labels (unicode, emoji, spaces, wildcards of LIKE, quotes, slashes)
 * given to random notes, then renamed and deleted at random. The notes of a label are exactly those
 * that have it, a renamed label is renamed in every note, a deleted one removed from every note.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class LabelFuzzTest {

    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun note(labels: List<String>, folder: Folder = Folder.NOTES) =
        BaseNote(
            0,
            Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            0L,
            0L,
            labels,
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

    private val baseNoteDao
        get() = database.getBaseNoteDao()

    private fun insertNote(labels: List<String>, folder: Folder = Folder.NOTES) = runBlocking {
        labels.forEach { database.getLabelDao().insert(Label(it, 0)) }
        baseNoteDao.insert(note(labels, folder))
    }

    private fun notesOf(label: String) = runBlocking {
        baseNoteDao.getByLabel(label).first().map { it.id }.toSet()
    }

    private fun labelsOf(id: Long) = runBlocking { baseNoteDao.get(id)!!.labels }

    // BUG-2-03

    @Test
    fun `the notes of a label with a slash are shown`() {
        val id = insertNote(listOf("Home/Work"))

        assertEquals(setOf(id), notesOf("Home/Work"))
    }

    @Test
    fun `renaming a label with a slash renames it in its notes`() {
        val id = insertNote(listOf("Home/Work"))

        runBlocking { database.getCommonDao().updateLabel("Home/Work", "Home") }

        assertEquals(listOf("Home"), labelsOf(id))
    }

    @Test
    fun `deleting a label with a slash removes it from its notes`() {
        val id = insertNote(listOf("Home/Work", "Other"))

        runBlocking { database.getCommonDao().deleteLabel("Home/Work") }

        assertEquals(listOf("Other"), labelsOf(id))
    }

    @Test
    fun `a search filtered by a label with a slash or a quote finds its notes`() {
        val slash = insertNote(listOf("Home/Work"))
        val quote = insertNote(listOf("Say \"hi\"", "C:\\"))

        val found = runBlocking {
            baseNoteDao.getByKeyword("Body", Folder.NOTES, "Home/Work").first().map { it.id }
        }
        assertEquals(listOf(slash), found)
        val foundByLabel = runBlocking {
            baseNoteDao.getByKeyword("hi\"", Folder.NOTES, "").first().map { it.id }
        }
        assertEquals(listOf(quote), foundByLabel)
        val foundBackslash = runBlocking {
            baseNoteDao.getByKeyword("Body", Folder.NOTES, "C:\\").first().map { it.id }
        }
        assertEquals(listOf(quote), foundBackslash)
    }

    @Test
    fun `a search finds a list item with a slash`() {
        val id = runBlocking {
            baseNoteDao.insert(
                note(listOf())
                    .copy(
                        type = Type.LIST,
                        body = "",
                        items =
                            listOf(
                                ListItem("https://example.org", false, false, 0, mutableListOf())
                            ),
                    )
            )
        }

        val foundUrl = runBlocking {
            baseNoteDao.getByKeyword("https://", Folder.NOTES, null).first().map { it.id }
        }
        assertEquals(listOf(id), foundUrl)
    }

    // Fuzzing

    private val parts =
        listOf(
            "a",
            "B",
            "é",
            "Ü",
            "ß",
            "日本",
            "😀",
            "👩‍💻",
            " ",
            "%",
            "_",
            "'",
            "[",
            "]",
            ",",
            "-",
            "1",
        )

    /** Escaped by JSON: a label with one of them was not found (BUG-2-03). */
    private val escaped = listOf("/", "\"", "\\", "\t")

    private fun randomLabel(random: Random) = buildString {
        repeat(1 + random.nextInt(4)) {
            append(if (random.nextInt(40) == 0) escaped.random(random) else parts.random(random))
        }
    }

    @Test
    fun `labels renamed and deleted at random stay consistent`() {
        var operations = 0
        for (seed in 0 until 80) {
            val random = Random(seed)
            database.clearAllTables()
            val pool = List(2 + random.nextInt(6)) { randomLabel(random) }.distinct()
            val ids =
                List(1 + random.nextInt(10)) {
                    insertNote(
                        pool.shuffled(random).take(random.nextInt(pool.size + 1)),
                        Folder.entries.random(random),
                    )
                }
            val labels = pool.toMutableList()
            val history = mutableListOf<String>()
            for (step in 0 until 10) {
                if (labels.isEmpty()) break
                val label = labels.random(random)
                val expected = ids.associateWith { labelsOf(it).toMutableList() }
                if (random.nextBoolean()) {
                    val newLabel = randomLabel(random)
                    if (newLabel in labels) continue
                    history += "rename '$label' to '$newLabel'"
                    runBlocking { database.getCommonDao().updateLabel(label, newLabel) }
                    expected.values.forEach { list -> if (list.remove(label)) list.add(newLabel) }
                    labels[labels.indexOf(label)] = newLabel
                } else {
                    history += "delete '$label'"
                    runBlocking { database.getCommonDao().deleteLabel(label) }
                    expected.values.forEach { it.remove(label) }
                    labels.remove(label)
                }
                operations++
                val failures = buildList {
                    ids.forEach { id ->
                        if (labelsOf(id) != expected[id]) {
                            add("note $id: ${labelsOf(id)} instead of ${expected[id]}")
                        }
                    }
                    labels.forEach { label ->
                        val shown = runBlocking {
                            baseNoteDao
                                .getAll()
                                .filter { it.folder != Folder.DELETED && label in it.labels }
                                .map { it.id }
                                .toSet()
                        }
                        if (notesOf(label) != shown) {
                            add("label '$label': notes ${notesOf(label)} instead of $shown")
                        }
                    }
                }
                if (failures.isNotEmpty()) {
                    fail(
                        "seed $seed: ${history.joinToString(", ")}\n${failures.joinToString("\n")}"
                    )
                }
            }
        }
        println("Labels: $operations operations")
        assertTrue(operations > 300)
    }
}
