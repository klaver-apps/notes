package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The schema of the database and its versions. The schema of each version is kept in
 * `desktop/schemas/<version>.sql`: a change of the tables without a new version makes
 * [theSchemaIsTheOneKeptForItsVersion] fail.
 */
class SchemaTest {
    private val dir: File = Files.createTempDirectory("notes-schema-test").toFile()
    private val file = File(dir, "notes.db")

    @After fun cleanUp() = check(dir.deleteRecursively())

    private fun schemaFile(version: Int) = File("schemas/$version.sql")

    private val clock = { 0L }

    @Test
    fun theSchemaIsTheOneKeptForItsVersion() {
        val sql = Sql.open(file, TEST_KEY)
        Schema.migrate(sql, file)
        val schema = Schema.describe(sql)
        assertEquals(Schema.VERSION, Schema.version(sql))
        assertEquals(Schema.VERSION, Schema.MIGRATIONS.last().version)
        sql.close()

        val kept = schemaFile(Schema.VERSION)
        if (System.getProperty("notes.schema.record") == "true") {
            kept.parentFile.mkdirs()
            kept.writeText(schema)
        }
        assertTrue(
            "No ${kept.path}: a new version of the schema is recorded with " +
                "./gradlew :desktop:test --tests '*SchemaTest*' -Pnotes.schema.record",
            kept.isFile,
        )
        assertEquals(
            "The schema changed: it takes a new version and a migration (Schema.MIGRATIONS)",
            kept.readText(),
            schema,
        )
    }

    @Test
    fun everyOlderVersionMigratesToTheSameSchema() {
        val expected = schemaFile(Schema.VERSION).readText()
        for (version in 1 until Schema.VERSION) {
            val old = File(dir, "v$version.db")
            val sql = Sql.open(old, TEST_KEY)
            // The database as the version made it
            Schema.migrate(sql, old, Schema.MIGRATIONS.filter { it.version <= version })
            assertEquals(schemaFile(version).readText(), Schema.describe(sql))
            Schema.migrate(sql, old)
            assertEquals("from version $version", expected, Schema.describe(sql))
            sql.close()
        }
        // Versions are numbered one after the other from 1
        assertEquals((1..Schema.VERSION).toList(), Schema.MIGRATIONS.map { it.version })
    }

    private val next =
        Schema.MIGRATIONS +
            Migration(Schema.VERSION + 1) { sql ->
                sql.execute("ALTER TABLE Device ADD COLUMN note TEXT")
                sql.execute("CREATE TABLE Setting (name TEXT NOT NULL PRIMARY KEY, value TEXT)")
            }

    @Test
    fun aMigrationKeepsTheDataAndACopyOfTheFileBefore() {
        val id =
            NotesDatabase.open(file, TEST_KEY).use { database ->
                database.writeBlocking { addLabel("Label") }
                database.writeBlocking { createNote(Note(title = "Before the migration")) }.id
            }
        val databaseId = NotesDatabase.open(file, TEST_KEY).use { it.readBlocking { databaseId() } }

        NotesDatabase.open(file, TEST_KEY, clock, next).use { database ->
            assertEquals("Before the migration", database.readBlocking { note(id) }!!.note.title)
            assertEquals(databaseId, database.readBlocking { databaseId() })
            assertEquals(2L, database.readBlocking { revision() })
            database.writeBlocking { createNote(Note(title = "After")) }
        }
        val sql = Sql.open(file, TEST_KEY)
        assertEquals(Schema.VERSION + 1, Schema.version(sql))
        assertEquals(0L, sql.long("SELECT count(*) FROM Setting"))
        sql.close()

        // The file as it was before, encrypted the same
        val backup = File(dir, "notes.db.v${Schema.VERSION}.bak")
        assertTrue(backup.isFile)
        assertFalse(containsPlainText(dir, "Before the migration"))
        NotesDatabase.open(backup, TEST_KEY).use { database ->
            assertEquals(1, database.readBlocking { noteCount() })
        }
    }

