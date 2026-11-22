package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.Sql
import com.klaver.notes.desktop.data.StoredLabel
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.sync.SyncFormat
import java.io.File
import java.nio.file.Files
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The database of Notes Android, written and read by the Linux app. */
class AndroidDatabaseTest {
    private val dir: File = Files.createTempDirectory("notes-android-db-test").toFile()

    @After fun delete() = check(dir.deleteRecursively())

    private fun stored(id: String, note: Note) = StoredNote(id, note, revision = 1, origin = null)

    /**
     * The tables written are those of the database of Android: when Android gets a new version of
     * its database, this test tells that [AndroidDatabase] must follow.
     */
    @Test
    fun theTablesAreThoseOfTheDatabaseOfAndroid() {
        val schemas = File("../android/schemas/com.klaver.notes.data.NotesDatabase")
        val latest = schemas.list()!!.mapNotNull { it.removeSuffix(".json").toIntOrNull() }.max()
        assertEquals("AndroidDatabase.VERSION", latest, AndroidDatabase.VERSION)
        val schema =
            Json.parseToJsonElement(File(schemas, "$latest.json").readText())
                .jsonObject
                .getValue("database")
                .jsonObject
        assertEquals(
            AndroidDatabase.IDENTITY_HASH,
            schema.getValue("identityHash").jsonPrimitive.content,
        )
        val expected =
            schema.getValue("entities").jsonArray.flatMap { entity ->
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                fun sql(element: kotlinx.serialization.json.JsonElement) =
                    element.jsonObject
                        .getValue("createSql")
                        .jsonPrimitive
                        .content
                        .replace("\${TABLE_NAME}", table)
                listOf(sql(entity)) +
                    entity.jsonObject["indices"]?.jsonArray.orEmpty().map { sql(it) }
            } +
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
        assertEquals(expected, AndroidDatabase.SCHEMA)
    }

    @Test
    fun whatIsWrittenIsReadBack() {
        val notes = SampleData.notes().map { (id, note) -> stored(id, note) }
        val labels =
            listOf("Travail", "Maison/Jardin").mapIndexed { index, value ->
                StoredLabel("1abe1000000000000000000000%06x".format(index), value, index, 1, null)
            }
        val file = File(dir, "NotallyDatabase")
        val ids = AndroidDatabase.write(file, BackupSnapshot(notes, labels, revision = 7))
        assertEquals(notes.size, ids.size)
        val read = AndroidDatabase.read(file)
        assertEquals(0, read.corrupted)
        assertEquals(
            notes.associate { it.id to it.note },
            read.notes.associate {
                it.syncId to
                    it.note.withLinks { id -> read.notes.first { n -> n.originalId == id }.syncId }
            },
        )
        assertEquals(
            labels.map { it.value to it.id }.toSet(),
            read.labels.map { it.value to it.syncId }.toSet(),
        )
        // A database of the version of Android, that Room opens as its own
        Sql.openPlain(file).use { sql ->
            assertEquals(AndroidDatabase.VERSION.toLong(), sql.long("PRAGMA user_version"))
            assertEquals(7L, sql.long("SELECT revision FROM SyncState"))
            assertEquals(
                AndroidDatabase.IDENTITY_HASH,
                sql.queryOne("SELECT identity_hash FROM room_master_table") { it.getString(1) },
            )
        }
    }

