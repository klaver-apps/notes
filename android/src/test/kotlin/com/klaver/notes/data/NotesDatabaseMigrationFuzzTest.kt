package com.klaver.notes.data

import android.content.ContentValues
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomItem
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomSpan
import com.klaver.notes.data.ConvertersFuzzTest.Companion.randomString
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the database migrations: random notes written in a database of the first version
 * (schema `android/schemas/.../1.json`), opened by the current version, all there unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NotesDatabaseMigrationFuzzTest {

    private val context = ContextWrapper(ApplicationProvider.getApplicationContext())
    private var database: NotesDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private class Row(
        val type: String,
        val folder: String,
        val title: String,
        val pinned: Boolean,
        val timestamp: Long,
        val labels: List<String>,
        val body: String,
        val spans: String,
        val items: String,
    )

    /** Writes a database of version 1 with [rows] and [labels]. */
    private fun createVersion1(rows: List<Row>, labels: List<String>) {
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
        val file = context.getDatabasePath(NotesDatabase.DATABASE_NAME)
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_BaseNote_id_folder_pinned_timestamp_labels` ON `BaseNote` (`id`, `folder`, `pinned`, `timestamp`, `labels`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `Label` (`value` TEXT NOT NULL, PRIMARY KEY(`value`))"
            )
            rows.forEach { row ->
                db.insertOrThrow(
                    "BaseNote",
                    null,
                    ContentValues().apply {
                        put("type", row.type)
                        put("folder", row.folder)
                        put("title", row.title)
                        put("pinned", if (row.pinned) 1 else 0)
                        put("timestamp", row.timestamp)
                        put("labels", Converters.labelsToJson(row.labels))
                        put("body", row.body)
                        put("spans", row.spans)
                        put("items", row.items)
                    },
                )
            }
            labels.forEach { label ->
                db.insertOrThrow("Label", null, ContentValues().apply { put("value", label) })
            }
            db.version = 1
        }
    }

    private fun openCurrent(): NotesDatabase =
        NotesDatabase.builder(context, dataInPublic = false).allowMainThreadQueries().build().also {
            database = it
        }

    private fun randomRow(random: Random) =
        Row(
            type = Type.entries.random(random).name,
            folder = Folder.entries.random(random).name,
            title = randomString(random),
            pinned = random.nextBoolean(),
            timestamp = random.nextLong(0, 4_102_444_800_000),
            labels = List(random.nextInt(3)) { "L${random.nextInt(5)}" }.distinct(),
            body = randomString(random, 200),
            spans = Converters.spansToJson(List(random.nextInt(3)) { randomSpan(random) }),
            items = Converters.itemsToJson(List(random.nextInt(5)) { randomItem(random) }),
        )

    @Test
    fun `notes of the first version are all there after the migrations`() {
        for (seed in 0 until 25) {
            val random = Random(seed)
            val rows = List(random.nextInt(1, 15)) { randomRow(random) }
            val labels = List(random.nextInt(6)) { randomString(random).ifEmpty { "x" } }.distinct()
            createVersion1(rows, labels)

            val db = openCurrent()
            val notes = db.getBaseNoteDao().getAll().sortedBy { it.id }

            assertEquals("seed $seed", rows.size, notes.size)
            rows.zip(notes).forEach { (row, note) ->
                assertEquals("seed $seed", row.title, note.title)
                assertEquals("seed $seed", row.body, note.body)
                assertEquals("seed $seed", row.timestamp, note.timestamp)
                assertEquals("seed $seed", row.pinned, note.pinned)
                assertEquals("seed $seed", row.labels, note.labels)
                assertEquals("seed $seed", Converters.jsonToSpans(row.spans), note.spans)
                assertEquals("seed $seed", Converters.jsonToItems(row.items), note.items)
            }
            val migratedLabels = runBlocking { db.getLabelDao().getAll().first() }
            assertEquals("seed $seed", labels.toSet(), migratedLabels.map { it.value }.toSet())
            assertEquals(
                "seed $seed: label orders",
                labels.size,
                migratedLabels.map { it.order }.toSet().size,
            )
            db.close()
            database = null
        }
    }

    @Test
    fun `migrated notes are modified when they were created`() {
        val row = Row("NOTE", "NOTES", "T", false, 1_600_000_000_000, listOf(), "B", "[]", "[]")
        createVersion1(listOf(row), listOf())

        val note = openCurrent().getBaseNoteDao().getAll().single()

        assertEquals(row.timestamp, note.modifiedTimestamp)
    }

    @Test
    fun `modification dates left at 0 by the former migration 6 are repaired`() {
        val rows =
            listOf(1_600_000_000_000, 1_600_000_100_000, 1_600_000_200_000).map { timestamp ->
                Row("NOTE", "NOTES", "T", false, timestamp, listOf(), "B", "[]", "[]")
            }
        createVersion1(rows, listOf())
        openCurrent().apply { getBaseNoteDao().getAll() }.close() // Migrated to the last version
        database = null
        // As the former migration 6 left them, in a database of version 11
        val file = context.getDatabasePath(NotesDatabase.DATABASE_NAME)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("UPDATE BaseNote SET modifiedTimestamp = 'timestamp' WHERE id = 1")
            db.execSQL("UPDATE BaseNote SET modifiedTimestamp = 0 WHERE id = 2")
            db.execSQL("UPDATE BaseNote SET modifiedTimestamp = 1700000000000 WHERE id = 3")
            db.version = 11
        }

        val notes = openCurrent().getBaseNoteDao().getAll().sortedBy { it.id }

        assertEquals(
            listOf(1_600_000_000_000, 1_600_000_100_000, 1_700_000_000_000),
            notes.map { it.modifiedTimestamp },
        )
    }
}