    /**
     * The version 4 (the documents): a database of version 3 with notes, a list, attachments and a
     * paired device gets the index of the text of the pages, empty, and nothing else changes: no
     * note is written again, none takes a revision.
     */
    @Test
    fun theVersion4AddsTheIndexOfTheTextOfThePagesAndKeepsEverything() {
        val version3 = Schema.MIGRATIONS.filter { it.version <= 3 }
        val list =
            Note(
                type = NoteType.LIST,
                title = "Courses",
                items = listOf(NoteItem("Lait", checked = true), NoteItem("Pain")),
            )
        val attached =
            Note(
                title = "Pièces jointes",
                images = listOf(NoteFile("photo.jpg", "IMG.jpg", "image/jpeg")),
                files = listOf(NoteFile("facture.pdf", "Facture.pdf", "application/pdf")),
                audios = listOf(NoteAudio("memo.m4a", 1200, 3000)),
                hidden = true,
            )
        val ids =
            NotesDatabase.open(file, TEST_KEY, clock, version3).use { database ->
                database.writeBlocking {
                    addLabel("Travail")
                    putAttachment(StoredAttachment(AttachmentKind.IMAGE, "photo.jpg", "ab", 10))
                    putPendingAttachment(StoredAttachment(AttachmentKind.FILE, "x.pdf", "cd", 20))
                    putDevice(
                        DeviceSync("device", "base", 3, 4, 5, sentRevision = 6, seenRevision = 7)
                    )
                    listOf(
                            Note(title = "Réunion 🍐", body = "Texte", labels = listOf("Travail")),
                            list,
                            attached,
                        )
                        .map { createNote(it).id }
                        .also { setNoteBase("device", it[0], Note(title = "Réunion")) }
                }
            }
        val sql3 = Sql.open(file, TEST_KEY)
        assertEquals(3, Schema.version(sql3))
        val tables =
            listOf(
                "Note",
                "Label",
                "SyncState",
                "Attachment",
                "PendingAttachment",
                "Device",
                "NoteBase",
            )
        fun Sql.dump() = tables.associateWith { table ->
            query("SELECT * FROM $table ORDER BY 1") { row ->
                (1..row.metaData.columnCount).joinToString("|") { row.getString(it) ?: "NULL" }
            }
        }
        val before = sql3.dump()
        sql3.close()

        NotesDatabase.open(file, TEST_KEY).use { database ->
            val notes = database.readBlocking { allNotes() }.associateBy { it.id }
            assertEquals("Réunion 🍐", notes.getValue(ids[0]).note.title)
            assertEquals(list, notes.getValue(ids[1]).note)
            assertEquals(attached, notes.getValue(ids[2]).note)
            assertTrue(notes.values.all { it.note.pages.isEmpty() })
            assertEquals(emptySet<String>(), database.readBlocking { pageTextNames() })
            assertEquals(4L, database.readBlocking { revision() })
            assertEquals(7L, database.readBlocking { device("device") }!!.seenRevision)
        }
        val sql4 = Sql.open(file, TEST_KEY)
        assertEquals(4, Schema.version(sql4))
        assertEquals(before, sql4.dump())
        assertEquals(0L, sql4.long("SELECT count(*) FROM PageTextIndex"))
        sql4.close()
        // The file as it was before, encrypted the same
        val backup = File(dir, "notes.db.v3.bak")
        assertTrue(backup.isFile)
        assertFalse(containsPlainText(dir, "Réunion"))
    }

    @Test
    fun aDatabaseOfANewerVersionIsRefusedAndLeftAsItIs() {
        NotesDatabase.open(file, TEST_KEY, clock, next).use { database ->
            database.writeBlocking { createNote(Note(title = "Written by a newer app")) }
            database.checkpoint()
        }
        val before = file.readBytes()

        val failure =
            assertThrows(DatabaseTooNewException::class.java) { NotesDatabase.open(file, TEST_KEY) }

        assertEquals(Schema.VERSION + 1, failure.version)
        assertEquals(Schema.VERSION, failure.known)
        NotesDatabase.open(file, TEST_KEY, clock, next).use { database ->
            assertEquals(1, database.readBlocking { noteCount() })
        }
        assertEquals(before.size, file.readBytes().size)
    }

    @Test
    fun aMigrationThatFailsLeavesTheDatabaseAtItsVersion() {
        val id =
            NotesDatabase.open(file, TEST_KEY).use { database ->
                database.writeBlocking { createNote(Note(title = "Kept")) }.id
            }
        val broken =
            Schema.MIGRATIONS +
                Migration(Schema.VERSION + 1) { sql ->
                    sql.execute("CREATE TABLE Half (id INTEGER)")
                    sql.execute("DELETE FROM Note")
                    error("the migration fails")
                }

        assertThrows(IllegalStateException::class.java) {
            NotesDatabase.open(file, TEST_KEY, clock, broken)
        }

        NotesDatabase.open(file, TEST_KEY).use { database ->
            assertEquals("Kept", database.readBlocking { note(id) }!!.note.title)
        }
        val sql = Sql.open(file, TEST_KEY)
        assertEquals(Schema.VERSION, Schema.version(sql))
        assertEquals(0L, sql.long("SELECT count(*) FROM sqlite_master WHERE name = 'Half'"))
        sql.close()
    }
}
