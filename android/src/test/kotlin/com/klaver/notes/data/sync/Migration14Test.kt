package com.klaver.notes.data.sync

import android.content.ContentValues
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.BackupOpenHelperFactory
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import java.util.Date
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [NotesDatabase.Companion.Migration14] on a database of version 13 as the app before left it, with
 * notes of every kind: no note and no label is changed, each one gets an identity and a revision
 * (its own for each note), the changes made afterwards are tracked, and a second run keeps
 * everything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class Migration14Test {

    private val context = ContextWrapper(ApplicationProvider.getApplicationContext())
    private val file
        get() = context.getDatabasePath(NotesDatabase.DATABASE_NAME)

    private var opened: NotesDatabase? = null

    @After
    fun tearDown() {
        opened?.close()
        context.deleteDatabase(NotesDatabase.DATABASE_NAME)
    }

    private fun note(
        type: Type,
        folder: Folder,
        title: String,
        body: String = "",
        labels: List<String> = listOf(),
        spans: List<SpanRepresentation> = listOf(),
        items: List<ListItem> = listOf(),
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
        reminders: List<Reminder> = listOf(),
        color: String = BaseNote.COLOR_DEFAULT,
        pinned: Boolean = false,
        hidden: Boolean = false,
        viewMode: NoteViewMode = NoteViewMode.EDIT,
        timestamp: Long = 1_700_000_000_000,
        modifiedTimestamp: Long = 1_700_000_600_000,
    ) =
        BaseNote(
            0,
            type,
            folder,
            color,
            title,
            pinned,
            timestamp,
            modifiedTimestamp,
            labels,
            body,
            spans,
            items,
            images,
            files,
            audios,
            reminders,
            viewMode,
            false,
            hidden,
        )

    private fun item(
        body: String,
        checked: Boolean = false,
        isChild: Boolean = false,
        order: Int? = null,
        collapsed: Boolean = false,
    ) = ListItem(body, checked, isChild, order, mutableListOf(), collapsed = collapsed)

    /** Notes as years of use leave them. */
    private val notes =
        listOf(
            note(
                Type.NOTE,
                Folder.NOTES,
                "Réunion du lundi",
                "Ordre du jour : budget, congés\nhttps://example.org",
                labels = listOf("Travail", "Achats/Été"),
                spans =
                    listOf(
                        SpanRepresentation(0, 13, bold = true),
                        SpanRepresentation(31, 50, link = true, linkData = "https://example.org"),
                    ),
                pinned = true,
                color = "#FFD5E5",
            ),
            note(
                Type.LIST,
                Folder.NOTES,
                "Courses",
                items =
                    listOf(
                        item("Fruits", order = 0, collapsed = true),
                        item("Pommes", checked = true, isChild = true, order = 1),
                        item("Poires 🍐", isChild = true, order = 2),
                        item("Pain", checked = true, order = 3),
                    ),
                labels = listOf("Achats/Été"),
            ),
            note(
                Type.NOTE,
                Folder.NOTES,
                "Photos de la maison",
                "Avant travaux",
                images =
                    listOf(
                        FileAttachment("1b6d0c1e.jpg", "IMG_0001.jpg", "image/jpeg"),
                        FileAttachment("7a2b9c3d.png", "plan (1).png", "image/png"),
                    ),
                files = listOf(FileAttachment("2c7e1d2f.pdf", "devis.pdf", "application/pdf")),
                audios = listOf(Audio("3d8f2e3a.m4a", 12_345L, 1_700_000_100_000)),
            ),
            note(
                Type.NOTE,
                Folder.NOTES,
                "Rappel dentiste",
                "Mardi 9 h",
                reminders =
                    listOf(
                        Reminder(1, Date(1_800_000_000_000), null),
                        Reminder(
                            2,
                            Date(1_800_000_000_000),
                            Repetition(2, RepetitionTimeUnit.WEEKS),
                        ),
                    ),
            ),
            note(
                Type.NOTE,
                Folder.ARCHIVED,
                "Archivée",
                "Vieille note",
                viewMode = NoteViewMode.READ_ONLY,
            ),
            note(
                Type.LIST,
                Folder.DELETED,
                "Dans la corbeille",
                items = listOf(item("Fini", true)),
            ),
            note(Type.NOTE, Folder.NOTES, "Masquée", "Code du portail : 4821", hidden = true),
            note(Type.NOTE, Folder.DELETED, "Masquée supprimée", hidden = true),
            note(Type.NOTE, Folder.NOTES, "", ""),
            note(
                Type.NOTE,
                Folder.NOTES,
                "Unicode 😀 'quote' \"double\" \\ %_",
                "日本語 עברית\n\tمرحبا \u0000 après",
            ),
            // An old note: its date of modification is its date of creation (migration 12)
            note(
                Type.NOTE,
                Folder.NOTES,
                "Ancienne",
                "2019",
                timestamp = 1_550_000_000_000,
                modifiedTimestamp = 1_550_000_000_000,
            ),
            note(
                Type.NOTE,
                Folder.NOTES,
                "Très longue",
                "Lorem ipsum dolor sit amet. ".repeat(12_000),
            ),
        )

    private val labels =
        listOf("Travail", "Achats/Été", "Sans note", "100 % 'fait'", "work", "Work")

    /** The database of version 13, written as that version wrote it. */
    private fun createVersion13(
        notes: List<BaseNote> = this.notes,
        labels: List<String> = this.labels,
    ) {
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
            notes.forEach { note ->
                db.insertOrThrow(
                    "BaseNote",
                    null,
                    ContentValues().apply {
                        put("type", note.type.name)
                        put("folder", note.folder.name)
                        put("color", note.color)
                        put("title", note.title)
                        put("pinned", if (note.pinned) 1 else 0)
                        put("timestamp", note.timestamp)
                        put("modifiedTimestamp", note.modifiedTimestamp)
                        put("labels", Converters.labelsToJson(note.labels))
                        put("body", note.body)
                        put("spans", Converters.spansToJson(note.spans))
                        put("items", Converters.itemsToJson(note.items))
                        put("images", Converters.filesToJson(note.images))
                        put("files", Converters.filesToJson(note.files))
                        put("audios", Converters.audiosToJson(note.audios))
                        put("reminders", Converters.remindersToJson(note.reminders))
                        put("viewMode", note.viewMode.name)
                        put("isPinnedToStatus", 0)
                        put("hidden", if (note.hidden) 1 else 0)
                    },
                )
            }
            labels.forEachIndexed { order, value ->
                db.execSQL(
                    "INSERT INTO `Label` (`value`, `order`) VALUES (?, ?)",
                    arrayOf<Any>(value, order),
                )
            }
            // Notes deleted for good long ago: the ids are not all there
            db.execSQL("DELETE FROM BaseNote WHERE title = 'Ancienne'")
            db.version = 13
        }
    }

    private fun openAsTheApp(): NotesDatabase =
        NotesDatabase.builder(context, dataInPublic = false)
            .openHelperFactory(BackupOpenHelperFactory(context))
            .allowMainThreadQueries()
            .build()
            .also {
                opened = it
                // Opened, and migrated
                it.getBaseNoteDao().count()
            }

    private fun close() {
        opened?.close()
        opened = null
    }

    private fun <T> raw(write: Boolean = false, block: (SQLiteDatabase) -> T): T =
        SQLiteDatabase.openDatabase(
                file.path,
                null,
                if (write) SQLiteDatabase.OPEN_READWRITE else SQLiteDatabase.OPEN_READONLY,
            )
            .use(block)

    /** Every column of every row of [table], as SQLite holds it: its type and its bytes. */
    private fun rows(table: String, orderBy: String): List<List<String?>> = raw { db ->
        val columns =
            db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                    }
                }
            }
        // (but the column of the pages of the documents, added since by the version 16)
        val select =
            columns
                .filter { table != "BaseNote" || it != "pages" }
                .joinToString { "typeof(`$it`) || ':' || hex(`$it`)" }
        db.rawQuery("SELECT $select FROM `$table` ORDER BY $orderBy", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(List(cursor.columnCount) { cursor.getString(it) })
            }
        }
    }

    private fun long(sql: String): Long = raw { db ->
        db.rawQuery(sql, null).use { cursor ->
            cursor.moveToFirst()
            cursor.getLong(0)
        }
    }

    private fun triggers(): List<String> = raw { db ->
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'trigger' ORDER BY name", null)
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
    }

    private val allTriggers =
        listOf(
            "sync_label_delete",
            "sync_label_insert",
            "sync_label_update",
            "sync_note_delete",
            "sync_note_insert",
            "sync_note_update",
        )

    @Test
    fun `the migration changes no note and no label, and gives each one an identity`() {
        createVersion13()
        val notesBefore = rows("BaseNote", "id")
        val labelsBefore = rows("Label", "value")
        val sequenceBefore = long("SELECT seq FROM sqlite_sequence WHERE name = 'BaseNote'")
        assertEquals(notes.size - 1, notesBefore.size)

        val database = openAsTheApp()
        val sync = database.getSyncDao()

        // What Room reads
        val read = database.getBaseNoteDao().getAll().sortedBy { it.id }
        assertEquals(
            notes.filter { it.title != "Ancienne" }.map { it.title },
            read.map { it.title },
        )
        assertEquals(
            notes.single { it.title == "Courses" }.items,
            read.single { it.title == "Courses" }.items,
        )
        val identities = runBlocking { sync.getAllNoteSync() }
        assertEquals(read.map { it.id }, identities.map { it.noteId })
        assertEquals(identities.size, identities.map { it.syncId }.toSet().size)
        identities.forEach {
            assertTrue("identity '${it.syncId}'", Regex("[0-9a-f]{32}").matches(it.syncId))
            assertNull(it.origin)
        }
        // A revision of its own for each note, in the order of the notes: the synchronisation
        // sends them by revision, and never sent those that shared one (sous-étape 26)
        val revisions = identities.map { it.revision }
        assertEquals((2L..identities.size + 1).toList(), revisions)
        val labelIdentities = runBlocking { sync.getAllLabelSync() }
        assertEquals(labels.sorted(), labelIdentities.map { it.value }.sorted())
        assertEquals(labels.size, labelIdentities.map { it.syncId }.toSet().size)
        labelIdentities.forEach { assertEquals(1L, it.revision) }
        assertEquals(revisions.last(), runBlocking { sync.getRevision() })
        assertNotNull(runBlocking { sync.getDatabaseId() })
        assertTrue(runBlocking { sync.getDeletedNotesSince(0) }.isEmpty())
        assertTrue(runBlocking { sync.getDeletedLabelsSince(0) }.isEmpty())
        // Everything is to send to a device that has nothing yet
        assertEquals(read.size, runBlocking { sync.getNoteChangesSince(0) }.size)
        database.checkpoint()
        close()

        // What the file holds, byte for byte
        assertEquals(notesBefore, rows("BaseNote", "id"))
        assertEquals(labelsBefore, rows("Label", "value"))
        assertEquals(
            sequenceBefore,
            long("SELECT seq FROM sqlite_sequence WHERE name = 'BaseNote'"),
        )
        // Opened by the app, the database goes on to its last version (15: Migration15Test)
        assertEquals(16L, long("PRAGMA user_version"))
        assertEquals(allTriggers, triggers())
    }

    @Test
    fun `after the migration, the changes are tracked`() {
        createVersion13()
        val database = openAsTheApp()
        val notes = database.getBaseNoteDao()
        val sync = database.getSyncDao()
        val list = notes.getAll().single { it.title == "Courses" }
        val hidden = notes.getAll().single { it.title == "Masquée" }
        val identity = runBlocking { sync.getNoteSync(hidden.id) }!!.syncId
        val migrated = runBlocking { sync.getRevision() }

        runBlocking {
            notes.updateChecked(list.id, 2, true)
            database.getCommonDao().updateLabel("Travail", "Boulot")
            notes.delete(hidden.id)
            notes.insert(note(Type.NOTE, Folder.NOTES, "Nouvelle"))
        }

        val changed = runBlocking { sync.getNoteChangesSince(migrated) }
        assertEquals(
            setOf("Courses", "Réunion du lundi", "Nouvelle"),
            changed.map { notes.get(it.noteId)!!.title }.toSet(),
        )
        assertEquals(
            listOf("Boulot"),
            runBlocking { sync.getLabelChangesSince(migrated) }.map { it.value },
        )
        assertEquals(
            listOf(identity),
            runBlocking { sync.getDeletedNotesSince(migrated) }.map { it.syncId },
        )
        assertEquals(migrated + 5, runBlocking { sync.getRevision() })
    }

    @Test
    fun `run again, the migration keeps the identities, the revisions and the traces`() {
        createVersion13()
        var database = openAsTheApp()
        runBlocking {
            val notes = database.getBaseNoteDao()
            notes.updatePinned(longArrayOf(2), true)
            notes.delete(3)
            database.getLabelDao().delete("Sans note")
        }
        val sync = database.getSyncDao()
        val notesBefore = runBlocking { sync.getAllNoteSync() }
        val labelsBefore = runBlocking { sync.getAllLabelSync() }
        val deletedBefore = runBlocking { sync.getDeletedNotesSince(0) }
        val deletedLabelsBefore = runBlocking { sync.getDeletedLabelsSince(0) }
        val stateBefore = runBlocking { sync.getState() }
        database.checkpoint()
        close()
        val rowsBefore = rows("BaseNote", "id")

        raw(write = true) { db -> db.version = 13 }
        database = openAsTheApp()

        val again = database.getSyncDao()
        assertEquals(notesBefore, runBlocking { again.getAllNoteSync() })
        assertEquals(labelsBefore, runBlocking { again.getAllLabelSync() })
        assertEquals(deletedBefore, runBlocking { again.getDeletedNotesSince(0) })
        assertEquals(deletedLabelsBefore, runBlocking { again.getDeletedLabelsSince(0) })
        assertEquals(stateBefore, runBlocking { again.getState() })
        database.checkpoint()
        close()
        assertEquals(rowsBefore, rows("BaseNote", "id"))
    }

    @Test
    fun `opened again, the database is not written, and the triggers are as they should be`() {
        createVersion13()
        openAsTheApp().checkpoint()
        close()
        val schemaVersion = long("PRAGMA schema_version")

        val database = openAsTheApp()
        // As SQLite keeps them: compared when the database is opened, made again if they differ
        val expected = SyncTracking.triggers(database.openHelper.writableDatabase)
        database.checkpoint()
        close()

        assertEquals("triggers made again", schemaVersion, long("PRAGMA schema_version"))
        val kept = raw { db ->
            db.rawQuery("SELECT name, sql FROM sqlite_master WHERE type = 'trigger'", null).use {
                cursor ->
                buildMap {
                    while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
                }
            }
        }
        assertEquals(expected, kept)
    }

    @Test
    fun `a database changed without its triggers is repaired when opened`() {
        createVersion13()
        openAsTheApp().checkpoint()
        close()
        val counter = long("SELECT revision FROM SyncState")
        val deleted = raw { db ->
            db.rawQuery("SELECT syncId FROM NoteSync WHERE noteId = 2", null).use {
                it.moveToFirst()
                it.getString(0)
            }
        }
        raw(write = true) { db ->
            allTriggers.forEach { db.execSQL("DROP TRIGGER $it") }
            db.execSQL(
                "INSERT INTO BaseNote SELECT NULL, type, folder, color, 'Sans suivi', pinned, timestamp, modifiedTimestamp, labels, body, spans, items, images, files, audios, reminders, viewMode, isPinnedToStatus, hidden, pages FROM BaseNote WHERE id = 1"
            )
            db.execSQL("DELETE FROM BaseNote WHERE id = 2")
            db.execSQL("INSERT INTO Label VALUES ('Sans suivi', 9)")
            db.execSQL("DELETE FROM Label WHERE value = 'work'")
            db.execSQL("UPDATE SyncState SET remoteOrigin = 'pc'")
        }
        assertTrue(triggers().isEmpty())

        val database = openAsTheApp()
        val sync = database.getSyncDao()
        val added = database.getBaseNoteDao().getAll().single { it.title == "Sans suivi" }

        assertTrue(runBlocking { sync.getNoteSync(added.id) }!!.revision > counter)
        assertTrue(runBlocking { sync.getLabelSync("Sans suivi") }!!.revision > counter)
        assertNull(runBlocking { sync.getNoteSync(2) })
        assertTrue(runBlocking { sync.getDeletedNote(deleted) }!!.revision > counter)
        assertNull(runBlocking { sync.getLabelSync("work") })
        assertEquals(
            listOf("work"),
            runBlocking { sync.getDeletedLabelsSince(counter) }.map { it.value },
        )
        assertNull(runBlocking { sync.getState() }!!.remoteOrigin)
        database.checkpoint()
        close()
        assertEquals(allTriggers, triggers())
    }

    @Test
    fun `a new database tracks its changes from the start`() {
        val database = openAsTheApp()
        val id = runBlocking {
            database.getBaseNoteDao().insert(note(Type.NOTE, Folder.NOTES, "Première"))
        }
        assertEquals(1L, runBlocking { database.getSyncDao().getNoteSync(id) }!!.revision)
        database.checkpoint()
        close()
        assertEquals(allTriggers, triggers())
    }

    @Test
    fun `random databases of version 13 are migrated without a change`() {
        for (seed in 0 until 20) {
            val random = Random(seed)
            context.deleteDatabase(NotesDatabase.DATABASE_NAME)
            val labels = List(random.nextInt(6)) { "Label $it" }
            val notes =
                List(random.nextInt(25)) {
                    note(
                        Type.entries.random(random),
                        Folder.entries.random(random),
                        randomText(random, 20),
                        randomText(random, 400),
                        labels = labels.filter { random.nextInt(3) == 0 },
                        items =
                            List(random.nextInt(4)) { index ->
                                item(randomText(random, 30), random.nextBoolean(), order = index)
                            },
                        hidden = random.nextInt(5) == 0,
                        pinned = random.nextBoolean(),
                        timestamp = random.nextLong(1, 4_102_444_800_000),
                        modifiedTimestamp = random.nextLong(1, 4_102_444_800_000),
                    )
                }
            createVersion13(notes + note(Type.NOTE, Folder.NOTES, "Ancienne"), labels)
            val notesBefore = rows("BaseNote", "id")
            val labelsBefore = rows("Label", "value")

            val database = openAsTheApp()
            val identities = runBlocking { database.getSyncDao().getAllNoteSync() }
            assertEquals("seed $seed", notes.size, identities.size)
            assertEquals("seed $seed", notes.size, identities.map { it.syncId }.toSet().size)
            assertEquals(
                "seed $seed",
                labels.size,
                runBlocking { database.getSyncDao().getAllLabelSync() }.size,
            )
            database.checkpoint()
            close()
            assertEquals("seed $seed", notesBefore, rows("BaseNote", "id"))
            assertEquals("seed $seed", labelsBefore, rows("Label", "value"))
        }
    }

    private fun randomText(random: Random, max: Int): String {
        val alphabet = "abc déf 😀\n'\"%_\\/日本\u0000"
        val codePoints = alphabet.codePoints().toArray()
        return buildString {
            repeat(random.nextInt(max + 1)) {
                appendCodePoint(codePoints[random.nextInt(codePoints.size)])
            }
        }
    }
}
