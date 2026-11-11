package com.klaver.notes.data

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase.CONFLICT_NONE
import android.os.CancellationSignal
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.randomNote
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.randomUnicode
import com.klaver.notes.data.UnicodeStorageFuzzTest.Companion.visible
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Type
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * Fuzzing of [TextBindingOpenHelperFactory] (BUG-7-01, BUG-7-07), the wrapper of the database that
 * changes every text bound: a text that starts with U+FEFF or U+FFFE gets one U+FEFF more, a lone
 * surrogate followed by something becomes U+FFFD.
 * - a text that needs neither is never changed;
 * - every way of binding a text (statement compiled, ContentValues, execSQL, query with arguments,
 *   SupportSQLiteQuery with or without CancellationSignal, delete with arguments) stores what
 *   SQLite reads back unchanged, of the right length, found by `=`, `instr` and `LIKE`;
 * - a text read then written again keeps its form, saved any number of times;
 * - the check made once when the database is opened is made again when it is opened again, or
 *   replaced (restore, encryption: the database is closed then a new instance built), and when
 *   several threads open it at the same time;
 * - many writes through the wrapper cost about the same as without it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class TextBindingFuzzTest {

    companion object {
        private const val BOM = '﻿'
        private const val SWAPPED_BOM = '￾'

        /**
         * What SQLite keeps of [text] once bound by the wrapper: each lone surrogate followed by
         * something as U+FFFD (written here without the code of the app), everything else as it is.
         */
        fun stored(text: String): String = buildString {
            var index = 0
            while (index < text.length) {
                val c = text[index]
                when {
                    c.isHighSurrogate() &&
                        index + 1 < text.length &&
                        text[index + 1].isLowSurrogate() -> {
                        append(c).append(text[index + 1])
                        index += 2
                        continue
                    }
                    c.isSurrogate() && index < text.length - 1 -> append('�')
                    else -> append(c)
                }
                index++
            }
        }

        /** Random Unicode, a byte order mark or a lone surrogate at the start often. */
        fun randomText(random: Random): String {
            val prefix =
                when (random.nextInt(8)) {
                    0 -> "$BOM"
                    1 -> "$SWAPPED_BOM"
                    2 -> "$BOM$BOM"
                    3 -> "$SWAPPED_BOM$BOM"
                    4 -> "\uD83D"
                    5 -> "\uDE00"
                    else -> ""
                }
            val suffix = if (random.nextInt(6) == 0) "\uD83D" else ""
            return prefix + randomUnicode(random, 10) + suffix
        }
    }

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val openHelpers = mutableListOf<SupportSQLiteOpenHelper>()
    private val databases = mutableListOf<NotesDatabase>()

    @Before
    fun setUp() {
        listOf("binding.db", "binding-raw.db", "binding-notes.db", "binding-other.db").forEach {
            application.deleteDatabase(it)
        }
    }

    @After
    fun tearDown() {
        openHelpers.forEach { it.close() }
        databases.forEach { if (it.isOpen) it.close() }
        listOf("binding.db", "binding-raw.db", "binding-notes.db", "binding-other.db").forEach {
            application.deleteDatabase(it)
        }
    }

    /** A database of one table `t(id, v)`, opened by [factory] (the one of the app by default). */
    private fun openTable(
        name: String = "binding.db",
        factory: SupportSQLiteOpenHelper.Factory = BackupOpenHelperFactory(application),
    ): SupportSQLiteDatabase {
        val helper =
            factory.create(
                SupportSQLiteOpenHelper.Configuration.builder(application)
                    .name(name)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(1) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL("CREATE TABLE t (id INTEGER PRIMARY KEY, v TEXT)")
                            }

                            override fun onUpgrade(
                                db: SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int,
                            ) {}
                        }
                    )
                    .build()
            )
        openHelpers += helper
        return helper.writableDatabase
    }

    private fun SupportSQLiteDatabase.single(sql: String, vararg args: Any?): String? =
        query(sql, args).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }

    /** A text that needs no change is bound as it is, by a SQLite that changes texts or not. */
    @Test
    fun `texts that need no change are bound as they are`() {
        val changing = SqliteTextBinding(removesByteOrderMark = true, joinsLoneSurrogate = true)
        val asIs = SqliteTextBinding(removesByteOrderMark = false, joinsLoneSurrogate = false)
        val failures = mutableListOf<String>()
        for (seed in 0 until 20_000) {
            val random = Random(seed)
            val text = randomUnicode(random, 16)
            if (asIs.bound(text) !== text) failures += "seed $seed as is: ${text.visible()}"
            val needsChange =
                text.startsWith(BOM) ||
                    text.startsWith(SWAPPED_BOM) ||
                    UnicodeStorageFuzzTest.hasLoneSurrogate(text.dropLast(1))
            if (!needsChange && changing.bound(text) != text) {
                failures += "seed $seed: ${text.visible()} -> ${changing.bound(text).visible()}"
            }
            if (needsChange) {
                // Only what must change does: the lone surrogates, one U+FEFF before
                val expected =
                    stored(text).let {
                        if (it.startsWith(BOM) || it.startsWith(SWAPPED_BOM)) "$BOM$it" else it
                    }
                if (changing.bound(text) != expected) {
                    failures +=
                        "seed $seed: ${text.visible()} -> ${changing.bound(text).visible()}, " +
                            "expected ${expected.visible()}"
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * Each way the app (or Room) binds a text, with random texts that start with a byte order mark
     * or a lone surrogate: the text stored is the text, lone surrogates followed by something as
     * U+FFFD; SQLite counts its characters right; `=`, `instr` and `LIKE` with the same text bound
     * find it; a query that only returns the text bound returns it.
     */
    @Test
    fun `every way of binding a text stores it as it is`() {
        val db = openTable()
        val failures = mutableListOf<String>()
        val ways = 7
        for (seed in 0 until 600) {
            val random = Random(seed)
            val text = randomText(random)
            val expected = stored(text)
            val way = seed % ways
            val id = seed.toLong()
            when (way) {
                0 ->
                    db.compileStatement("INSERT INTO t (id, v) VALUES (?, ?)").use {
                        it.bindLong(1, id)
                        it.bindString(2, text)
                        it.executeInsert()
                    }
                1 ->
                    db.insert(
                        "t",
                        CONFLICT_NONE,
                        ContentValues().apply {
                            put("id", id)
                            put("v", text)
                        },
                    )
                2 -> db.execSQL("INSERT INTO t (id, v) VALUES (?, ?)", arrayOf<Any>(id, text))
                3 -> {
                    db.execSQL("INSERT INTO t (id, v) VALUES (?, 'x')", arrayOf(id))
                    db.update(
                        "t",
                        CONFLICT_NONE,
                        ContentValues().apply { put("v", text) },
                        "id = ?",
                        arrayOf(id),
                    )
                }
                4 -> {
                    db.execSQL("INSERT INTO t (id, v) VALUES (?, 'x')", arrayOf(id))
                    db.compileStatement("UPDATE t SET v = ? WHERE id = ?").use {
                        it.bindString(1, text)
                        it.bindLong(2, id)
                        it.executeUpdateDelete()
                    }
                }
                5 ->
                    // A query that writes (Room's RawQuery, a pragma): SupportSQLiteQuery
                    db.query(
                            SimpleSQLiteQuery(
                                "INSERT INTO t (id, v) VALUES (?, ?) RETURNING id",
                                arrayOf<Any>(id, text),
                            )
                        )
                        .use { it.moveToFirst() }
                else ->
                    db.query(
                            SimpleSQLiteQuery(
                                "INSERT INTO t (id, v) VALUES (?, ?) RETURNING id",
                                arrayOf<Any>(id, text),
                            ),
                            CancellationSignal(),
                        )
                        .use { it.moveToFirst() }
            }
            val case = "seed $seed way $way: ${text.visible()}"
            val read = db.single("SELECT v FROM t WHERE id = ?", id)
            if (read != expected) {
                failures += "$case stored ${read?.visible()} instead of ${expected.visible()}"
            }
            val length = db.single("SELECT length(v) FROM t WHERE id = ?", id)?.toInt()
            // SQLite counts the characters before the first NUL
            val counted = expected.substringBefore('\u0000')
            if (length != counted.codePointCount(0, counted.length)) {
                failures += "$case length $length"
            }
            if (db.single("SELECT count(*) FROM t WHERE v = ? AND id = ?", text, id) != "1") {
                failures += "$case not found by ="
            }
            if (
                text.isNotEmpty() &&
                    db.single("SELECT instr(v, ?) FROM t WHERE id = ?", text, id) != "1"
            ) {
                failures += "$case not found by instr"
            }
            val pattern = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            if (
                db.single(
                    "SELECT count(*) FROM t WHERE id = ? AND v LIKE ? ESCAPE '\\'",
                    id,
                    pattern,
                ) != "1"
            ) {
                failures += "$case not found by LIKE"
            }
            if (db.single("SELECT ?", text) != expected) {
                failures += "$case SELECT ? gives ${db.single("SELECT ?", text)?.visible()}"
            }
            val selected =
                db.query(SimpleSQLiteQuery("SELECT ?", arrayOf(text))).use {
                    it.moveToFirst()
                    it.getString(0)
                }
            if (selected != expected)
                failures += "$case SupportSQLiteQuery gives ${selected.visible()}"
            if (seed % 3 == 0) {
                val deleted = db.delete("t", "v = ? AND id = ?", arrayOf<Any>(text, id))
                if (deleted != 1) failures += "$case delete with arguments: $deleted rows"
            }
            if (failures.size > 8) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    /**
     * A note, a label read then saved again, ten times over (the editor saves what it read): the
     * title, the text and the label keep their form, and the label keeps finding the note. No
     * U+FEFF is gained or lost at each round trip.
     */
    @Test
    fun `texts read then written again keep their form`() {
        val database =
            Room.databaseBuilder(application, NotesDatabase::class.java, "binding-notes.db")
                .openHelperFactory(BackupOpenHelperFactory(application))
                .allowMainThreadQueries()
                .build()
                .also { databases += it }
        val dao = database.getBaseNoteDao()
        val labelDao = database.getLabelDao()
        val failures = mutableListOf<String>()
        for (seed in 0 until 150) {
            val random = Random(seed)
            val label = randomText(random).filterNot { it.isSurrogate() } + seed
            val note =
                randomNote(random)
                    .copy(
                        type = Type.NOTE,
                        title = randomText(random),
                        body = randomText(random),
                        labels = listOf(label),
                        spans = listOf(),
                        items = listOf(),
                    )
            runBlocking { labelDao.insert(Label(label, 0)) }
            var saved = dao.get(runBlocking { dao.insert(note) })!!
            val first = saved
            repeat(10) { round ->
                saved = dao.get(runBlocking { dao.insert(saved) })!!
                val storedLabel = runBlocking { labelDao.getAll().first() }.single().value
                runBlocking { labelDao.deleteAll() }
                runBlocking { labelDao.insert(Label(storedLabel, 0)) }
                val case = "seed $seed round $round"
                if (saved != first) {
                    failures +=
                        "$case: ${first.title.visible()} ${first.body.visible()} -> " +
                            "${saved.title.visible()} ${saved.body.visible()}"
                }
                if (storedLabel != label) failures += "$case label ${storedLabel.visible()}"
                if (
                    runBlocking { dao.getByLabel(storedLabel).first() }.map { it.id } !=
                        listOf(saved.id)
                ) {
                    failures += "$case: label ${label.visible()} without its note"
                }
            }
            if (first.title != stored(note.title) || first.body != stored(note.body)) {
                failures +=
                    "seed $seed first save: ${note.title.visible()} -> ${first.title.visible()}, " +
                        "${note.body.visible()} -> ${first.body.visible()}"
            }
            if (dao.getByTitle(note.title).map { it.id } != listOf(saved.id)) {
                failures += "seed $seed: not found by its title ${note.title.visible()}"
            }
            database.clearAllTables()
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    private fun openNotes(name: String) =
        Room.databaseBuilder(application, NotesDatabase::class.java, name)
            .openHelperFactory(BackupOpenHelperFactory(application))
            .allowMainThreadQueries()
            .build()
            .also { databases += it }

    private val tricky =
        randomNote(Random(1))
            .copy(
                type = Type.NOTE,
                title = "﻿Titre",
                body = "￾Maison\uD83D et \uDE00jardin",
                spans = listOf(),
                items = listOf(),
                labels = listOf("﻿Maison"),
            )

    private fun NotesDatabase.checkTricky(case: String) {
        val dao = getBaseNoteDao()
        val id = runBlocking { dao.insert(tricky) }
        val saved = dao.get(id)!!
        assertEquals(case, tricky.title.visible(), saved.title.visible())
        assertEquals(case, stored(tricky.body).visible(), saved.body.visible())
        runBlocking { getLabelDao().insert(Label("﻿Maison", 0)) }
        assertEquals(case, true, runBlocking { getLabelDao().exists("﻿Maison") })
        assertTrue(case, runBlocking { dao.getByLabel("﻿Maison").first() }.any { it.id == id })
    }

    /**
     * The check made when the database is opened, made again for each new instance: the database
     * closed then opened again (as after a restore, an encryption, a move to the public folder: the
     * instance is closed, the file replaced, a new instance built), its file replaced by another
     * database meanwhile, and a database opened by several threads at the same time.
     */
    @Test
    fun `the binding holds when the database is opened again or replaced`() {
        openNotes("binding-notes.db").apply {
            checkTricky("first opening")
            close()
        }
        openNotes("binding-notes.db").apply {
            assertEquals(1, getBaseNoteDao().getAll().size)
            checkTricky("opened again")
            close()
        }
        // Another database written, then copied over the first one (a restore, a decryption)
        openNotes("binding-other.db").apply {
            runBlocking { getBaseNoteDao().insert(tricky.copy(title = "Autre")) }
            checkpoint()
            close()
        }
        val target = application.getDatabasePath("binding-notes.db")
        listOf("-wal", "-shm").forEach { java.io.File(target.path + it).delete() }
        application.getDatabasePath("binding-other.db").copyTo(target, overwrite = true)
        openNotes("binding-notes.db").apply {
            assertEquals(listOf("Autre"), getBaseNoteDao().getAll().map { it.title })
            checkTricky("replaced")
            close()
        }
        // Opened by several threads at once: each write through the same check
        val database = openNotes("binding-notes.db")
        val pool = Executors.newFixedThreadPool(8)
        try {
            val ids =
                pool
                    .invokeAll(
                        List(8) { thread ->
                            Callable {
                                runBlocking {
                                    database
                                        .getBaseNoteDao()
                                        .insert(tricky.copy(title = "﻿$thread"))
                                }
                            }
                        },
                        30,
                        TimeUnit.SECONDS,
                    )
                    .map { it.get() }
            ids.forEachIndexed { thread, id ->
                assertEquals(
                    "﻿$thread".visible(),
                    database.getBaseNoteDao().get(id)!!.title.visible(),
                )
            }
        } finally {
            pool.shutdownNow()
        }
    }

    /**
     * Many writes (texts with emoji, some with a byte order mark at the start) through the wrapper
     * and without it: about the same time. The ratio is printed; the bound is generous (shared
     * machine), it only catches a cost that grows with the number of writes or the size of texts.
     */
    @Test
    fun `many writes through the binding cost about the same`() {
        val random = Random(42)
        val texts =
            List(4_000) {
                (if (it % 10 == 0) "﻿" else "") +
                    List(random.nextInt(50, 400)) { "mot 😀 é " }.joinToString("")
            }
        fun time(db: SupportSQLiteDatabase): Long {
            val start = System.nanoTime()
            db.beginTransaction()
            try {
                db.compileStatement("INSERT INTO t (v) VALUES (?)").use { statement ->
                    texts.forEach {
                        statement.bindString(1, it)
                        statement.executeInsert()
                        statement.clearBindings()
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            return (System.nanoTime() - start) / 1_000_000
        }
        val raw = openTable("binding-raw.db", FrameworkSQLiteOpenHelperFactory())
        val wrapped = openTable("binding.db")
        // Warm up both, then measure
        time(raw)
        time(wrapped)
        val rawMs = time(raw)
        val wrappedMs = time(wrapped)
        println("TextBindingFuzzTest: ${texts.size} writes, raw $rawMs ms, wrapped $wrappedMs ms")
        assertTrue("raw $rawMs ms, wrapped $wrappedMs ms", wrappedMs <= rawMs * 3 + 2_000)
        assertEquals(
            texts.first(),
            wrapped.single("SELECT v FROM t ORDER BY rowid LIMIT 1"),
        )
    }
}
