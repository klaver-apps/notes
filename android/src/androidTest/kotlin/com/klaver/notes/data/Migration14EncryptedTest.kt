package com.klaver.notes.data

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.sync.applyRemoteChanges
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.isEncryptedDatabase
import com.klaver.notes.utils.security.isUnencryptedDatabase
import java.io.File
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [NotesDatabase.Companion.Migration14] and the tracking of the changes
 * ([com.klaver.notes.data.sync.SyncTracking]) on a database encrypted with SQLCipher, which has no
 * native library on the JVM of the unit tests: a database of version 13 encrypted as the app
 * encrypts it is migrated and tracked like a plain one, and the tracking (tables, identities,
 * triggers) is kept when the database is decrypted, then encrypted again.
 */
@RunWith(AndroidJUnit4::class)
class Migration14EncryptedTest {

    private lateinit var context: ContextWrapper
    private lateinit var file: File
    private val passphrase = "passphrase of the test".toByteArray()
    private var opened: NotesDatabase? = null

    @Before
    fun setUp() {
        context =
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
                as ContextWrapper
        System.loadLibrary("sqlcipher")
        // Never the database of the app
        file = context.getDatabasePath("migration14-encrypted-test")
        delete()
        createVersion13()
    }

    @After
    fun tearDown() {
        opened?.close()
        delete()
    }

    private fun delete() {
        file.parentFile?.listFiles { it -> it.name.startsWith(file.name) }?.forEach { it.delete() }
    }

    /** A plain database of version 13, written as that version wrote it. */
    private fun createVersion13() {
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `color` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `modifiedTimestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL, `images` TEXT NOT NULL, `files` TEXT NOT NULL, `audios` TEXT NOT NULL, `reminders` TEXT NOT NULL, `viewMode` TEXT NOT NULL, `isPinnedToStatus` INTEGER NOT NULL, `hidden` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_BaseNote_id_folder_pinned_timestamp_labels` ON `BaseNote` (`id`, `folder`, `pinned`, `timestamp`, `labels`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `Label` (`value` TEXT NOT NULL, `order` INTEGER NOT NULL, PRIMARY KEY(`value`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '1f018db67e22f5639b4ca3c1dc7819c8')"
            )
            listOf(
                    Triple("Réunion", "NOTES", "[\"Travail\"]"),
                    Triple("Courses 🍐", "NOTES", "[]"),
                    Triple("Archivée", "ARCHIVED", "[]"),
                    Triple("Corbeille", "DELETED", "[]"),
                )
                .forEach { (title, folder, labels) ->
                    db.execSQL(
                        "INSERT INTO BaseNote (type, folder, color, title, pinned, timestamp, modifiedTimestamp, labels, body, spans, items, images, files, audios, reminders, viewMode, isPinnedToStatus, hidden) VALUES ('NOTE', ?, 'DEFAULT', ?, 0, 1000, 2000, ?, ?, '[]', '[]', '[]', '[]', '[]', '[]', 'EDIT', 0, 0)",
                        arrayOf<Any>(folder, title, labels, "Texte de $title"),
                    )
                }
            db.execSQL("INSERT INTO Label VALUES ('Travail', 0), ('Maison', 1)")
            db.version = 13
        }
    }

    private fun open(encrypted: Boolean): NotesDatabase {
        val builder =
            Room.databaseBuilder(context, NotesDatabase::class.java, file.path)
                // 13 → 16: the database is now at version 16 (Migration15 adds the tables of the
                // paired devices, Migration16 the pages of the documents and the marks)
                .addMigrations(
                    NotesDatabase.Companion.Migration14,
                    NotesDatabase.Companion.Migration15,
                    NotesDatabase.Companion.Migration16,
                )
                .allowMainThreadQueries()
        // As NotesDatabase opens it, encrypted or not
        if (encrypted) {
            builder.openHelperFactory(
                BackupOpenHelperFactory(context, SupportOpenHelperFactory(passphrase))
            )
        } else {
            builder.openHelperFactory(BackupOpenHelperFactory(context))
        }
        return builder.build().also {
            opened = it
            it.getBaseNoteDao().count()
        }
    }

    private fun close() {
        opened?.checkpoint()
        opened?.close()
        opened = null
    }

