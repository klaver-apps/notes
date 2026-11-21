package com.klaver.notes.data.sync

import android.app.Application
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.hideBaseNotes
import com.klaver.notes.data.dao.moveBaseNotes
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.LabelsInBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tracking of the changes for the synchronisation between devices ([SyncTracking]): every way
 * the app changes a note or a label gives it a new revision, whether its date of modification
 * changes or not, a note written as it was keeps its revision, a deletion for good leaves a trace,
 * and the identities are kept (label renamed, deletion undone).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class SyncTrackingTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

    private val notes
        get() = database.getBaseNoteDao()

    private val labels
        get() = database.getLabelDao()

    private val sync
        get() = database.getSyncDao()

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        // Built as most tests build it, without anything about the tracking
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun note(title: String = "Title", folder: Folder = Folder.NOTES) =
        BaseNote(
            0,
            Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            1_000L,
            2_000L,
            listOf(),
            "Body",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private fun insert(note: BaseNote = note()): Long = runBlocking { notes.insert(note) }

    private fun noteSync(id: Long) = runBlocking { sync.getNoteSync(id) }

    private fun revision() = runBlocking { sync.getRevision() }

    /** [change] gives the note [id] a new revision, the highest, and keeps its identity. */
    private fun assertTracked(
        what: String,
        id: Long,
        last: Boolean = true,
        change: suspend () -> Unit,
    ) {
        val before = noteSync(id)!!
        val counter = revision()
        runBlocking { change() }
        val after = noteSync(id)
        assertNotNull("$what: not tracked any more", after)
        assertEquals("$what: identity", before.syncId, after!!.syncId)
        assertTrue(
            "$what: revision ${before.revision} -> ${after.revision}",
            after.revision > counter,
        )
        // The label itself changes after its notes
        if (last) assertEquals("$what: counter", revision(), after.revision)
        assertNull("$what: origin", after.origin)
    }

    /** [change] leaves the revision of the note [id], and the counter, as they are. */
    private fun assertUnchanged(what: String, id: Long, change: suspend () -> Unit) {
        val before = noteSync(id)!!
        val counter = revision()
        runBlocking { change() }
        assertEquals(what, before, noteSync(id))
        assertEquals("$what: counter", counter, revision())
    }

    @Test
    fun `a new note gets an identity and the revision of the counter`() {
        assertEquals(0L, revision())
        val first = insert()
        val second = insert()

        val a = noteSync(first)!!
        val b = noteSync(second)!!
        assertTrue("identity '${a.syncId}'", Regex("[0-9a-f]{32}").matches(a.syncId))
        assertTrue(a.syncId.isSyncId())
        assertNotEquals(a.syncId, b.syncId)
        assertEquals(1L, a.revision)
        assertEquals(2L, b.revision)
        assertEquals(2L, revision())
        assertNotNull(runBlocking { sync.getDatabaseId() })
        assertEquals(first, runBlocking { sync.getNoteBySyncId(a.syncId) }!!.id)
    }

    @Test
    fun `every way of changing a note gives it a new revision`() {
        val id = insert()
        val context = ContextWrapper(application)
        runBlocking { labels.insert(Label("Work", 0)) }
        val ids = longArrayOf(id)

        // The editor: the note saved with its id
        assertTracked("title", id) { notes.insert(notes.get(id)!!.copy(title = "Other")) }
        assertTracked("body, same date", id) { notes.insert(notes.get(id)!!.copy(body = "Text")) }
        assertTracked("insertSafe", id) {
            notes.insertSafe(context, notes.get(id)!!.copy(body = "Text 2"))
        }
        assertTracked("view mode", id) {
            notes.insert(notes.get(id)!!.copy(viewMode = NoteViewMode.READ_ONLY))
        }
        // Moves: the date of modification is kept
        assertTracked("archived", id) { notes.move(ids, Folder.ARCHIVED) }
        assertEquals(2_000L, notes.get(id)!!.modifiedTimestamp)
        assertTracked("moved back", id) { context.moveBaseNotes(notes, ids, Folder.NOTES) }
        assertTracked("deleted", id) { context.moveBaseNotes(notes, ids, Folder.DELETED) }
        assertTracked("restored with its date", id) { notes.move(id, Folder.NOTES, 2_000L) }
        assertTracked("hidden", id) { context.hideBaseNotes(notes, ids, true) }
        assertTracked("shown", id) { notes.updateHidden(ids, false) }
        // Actions on a selection
        assertTracked("color", id) { notes.updateColor(ids, "#FF0000") }
        assertTracked("color replaced", id) { notes.updateColor("#FF0000", "#00FF00") }
        assertTracked("pinned", id) { notes.updatePinned(ids, true) }
        assertTracked("pinned to status", id) { notes.updatePinnedToStatus(id, true) }
        assertTracked("unpinned from status", id) { notes.updatePinnedToStatus(ids, false) }
        assertTracked("labels", id) { notes.updateLabels(id, listOf("Work")) }
        assertTracked("labels of a selection", id) {
            notes.update(listOf(LabelsInBaseNote(id, listOf())))
        }
        assertTracked("all the columns", id) {
            notes.updateAll(listOf(notes.get(id)!!.copy(pinned = false)))
        }
        // Parts of the note
        assertTracked("items", id) {
            notes.updateItems(id, listOf(ListItem("Task", false, false, 0, mutableListOf())))
        }
        assertTracked("item checked (widget)", id) { notes.updateChecked(id, 0, true) }
        assertTracked("items checked (widget)", id) { notes.updateChecked(id, listOf(0), false) }
        assertTracked("images", id) {
            notes.updateImages(id, listOf(FileAttachment("a.png", "a.png", "image/png")))
        }
        assertTracked("files", id) {
            notes.updateFiles(id, listOf(FileAttachment("a.pdf", "a.pdf", "application/pdf")))
        }
        assertTracked("audios", id) { notes.updateAudios(id, listOf(Audio("a.m4a", 1L, 2L))) }
        assertTracked("reminders", id) {
            notes.updateReminders(id, listOf(Reminder(1, Date(5_000L), null)))
        }
        assertTracked("spans", id) {
            notes.updateSpans(id, listOf(SpanRepresentation(0, 1, bold = true)))
        }
        assertTracked("body truncated", id) { notes.truncateBody(id, 2) }
        // Labels renamed and deleted: the notes that have them are rewritten
        runBlocking { notes.updateLabels(id, listOf("Work")) }
        assertTracked("label renamed", id, last = false) {
            database.getCommonDao().updateLabel("Work", "Job")
        }
        assertEquals(listOf("Job"), notes.get(id)!!.labels)
        assertTracked("label deleted", id, last = false) {
            database.getCommonDao().deleteLabel("Job")
        }
        // Any query, even one the app doesn't have
        assertTracked("raw query", id) {
            database.openHelper.writableDatabase.execSQL(
                "UPDATE BaseNote SET timestamp = 7 WHERE id = $id"
            )
        }
    }

    @Test
    fun `a note written as it was keeps its revision`() {
        val id = insert()
        val other = insert(note("Other"))
        val ids = longArrayOf(id)

        assertUnchanged("saved unchanged", id) { notes.insert(notes.get(id)!!) }
        assertUnchanged("updated unchanged", id) { notes.updateAll(listOf(notes.get(id)!!)) }
        assertUnchanged("moved where it is", id) { notes.move(ids, Folder.NOTES) }
        assertUnchanged("same color", id) { notes.updateColor(ids, BaseNote.COLOR_DEFAULT) }
        assertUnchanged("same pin", id) { notes.updatePinned(ids, false) }
        // Another note changed: the counter goes on, not the revision of this one
        val before = noteSync(id)
        runBlocking { notes.updatePinned(longArrayOf(other), true) }
        assertEquals(before, noteSync(id))
    }

    @Test
    fun `a note saved over itself is updated, a note with an unknown id is inserted`() {
        val id = insert()
        assertEquals(id, insert(notes.get(id)!!.copy(title = "Saved")))
        assertEquals("Saved", notes.get(id)!!.title)
        assertEquals(1, notes.count())

        assertEquals(42L, insert(note("With its id").copy(id = 42)))
        assertEquals("With its id", notes.get(42)!!.title)
        assertNotNull(noteSync(42))
        assertEquals(2, notes.count())
    }

    @Test
    fun `a note deleted for good leaves a trace, in every way of deleting`() {
        val one = insert()
        val many = listOf(insert(), insert())
        val inBin = insert(note(folder = Folder.DELETED))
        val hiddenInBin = insert(note(folder = Folder.DELETED).copy(hidden = true))
        val kept = insert()
        val identities = runBlocking { sync.getAllNoteSync() }.associate { it.noteId to it.syncId }

        fun assertDeleted(what: String, ids: List<Long>, delete: suspend () -> Unit) {
            val counter = revision()
            val before = System.currentTimeMillis()
            runBlocking { delete() }
            ids.forEach { id ->
                assertNull("$what: still tracked", noteSync(id))
                val trace = runBlocking { sync.getDeletedNote(identities.getValue(id)) }
                assertNotNull("$what: no trace", trace)
                assertEquals(id, trace!!.noteId)
                assertTrue("$what: revision", trace.revision > counter)
                assertTrue(
                    "$what: date ${trace.deletedTimestamp}",
                    trace.deletedTimestamp in
                        (before - 1_000)..(System.currentTimeMillis() + 1_000),
                )
                assertNull(trace.origin)
            }
        }

        assertDeleted("delete(id)", listOf(one)) { notes.delete(one) }
        assertDeleted("delete(ids)", many) { notes.delete(many.toLongArray()) }
        assertDeleted("bin emptied", listOf(inBin)) { notes.deleteFrom(Folder.DELETED, false) }
        assertNotNull("hidden note of the bin deleted with the others", noteSync(hiddenInBin))
        assertDeleted("hidden bin emptied", listOf(hiddenInBin)) {
            notes.deleteFrom(Folder.DELETED, true)
        }

        assertNotNull(noteSync(kept))
        val traces = runBlocking { sync.getDeletedNotesSince(0) }
        assertEquals(5, traces.size)
        assertEquals(traces.sortedBy { it.revision }, traces)
        // A note put in the bin is only moved
        runBlocking { notes.move(longArrayOf(kept), Folder.DELETED) }
        assertEquals(5, runBlocking { sync.getDeletedNotesSince(0) }.size)
    }

    @Test
    fun `a deletion undone gives the note its identity back`() {
        val id = insert()
        val saved = notes.get(id)!!
        val identity = noteSync(id)!!.syncId

        runBlocking { notes.delete(id) }
        assertNotNull(runBlocking { sync.getDeletedNote(identity) })
        // "Annuler": the notes are inserted again as they were, with their ids
        runBlocking { notes.insert(listOf(saved)) }

        val after = noteSync(id)!!
        assertEquals(identity, after.syncId)
        assertEquals(revision(), after.revision)
        assertNull(runBlocking { sync.getDeletedNote(identity) })
        assertTrue(runBlocking { sync.getDeletedNotesSince(0) }.isEmpty())
    }

    @Test
    fun `a note replaced by a query keeps its identity and leaves no trace`() {
        val id = insert()
        val before = noteSync(id)!!

        database.openHelper.writableDatabase.execSQL(
            "INSERT OR REPLACE INTO BaseNote SELECT id, type, folder, color, 'Replaced', pinned, timestamp, modifiedTimestamp, labels, body, spans, items, images, files, audios, reminders, viewMode, isPinnedToStatus, hidden, pages FROM BaseNote WHERE id = $id"
        )

        assertEquals("Replaced", notes.get(id)!!.title)
        val after = noteSync(id)!!
        assertEquals(before.syncId, after.syncId)
        assertTrue(after.revision > before.revision)
        assertTrue(runBlocking { sync.getDeletedNotesSince(0) }.isEmpty())
    }

    @Test
    fun `a label keeps its identity when renamed, and leaves a trace when deleted`() {
        runBlocking {
            labels.insert(Label("Work", 0))
            labels.insert(listOf(Label("Home", 1), Label("Travel", 2)))
            // Already there: ignored
            labels.insert(Label("Work", 5))
        }
        val work = runBlocking { sync.getLabelSync("Work") }!!
        val home = runBlocking { sync.getLabelSync("Home") }!!
        assertTrue(work.syncId.isSyncId())
        assertNotEquals(work.syncId, home.syncId)
        assertEquals(3, runBlocking { sync.getAllLabelSync() }.size)
        assertEquals(3L, revision())

        runBlocking { database.getCommonDao().updateLabel("Work", "Job") }
        assertNull(runBlocking { sync.getLabelSync("Work") })
        val job = runBlocking { sync.getLabelSync("Job") }!!
        assertEquals(work.syncId, job.syncId)
        assertTrue(job.revision > work.revision)
        assertEquals(job, runBlocking { sync.getLabelSyncBySyncId(work.syncId) })
        assertTrue(runBlocking { sync.getDeletedLabelsSince(0) }.isEmpty())

        // Reordered: only the labels whose order changes
        val counter = revision()
        runBlocking { labels.update(listOf(Label("Job", 0), Label("Home", 7), Label("Travel", 2))) }
        assertEquals(job, runBlocking { sync.getLabelSync("Job") })
        assertTrue(runBlocking { sync.getLabelSync("Home") }!!.revision > counter)
        assertEquals(counter + 1, revision())

        runBlocking { database.getCommonDao().deleteLabel("Home") }
        assertNull(runBlocking { sync.getLabelSync("Home") })
        val trace = runBlocking { sync.getDeletedLabel(home.syncId) }!!
        assertEquals("Home", trace.value)
        assertEquals(revision(), trace.revision)

        // Made again: another label, with another identity
        runBlocking { labels.insert(Label("Home", 0)) }
        assertNotEquals(home.syncId, runBlocking { sync.getLabelSync("Home") }!!.syncId)
        assertNotNull(runBlocking { sync.getDeletedLabel(home.syncId) })

        runBlocking { labels.deleteAll() }
        assertTrue(runBlocking { sync.getAllLabelSync() }.isEmpty())
        assertEquals(4, runBlocking { sync.getDeletedLabelsSince(0) }.size)
    }

    @Test
    fun `the changes since a revision, and the traces purged`() {
        val first = insert()
        val second = insert()
        val third = insert()
        val mark = revision()

        runBlocking {
            notes.updatePinned(longArrayOf(second), true)
            notes.delete(first)
            labels.insert(Label("Work", 0))
        }

        assertEquals(
            listOf(second),
            runBlocking { sync.getNoteChangesSince(mark) }.map { it.noteId },
        )
        assertEquals(
            listOf(third, second),
            runBlocking { sync.getNoteChangesSince(0) }.map { it.noteId },
        )
        assertEquals(
            listOf(third),
            runBlocking { sync.getNoteChangesSince(0, limit = 1) }.map { it.noteId },
        )
        assertTrue(runBlocking { sync.getNoteChangesSince(revision()) }.isEmpty())
        assertEquals(1, runBlocking { sync.getDeletedNotesSince(mark) }.size)
        assertEquals(
            listOf("Work"),
            runBlocking { sync.getLabelChangesSince(mark) }.map { it.value },
        )

        val deletedAt = runBlocking { sync.getDeletedNotesSince(0) }.single().revision
        assertEquals(0, runBlocking { sync.purgeDeletedNotes(deletedAt - 1) })
        assertEquals(1, runBlocking { sync.purgeDeletedNotes(deletedAt) })
        assertTrue(runBlocking { sync.getDeletedNotesSince(0) }.isEmpty())

        runBlocking { labels.delete("Work") }
        assertEquals(0, runBlocking { sync.purgeDeletedLabelsOlderThan(0) })
        assertEquals(
            1,
            runBlocking { sync.purgeDeletedLabelsOlderThan(System.currentTimeMillis() + 60_000) },
        )
        runBlocking { notes.delete(second) }
        assertEquals(
            1,
            runBlocking { sync.purgeDeletedNotesOlderThan(System.currentTimeMillis() + 60_000) },
        )
    }

    @Test
    fun `changes received from a device are not sent back to it`() {
        val local = insert()
        val changed = insert()
        val deleted = insert()
        val deletedIdentity = noteSync(deleted)!!.syncId
        val mark = revision()

        val received = runBlocking {
            database.applyRemoteChanges("pc") {
                notes.insert(notes.get(changed)!!.copy(title = "From the PC"))
                sync.deleteNoteBySyncId(deletedIdentity)
                labels.insert(Label("From the PC", 0))
                sync.upsertNoteBySyncId("0123456789abcdef0123456789abcdef", note("New from the PC"))
            }
        }

        // Stamped with their origin, with new revisions
        assertEquals("pc", noteSync(changed)!!.origin)
        assertEquals("pc", noteSync(received)!!.origin)
        assertEquals("0123456789abcdef0123456789abcdef", noteSync(received)!!.syncId)
        assertTrue(noteSync(changed)!!.revision > mark)
        assertEquals("pc", runBlocking { sync.getDeletedNote(deletedIdentity) }!!.origin)
        assertEquals("pc", runBlocking { sync.getLabelSync("From the PC") }!!.origin)
        assertNull(runBlocking { sync.getState() }!!.remoteOrigin)

        // Not for the device they come from, but for another one
        assertTrue(runBlocking { sync.getNoteChangesSince(mark, exceptOrigin = "pc") }.isEmpty())
        assertTrue(runBlocking { sync.getDeletedNotesSince(mark, exceptOrigin = "pc") }.isEmpty())
        assertTrue(runBlocking { sync.getLabelChangesSince(mark, exceptOrigin = "pc") }.isEmpty())
        assertEquals(
            setOf(changed, received),
            runBlocking { sync.getNoteChangesSince(mark, exceptOrigin = "other") }
                .map { it.noteId }
                .toSet(),
        )
        assertEquals(
            1,
            runBlocking { sync.getDeletedNotesSince(mark, exceptOrigin = "other") }.size,
        )
        assertEquals(2, runBlocking { sync.getNoteChangesSince(mark) }.size)

        // Changed on this device afterwards: a local change again
        runBlocking { notes.updatePinned(longArrayOf(changed, local), true) }
        assertNull(noteSync(changed)!!.origin)
        assertEquals(
            setOf(changed, local),
            runBlocking { sync.getNoteChangesSince(mark, exceptOrigin = "pc") }
                .map { it.noteId }
                .toSet(),
        )
    }

    @Test
    fun `changes received that fail are not applied at all`() {
        val id = insert()
        val before = noteSync(id)
        val counter = revision()

        try {
            runBlocking {
                database.applyRemoteChanges("pc") {
                    notes.updatePinned(longArrayOf(id), true)
                    error("failed")
                }
            }
            fail("no exception")
        } catch (e: IllegalStateException) {
            assertEquals("failed", e.message)
        }

        assertFalse(notes.get(id)!!.pinned)
        assertEquals(before, noteSync(id))
        assertEquals(counter, revision())
        assertNull(runBlocking { sync.getState() }!!.remoteOrigin)
        // The next change is a local one
        runBlocking { notes.updatePinned(longArrayOf(id), true) }
        assertNull(noteSync(id)!!.origin)
    }

    @Test
    fun `a note received is written over the note of its identity, or added`() {
        val id = insert()
        val identity = noteSync(id)!!.syncId

        // Over the note this device has, whatever the id it has elsewhere
        val updated = runBlocking {
            sync.upsertNoteBySyncId(identity, note("Received").copy(id = 99))
        }
        assertEquals(id, updated)
        assertEquals("Received", notes.get(id)!!.title)
        assertEquals(1, notes.count())

        // Deleted here, then received again: it comes back with its identity
        assertEquals("Received", runBlocking { sync.deleteNoteBySyncId(identity) }!!.title)
        assertNull(runBlocking { sync.deleteNoteBySyncId(identity) })
        assertNotNull(runBlocking { sync.getDeletedNote(identity) })
        val back = runBlocking { sync.upsertNoteBySyncId(identity, note("Back")) }
        assertEquals(identity, noteSync(back)!!.syncId)
        assertNull(runBlocking { sync.getDeletedNote(identity) })
        assertEquals("Back", runBlocking { sync.getNoteBySyncId(identity) }!!.title)

        try {
            runBlocking { sync.upsertNoteBySyncId("", note()) }
            fail("no exception")
        } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun `an identity is adopted only when this device doesn't know it`() {
        val first = insert()
        val second = insert()
        val third = insert()
        val identity = "a".repeat(32)

        assertTrue(runBlocking { sync.adoptNoteSyncId(first, identity) })
        assertEquals(identity, noteSync(first)!!.syncId)
        // A note of this device has it
        assertFalse(runBlocking { sync.adoptNoteSyncId(second, identity) })
        assertNotEquals(identity, noteSync(second)!!.syncId)
        // A note deleted on this device had it
        runBlocking { notes.delete(first) }
        assertFalse(runBlocking { sync.adoptNoteSyncId(second, identity) })
        // Not an identity, or not a note
        assertFalse(runBlocking { sync.adoptNoteSyncId(third, "x' OR 1=1") })
        assertFalse(runBlocking { sync.adoptNoteSyncId(third, "") })
        assertFalse(runBlocking { sync.adoptNoteSyncId(1234, "b".repeat(32)) })

        runBlocking { labels.insert(listOf(Label("One", 0), Label("Two", 1))) }
        assertTrue(runBlocking { sync.adoptLabelSyncId("One", identity) })
        assertFalse(runBlocking { sync.adoptLabelSyncId("Two", identity) })
        // Two devices with the same label agree on its identity
        assertTrue(runBlocking { sync.setLabelIdentity("Two", "c".repeat(32)) })
        assertEquals("c".repeat(32), runBlocking { sync.getLabelSync("Two") }!!.syncId)
        assertFalse(runBlocking { sync.setLabelIdentity("One", "c".repeat(32)) })
        assertFalse(runBlocking { sync.setLabelIdentity("Missing", "d".repeat(32)) })
    }

    @Test
    fun `the counter of the changes can be observed`() = runBlocking {
        val seen = Channel<Long>(Channel.UNLIMITED)
        val job = launch(Dispatchers.IO) { sync.observeRevision().collect { seen.send(it) } }
        suspend fun next(after: Long): Long =
            withTimeout(10_000) {
                var value = seen.receive()
                while (value <= after) value = seen.receive()
                value
            }
        assertEquals(0L, withTimeout(10_000) { seen.receive() })

        val id = notes.insert(note())
        assertEquals(1L, next(0))
        // Changed by a query that says nothing of the tracking
        notes.updatePinned(longArrayOf(id), true)
        assertEquals(2L, next(1))
        notes.delete(id)
        assertEquals(3L, next(2))
        job.cancel()
    }

    @Test
    fun `a note left without identity gets one when the tracking is repaired`() {
        val id = insert()
        val other = insert()
        val before = noteSync(other)
        val identity = noteSync(id)!!.syncId
        val counter = revision()
        val raw = database.openHelper.writableDatabase
        raw.execSQL("DELETE FROM NoteSync WHERE noteId = $id")
        raw.execSQL("INSERT INTO NoteSync VALUES (77, '${"e".repeat(32)}', 1, NULL)")

        runBlocking { database.repairSyncTracking() }

        val repaired = noteSync(id)!!
        assertNotEquals(identity, repaired.syncId)
        assertTrue(repaired.revision > counter)
        assertEquals(before, noteSync(other))
        // The note that is gone left a trace
        assertNull(noteSync(77))
        assertNotNull(runBlocking { sync.getDeletedNote("e".repeat(32)) })
        // Nothing more to repair
        val after = revision()
        runBlocking { database.repairSyncTracking() }
        assertEquals(after, revision())
    }

    @Test
    fun `the tracking goes on after the tables are cleared`() {
        insert()
        val databaseId = runBlocking { sync.getDatabaseId() }
        runBlocking(Dispatchers.IO) { database.clearAllTables() }

        val id = insert()
        assertNotNull(noteSync(id))
        assertTrue(revision() > 0)
        assertNotNull(runBlocking { sync.getDatabaseId() })
        assertNotEquals(databaseId, runBlocking { sync.getDatabaseId() })
    }
}