    /**
     * A document is written with its pages, in the column and the JSON of Android
     * (`Converters.pagesToJson`: the classes of the shared module), and read back the same.
     */
    @Test
    fun aDocumentIsWrittenAndReadBackWithItsPages() {
        val pages =
            listOf(
                NotePage(
                    id = "a".repeat(32),
                    original = NoteFile("photo.jpg", "IMG_1.jpg", "image/jpeg"),
                    processed = "page.jpg",
                    settings =
                        PageSettings(
                            quad =
                                PageQuad(
                                    PagePoint(0.1, 0.1),
                                    PagePoint(0.9, 0.1),
                                    PagePoint(0.9, 0.9),
                                    PagePoint(0.1, 0.9),
                                ),
                            rotation = 270,
                            colorMode = PageColorMode.BLACK_AND_WHITE,
                            sourceWidth = 4_000,
                            sourceHeight = 3_000,
                        ),
                    text = PageTextRef("text.json", "page.jpg"),
                ),
                NotePage(
                    id = "b".repeat(32),
                    original = NoteFile("kept.png", "reçu.png", "image/png"),
                ),
                NotePage(
                    id = "c".repeat(32),
                    kind = NotePageKind.PDF,
                    original = NoteFile("contract.pdf", "Contrat \"2026\".pdf", "application/pdf"),
                    pageCount = 12,
                    text = PageTextRef("contract.json", "contract.pdf", partial = true),
                ),
            )
        val document =
            Note(
                type = NoteType.DOCUMENT,
                title = "Assurance",
                body = "Contrat",
                hidden = true,
                timestamp = 5,
                modifiedTimestamp = 6,
                pages = pages,
            )
        val id = "d0c00000000000000000000000000001"
        val file = File(dir, "NotallyDatabase")
        AndroidDatabase.write(file, BackupSnapshot(listOf(stored(id, document)), emptyList()))

        val read = AndroidDatabase.read(file)
        assertEquals(0, read.corrupted)
        assertEquals(id, read.notes.single().syncId)
        assertEquals(document, read.notes.single().note)
        Sql.openPlain(file).use { sql ->
            assertEquals("DOCUMENT", sql.queryOne("SELECT type FROM BaseNote") { it.getString(1) })
            // The JSON the phone reads: the list of the pages as the devices exchange them
            assertEquals(
                pages,
                SyncFormat.json.decodeFromString(
                    ListSerializer(NotePage.serializer()),
                    sql.queryOne("SELECT pages FROM BaseNote") { it.getString(1) }!!,
                ),
            )
            // The index of the search is not part of a backup: each app makes it again
            assertEquals(0L, sql.long("SELECT count(*) FROM PageTextIndex"))
        }
    }

    @Test
    fun theColumnsHaveTheFormOfAndroid() {
        val note =
            Note(
                type = NoteType.LIST,
                title = "Liste",
                labels = listOf("Maison/Jardin", "Dit \"bio\""),
                items =
                    listOf(
                        NoteItem("Fait", checked = true, checkedTimestamp = 5),
                        NoteItem("À faire"),
                        NoteItem("Sous-tâche", isChild = true),
                    ),
            )
        val file = File(dir, "NotallyDatabase")
        AndroidDatabase.write(
            file,
            BackupSnapshot(listOf(stored("a".repeat(32), note)), emptyList()),
        )
        Sql.openPlain(file).use { sql ->
            // The label as Android looks for the notes of a label (LIKE on the column)
            assertEquals(
                """["Maison\/Jardin","Dit \"bio\""]""",
                sql.queryOne("SELECT labels FROM BaseNote") { it.getString(1) },
            )
            // The checked task after the others, its order telling its place in the list
            val items =
                Json.parseToJsonElement(
                        sql.queryOne("SELECT items FROM BaseNote") { it.getString(1) }!!
                    )
                    .jsonArray
                    .map { it.jsonObject }
            assertEquals(
                listOf("À faire" to 1, "Sous-tâche" to 2, "Fait" to 0),
                items.map {
                    it.getValue("body").jsonPrimitive.content to
                        it.getValue("order").jsonPrimitive.content.toInt()
                },
            )
        }
        assertEquals(note, AndroidDatabase.read(file).notes.single().note)
    }

    @Test
    fun textsThatSqliteOrJsonCouldBreakAreKept() {
        val body = "avant\u0000après \uD83D seul"
        val note =
            Note(
                title = "Titre",
                body = body,
                spans = listOf(NoteSpan(0, 5, bold = true)),
                labels = listOf("demi \uD83D paire"),
            )
        val list = Note(type = NoteType.LIST, items = listOf(NoteItem("item \uDE00 seul")))
        val file = File(dir, "NotallyDatabase")
        AndroidDatabase.write(
            file,
            BackupSnapshot(
                listOf(stored("a".repeat(32), note), stored("b".repeat(32), list)),
                emptyList(),
            ),
        )
        val read = AndroidDatabase.read(file).notes.associate { it.syncId to it.note }
        assertEquals("avant\u0000après", read.getValue("a".repeat(32)).body.substringBefore(" "))
        assertEquals(listOf("demi \uD83D paire"), read.getValue("a".repeat(32)).labels)
        assertEquals("item \uDE00 seul", read.getValue("b".repeat(32)).items.single().body)
    }

