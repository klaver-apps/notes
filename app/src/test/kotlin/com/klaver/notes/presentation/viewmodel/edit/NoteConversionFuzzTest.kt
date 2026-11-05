package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.text.SpannableStringBuilder
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the conversion of a text note into a list, and back ([NoteModel.convertTo], the
 * "Convert" action of the editor): each line with text becomes one item with that text, a line
 * without indentation is never a subtask, and only the list syntax of a line ("- [ ]", "- [x]", "[
 * ]", "[✓]", "- ", "* ") is taken off it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class NoteConversionFuzzTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    /** The items of the text note [text] converted into a list, as saved. */
    private fun convertToList(text: String): List<ListItem> {
        val model = EditActivityViewModel(application, NotesPreferences.getInstance(application))
        runBlocking { model.setState(0L) }
        model.type = Type.NOTE
        model.body = SpannableStringBuilder(text)
        runBlocking { model.convertTo(Type.LIST) }
        return database.getBaseNoteDao().get(model.id)!!.items
    }

    private fun List<ListItem>.describe() =
        joinToString(" | ") {
            (if (it.isChild) "> " else "") + (if (it.checked) "[x] " else "") + it.body
        }

    // BUG-5-01

    @Ignore(
        "BUG-5-01: une ligne sans syntaxe de liste perd son x, son [ ou son - de tête, et un x la coche"
    )
    @Test
    fun `a line starting with an x is not taken for a checked item`() {
        val items = convertToList("- [ ] Pain\nXavier rappelle")

        assertEquals("[ ] Pain | Xavier rappelle", "[ ] " + items.describe())
        assertEquals(listOf(false, false), items.map { it.checked })
    }

    // BUG-5-02

    @Ignore("BUG-5-02: la ligne qui suit une ligne vide devient une sous-tâche")
    @Test
    fun `a line after an empty line is not a subtask`() {
        val items = convertToList("Courses\n\nPain\nLait")

        assertEquals("Courses | Pain | Lait", items.describe())
    }

    /** A random line: plain text, list syntax, indentation, words starting with x, hyphens. */
    private fun randomLine(random: Random): Line {
        val words =
            listOf(
                "Pain",
                "lait",
                "Xavier",
                "xylophone",
                "X-Men",
                "rendez-vous",
                "2026-11-05",
                "école",
                "✓ fait",
                "[note]",
                "a * b",
                "x",
            )
        val text = List(1 + random.nextInt(3)) { words.random(random) }.joinToString(" ")
        val indented = random.nextInt(5) == 0
        val marker =
            when (random.nextInt(6)) {
                0 -> Marker.UNCHECKED
                1 -> Marker.CHECKED
                2 -> Marker.DASH
                else -> Marker.NONE
            }
        return Line(text, indented, marker)
    }

    enum class Marker(val prefix: String, val checked: Boolean) {
        NONE("", false),
        UNCHECKED("- [ ] ", false),
        CHECKED("- [x] ", true),
        DASH("- ", false),
    }

    data class Line(val text: String, val indented: Boolean, val marker: Marker) {
        override fun toString() = (if (indented) "    " else "") + marker.prefix + text
    }

    /**
     * Fuzz: random texts of 1 to 8 lines, with empty lines between some of them. Only the lines
     * written with a list syntax lose it ("- " in front of a text starting with a "-" being part of
     * the syntax too); a line starting with a word is kept whole.
     */
    @Ignore("BUG-5-01, BUG-5-02: lignes tronquées et cochées, sous-tâches après une ligne vide")
    @Test
    fun `random texts converted into a list keep each line as an item`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 300) {
            val random = Random(seed)
            val lines = List(1 + random.nextInt(8)) { randomLine(random) }
            // The first line of a subtask always has a task above it
            val fixed = lines.mapIndexed { index, line ->
                if (index == 0) line.copy(indented = false) else line
            }
            val text = buildString {
                fixed.forEachIndexed { index, line ->
                    if (index > 0) append(if (random.nextInt(4) == 0) "\n\n" else "\n")
                    append(line.toString())
                }
            }
            val items = convertToList(text)
            // A text without any list syntax is taken line by line: the syntax of a line is only
            // taken off when the text has some
            val expected =
                fixed.joinToString(" | ") {
                    (if (it.indented) "> " else "") +
                        (if (it.marker.checked) "[x] " else "") +
                        it.text.trim()
                }
            val actual = items.describe()
            if (expected != actual) {
                failures +=
                    "seed $seed: ${text.replace("\n", "⏎")}\n  expected $expected\n  got      $actual"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(10).joinToString("\n"),
            0,
            failures.size,
        )
    }

    @Test
    fun `a text without list syntax becomes one item per line`() {
        val items = convertToList("Pain\nLait\nBeurre")

        assertEquals("Pain | Lait | Beurre", items.describe())
    }

    @Test
    fun `a list written with its syntax keeps its checked items and subtasks`() {
        val items = convertToList("- [ ] Lundi\n    - [x] Pain\n    - [ ] Lait\n- [x] Mardi")

        assertEquals("Lundi | > [x] Pain | > Lait | [x] Mardi", items.describe())
    }
}
