package com.klaver.notes.data.sync

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.BackupOpenHelperFactory
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.sync.engine.LocalChanges
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.sync.engine.SyncStore
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The synchronisation of a phone whose notes were made before the tracking of the changes: a
 * database of version 13 with more notes than a message takes, migrated, then synchronised
 * (sous-étape 26).
 *
 * Seen on the real phone: 120 notes of before, all given the revision 1 by the migration; the first
 * message took fifty of them, what followed was read "after the revision 1", and the other others were
 * never sent, while both devices said they were up to date.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class SyncOfMigratedNotesTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var phone: AndroidSyncStore
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()

    private val file
        get() = application.getDatabasePath(NotesDatabase.DATABASE_NAME)

    private val sync
        get() = database.getSyncDao()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        File(application.filesDir, "sync").deleteRecursively()
    }

    /**
     * The database of version 13, written as that version wrote it: notes and lists, in the three
     * folders, one of them hidden.
     */
    private fun createVersion13(count: Int) {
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
            for (number in 1..count) {
                val list = number % 2 == 0
                val items =
                    if (list)
                        List(3) { ListItem("Élément $it", it == 1, false, it, mutableListOf()) }
                    else emptyList()
                db.insertOrThrow(
                    "BaseNote",
                    null,
                    ContentValues().apply {
                        put("type", if (list) "LIST" else "NOTE")
                        put("folder", FOLDERS[number % FOLDERS.size])
                        put("color", "DEFAULT")
                        put("title", title(number))
                        put("pinned", 0)
                        put("timestamp", 1_700_000_000_000 + number)
                        put("modifiedTimestamp", 1_700_000_600_000 + number)
                        put("labels", if (number % 5 == 0) "[\"Travail\"]" else "[]")
                        put("body", if (list) "" else "Texte de la note $number")
                        put("spans", "[]")
                        put("items", Converters.itemsToJson(items))
                        put("images", "[]")
                        put("files", "[]")
                        put("audios", "[]")
                        put("reminders", "[]")
                        put("viewMode", "EDIT")
                        put("isPinnedToStatus", 0)
                        put("hidden", if (number == 13) 1 else 0)
                    },
                )
            }
            db.execSQL("INSERT INTO `Label` (`value`, `order`) VALUES ('Travail', 0)")
            db.version = 13
        }
    }

    private fun title(number: Int) = "Note d'avant $number"

    /** Opens the database as the app does (and migrates it), for a new launch of the app. */
    private fun launch() {
        if (::database.isInitialized) database.close()
        NotesDatabase.clearInstance()
        database =
            NotesDatabase.builder(application, dataInPublic = false)
                .openHelperFactory(BackupOpenHelperFactory(application))
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        database.getBaseNoteDao().count()
        phone = AndroidSyncStore(application, database)
    }

    /** A new channel, as `SyncManager` opens it. */
    private fun connect(store: SyncStore = phone) {
        toComputer.clear()
        toPhone.clear()
        phone.prepare()
        onPhone = SyncSession(store, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    /** Both devices talk until neither has anything to say. */
    private fun synchronise() {
        onPhone.localChanged()
        onComputer.localChanged()
        var steps = 0
        while (true) {
            var moved = false
            while (true) toComputer.addLast(onPhone.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toComputer, onComputer)) moved = true
            while (true) toPhone.addLast(onComputer.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toPhone, onPhone)) moved = true
            if (!moved) break
            check(++steps < 10_000) { "The devices never stop talking" }
        }
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
        assertTrue("the phone is not settled", onPhone.isSettled)
        assertTrue("the computer is not settled", onComputer.isSettled)
    }

    private fun long(sql: String): Long =
        database.openHelper.readableDatabase.query(sql).use { cursor ->
            cursor.moveToFirst()
            cursor.getLong(0)
        }

    private fun titlesOnComputer() = computer.notes.values.map { it.title }.sorted()

    private fun titlesOnPhone() = database.getBaseNoteDao().getAll().map { it.title }.sorted()

    @Test
    fun `the notes of a database of before the tracking all reach the other device`() {
        createVersion13(NOTES)
        launch()
        assertEquals(16L, long("PRAGMA user_version"))

        connect()
        synchronise()

        assertEquals(NOTES, computer.notes.size)
        assertEquals(titlesOnPhone(), titlesOnComputer())
        assertNothingLeftToSend()
        // Each note has a revision of its own: a session goes from one to the next
        assertEquals(NOTES.toLong(), long("SELECT count(DISTINCT revision) FROM NoteSync"))
        assertEquals(long("SELECT max(revision) FROM NoteSync"), runBlocking { sync.getRevision() })
    }

    @Test
    fun `the notes the version of before never sent are sent once the app is updated`() {
        createVersion13(NOTES)
        launch()
        leftByTheVersionOfBefore()
        val notesBefore = database.getBaseNoteDao().getAll().sortedBy { it.id }
        // What the user did meanwhile on the computer, to one of the notes it holds
        val changed = computer.notes.entries.first()
        computer.put(changed.key, changed.value.copy(body = "Changée sur l'ordinateur"))

        // The app is updated and opened: nothing is asked of the user
        launch()
        connect()
        synchronise()

        assertEquals(NOTES, computer.notes.size)
        assertEquals(titlesOnPhone(), titlesOnComputer())
        assertEquals(NOTES.toLong(), long("SELECT count(DISTINCT revision) FROM NoteSync"))
        assertNothingLeftToSend()
        assertEquals(NOTES, runBlocking { sync.countNoteBases(COMPUTER) })
        // Nothing of the phone changed, but the note changed on the computer: merged against what
        // both held, not doubled nor written over
        val notesAfter = database.getBaseNoteDao().getAll().sortedBy { it.id }
        val merged = runBlocking { sync.getNoteBySyncId(changed.key) }!!
        assertEquals("Changée sur l'ordinateur", merged.body)
        assertEquals("Changée sur l'ordinateur", computer.note(changed.key)?.body)
        assertEquals(notesBefore.filter { it.id != merged.id }, notesAfter - merged)

        // And nothing is sent again at the next launch
        launch()
        connect()
        val revision = runBlocking { sync.getRevision() }
        synchronise()
        assertEquals(revision, runBlocking { sync.getRevision() })
    }

    /**
     * The state the version of before the sous-étape 26 left, as read on the real phone and on the
     * Pixel 7: every note at the revision 1, the first fifty on the computer, and both devices up
     * to date at the revision 1.
     */
    private fun leftByTheVersionOfBefore() {
        val raw = database.openHelper.writableDatabase
        raw.execSQL("UPDATE NoteSync SET revision = 1, origin = NULL")
        raw.execSQL("UPDATE SyncState SET revision = 1")
        // Its session: the first message takes fifty notes, and nothing follows the revision 1
        val before =
            object : SyncStore by phone {
                override fun changesSince(peer: String, since: Long, limit: Int): LocalChanges =
                    phone.changesSince(peer, since, SENT_BEFORE).copy(moreNotes = false)
            }
        toComputer.clear()
        toPhone.clear()
        onPhone = SyncSession(before, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
        synchronise()
        assertEquals(SENT_BEFORE, computer.notes.size)
        assertEquals(1L, long("SELECT count(DISTINCT revision) FROM NoteSync"))
        assertEquals(1L, runBlocking { sync.getRevision() })
        assertEquals(1L, acknowledged())
        assertEquals(SENT_BEFORE, runBlocking { sync.countNoteBases(COMPUTER) })
    }

    private fun acknowledged(): Long =
        runBlocking { sync.getDevice(COMPUTER) }!!.acknowledgedRevision

    /** As `SyncManager` looks for what a device has not got yet. */
    private fun assertNothingLeftToSend() {
        val left = runBlocking { sync.getNoteChangesSince(acknowledged(), COMPUTER) }
        assertEquals("notes left to send", 0, left.size)
    }

    private companion object {
        const val PHONE = "phone000000000000000000000000001"
        const val COMPUTER = "computer000000000000000000000002"

        /** As many notes as the real phone held, and as many as it sent. */
        const val NOTES = 120
        const val SENT_BEFORE = 50
        val FOLDERS = listOf("NOTES", "DELETED", "NOTES", "ARCHIVED", "DELETED")

        fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }
}
