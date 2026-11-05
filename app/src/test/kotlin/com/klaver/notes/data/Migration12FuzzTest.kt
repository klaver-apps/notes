package com.klaver.notes.data

import android.content.ContextWrapper
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomString
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of [NotesDatabase.Companion.Migration12]: databases of version 11 with modification dates
 * of every kind (valid, 0, negative, the text 'timestamp', other texts, reals), migrated once, then
 * a second time (the version put back to 11). Only the invalid dates become the creation date,
 * every other value of every note is unchanged, and a second run changes nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class Migration12FuzzTest {

    private val context = ContextWrapper(ApplicationProvider.getApplicationContext())
    private val file
        get() = context.getDatabasePath(NotesDatabase.DATABASE_NAME)

    @After
    fun tearDown() {
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private fun note(random: Random) =
        BaseNote(
            0,
            Type.entries.random(random),
            Folder.entries.random(random),
            BaseNote.COLOR_DEFAULT,
            randomString(random),
            random.nextBoolean(),
            random.nextLong(1, 4_102_444_800_000),
            random.nextLong(1, 4_102_444_800_000),
            listOf(),
            randomString(random, 100),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun openCurrent() =
        NotesDatabase.builder(context, dataInPublic = false).allowMainThreadQueries().build()

    /** Every column of every note, as SQLite holds it (type included). */
    private fun rows(): List<Map<String, Pair<Int, String?>>> =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM BaseNote ORDER BY id", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            cursor.columnNames.associateWith { name ->
                                val index = cursor.getColumnIndexOrThrow(name)
                                cursor.getType(index) to
                                    if (cursor.getType(index) == Cursor.FIELD_TYPE_NULL) null
                                    else cursor.getString(index)
                            }
                        )
                    }
                }
            }
        }

    private fun setVersion11(update: (SQLiteDatabase) -> Unit = {}) {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            update(db)
            db.version = 11
        }
    }

    private fun migrate() {
        openCurrent().apply { getBaseNoteDao().getAll() }.close()
    }

    @Test
    fun `migration 12 repairs only invalid dates, and twice changes nothing more`() {
        var notes = 0
        for (seed in 0 until 30) {
            val random = Random(seed)
            context.deleteDatabase(NotesDatabase.DATABASE_NAME)
            openCurrent()
                .apply {
                    runBlocking {
                        repeat(1 + random.nextInt(12)) { getBaseNoteDao().insert(note(random)) }
                    }
                }
                .close()
            val values =
                listOf(
                    "0",
                    "-1",
                    "-1700000000000",
                    "'timestamp'",
                    "'1700000000000'",
                    "1.5e12",
                    "''",
                )
            setVersion11 { db ->
                db.rawQuery("SELECT id FROM BaseNote", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        if (random.nextBoolean()) {
                            db.execSQL(
                                "UPDATE BaseNote SET modifiedTimestamp = ${values.random(random)} WHERE id = ${cursor.getLong(0)}"
                            )
                        }
                    }
                }
            }
            val before = rows()

            migrate()
            val once = rows()
            setVersion11()
            migrate()
            val twice = rows()

            assertEquals("seed $seed: second migration", once, twice)
            assertEquals("seed $seed", before.size, once.size)
            before.zip(once).forEach { (old, new) ->
                notes++
                val (type, value) = old.getValue("modifiedTimestamp")
                val valid = type == Cursor.FIELD_TYPE_INTEGER && value!!.toLong() > 0
                val expected = if (valid) old else old + ("modifiedTimestamp" to old["timestamp"]!!)
                assertEquals("seed $seed: modifiedTimestamp $type '$value'", expected, new)
            }
        }
        assertEquals(true, notes > 150)
    }
}
