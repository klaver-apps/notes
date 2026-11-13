package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.prepareDataDirectory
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
            // (the folders of the app are made with the data folder, the user's only; the mark is
            // the one of the folders of the tests)
            setOf(
                "key.json",
                "master.key",
                "notes.db",
                "notes.lock",
                "attachments",
                "sync",
                "logs",
                NotesStorage.TRIAL_MARK,
            ),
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

    /** Sous-étape 23 (revue 22, remarque 10): what makes a folder one of a trial. */
    @Test
    fun aFolderOfATrialIsMarkedWhenItIsMadeNeverAfterAndNeverTheOneOfTheUser() {
        val home = File(data.dir, "home").path
        val user = File(home, ".local/share/com.klaver.notes")
        fun mark(dir: File) = NotesStorage.markTrialDirectory(dir, emptyMap(), home)
        fun isTrial(dir: File) = NotesStorage.isTrialDirectory(dir, emptyMap(), home)

        // A new folder: made and marked; marked already: nothing to do
        val trial = File(data.dir, "trial")
        assertFalse(isTrial(trial))
        assertTrue(mark(trial))
        assertTrue(isTrial(trial))
        assertTrue(mark(trial))
        NotesStorage.open(trial, KeyStorePreference.FILE).close()
        assertTrue("still one once it holds notes", isTrial(trial))

        // A folder that holds a database without the mark: the notes of a user
        val real = File(data.dir, "real")
        NotesStorage.open(real, KeyStorePreference.FILE).close()
        assertFalse(isTrial(real))
        assertFalse(mark(real))
        assertFalse(File(real, NotesStorage.TRIAL_MARK).exists())

        // The folder of the user: never, even with the mark in it
        assertFalse(mark(user))
        user.mkdirs()
        File(user, NotesStorage.TRIAL_MARK).writeText("")
        assertFalse(isTrial(user))
    }

    /**
     * The data folder is the user's only (review of the sous-étape 20, anomaly 8): made by the app,
     * or the default folder of the user found open to the group and the others (`rwxrwxr-x` of the
     * umask), it is `rwx------` once opened, with its folders of attachments, of the
     * synchronisation and of the logs.
     */
    @Test
    fun theDataFolderAndItsFoldersAreTheUsersOnly() {
        val open = PosixFilePermissions.fromString("rwxrwxr-x")
        // The default folder of the user, made with the umask by a version of before
        val home = File(data.dir, "home").path
        val user = File(home, ".local/share/com.klaver.notes")
        val folders = listOf("attachments", "sync", "logs").map { File(user, it) }
        (listOf(user) + folders).forEach {
            it.mkdirs()
            Files.setPosixFilePermissions(it.toPath(), open)
        }
        prepareDataDirectory(user, emptyMap(), home)
        assertEquals("rwx------", permissions(user))
        folders.forEach { assertEquals(it.name, "rwx------", permissions(it)) }

        // Made by the app, with its folders
        val made = File(data.dir, "made/notes")
        NotesStorage.open(made, KeyStorePreference.FILE).close()
        assertEquals("rwx------", permissions(made))
        listOf("attachments", "sync", "logs").forEach {
            assertEquals(it, "rwx------", permissions(File(made, it)))
        }
    }

    /**
     * Sous-étape 23 (revue 22, remarque 11): a folder that exists and that the app didn't make (a
     * folder given by `--data-dir` that serves something else too, "." in a shared folder) was
     * closed to the group and the others, with any folder named `attachments`, `sync` or `logs` in
     * it. The app only closes the folders that are its own.
     */
    @Test
    fun aFolderTheAppDidNotMakeKeepsItsRights() {
        val open = PosixFilePermissions.fromString("rwxrwxr-x")
        val shared = File(data.dir, "shared").apply { mkdirs() }
        val logs = File(shared, "logs").apply { mkdirs() }
        listOf(shared, logs).forEach { Files.setPosixFilePermissions(it.toPath(), open) }

        NotesStorage.open(shared, KeyStorePreference.FILE).close()

        assertEquals("the folder of someone else", "rwxrwxr-x", permissions(shared))
        assertEquals("a folder that was there", "rwxrwxr-x", permissions(logs))
        // What the app made in it is the user's only
        assertEquals("rwx------", permissions(File(shared, "attachments")))
        assertEquals("rwx------", permissions(File(shared, "sync")))
        // Opened again: the folder is still not closed; the folders of the app in it are (the
        // database of the app is there now)
        Files.setPosixFilePermissions(File(shared, "sync").toPath(), open)
        NotesStorage.open(shared, KeyStorePreference.FILE).close()
        assertEquals("rwxrwxr-x", permissions(shared))
        assertEquals("rwx------", permissions(File(shared, "sync")))
    }
}