    /** A database as Notally made them, long before the identities: fewer columns, other values. */
    @Test
    fun anOldDatabaseIsRead() {
        val file = File(dir, "old")
        Sql.openPlain(file).use { sql ->
            sql.execute(
                "CREATE TABLE BaseNote (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, folder TEXT NOT NULL, color TEXT NOT NULL, title TEXT NOT NULL, pinned INTEGER NOT NULL, timestamp INTEGER NOT NULL, labels TEXT NOT NULL, body TEXT NOT NULL, spans TEXT NOT NULL, items TEXT NOT NULL, reminder TEXT)"
            )
            sql.execute("CREATE TABLE Label (value TEXT NOT NULL PRIMARY KEY)")
            sql.execute("INSERT INTO Label VALUES ('Ancienne')")
            sql.execute(
                "INSERT INTO BaseNote VALUES (4, 'NOTE', 'ARCHIVED', 'CORAL', 'Vieille note', 1, 1600000000000, '[\"Ancienne\"]', 'texte', '[{\"start\":0,\"end\":5,\"bold\":true}]', '[]', '{\"timestamp\":1700000000000,\"frequency\":\"DAILY\"}')"
            )
            sql.execute(
                "INSERT INTO BaseNote VALUES (5, 'LIST', 'NOTES', 'pas une couleur', 'Vieille liste', 0, 1600000000001, '[]', '', '[]', '[{\"body\":\"a\",\"checked\":true},{\"body\":\"b\",\"checked\":false}]', NULL)"
            )
            // A note that can't be read doesn't make the others lost
            sql.execute(
                "INSERT INTO BaseNote VALUES (6, 'NOTE', 'NOTES', 'DEFAULT', 'Abîmée', 7, 1, '[]', '', '[]', '[]', NULL)"
            )
        }
        val read = AndroidDatabase.read(file)
        assertEquals(1, read.corrupted)
        assertEquals(listOf(BackupLabel("Ancienne", 0, null)), read.labels)
        val note = read.notes.single { it.originalId == 4L }
        assertNull(note.syncId)
        assertEquals("#FAAFA9", note.note.color)
        assertEquals(1_600_000_000_000, note.note.modifiedTimestamp)
        assertTrue(note.note.pinned && note.note.spans.single().bold)
        assertEquals(RepetitionUnit.DAYS, note.note.reminders.single().repetition?.unit)
        val list = read.notes.single { it.originalId == 5L }.note
        assertEquals(Note.COLOR_DEFAULT, list.color)
        assertEquals(listOf("a" to true, "b" to false), list.items.map { it.body to it.checked })
    }

    /** The database of the version 11 kept by the tests of Android. */
    @Test
    fun theDatabaseOfAnOlderAndroidIsRead() {
        val copy = File(dir, "v11")
        File("../android/src/test/resources/database/unencrypted/NotallyDatabase").copyTo(copy)
        val read = AndroidDatabase.read(copy)
        assertEquals(1, read.notes.size)
        assertEquals(0, read.corrupted)
        assertNull(read.notes.single().syncId)
    }

    @Test
    fun whatIsNotADatabaseOfNotesIsRefused() {
        val text = File(dir, "text").apply { writeText("not a database at all, just some text") }
        assertThrows(InvalidBackupException::class.java) { AndroidDatabase.read(text) }
        val other = File(dir, "other")
        Sql.openPlain(other).use { it.execute("CREATE TABLE Other (id INTEGER)") }
        assertThrows(InvalidBackupException::class.java) { AndroidDatabase.read(other) }
        // Encrypted by the phone: nothing can be read without its key
        val encrypted = File(dir, "encrypted")
        File("../android/src/test/resources/database/encrypted/NotallyDatabase").copyTo(encrypted)
        assertThrows(InvalidBackupException::class.java) { AndroidDatabase.read(encrypted) }
    }
}
