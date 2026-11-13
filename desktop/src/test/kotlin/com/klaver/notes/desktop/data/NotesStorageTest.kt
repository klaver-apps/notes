package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.transport.Pkcs12IdentityStore
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The data folder as a whole: key, database, attachments, identity of the computer. */
class NotesStorageTest {
    private val data = TestDataDir("notes-storage-test")

    @After fun cleanUp() = data.delete()

    @Test
    fun theFirstOpeningMakesEverythingTheNextOnesFindItAgain() {
        val noteId: String
        val databaseId: String
        data.open().use { storage ->
            assertTrue(storage.keyCreated)
            assertEquals(KeyPlace.FILE, storage.keyPlace)
            storage.attachments.add(
                AttachmentKind.IMAGE,
                "a.png",
                ByteArrayInputStream("image".toByteArray()),
            )
            noteId =
                storage.database
                    .writeBlocking {
                        createNote(Note(title = "Kept", images = listOf(NoteFile("a.png"))))
                    }
                    .id
            databaseId = storage.database.readBlocking { databaseId() }
        }
        assertEquals(
            setOf("key.json", "master.key", "notes.db", "notes.lock", "attachments"),
            data.dir.list()!!.toSet(),
        )

        data.open().use { storage ->
            assertFalse(storage.keyCreated)
            assertEquals("Kept", storage.database.readBlocking { note(noteId) }!!.note.title)
            assertEquals(databaseId, storage.database.readBlocking { databaseId() })
            assertArrayEquals(
                "image".toByteArray(),
                storage.attachments.readBytes(AttachmentKind.IMAGE, "a.png"),
            )
        }
    }

    @Test
    fun oneAppPerDataFolder() {
        val first = data.open()
        assertThrows(DataDirectoryInUseException::class.java) { data.open() }
        first.close()
        data.open().close()
        // Closing twice is fine
        first.close()
    }

    @Test
    fun withoutItsKeyTheDataIsLeftUntouched() {
        data.open().use { it.database.writeBlocking { createNote(Note(title = "Precious")) } }
        val database = File(data.dir, "notes.db").readBytes()
        val key = File(data.dir, "master.key")
        val savedKey = key.readBytes()

        key.delete()
        assertThrows(KeyLostException::class.java) { data.open() }
        // Another key: the database says no, and stays
        NotesStorage.open(File(data.dir, "elsewhere"), KeyStorePreference.FILE).close()
        File(data.dir, "elsewhere/master.key").copyTo(key)
        assertThrows(DatabaseUnreadableException::class.java) { data.open() }
        assertArrayEquals(database, File(data.dir, "notes.db").readBytes())

        // The lock is not kept by an opening that failed
        key.writeBytes(savedKey)
        data.open().use { storage ->
            assertEquals(1, storage.database.readBlocking { noteCount() })
        }
    }

    @Test
    fun theIdentityOfTheComputerIsClosedByTheKeyOfTheData() {
        val file = File(data.dir, "sync/identity.p12")
        // Written by the app before it had a database (sous-étape 05): rights of the file only
        val before = Pkcs12IdentityStore(file).loadOrCreate()

        data.open().use { storage ->
            val identity = storage.identityStore().loadOrCreate()
            // The same computer for the devices paired with it
            assertEquals(before.id, identity.id)
            assertArrayEquals(before.privateKey.encoded, identity.privateKey.encoded)
        }

        // The file is not read any more without the key of the data
        assertThrows(java.io.IOException::class.java) { Pkcs12IdentityStore(file).loadOrCreate() }
        data.open().use { storage ->
            assertEquals(before.id, storage.identityStore().loadOrCreate().id)
        }
    }

    @Test
    fun theDataFolderOfTheUserIsToldFromThoseOfTheTrials() {
        val home = "/home/someone"
        fun isUser(path: String, environment: Map<String, String> = emptyMap()) =
            NotesStorage.isUserDataDirectory(File(path), environment, home)

        assertTrue(isUser("$home/.local/share/com.klaver.notes"))
        assertTrue(isUser("/data/xdg/com.klaver.notes", mapOf("XDG_DATA_HOME" to "/data/xdg")))
        assertFalse(
            isUser("$home/.local/share/com.klaver.notes", mapOf("XDG_DATA_HOME" to "/data/xdg"))
        )
        assertFalse(isUser("/tmp/notes-essai"))
        // The default folder is still the one of the user when a trial names another one
        assertTrue(
            isUser("$home/.local/share/com.klaver.notes", mapOf("NOTES_DATA_DIR" to "/tmp/trial"))
        )
        assertFalse(isUser("/tmp/trial", mapOf("NOTES_DATA_DIR" to "/tmp/trial")))
        // The tests never run on the data of the user
        assertFalse(NotesStorage.isUserDataDirectory(data.dir))
    }

    private fun permissions(file: File) =
        PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath()))

    /**
     * The data folder is the user's only (review of the sous-étape 20, anomaly 8): made, or found
     * open to the group and the others (`rwxrwxr-x` of the umask), it is `rwx------` once opened,
     * with its folders of attachments, of the synchronisation and of the logs.
     */
    @Test
    fun theDataFolderAndItsFoldersAreTheUsersOnly() {
        val open = PosixFilePermissions.fromString("rwxrwxr-x")
        Files.setPosixFilePermissions(data.dir.toPath(), open)
        val folders = listOf("attachments", "sync", "logs").map { File(data.dir, it) }
        folders.forEach {
            it.mkdirs()
            Files.setPosixFilePermissions(it.toPath(), open)
        }
        data.open().close()
        assertEquals("rwx------", permissions(data.dir))
        folders.forEach { assertEquals(it.name, "rwx------", permissions(it)) }

        // Made by the app
        val made = File(data.dir, "made/notes")
        NotesStorage.open(made, KeyStorePreference.FILE).close()
        assertEquals("rwx------", permissions(made))
    }
}
