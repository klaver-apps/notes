package com.klaver.notes.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * BUG-6-11: a lone surrogate (half of an emoji, from an unusual paste) in an item of a list, a
 * label, the name of a file or the address of a link. The columns of these are JSON, kept by SQLite
 * in UTF-8, where a lone surrogate can't be encoded: the JSON read back was invalid, and the whole
 * column was lost (every item of the list). Found by a longer local run of ListPasteFuzzTest (lines
 * pasted with the cursor inside an emoji).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class LoneSurrogateSaveTest {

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

    private fun item(body: String, order: Int) =
        ListItem(body, false, false, order, mutableListOf())

    @Test
    fun `a lone surrogate in an item, a label, a file or a link is saved as it is`() {
        val high = "\uD83D"
        val low = "\uDE00"
        val note =
            BaseNote(
                0,
                Type.LIST,
                Folder.NOTES,
                BaseNote.COLOR_DEFAULT,
                "Courses",
                false,
                0L,
                0L,
                listOf("Maison$high", "${low}Travail"),
                "",
                listOf(SpanRepresentation(0, 1, link = true, linkData = "https://a.fr/$high")),
                listOf(item("Pain$high", 0), item("${low}lait", 1), item("😀 entier", 2)),
                listOf(),
                listOf(FileAttachment("a.txt", "fichier$low.txt", "text/plain")),
                listOf(),
                listOf(),
                NoteViewMode.EDIT,
                false,
            )
        val id = runBlocking { database.getBaseNoteDao().insert(note) }

        val saved = database.getBaseNoteDao().get(id)!!

        assertEquals(note.items.map { it.body }, saved.items.map { it.body })
        assertEquals(note.labels, saved.labels)
        assertEquals(note.files, saved.files)
        assertEquals(note.spans.map { it.linkData }, saved.spans.map { it.linkData })
    }

    /** The JSON keeps what it had: a whole emoji is not escaped, a lone surrogate is. */
    @Test
    fun `only lone surrogates are escaped in the JSON`() {
        val json = Converters.itemsToJson(listOf(item("😀\uD83Da\uDE00", 0)))

        assertEquals(true, json.contains("😀\\ud83da\\ude00"))
        assertEquals("😀\uD83Da\uDE00", Converters.jsonToItems(json).single().body)
    }
}
