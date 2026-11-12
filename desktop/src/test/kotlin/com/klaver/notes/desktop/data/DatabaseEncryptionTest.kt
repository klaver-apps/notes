package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The file of the database can't be read without its key. */
class DatabaseEncryptionTest {
    private val dir: File = Files.createTempDirectory("notes-encryption-test").toFile()
    private val file = File(dir, "notes.db")

    @After fun cleanUp() = check(dir.deleteRecursively())

    private val secrets =
        listOf(
            "TitreTresSecret",
            "CorpsConfidentiel",
            "ElementCache",
            "EtiquettePrivee",
            "MasqueeAbsolument",
        )

    private fun fill(): String =
        NotesDatabase.open(file, TEST_KEY).use { database ->
            database.writeBlocking {
                addLabel(secrets[3])
                createNote(Note(title = secrets[0], body = secrets[1], labels = listOf(secrets[3])))
                createNote(Note(type = NoteType.LIST, items = listOf(NoteItem(secrets[2]))))
                setNoteBase("device-0000000000001", newSyncId(), Note(title = secrets[0]))
                createNote(Note(title = secrets[4], hidden = true)).id
            }
        }

    @Test
    fun nothingOfTheNotesIsWrittenInClear() {
        // While the database is open (write-ahead log) and once it is closed
        val database = NotesDatabase.open(file, TEST_KEY)
        database.writeBlocking { createNote(Note(title = secrets[0], body = secrets[1])) }
        assertTrue(File(dir, "notes.db-wal").length() > 0)
        for (secret in secrets.take(2)) assertFalse(secret, containsPlainText(dir, secret))
        database.close()

        fill()
        for (secret in secrets) assertFalse(secret, containsPlainText(dir, secret))
        // Not even what a database is: no header of SQLite, no name of table
        assertFalse(containsPlainText(dir, "SQLite format 3"))
        assertFalse(containsPlainText(dir, "CREATE TABLE"))
        assertFalse(containsPlainText(dir, "DeletedNote"))
        // The check itself finds a text written in clear
        File(dir, "clear.txt").writeText("x ${secrets[0]} y")
        assertTrue(containsPlainText(dir, secrets[0]))
    }

    @Test
    fun theFileIsNotADatabaseWithoutTheKey() {
        fill()
        assertThrows(java.sql.SQLException::class.java) {
            Sql.openPlain(file).use { it.long("SELECT count(*) FROM sqlite_master") }
        }
    }

    @Test
    fun anotherKeyDoesNotOpenItAndLeavesItAsItIs() {
        val hiddenId = fill()
        val before = file.readBytes()
        val wrong = TEST_KEY.copyOf().also { it[0] = (it[0] + 1).toByte() }

        assertThrows(DatabaseUnreadableException::class.java) { NotesDatabase.open(file, wrong) }
        assertThrows(DatabaseUnreadableException::class.java) {
            NotesDatabase.open(file, ByteArray(MasterKey.SIZE))
        }

        assertArrayEquals(before, file.readBytes())
        NotesDatabase.open(file, TEST_KEY).use { database ->
            assertEquals(3, database.readBlocking { noteCount() })
            assertEquals(secrets[4], database.readBlocking { note(hiddenId) }!!.note.title)
        }
    }

    @Test
    fun aFileThatIsNotADatabaseIsRefusedAndKept() {
        file.writeText("This is not a database, and not to be deleted. ".repeat(200))
        val before = file.readBytes()
        assertThrows(DatabaseUnreadableException::class.java) { NotesDatabase.open(file, TEST_KEY) }
        assertArrayEquals(before, file.readBytes())
    }

    @Test
    fun twoDatabasesOfTheSameContentAndKeyAreNotTheSameBytes() {
        // A salt of its own for each file
        fill()
        val other = File(dir, "other.db")
        NotesDatabase.open(other, TEST_KEY).use {
            it.writeBlocking { createNote(Note(title = secrets[0])) }
        }
        assertFalse(file.readBytes().copyOf(16).contentEquals(other.readBytes().copyOf(16)))
    }
}
