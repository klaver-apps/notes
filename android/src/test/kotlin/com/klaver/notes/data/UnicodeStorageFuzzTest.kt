package com.klaver.notes.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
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

/**
 * Fuzzing of every text of every model with random Unicode: lone surrogates (BUG-6-11), NUL,
 * control characters, line and paragraph separators, BOM, noncharacters, whole emoji, JSON escapes.
 * Saved in the database and read back (JSON columns and plain columns), labels of the label table
 * and of the notes kept consistent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class UnicodeStorageFuzzTest {

    companion object {
        private val PIECES =
            listOf(
                "\uD83D",
                "\uDE00",
                "\uDBFF",
                "\uDC00",
                "\u0000",
                "\u0001",
                "\u001F",
                "\u007F",
                "\u0085",
                " ",
                " ",
                "\uFEFF",
                "�",
                "\uFFFE",
                "￿",
                "\"",
                "\\",
                "/",
                "\\u0041",
                "\\ud83d",
                "%",
                "_",
                "'",
                "\n",
                "\r\n",
                "\t",
                "😀",
                "👨‍👩‍👧",
                "𐀀",
                "􏿿",
                "é",
                "中",
            )

        /** Random Unicode, lone surrogates included. */
        fun randomUnicode(random: Random, maxParts: Int = 12): String = buildString {
            repeat(random.nextInt(maxParts + 1)) {
                when (random.nextInt(4)) {
                    0 -> append(PIECES.random(random))
                    1 -> append(Char(random.nextInt(0, 0x10000)))
                    2 -> append(('a'..'z').random(random))
                    else -> append(Character.toChars(random.nextInt(0x10000, 0x110000)))
                }
            }
        }

        fun String.visible() = buildString {
            this@visible.forEach { c ->
                if (c.code in 0x21..0x7E && c != '\\') append(c)
                else append("\\u%04x".format(c.code))
            }
        }

        /** @param types the types a note is drawn from */
        fun randomNote(random: Random, types: List<Type> = Type.entries): BaseNote {
            val type = types.random(random)
            val body = if (type == Type.NOTE) randomUnicode(random, 30) else ""
            return BaseNote(
                0,
                type,
                Folder.NOTES,
                BaseNote.COLOR_DEFAULT,
                randomUnicode(random),
                false,
                1L,
                2L,
                List(random.nextInt(4)) { randomUnicode(random, 5) }.distinct(),
                body,
                if (body.isEmpty()) listOf()
                else
                    List(random.nextInt(3)) {
                        val start = random.nextInt(body.length)
                        SpanRepresentation(
                            start,
                            random.nextInt(start, body.length + 1),
                            link = true,
                            linkData = randomUnicode(random, 6),
                        )
                    },
                if (type == Type.LIST)
                    List(random.nextInt(5)) {
                        ListItem(
                            randomUnicode(random),
                            random.nextBoolean(),
                            false,
                            it,
                            mutableListOf(),
                        )
                    }
                else listOf(),
                List(random.nextInt(3)) {
                    FileAttachment(randomUnicode(random, 4), randomUnicode(random, 4), "image/png")
                },
                List(random.nextInt(3)) {
                    FileAttachment(
                        randomUnicode(random, 4),
                        randomUnicode(random, 4),
                        randomUnicode(random, 3),
                    )
                },
                List(random.nextInt(2)) { Audio(randomUnicode(random, 4), 1L, 2L) },
                listOf(),
                NoteViewMode.EDIT,
                false,
            )
        }

        fun hasLoneSurrogate(text: String): Boolean {
            var index = 0
            while (index < text.length) {
                val c = text[index]
                if (
                    c.isHighSurrogate() &&
                        index + 1 < text.length &&
                        text[index + 1].isLowSurrogate()
                ) {
                    index += 2
                    continue
                }
                if (c.isSurrogate()) return true
                index++
            }
            return false
        }
    }

    private lateinit var database: NotesDatabase

    /**
     * The factory of the app's database (NotesDatabase.createInstance): its texts are bound as
     * SQLite stores them unchanged (BUG-7-01, BUG-7-07).
     */
    @Before
    fun setUp() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .openHelperFactory(BackupOpenHelperFactory(application))
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private val dao
        get() = database.getBaseNoteDao()

    private fun save(note: BaseNote): BaseNote = runBlocking { dao.get(dao.insert(note))!! }

    private fun BaseNote.jsonTexts() =
        listOf(
            "labels" to labels,
            "items" to items.map { it.body },
            "links" to spans.map { it.linkData },
            "images" to images,
            "files" to files,
        )

    /**
     * The columns kept as JSON (items, labels, addresses of links, names of images and files):
     * every text comes back exactly, lone surrogates (BUG-6-11), NUL and control characters
     * included.
     */
    @Test
    fun `every text kept as JSON comes back as it was`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 400) {
            val random = Random(seed)
            val note = randomNote(random)
            val saved = save(note)
            note.jsonTexts().zip(saved.jsonTexts()).forEach { (before, after) ->
                if (before != after) {
                    failures +=
                        "seed $seed ${before.first}: ${before.second.toString().visible()} -> " +
                            after.second.toString().visible()
                }
            }
            // The names of recordings are made by the app (UUID), without lone surrogates
            val audios = listOf(Audio(randomUnicode(random).filterNot { it.isSurrogate() }, 1L, 2L))
            if (save(note.copy(audios = audios)).audios != audios) {
                failures += "seed $seed audios: ${audios.toString().visible()}"
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * The columns of plain text (title, text of a note, label of the label table) come back
     * exactly, for texts without lone surrogates (see the test of BUG-7-07 for them), byte order
     * marks at the start included (BUG-7-01).
     */
    @Test
    fun `plain texts without lone surrogates come back as they were`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 400) {
            val random = Random(seed)
            val title = randomUnicode(random).filterNot { it.isSurrogate() } + "😀"
            val body = randomUnicode(random, 30).filterNot { it.isSurrogate() }
            val label = randomUnicode(random, 5).filterNot { it.isSurrogate() } + "x"
            val note = randomNote(random).copy(type = Type.NOTE, title = title, body = body)
            val saved = save(note)
            runBlocking { database.getLabelDao().insert(Label(label, 0)) }
            val labels = runBlocking { database.getLabelDao().getAll().first() }.map { it.value }
            runBlocking { database.getLabelDao().deleteAll() }
            listOf(
                    Triple("title", title, saved.title),
                    Triple("body", body, saved.body),
                    Triple("label", label, labels.singleOrNull()),
                )
                .forEach { (name, before, after) ->
                    if (before != after) {
                        failures += "seed $seed $name: ${before.visible()} -> ${after?.visible()}"
                    }
                }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * BUG-7-01: a text of a plain column (title, text, label) starting with U+FEFF loses it, and
     * one starting with U+FFFE is read with its bytes swapped. The styles of the text are then one
     * character off.
     */
    @Test
    fun `a text starting with a byte order mark is saved as it is`() {
        val body = "\uFEFFBonjour le monde"
        val note =
            randomNote(Random(0))
                .copy(
                    type = Type.NOTE,
                    title = "\uFFFETitre",
                    body = body,
                    spans = listOf(SpanRepresentation(1, 8, bold = true)),
                    items = listOf(),
                )

        val saved = save(note)

        assertEquals("Bonjour", saved.body.substring(saved.spans[0].start, saved.spans[0].end))
        assertEquals(body, saved.body)
        assertEquals("\uFFFETitre", saved.title)
        // Saved again as it was read: still the same (one byte order mark more is not kept)
        assertEquals(saved, save(saved))
    }

    /**
     * BUG-7-01: a label starting with U+FEFF or U+FFFE, in the label table and in the note: the
     * notes of the label are found, renamed and deleted with it.
     */
    @Test
    fun `a label starting with a byte order mark keeps its notes`() {
        val commonDao = database.getCommonDao()
        for (label in listOf("\uFEFFMaison", "\uFFFEMaison", "\uFEFF\uFEFF", "\uFFFE")) {
            runBlocking { database.getLabelDao().insert(Label(label, 0)) }
            val id = runBlocking { dao.insert(randomNote(Random(4)).copy(labels = listOf(label))) }
            val stored = runBlocking { database.getLabelDao().getAll().first() }.single().value
            assertEquals(label.visible(), stored.visible())
            assertEquals(true, runBlocking { database.getLabelDao().exists(label) })
            assertEquals(listOf(id), notesOf(stored))
            runBlocking { commonDao.updateLabel(stored, "\uFEFF$label") }
            assertEquals(listOf("\uFEFF$label"), dao.get(id)!!.labels)
            assertEquals(listOf(id), notesOf("\uFEFF$label"))
            runBlocking { commonDao.deleteLabel("\uFEFF$label") }
            assertEquals(listOf<String>(), dao.get(id)!!.labels)
            assertEquals(listOf<Label>(), runBlocking { database.getLabelDao().getAll().first() })
            database.clearAllTables()
        }
    }

    /**
     * BUG-7-07: a lone surrogate (half of an emoji, from an unusual paste) in a plain column was
     * read by SQLite together with the character after it: that character was lost, and a lone low
     * surrogate before an emoji broke the emoji and the character after it. The lone surrogate
     * becomes U+FFFD, every other character is kept, and the styles stay on their characters.
     */
    @Test
    fun `a lone surrogate in a text keeps the characters after it`() {
        val body = "Maison\uD83D et jardin \uDE00\uD83D\uDE00!"
        val note =
            randomNote(Random(5))
                .copy(
                    type = Type.NOTE,
                    title = "Titre\uDBFFx",
                    body = body,
                    spans = listOf(SpanRepresentation(8, 10, bold = true)),
                    items = listOf(),
                )

        val saved = save(note)

        assertEquals("Maison\uFFFD et jardin \uFFFD\uD83D\uDE00!".visible(), saved.body.visible())
        assertEquals("et", saved.body.substring(saved.spans[0].start, saved.spans[0].end))
        assertEquals("Titre\uFFFDx", saved.title)
        // At the end, SQLite keeps it as it is
        assertEquals("Fin\uD83D", save(note.copy(title = "Fin\uD83D")).title)
    }

    private fun notesOf(label: String) = runBlocking { dao.getByLabel(label).first() }.map { it.id }

    /**
     * Random labels (no lone surrogate, byte order marks at the start included): the notes of a
     * label are found, a label renamed is renamed in its notes, a label deleted is removed from
     * them.
     */
    @Test
    fun `labels with random unicode stay consistent with their notes`() {
        val failures = mutableListOf<String>()
        val commonDao = database.getCommonDao()
        for (seed in 0 until 200) {
            val random = Random(seed)
            fun label() = randomUnicode(random, 6).filterNot { it.isSurrogate() } + seed
            val label = label()
            val other = label() + "b"
            runBlocking { database.getLabelDao().insert(Label(label, 0)) }
            val stored = runBlocking { database.getLabelDao().getAll().first() }.single().value
            val id = runBlocking { dao.insert(randomNote(random).copy(labels = listOf(label))) }
            val visible = label.visible()
            if (stored != label) failures += "seed $seed label table: $visible"
            if (id !in notesOf(stored)) failures += "seed $seed note not found: $visible"
            runBlocking { commonDao.updateLabel(stored, other) }
            if (dao.get(id)!!.labels != listOf(other)) {
                failures += "seed $seed rename: $visible -> ${dao.get(id)!!.labels}"
            }
            runBlocking { commonDao.deleteLabel(other) }
            if (dao.get(id)!!.labels.isNotEmpty()) failures += "seed $seed delete: $visible"
            database.clearAllTables()
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * BUG-7-02: since BUG-6-11, a label with a lone surrogate is kept in the note (escaped in the
     * JSON), but the notes of the label are looked for without this escape: the label shows no
     * note, and renamed or deleted, it stays in its notes.
     */
    @Test
    fun `the notes of a label with a lone surrogate are found`() {
        val label = "Maison\uD83D"
        runBlocking { database.getLabelDao().insert(Label(label, 0)) }
        val id = runBlocking { dao.insert(randomNote(Random(1)).copy(labels = listOf(label))) }
        assertEquals(listOf(label), dao.get(id)!!.labels)

        assertEquals(listOf(id), notesOf(label))
        runBlocking { database.getCommonDao().deleteLabel(label) }
        assertEquals(listOf<String>(), dao.get(id)!!.labels)
    }

    /** BUG-7-02: renamed, a label with a lone surrogate is renamed in its notes too. */
    @Test
    fun `a label with a lone surrogate renamed is renamed in its notes`() {
        val label = "Maison\uD83D"
        runBlocking { database.getLabelDao().insert(Label(label, 0)) }
        val id = runBlocking { dao.insert(randomNote(Random(2)).copy(labels = listOf(label))) }

        runBlocking { database.getCommonDao().updateLabel(label, "Jardin\uDE00") }

        assertEquals(listOf("Jardin\uDE00"), dao.get(id)!!.labels)
        assertEquals(listOf(id), notesOf("Jardin\uDE00"))
        assertEquals(listOf<Long>(), notesOf(label))
    }

    /**
     * Data saved by former versions: JSON written without escaping the lone surrogates (and
     * corrupted by SQLite, see BUG-6-11), or with every character as it is, or with the escapes of
     * Android's JSON ("\/"). The valid JSON is read as before, the corrupted one gives nothing for
     * its column without making the note, nor the other notes, unreadable.
     */
    @Test
    fun `JSON saved by former versions is still read`() {
        val sqlite = database.openHelper.writableDatabase
        val note = randomNote(Random(3)).copy(type = Type.LIST, title = "Ancienne", body = "")
        val id = runBlocking { dao.insert(note) }
        val other = runBlocking { dao.insert(note.copy(title = "Autre")) }
        fun read(labels: String, items: String): BaseNote {
            sqlite.execSQL(
                "UPDATE BaseNote SET labels = ?, items = ? WHERE id = ?",
                arrayOf<Any>(labels, items, id),
            )
            return dao.get(id)!!
        }

        val valid =
            read(
                "[\"a\\/b\",\"😀 é\u2028\",\"\\u0000\"]",
                "[{\"body\":\"Pain \\/ 😀\\n\",\"checked\":true,\"isChild\":false,\"order\":0}]",
            )
        assertEquals(listOf("a/b", "😀 é\u2028", "\u0000"), valid.labels)
        assertEquals(listOf("Pain / 😀\n"), valid.items.map { it.body })
        assertEquals(true, valid.items.single().checked)

        // As saved before BUG-6-11: the lone surrogate takes the quote after it with it
        val corrupted = read("[\"Maison\uD83D\",\"Travail\"]", "[{\"body\":\"Pain\uD83D\"}]")
        assertEquals("Ancienne", corrupted.title)
        assertEquals(listOf(id, other).sorted(), dao.getAll().map { it.id }.sorted())
        assertEquals(note.images, corrupted.images)
    }
}
