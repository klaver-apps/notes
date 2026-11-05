package com.klaver.notes.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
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
import org.robolectric.annotation.SQLiteMode

/**
 * Fuzzing of the search (`BaseNoteDao.getByKeyword`): random notes (titles, bodies, list items and
 * labels with accents, case, wildcards of LIKE, quotes, slashes, backslashes, emoji), searched with
 * random keywords, in every folder, among all notes, the notes without label, or the notes of one
 * label (search opened from a label). The result must be the notes of the folder that the search
 * covers and that contain the keyword, ignoring case, as the filter of the app does it
 * (`matchesKeyword`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class SearchFuzzTest {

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

    private val dao
        get() = database.getBaseNoteDao()

    private fun note(
        folder: Folder = Folder.NOTES,
        title: String = "",
        body: String = "",
        labels: List<String> = listOf(),
        items: List<String>? = null,
    ) =
        BaseNote(
            0,
            if (items != null) Type.LIST else Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            0L,
            0L,
            labels,
            if (items != null) "" else body,
            listOf(),
            items.orEmpty().mapIndexed { index, it ->
                ListItem(it, false, false, index, mutableListOf(), index)
            },
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun insert(note: BaseNote) = runBlocking { note.copy(id = dao.insert(note)) }

    private fun search(keyword: String, folder: Folder, label: String?) = runBlocking {
        dao.getByKeyword(keyword, folder, label).first().map { it.id }.toSet()
    }

    /**
     * What the search must find: the notes the search covers that contain the keyword. The text of
     * the labels is searched among all the notes only: opened from a label, all its notes have it.
     */
    private fun expected(notes: List<BaseNote>, keyword: String, folder: Folder, label: String?) =
        notes
            .filter { it.folder == folder }
            .filter {
                when (label) {
                    null -> it.labels.isEmpty()
                    "" -> true
                    else -> label in it.labels
                }
            }
            .filter { note ->
                note.title.contains(keyword, true) ||
                    note.body.contains(keyword, true) ||
                    (label == "" && note.labels.any { it.contains(keyword, true) }) ||
                    note.items.any { it.body.contains(keyword, true) }
            }
            .map { it.id }
            .toSet()

    // BUG-3-03

    @Test
    fun `the search opened from a label finds only the notes of this label`() {
        val work = insert(note(title = "Report", labels = listOf("Work")))
        insert(note(title = "Report", labels = listOf("Homework")))
        insert(note(title = "Report", labels = listOf("work")))

        assertEquals(setOf(work.id), search("Report", Folder.NOTES, "Work"))
    }

    @Test
    fun `the search ignores the case of accented letters`() {
        val school = insert(note(title = "École"))
        val summer = insert(note(body = "Un ÉTÉ chaud"))

        assertEquals(setOf(school.id), search("école", Folder.NOTES, ""))
        assertEquals(setOf(summer.id), search("été", Folder.NOTES, ""))
    }

    // BUG-3-08

    /**
     * The SQLite of Android and SQLCipher, built without ICU, ignore in LIKE the case of the ASCII
     * letters only: "école" LIKE "%École%" is false on the phone. The native SQLite of Robolectric
     * (above) ignores the case of every letter, the one of its legacy mode does as the phone.
     */
    @Test
    @SQLiteMode(SQLiteMode.Mode.LEGACY)
    fun `the search ignores the case of accented letters with the SQLite of the phone`() {
        val school = insert(note(title = "École"))
        val summer = insert(note(body = "Un ÉTÉ chaud"))
        val list = insert(note(items = listOf("Leçon de GRÈCE")))
        val labelled = insert(note(title = "Été", labels = listOf("Vacances")))

        assertEquals(setOf(school.id), search("école", Folder.NOTES, ""))
        assertEquals(setOf(summer.id, labelled.id), search("été", Folder.NOTES, ""))
        assertEquals(setOf(list.id), search("grèce", Folder.NOTES, ""))
        assertEquals(setOf(labelled.id), search("ÉTÉ", Folder.NOTES, "Vacances"))
        assertEquals(setOf(list.id), search("ç", Folder.NOTES, null))
    }

    private val words =
        listOf(
            "work",
            "Work",
            "Homework",
            "école",
            "École",
            "ÉCOLE",
            "été",
            "straße",
            "a_b",
            "axb",
            "100%",
            "1000",
            "Maison/Travail",
            "say \"hi\"",
            "C:\\temp",
            "l'été",
            "😀 smile",
            "日本語",
            "tab\there",
        )

    private fun Random.text(): String = List(nextInt(0, 3)) { words.random(this) }.joinToString(" ")

    private fun Random.keyword(): String {
        val word = words.random(this)
        return when (nextInt(4)) {
            0 -> word
            1 -> word.uppercase()
            2 -> word.lowercase()
            else -> {
                val start = nextInt(word.length)
                word.substring(start, nextInt(start + 1, word.length + 1))
            }
        }
    }

    /** Any difference fails (BUG-3-03: the notes of another label were found). */
    @Test fun `random searches find exactly the notes that contain the keyword`() = randomSearches()

    /** As above, with an SQLite that ignores the case of the ASCII letters only (BUG-3-08). */
    @Test
    @SQLiteMode(SQLiteMode.Mode.LEGACY)
    fun `random searches with the SQLite of the phone find the notes that contain the keyword`() =
        randomSearches()

    private fun randomSearches() {
        var searches = 0
        for (seed in 0 until 60) {
            val random = Random(seed)
            database.clearAllTables()
            val notes =
                List(1 + random.nextInt(12)) {
                    insert(
                        note(
                            folder = Folder.entries.random(random),
                            title = random.text(),
                            body = random.text(),
                            labels = List(random.nextInt(3)) { words.random(random) }.distinct(),
                            items =
                                if (random.nextBoolean()) null
                                else List(random.nextInt(3)) { random.text() },
                        )
                    )
                }
            repeat(15) {
                val keyword = random.keyword()
                val folder = Folder.entries.random(random)
                val label =
                    when (random.nextInt(3)) {
                        0 -> null
                        1 -> ""
                        else -> words.random(random)
                    }
                val actual = search(keyword, folder, label)
                val wanted = expected(notes, keyword, folder, label)
                searches++
                if (actual != wanted) {
                    val extra = notes.filter { it.id in actual - wanted }
                    val missing = notes.filter { it.id in wanted - actual }
                    fail(
                        "seed $seed: search '$keyword' in $folder, label '$label'\n" +
                            "found also: ${extra.map { it.describe() }}\n" +
                            "missed: ${missing.map { it.describe() }}"
                    )
                }
            }
        }
        assertTrue(searches >= 900)
    }

    private fun BaseNote.describe() =
        "($folder, title '$title', body '$body', labels $labels, items ${items.map { it.body }})"
}