    @Test
    fun anEncryptedDatabaseIsMigratedAndTracked() {
        encryptDatabase(context, file, passphrase)
        assertTrue(file.isEncryptedDatabase(context))

        val database = open(encrypted = true)
        val notes = database.getBaseNoteDao()
        val sync = database.getSyncDao()

        // Migrated: every note as it was, with an identity and the first revision
        val read = notes.getAll().sortedBy { it.id }
        assertEquals(
            listOf("Réunion", "Courses 🍐", "Archivée", "Corbeille"),
            read.map { it.title },
        )
        assertEquals("Texte de Courses 🍐", read[1].body)
        val identities = runBlocking { sync.getAllNoteSync() }
        assertEquals(read.map { it.id }, identities.map { it.noteId })
        assertEquals(4, identities.map { it.syncId }.toSet().size)
        assertTrue(identities.all { it.revision == 1L && Regex("[0-9a-f]{32}").matches(it.syncId) })
        assertEquals(2, runBlocking { sync.getAllLabelSync() }.size)
        assertEquals(1L, runBlocking { sync.getRevision() })

        // Tracked: saved (updated in place), saved unchanged, moved, label renamed, deleted
        runBlocking {
            assertEquals(read[0].id, notes.insert(read[0].copy(body = "Changé")))
            assertEquals(2L, sync.getNoteSync(read[0].id)!!.revision)
            notes.insert(notes.get(read[0].id)!!)
            assertEquals(2L, sync.getRevision())
            val added = notes.insert(read[1].copy(id = 0, title = "Nouvelle"))
            assertEquals(3L, sync.getNoteSync(added)!!.revision)
            notes.move(longArrayOf(read[1].id), com.klaver.notes.data.model.Folder.ARCHIVED)
            assertEquals(4L, sync.getNoteSync(read[1].id)!!.revision)
            val travail = sync.getLabelSync("Travail")!!.syncId
            database.getCommonDao().updateLabel("Travail", "Boulot")
            assertEquals(travail, sync.getLabelSync("Boulot")!!.syncId)
            assertEquals(listOf("Boulot"), notes.get(read[0].id)!!.labels)
            notes.delete(read[3].id)
            assertNotNull(sync.getDeletedNote(identities[3].syncId))
            assertNull(sync.getNoteSync(read[3].id))
            // Received from another device: one transaction, stamped with its origin
            database.applyRemoteChanges("pc") {
                notes.updatePinned(longArrayOf(read[2].id), true)
                database.getLabelDao().insert(Label("Du PC", 5))
            }
            assertEquals("pc", sync.getNoteSync(read[2].id)!!.origin)
            assertTrue(
                sync.getNoteChangesSince(1, exceptOrigin = "pc").none { it.noteId == read[2].id }
            )
        }
        val identitiesAfter = runBlocking { sync.getAllNoteSync() }
        val labelsAfter = runBlocking { sync.getAllLabelSync() }
        val deletedAfter = runBlocking { sync.getDeletedNotesSince(0) }
        val stateAfter = runBlocking { sync.getState() }
        close()
        assertTrue("no longer encrypted", file.isEncryptedDatabase(context))

        // Opened again encrypted: all there
        var again = open(encrypted = true)
        assertEquals(identitiesAfter, runBlocking { again.getSyncDao().getAllNoteSync() })
        close()

        // Decrypted, as when the lock of the app is disabled: the tracking is kept, and goes on
        decryptDatabase(context, file, passphrase)
        assertTrue(file.isUnencryptedDatabase(context))
        assertEquals(6, triggers())
        again = open(encrypted = false)
        assertEquals(identitiesAfter, runBlocking { again.getSyncDao().getAllNoteSync() })
        assertEquals(labelsAfter, runBlocking { again.getSyncDao().getAllLabelSync() })
        assertEquals(deletedAfter, runBlocking { again.getSyncDao().getDeletedNotesSince(0) })
        assertEquals(stateAfter, runBlocking { again.getSyncDao().getState() })
        runBlocking { again.getBaseNoteDao().updatePinned(longArrayOf(read[0].id), true) }
        assertEquals(
            stateAfter!!.revision + 1,
            runBlocking { again.getSyncDao().getNoteSync(read[0].id) }!!.revision,
        )
        close()

        // Encrypted again
        encryptDatabase(context, file, passphrase)
        assertTrue(file.isEncryptedDatabase(context))
        again = open(encrypted = true)
        assertEquals(
            identitiesAfter.map { it.syncId },
            runBlocking { again.getSyncDao().getAllNoteSync() }.map { it.syncId },
        )
        runBlocking { again.getBaseNoteDao().updatePinned(longArrayOf(read[0].id), false) }
        assertEquals(
            stateAfter.revision + 2,
            runBlocking { again.getSyncDao().getNoteSync(read[0].id) }!!.revision,
        )
        close()
    }

    /** The triggers of the plain database, read without Room. */
    private fun triggers(): Int =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger'", null).use {
                it.moveToFirst()
                it.getInt(0)
            }
        }
}
