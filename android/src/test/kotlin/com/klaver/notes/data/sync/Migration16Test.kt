package com.klaver.notes.data.sync

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.BackupOpenHelperFactory
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.Type
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [NotesDatabase.Companion.Migration16] on a database of version 15 made as Room made it (schema
 * `android/schemas/…/15.json`), with notes, a list, attachments, labels, their tracking and a
 * paired device: the column of the pages, the index of their text and the two marks of the devices
 * are added, and nothing that was there is written again (no note, no label, no revision). The
 * tracking then follows the pages, and a second run keeps everything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class Migration16Test {

    private val context = ContextWrapper(ApplicationProvider.getApplicationContext())
    private val file
        get() = context.getDatabasePath(NotesDatabase.DATABASE_NAME)

    private var opened: NotesDatabase? = null

    @After
    fun tearDown() {
        opened?.close()
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private fun openAsTheApp(): NotesDatabase =
        NotesDatabase.builder(context, dataInPublic = false)
            .openHelperFactory(BackupOpenHelperFactory(context))
            .allowMainThreadQueries()
            .build()
            .also { opened = it }

    private fun raw(block: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(block)
    }

    private fun SQLiteDatabase.rows(table: String, columns: String = "*"): List<String> =
        rawQuery("SELECT $columns FROM `$table` ORDER BY 1", null).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { row ->
                    (0 until row.columnCount).joinToString("|") { row.getString(it) ?: "NULL" }
                }
                .toList()
        }

    private fun SQLiteDatabase.columns(table: String): List<String> =
        rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { it.getString(it.getColumnIndexOrThrow("name")) }
                .toList()
        }

    /** A database of version 15, table for table as Room made it, filled as the app left it. */
    private fun createVersion15() {
        val schema =
            JSONObject(File("schemas/com.klaver.notes.data.NotesDatabase/15.json").readText())
                .getJSONObject("database")
        assertEquals(15, schema.getInt("version"))
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: org.json.JSONArray()
                for (i in 0 until indices.length()) {
                    db.execSQL(
                        indices
                            .getJSONObject(i)
                            .getString("createSql")
                            .replace(
                                "\${TABLE_NAME}",
                                table,
                            )
                    )
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) db.execSQL(setup.getString(index))

            fun note(type: String, title: String, folder: String, more: Map<String, String>) {
                val columns =
                    mapOf(
                        "type" to type,
                        "folder" to folder,
                        "color" to "DEFAULT",
                        "title" to title,
                        "pinned" to "0",
                        "timestamp" to "1000",
                        "modifiedTimestamp" to "2000",
                        "labels" to "[]",
                        "body" to "",
                        "spans" to "[]",
                        "items" to "[]",
                        "images" to "[]",
                        "files" to "[]",
                        "audios" to "[]",
                        "reminders" to "[]",
                        "viewMode" to "EDIT",
                        "isPinnedToStatus" to "0",
                        "hidden" to "0",
                    ) + more
                db.execSQL(
                    "INSERT INTO BaseNote (${columns.keys.joinToString()}) VALUES (${columns.keys.joinToString { "?" }})",
                    columns.values.toTypedArray(),
                )
            }
            note(
                "NOTE",
                "Réunion 🍐",
                "NOTES",
                mapOf(
                    "body" to "Texte de la réunion",
                    "labels" to "[\"Travail\"]",
                    "spans" to "[{\"bold\":true,\"start\":0,\"end\":5}]",
                    "reminders" to "[{\"id\":1,\"dateTime\":4102444800000}]",
                ),
            )
            note(
                "LIST",
                "Courses",
                "NOTES",
                mapOf(
                    "items" to
                        "[{\"body\":\"Lait\",\"checked\":true,\"isChild\":false,\"order\":0}," +
                            "{\"body\":\"Pain\",\"checked\":false,\"isChild\":false,\"order\":1}]"
                ),
            )
            note(
                "NOTE",
                "Pièces jointes",
                "ARCHIVED",
                mapOf(
                    "images" to
                        "[{\"localName\":\"photo.jpg\",\"originalName\":\"IMG.jpg\",\"mimeType\":\"image/jpeg\"}]",
                    "files" to
                        "[{\"localName\":\"facture.pdf\",\"originalName\":\"Facture.pdf\",\"mimeType\":\"application/pdf\"}]",
                    "audios" to "[{\"name\":\"memo.m4a\",\"duration\":1200,\"timestamp\":3000}]",
                ),
            )
            note("NOTE", "Masquée", "DELETED", mapOf("hidden" to "1", "body" to "Secret"))
            db.execSQL("INSERT INTO Label VALUES ('Travail', 0), ('Maison', 1)")
            // Their tracking, as the triggers of the version 15 kept it
            db.execSQL(
                "INSERT INTO SyncState (id, revision, remoteOrigin, databaseId) VALUES (0, 9, NULL, 'database00000000')"
            )
            for (id in 1..4) {
                db.execSQL(
                    "INSERT INTO NoteSync (noteId, syncId, revision, origin) VALUES (?, ?, ?, ?)",
                    arrayOf<Any?>(
                        id,
                        "note${id}000000000000000",
                        id + 2,
                        if (id == 2) "pc" else null,
                    ),
                )
            }
            db.execSQL(
                "INSERT INTO LabelSync (value, syncId, revision, origin) VALUES ('Travail', 'label10000000000', 1, NULL), ('Maison', 'label20000000000', 2, NULL)"
            )
            db.execSQL(
                "INSERT INTO DeletedNote (syncId, noteId, revision, deletedTimestamp, origin) VALUES ('gone000000000000', 7, 8, 5000, NULL)"
            )
            db.execSQL(
                "INSERT INTO AttachmentHash (subfolder, name, sha256, size, lastModified) VALUES ('Images', 'photo.jpg', 'abc', 10, 20)"
            )
            db.execSQL(
                "INSERT INTO SyncDevice (device, databaseId, receivedRevision, acknowledgedRevision, lastSyncTimestamp, labelsBase) VALUES ('device0000000000', 'base', 3, 4, 5, '[]')"
            )
            db.execSQL(
                "INSERT INTO SyncNoteBase (device, syncId, content) VALUES ('device0000000000', 'note1000000000000000', '{}')"
            )
            db.execSQL(
                "INSERT INTO PendingAttachment (subfolder, name, sha256, size) VALUES ('Files', 'wanted.pdf', 'def', 30)"
            )
            db.version = 15
        }
    }

    private val kept =
        listOf(
            "Label",
            "NoteSync",
            "LabelSync",
            "DeletedNote",
            "SyncState",
            "AttachmentHash",
            "SyncNoteBase",
            "PendingAttachment",
        )

    @Test
    fun `the pages, their index and the marks are added and nothing else changes`() {
        createVersion15()
        val before = HashMap<String, List<String>>()
        lateinit var noteColumns: String
        lateinit var deviceColumns: String
        raw { db ->
            noteColumns = db.columns("BaseNote").joinToString { "`$it`" }
            deviceColumns = db.columns("SyncDevice").joinToString { "`$it`" }
            kept.forEach { before[it] = db.rows(it) }
            before["BaseNote"] = db.rows("BaseNote", noteColumns)
            before["SyncDevice"] = db.rows("SyncDevice", deviceColumns)
        }

        val database = openAsTheApp()
        val notes = database.getBaseNoteDao()
        val read = notes.getAll().sortedBy { it.id }
        assertEquals(
            listOf("Réunion 🍐", "Courses", "Pièces jointes", "Masquée"),
            read.map { it.title },
        )
        assertTrue(read.all { it.pages.isEmpty() })
        assertEquals(listOf("Lait", "Pain"), read[1].items.map { it.body })
        assertEquals("photo.jpg", read[2].images.single().localName)
        assertEquals("facture.pdf", read[2].files.single().localName)
        assertEquals("memo.m4a", read[2].audios.single().name)
        assertTrue(read[3].hidden)
        runBlocking {
            assertEquals(emptyList<String>(), notes.getPageTextNames())
            val device = database.getSyncDao().getDevice("device0000000000")!!
            assertEquals(3L, device.receivedRevision)
            assertNull(device.sentRevision)
            assertNull(device.seenRevision)
            // Nothing took a revision: no note is seen as changed, none is sent again
            assertEquals(9L, database.getSyncDao().getRevision())
        }
        database.close()
        raw { db ->
            assertEquals(16, db.version)
            kept.forEach { assertEquals(it, before[it], db.rows(it)) }
            assertEquals(before["BaseNote"], db.rows("BaseNote", noteColumns))
            assertEquals(before["SyncDevice"], db.rows("SyncDevice", deviceColumns))
            assertEquals(listOf("[]", "[]", "[]", "[]"), db.rows("BaseNote", "pages"))
            assertEquals(noteColumns + ", `pages`", db.columns("BaseNote").joinToString { "`$it`" })
            assertEquals(
                "$deviceColumns, `sentRevision`, `seenRevision`",
                db.columns("SyncDevice").joinToString { "`$it`" },
            )
        }

        // The tracking follows the pages: a document made and changed takes revisions
        val again = openAsTheApp()
        runBlocking {
            val dao = again.getBaseNoteDao()
            val sync = again.getSyncDao()
            val page = NotePage(id = "a".repeat(32), original = NoteFile("scan.jpg"))
            val id = dao.insert(read[0].copy(id = 0, type = Type.DOCUMENT, pages = listOf(page)))
            assertEquals(10L, sync.getNoteSync(id)!!.revision)
            dao.updatePages(id, listOf(page.copy(processed = "page.jpg")))
            assertEquals(11L, sync.getNoteSync(id)!!.revision)
            // Written as they were: no change
            dao.updatePages(id, listOf(page.copy(processed = "page.jpg")))
            assertEquals(11L, sync.getRevision())
            assertEquals("page.jpg", dao.get(id)!!.pages.single().processed)
            assertEquals(Type.DOCUMENT, dao.get(id)!!.type)
            sync.putDevice(
                sync.getDevice("device0000000000")!!.copy(sentRevision = 11, seenRevision = 6)
            )
        }
        again.close()

        // Run again (the version set back): what is there is kept
        raw { db -> db.execSQL("PRAGMA user_version = 15") }
        val third = openAsTheApp()
        runBlocking {
            assertEquals(5, third.getBaseNoteDao().getAll().size)
            assertEquals(
                "page.jpg",
                third
                    .getBaseNoteDao()
                    .getAll()
                    .single { it.type == Type.DOCUMENT }
                    .pages[0]
                    .processed,
            )
            val device = third.getSyncDao().getDevice("device0000000000")!!
            assertEquals(11L, device.sentRevision)
            assertEquals(6L, device.seenRevision)
        }
    }

    /**
     * The oldest database the app updates is the version 15 (the one of the Pixel 9a, 22b): the
     * migrations of before are gone. An older one is neither migrated nor deleted (no destructive
     * migration): its opening fails, saying which migration is missing, and its notes stay.
     */
    @Test
    fun `a database older than the version 15 fails to open and is kept`() {
        createVersion15()
        raw { db -> db.execSQL("PRAGMA user_version = 14") }
        lateinit var before: List<String>
        raw { db -> before = db.rows("BaseNote") }

        val failure =
            assertThrows(IllegalStateException::class.java) {
                openAsTheApp().getBaseNoteDao().getAll()
            }

        assertTrue(failure.message, failure.message!!.contains("from 14 to 16"))
        opened?.close()
        opened = null
        raw { db ->
            assertEquals(14, db.version)
            assertEquals(before, db.rows("BaseNote"))
            assertEquals(4, before.size)
        }
    }

    @Test
    fun `a database made by this version has the same tables as a migrated one`() {
        createVersion15()
        openAsTheApp().also { it.getBaseNoteDao().count() }.close()
        fun schema(): List<String> {
            lateinit var tables: List<String>
            raw { db ->
                tables =
                    listOf("BaseNote", "SyncDevice", "PageTextIndex").map { table ->
                        table +
                            db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
                                generateSequence { if (cursor.moveToNext()) cursor else null }
                                    .map { row ->
                                        // name, type, notnull, default, primary key
                                        (1..5).joinToString(":") { row.getString(it) ?: "" }
                                    }
                                    .toList()
                            }
                    }
            }
            return tables
        }
        val migrated = schema()
        opened = null
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)

        openAsTheApp().also { it.getBaseNoteDao().count() }.close()

        assertEquals(migrated, schema())
    }
}
