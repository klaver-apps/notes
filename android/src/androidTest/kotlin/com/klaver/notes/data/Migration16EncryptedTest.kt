package com.klaver.notes.data

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.PageTextIndex
import com.klaver.notes.data.sync.SyncDevice
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.isEncryptedDatabase
import com.klaver.notes.utils.security.isUnencryptedDatabase
import java.io.File
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [NotesDatabase.Companion.Migration16] on a database encrypted with SQLCipher, which has no native
 * library on the JVM of the unit tests (`Migration16Test` there, on a plain database): a database
 * of version 15 with notes, a list, attachments, labels and a paired device, encrypted as the app
 * encrypts it, is migrated like a plain one. Nothing that was there changes, no note takes a
 * revision; the pages of a document, the index of their text and the marks of the device are then
 * written and read back, encrypted, and kept when the database is decrypted.
 */
@RunWith(AndroidJUnit4::class)
class Migration16EncryptedTest {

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
        file = context.getDatabasePath("migration16-encrypted-test")
        delete()
        createVersion15()
    }

    @After
    fun tearDown() {
        opened?.close()
        delete()
    }

    private fun delete() {
        file.parentFile?.listFiles { it -> it.name.startsWith(file.name) }?.forEach { it.delete() }
    }

    private fun note(type: Type, title: String, folder: Folder = Folder.NOTES) =
        BaseNote(
            id = 0,
            type = type,
            folder = folder,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = emptyList(),
            body = "Texte de $title",
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = false,
        )

    /**
     * A plain database of version 15 as that version left it: made by the app, filled, then what
     * the version 16 adds is taken off (the column of the pages, the index of their text, the marks
     * of the devices; the triggers of the tracking, which name the columns, are made again when the
     * database is opened, as after any update of the app).
     */
    private fun createVersion15() {
        file.parentFile!!.mkdirs()
        open(encrypted = false).let { database ->
            runBlocking {
                val notes = database.getBaseNoteDao()
                database.getLabelDao().insert(Label("Travail", 0))
                notes.insert(note(Type.NOTE, "Réunion 🍐").copy(labels = listOf("Travail")))
                notes.insert(
                    note(Type.LIST, "Courses")
                        .copy(
                            body = "",
                            items =
                                listOf(
                                    ListItem("Lait", true, false, 0, mutableListOf()),
                                    ListItem("Pain", false, false, 1, mutableListOf()),
                                ),
                        )
                )
                notes.insert(
                    note(Type.NOTE, "Pièces jointes", Folder.ARCHIVED)
                        .copy(
                            images = listOf(FileAttachment("photo.jpg", "IMG.jpg", "image/jpeg")),
                            files =
                                listOf(
                                    FileAttachment("facture.pdf", "Facture.pdf", "application/pdf")
                                ),
                        )
                )
                notes.insert(note(Type.NOTE, "Masquée", Folder.DELETED).copy(hidden = true))
                database
                    .getSyncDao()
                    .putDevice(SyncDevice("device0000000000", "base", 3, 4, 5, "[]"))
            }
        }
        close()
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val triggers =
                db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'trigger'", null).use {
                    generateSequence { if (it.moveToNext()) it.getString(0) else null }.toList()
                }
            triggers.forEach { db.execSQL("DROP TRIGGER `$it`") }
            db.execSQL("ALTER TABLE `BaseNote` DROP COLUMN `pages`")
            db.execSQL("ALTER TABLE `SyncDevice` DROP COLUMN `sentRevision`")
            db.execSQL("ALTER TABLE `SyncDevice` DROP COLUMN `seenRevision`")
            db.execSQL("DROP TABLE `PageTextIndex`")
            db.version = 15
        }
    }

    private fun open(encrypted: Boolean): NotesDatabase {
        val builder =
            Room.databaseBuilder(context, NotesDatabase::class.java, file.path)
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
    fun anEncryptedDatabaseOfVersion15IsMigratedAndHoldsDocuments() {
        // What the version 15 held, read before it is encrypted
        val before =
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                assertEquals(15, db.version)
                listOf("BaseNote", "Label", "NoteSync", "LabelSync", "SyncState", "SyncDevice")
                    .associateWith { table ->
                        db.rawQuery("SELECT * FROM `$table` ORDER BY 1", null).use { cursor ->
                            generateSequence { if (cursor.moveToNext()) cursor else null }
                                .map { row ->
                                    (0 until row.columnCount).joinToString("|") {
                                        row.getString(it) ?: "NULL"
                                    }
                                }
                                .toList()
                        }
                    }
            }
        val revision = before.getValue("SyncState").single().split("|")[1].toLong()
        encryptDatabase(context, file, passphrase)
        assertTrue(file.isEncryptedDatabase(context))

        val database = open(encrypted = true)
        val notes = database.getBaseNoteDao()
        val sync = database.getSyncDao()

        // Migrated: every note as it was, without pages, and none seen as changed
        val read = notes.getAll().sortedBy { it.id }
        assertEquals(
            listOf("Réunion 🍐", "Courses", "Pièces jointes", "Masquée"),
            read.map { it.title },
        )
        assertTrue(read.all { it.pages.isEmpty() })
        assertEquals(listOf("Lait", "Pain"), read[1].items.map { it.body })
        assertEquals("photo.jpg", read[2].images.single().localName)
        assertEquals("facture.pdf", read[2].files.single().localName)
        assertTrue(read[3].hidden)
        runBlocking {
            assertEquals(revision, sync.getRevision())
            assertEquals(
                before.getValue("NoteSync").map { it.split("|")[1] },
                sync.getAllNoteSync().map { it.syncId },
            )
            val device = sync.getDevice("device0000000000")!!
            assertEquals(3L, device.receivedRevision)
            assertEquals("[]", device.labelsBase)
            assertNull(device.sentRevision)
            assertNull(device.seenRevision)
            assertEquals(emptyList<String>(), notes.getPageTextNames())
        }

        // A document, its pages tracked, the text of a page indexed, the marks of the device
        val page = NotePage(id = "a".repeat(32), original = NoteFile("scan.jpg"))
        val id = runBlocking {
            val id = notes.insert(note(Type.DOCUMENT, "Contrat").copy(pages = listOf(page)))
            assertEquals(revision + 1, sync.getNoteSync(id)!!.revision)
            notes.updatePages(id, listOf(page.copy(processed = "page.jpg")))
            assertEquals(revision + 2, sync.getNoteSync(id)!!.revision)
            notes.insertPageTexts(listOf(PageTextIndex("text.json", 0, "Texte reconnu")))
            sync.putDevice(
                sync.getDevice("device0000000000")!!.copy(sentRevision = 11, seenRevision = 6)
            )
            id
        }
        close()
        assertTrue("no longer encrypted", file.isEncryptedDatabase(context))

        // Opened again encrypted: all there
        var again = open(encrypted = true)
        assertEquals("page.jpg", again.getBaseNoteDao().get(id)!!.pages.single().processed)
        assertEquals(Type.DOCUMENT, again.getBaseNoteDao().get(id)!!.type)
        runBlocking {
            assertEquals(listOf("text.json"), again.getBaseNoteDao().getPageTextNames())
            assertEquals(11L, again.getSyncDao().getDevice("device0000000000")!!.sentRevision)
            assertEquals(6L, again.getSyncDao().getDevice("device0000000000")!!.seenRevision)
        }
        close()

        // Decrypted, as when the lock of the app is disabled: kept, and the notes of before too
        decryptDatabase(context, file, passphrase)
        assertTrue(file.isUnencryptedDatabase(context))
        again = open(encrypted = false)
        assertEquals(5, again.getBaseNoteDao().getAll().size)
        assertEquals(
            listOf(page.copy(processed = "page.jpg")),
            again.getBaseNoteDao().get(id)!!.pages,
        )
        runBlocking {
            assertEquals(revision + 2, again.getSyncDao().getRevision())
            assertEquals(6L, again.getSyncDao().getDevice("device0000000000")!!.seenRevision)
        }
        close()
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(16, db.version)
            // Nothing of what the version 15 held was written again
            val notesNow =
                db.rawQuery("SELECT * FROM `BaseNote` WHERE id <= 4 ORDER BY 1", null).use { cursor
                    ->
                    generateSequence { if (cursor.moveToNext()) cursor else null }
                        .map { row ->
                            (0 until row.columnCount - 1).joinToString("|") {
                                row.getString(it) ?: "NULL"
                            }
                        }
                        .toList()
                }
            assertEquals(before.getValue("BaseNote"), notesNow)
        }
    }
}
