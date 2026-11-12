package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.SyncLabel
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The notes, the labels and the tracking of their changes (same meaning as on Android, 03). */
class NotesDatabaseTest {
    private val dir: File = Files.createTempDirectory("notes-database-test").toFile()
    private var now = 5_000L
    private val database = NotesDatabase.open(File(dir, "notes.db"), TEST_KEY) { now }

    @After
    fun cleanUp() {
        database.close()
        check(dir.deleteRecursively())
    }

    private fun <T> read(block: NotesReader.() -> T): T = database.readBlocking(block)

    private fun <T> write(origin: String? = null, block: NotesWriter.() -> T): T =
        database.writeBlocking(origin, block)

    private val phone = "0123456789abcdef0123456789abcdef"

    // --- Notes and their tracking ---

    @Test
    fun aNewDatabaseIsEmptyWithAnIdentity() {
        assertEquals(0L, read { revision() })
        assertTrue(read { databaseId() }.isSyncId())
        assertEquals(0, read { noteCount() })
        assertTrue(read { labels() }.isEmpty())
    }

    @Test
    fun aNoteCreatedGetsAnIdentityAndARevision() {
        val first = write { createNote(Note(title = "One", body = "Text")) }
        val second = write { createNote(Note(title = "Two")) }

        assertTrue(first.id.isSyncId())
        assertEquals(32, first.id.length)
        assertNotEquals(first.id, second.id)
        assertEquals(1L, first.revision)
        assertEquals(2L, second.revision)
        assertNull(first.origin)
        assertEquals(2L, read { revision() })
        assertEquals(Note(title = "One", body = "Text"), read { note(first.id) }!!.note)
        assertEquals(2, read { noteCount() })
    }

    @Test
    fun everyChangeOfANoteTakesARevisionWhateverChanges() {
        val id = write { createNote(Note(title = "Note", modifiedTimestamp = 10)) }.id
        val changes =
            listOf<(Note) -> Note>(
                { it.copy(folder = NoteFolder.ARCHIVED) }, // moved: the date doesn't change
                { it.copy(pinned = true) },
                { it.copy(color = "#FAAFA9") },
                { it.copy(hidden = true) },
                { it.copy(labels = listOf("Work")) },
                { it.copy(body = "Text", modifiedTimestamp = 20) },
                { it.copy(type = NoteType.LIST, items = listOf(NoteItem("Item"))) },
                { it.copy(items = listOf(NoteItem("Item", checked = true, checkedTimestamp = 5))) },
            )
        var revision = read { revision() }
        for (change in changes) {
            val after = write { updateNote(id, change) }!!
            assertEquals(revision + 1, after.revision)
            assertEquals(after.revision, read { revision() })
            revision = after.revision
        }
        // The date of the content was only changed by the change that set it
        assertEquals(20, read { note(id) }!!.note.modifiedTimestamp)
    }

    @Test
    fun aNoteWrittenAsItWasIsNotAChange() {
        val note = Note(title = "Same", body = "Text", labels = listOf("A"))
        val stored = write { createNote(note) }
        val changes = database.changes.value

        assertFalse(write { putNote(stored.id, note) })
        assertFalse(write { putNote(stored.id, note.copy()) })
        assertEquals(stored, write { updateNote(stored.id) { it } })

        assertEquals(stored.revision, read { revision() })
        assertEquals(stored, read { note(stored.id) })
        // Nobody is told of a block that wrote nothing
        assertEquals(changes, database.changes.value)
    }

    @Test
    fun aListIsKeptInItsCanonicalForm() {
        // A subtask that no task precedes is a task, as for the merge (04)
        val id = write {
            createNote(Note(type = NoteType.LIST, items = listOf(NoteItem("a", isChild = true))))
        }
            .id
        assertEquals(listOf(NoteItem("a")), read { note(id) }!!.note.items)
        assertFalse(
            write { putNote(id, Note(type = NoteType.LIST, items = listOf(NoteItem("a")))) }
        )
    }

    @Test
    fun aNoteDeletedForGoodLeavesATraceAndComesBackWithItsIdentity() {
        val kept = write { createNote(Note(title = "Kept")) }
        val stored = write { createNote(Note(title = "Gone")) }
        now = 7_000

        val deleted = write { deleteNote(stored.id) }

        assertEquals(stored, deleted)
        assertNull(read { note(stored.id) })
        val trace = read { deletedNote(stored.id) }!!
        assertEquals(DeletedNote(stored.id, 3, 7_000, null), trace)
        assertEquals(listOf(trace), read { deletedNotesSince(0) })
        assertNull(read { deletedNote(kept.id) })
        // Deleting what is not there changes nothing
        assertNull(write { deleteNote(stored.id) })
        assertEquals(3L, read { revision() })

        // "Undo": the same note for the other devices, and no trace any more
        write { putNote(stored.id, stored.note) }
        val back = read { note(stored.id) }!!
        assertEquals(stored.note, back.note)
        assertEquals(4L, back.revision)
        assertNull(read { deletedNote(stored.id) })
    }

    @Test
    fun aNoteMovedToTheBinIsNotDeleted() {
        val id = write { createNote(Note(title = "Binned")) }.id
        write { updateNote(id) { it.copy(folder = NoteFolder.DELETED) } }
        assertEquals(NoteFolder.DELETED, read { note(id) }!!.note.folder)
        assertTrue(read { deletedNotesSince(0) }.isEmpty())
    }

    @Test
    fun changesSinceAPointInTheOrderOfTheRevisions() {
        val a = write { createNote(Note(title = "a")) }.id
        val b = write { createNote(Note(title = "b")) }.id
        val c = write { createNote(Note(title = "c")) }.id
        val point = read { revision() }
        write { updateNote(a) { it.copy(pinned = true) } }
        write { deleteNote(b) }
        val d = write { createNote(Note(title = "d")) }.id

        assertEquals(listOf(c, a, d), read { noteChangesSince(0) }.map { it.id })
        assertEquals(listOf(a, d), read { noteChangesSince(point) }.map { it.id })
        assertEquals(listOf(a), read { noteChangesSince(point, limit = 1) }.map { it.id })
        assertEquals(listOf(b), read { deletedNotesSince(point) }.map { it.id })
        assertTrue(read { noteChangesSince(revision()) }.isEmpty())
    }

    @Test
    fun changesReceivedFromADeviceAreNotSentBackToIt() {
        val local = write { createNote(Note(title = "local")) }.id
        val received = newSyncId()
        val removed = write { createNote(Note(title = "removed by the phone")) }.id
        write(origin = phone) {
            assertEquals(phone, origin)
            putNote(received, Note(title = "from the phone"))
            deleteNote(removed)
            addLabel("From the phone")
        }

        assertEquals(phone, read { note(received) }!!.origin)
        // They still take a revision: another device gets them
        assertEquals(listOf(local, received), read { noteChangesSince(0) }.map { it.id })
        assertEquals(
            listOf(local),
            read { noteChangesSince(0, exceptOrigin = phone) }.map { it.id },
        )
        assertEquals(
            listOf(local, received),
            read { noteChangesSince(0, exceptOrigin = "other") }.map { it.id },
        )
        assertEquals(phone, read { deletedNote(removed) }!!.origin)
        assertTrue(read { deletedNotesSince(0, exceptOrigin = phone) }.isEmpty())
        assertEquals(1, read { deletedNotesSince(0, exceptOrigin = "other") }.size)
        assertTrue(read { labelChangesSince(0, exceptOrigin = phone) }.isEmpty())

        // Changed here afterwards: it goes back to the phone
        write { updateNote(received) { it.copy(body = "changed on the computer") } }
        assertNull(read { note(received) }!!.origin)
        assertEquals(
            listOf(local, received),
            read { noteChangesSince(0, exceptOrigin = phone) }.map { it.id },
        )
        // Received again as it is: nothing changes, it is still a change of this computer
        write(origin = phone) { putNote(received, read { note(received) }!!.note) }
        assertNull(read { note(received) }!!.origin)
    }

    @Test
    fun aNoteReceivedAfterItsDeletionHereComesBack() {
        val id = write { createNote(Note(title = "v1")) }.id
        write { deleteNote(id) }
        write(origin = phone) { putNote(id, Note(title = "v2 of the phone")) }
        assertEquals("v2 of the phone", read { note(id) }!!.note.title)
        assertNull(read { deletedNote(id) })
    }

    @Test
    fun aBlockThatFailsWritesNothing() {
        val id = write { createNote(Note(title = "Before")) }.id
        val changes = database.changes.value

        assertThrows(IllegalStateException::class.java) {
            write {
                updateNote(id) { it.copy(title = "After") }
                createNote(Note(title = "Never"))
                addLabel("Never")
                error("failure in the middle")
            }
        }

        assertEquals("Before", read { note(id) }!!.note.title)
        assertEquals(1, read { noteCount() })
        assertEquals(1L, read { revision() })
        assertTrue(read { labels() }.isEmpty())
        assertEquals(changes, database.changes.value)
        // And the database still works
        write { createNote(Note(title = "Next")) }
        assertEquals(2L, read { revision() })
    }

    @Test
    fun aBlockInsideABlockIsPartOfItsTransaction() {
        assertThrows(IllegalStateException::class.java) {
            write {
                createNote(Note(title = "outer"))
                database.writeBlocking { createNote(Note(title = "inner")) }
                assertEquals(2, database.readBlocking { noteCount() })
                error("the whole fails")
            }
        }
        assertEquals(0, read { noteCount() })
        assertThrows(IllegalStateException::class.java) {
            write(origin = phone) { database.writeBlocking { createNote(Note()) } }
        }
    }

    @Test
    fun blocksOfSeveralThreadsDontMix() {
        val threads = 8
        val perThread = 25
        val start = CountDownLatch(1)
        val workers =
            (0 until threads).map { worker ->
                thread {
                    start.await()
                    repeat(perThread) { index ->
                        write {
                            val stored = createNote(Note(title = "$worker-$index"))
                            updateNote(stored.id) { it.copy(body = "body") }
                        }
                    }
                }
            }
        start.countDown()
        workers.forEach { it.join(TimeUnit.SECONDS.toMillis(30)) }

        assertEquals(threads * perThread, read { noteCount() })
        assertEquals(threads * perThread * 2L, read { revision() })
        val revisions = read { allNotes() }.map { it.revision }
        assertEquals(revisions.size, revisions.toSet().size)
    }

    @Test
    fun identitiesMustBeIdentities() {
        assertThrows(IllegalArgumentException::class.java) { write { putNote("short", Note()) } }
        assertThrows(IllegalArgumentException::class.java) {
            write { putNote("../../etc/passwd-0123456789", Note()) }
        }
        // The form of an UUID, which another device may give
        write { putNote("123e4567-e89b-12d3-a456-426614174000", Note(title = "uuid")) }
        val stored = write { createNote(Note()) }
        assertThrows(IllegalArgumentException::class.java) {
            write { createNote(Note(), stored.id) }
        }
    }

    @Test
    fun aNoteThatCanNotBeReadIsLeftOutKeptAndNeverQuotedInTheLog() {
        val good = write { createNote(Note(title = "Good")) }.id
        val broken = write { createNote(Note(title = "Broken")) }.id
        write { setLabelsBase(phone, listOf(SyncLabel("cccccccccccccccc0001", "Label"))) }
        // What only a damaged file or a bug could do: a content that is not a note
        Sql.open(File(dir, "notes.db"), TEST_KEY).use { sql ->
            sql.execute(
                "UPDATE Note SET content = ? WHERE id = ?",
                "{\"title\": \"TopSecretTitle",
                broken,
            )
            sql.execute("UPDATE Device SET labelsBase = ?", "[{\"id\": \"TopSecretLabel")
        }
        val logged = ArrayList<String>()
        val handler =
            object : java.util.logging.Handler() {
                override fun publish(record: java.util.logging.LogRecord) {
                    logged += record.message + " " + record.thrown?.stackTraceToString().orEmpty()
                }

                override fun flush() = Unit

                override fun close() = Unit
            }
        com.klaver.notes.desktop.AppLog.logger.addHandler(handler)
        try {
            assertNull(read { note(broken) })
            assertEquals(listOf(good), read { allNotes() }.map { it.id })
            assertEquals(listOf(good), read { notes(NoteQuery()) }.map { it.id })
            assertEquals(listOf(good), read { noteChangesSince(0) }.map { it.id })
            assertNull(read { labelsBase(phone) })
            // Still there, and still counted
            assertEquals(2, read { noteCount() })
        } finally {
            com.klaver.notes.desktop.AppLog.logger.removeHandler(handler)
        }
        assertTrue(logged.any { broken in it })
        assertFalse(logged.toString(), logged.any { "TopSecret" in it })

        // It can be written again, or deleted for good
        assertNull(write { deleteNote(broken) })
        assertNotNull(read { deletedNote(broken) })
        assertEquals(1, read { noteCount() })
    }

    // --- Lists of notes ---

    private fun titles(query: NoteQuery) = read { notes(query) }.map { it.note.title }

    @Test
    fun notesOfAFolderHiddenOrNot() {
        write {
            createNote(Note(title = "note", timestamp = 1))
            createNote(Note(title = "archived", folder = NoteFolder.ARCHIVED, timestamp = 2))
            createNote(Note(title = "deleted", folder = NoteFolder.DELETED, timestamp = 3))
            createNote(Note(title = "hidden", hidden = true, timestamp = 4))
            createNote(Note(title = "hidden archived", hidden = true, folder = NoteFolder.ARCHIVED))
        }

        assertEquals(listOf("note"), titles(NoteQuery()))
        assertEquals(listOf("archived"), titles(NoteQuery(folders = setOf(NoteFolder.ARCHIVED))))
        assertEquals(listOf("deleted"), titles(NoteQuery(folders = setOf(NoteFolder.DELETED))))
        assertEquals(listOf("hidden"), titles(NoteQuery(hidden = true)))
        assertEquals(
            listOf("hidden archived"),
            titles(NoteQuery(folders = setOf(NoteFolder.ARCHIVED), hidden = true)),
        )
        assertTrue(titles(NoteQuery(folders = emptySet())).isEmpty())
        assertEquals(setOf(NoteFolder.NOTES, NoteFolder.ARCHIVED), read { foldersOfHiddenNotes() })
        // A hidden note is never among the others, whatever is asked
        assertFalse(
            "hidden" in titles(NoteQuery(folders = NoteFolder.entries.toSet(), keyword = "hid"))
        )
    }

    @Test
    fun notesOfALabelAndWithoutLabel() {
        write {
            createNote(Note(title = "work", labels = listOf("Work"), timestamp = 3))
            createNote(Note(title = "homework", labels = listOf("Homework"), timestamp = 2))
            createNote(Note(title = "both", labels = listOf("Work", "a/b"), timestamp = 1))
            createNote(Note(title = "none", timestamp = 0))
            createNote(
                Note(title = "archived work", labels = listOf("Work"), folder = NoteFolder.ARCHIVED)
            )
            createNote(Note(title = "hidden work", labels = listOf("Work"), hidden = true))
        }

        // The exact label, not those that contain its text; notes, then archived notes
        assertEquals(listOf("work", "both", "archived work"), titles(NoteQuery.ofLabel("Work")))
        assertEquals(listOf("both"), titles(NoteQuery.ofLabel("a/b")))
        assertEquals(listOf("none"), titles(NoteQuery(labels = LabelFilter.None)))
        assertTrue(titles(NoteQuery.ofLabel("work")).isEmpty())
    }

    @Test
    fun searchIgnoresTheCaseOfEveryLetter() {
        write {
            createNote(Note(title = "École de musique", timestamp = 5))
            createNote(
                Note(
                    title = "Liste",
                    type = NoteType.LIST,
                    items = listOf(NoteItem("Acheter des ŒUFS")),
                    timestamp = 4,
                )
            )
            createNote(
                Note(title = "Corps", body = "le mot ÉCOLE est dans le texte", timestamp = 3)
            )
            createNote(Note(title = "Étiquette", labels = listOf("Écologie"), timestamp = 2))
            createNote(Note(title = "Rien", timestamp = 1))
            createNote(Note(title = "école masquée", hidden = true))
        }

        assertEquals(listOf("École de musique", "Corps"), titles(NoteQuery(keyword = "école")))
        assertEquals(listOf("Liste"), titles(NoteQuery(keyword = "œufs")))
        // The text of the labels is searched among all the notes only
        assertEquals(listOf("Étiquette"), titles(NoteQuery(keyword = "écolog")))
        assertTrue(
            titles(NoteQuery(keyword = "écolog", labels = LabelFilter.Label("Écologie"))).isEmpty()
        )
        assertEquals(
            listOf("Étiquette"),
            titles(NoteQuery(keyword = "étiq", labels = LabelFilter.Label("Écologie"))),
        )
        assertEquals(listOf("école masquée"), titles(NoteQuery(keyword = "ÉCOLE", hidden = true)))
        assertTrue(titles(NoteQuery(keyword = "absent")).isEmpty())
    }

    @Test
    fun sortsPinnedNotesFirstThenByTheCriterion() {
        write {
            createNote(Note(title = "b", timestamp = 1, modifiedTimestamp = 30, color = "#222222"))
            createNote(Note(title = "a", timestamp = 2, modifiedTimestamp = 10, color = "#333333"))
            createNote(Note(title = "c", timestamp = 3, modifiedTimestamp = 20, color = "#111111"))
            createNote(
                Note(
                    title = "pinned",
                    timestamp = 0,
                    modifiedTimestamp = 0,
                    pinned = true,
                    color = "#999999",
                )
            )
        }
        fun sorted(by: NoteSortBy, direction: SortDirection) =
            titles(NoteQuery(sort = NoteSort(by, direction)))

        assertEquals(listOf("pinned", "c", "a", "b"), titles(NoteQuery()))
        assertEquals(
            listOf("pinned", "b", "a", "c"),
            sorted(NoteSortBy.CREATION_DATE, SortDirection.ASC),
        )
        assertEquals(
            listOf("pinned", "b", "c", "a"),
            sorted(NoteSortBy.MODIFIED_DATE, SortDirection.DESC),
        )
        assertEquals(listOf("pinned", "a", "b", "c"), sorted(NoteSortBy.TITLE, SortDirection.ASC))
        assertEquals(listOf("pinned", "c", "b", "a"), sorted(NoteSortBy.TITLE, SortDirection.DESC))
        assertEquals(listOf("pinned", "c", "b", "a"), sorted(NoteSortBy.COLOR, SortDirection.ASC))
    }

    @Test
    fun notesWithRemindersAndColours() {
        val reminder = com.klaver.notes.shared.model.NoteReminder(id = 0, dateTime = 99)
        write {
            createNote(Note(title = "reminder", reminders = listOf(reminder), color = "#FAAFA9"))
            createNote(Note(title = "none"))
            createNote(
                Note(title = "archived", reminders = listOf(reminder), folder = NoteFolder.ARCHIVED)
            )
            createNote(Note(title = "hidden", reminders = listOf(reminder), hidden = true))
        }
        assertEquals(listOf("reminder"), read { notesWithReminders() }.map { it.note.title })
        assertEquals(setOf("#FAAFA9", Note.COLOR_DEFAULT), read { colors() })
    }

    // --- Labels ---

    @Test
    fun labelsAreAddedInOrderAndKeepTheirIdentityWhenRenamed() {
        assertTrue(write { addLabel("Work") })
        assertTrue(write { addLabel("Home") })
        assertFalse(write { addLabel("Work") })
        val work = read { label("Work") }!!
        assertTrue(work.id.isSyncId())
        assertEquals(0, work.order)
        // The highest order first: the last added
        assertEquals(listOf("Home", "Work"), read { labels() }.map { it.value })

        val noteId = write { createNote(Note(title = "n", labels = listOf("Work", "Home"))) }.id
        val other = write { createNote(Note(title = "o", labels = listOf("Home"))) }
        val before = read { revision() }

        assertTrue(write { renameLabel("Work", "Job") })

        val job = read { label("Job") }!!
        assertEquals(work.id, job.id)
        assertNull(read { label("Work") })
        assertEquals(listOf("Job", "Home"), read { note(noteId) }!!.note.labels)
        // The note that has the label and the label took a revision, the other note none
        assertEquals(before + 2, read { revision() })
        assertEquals(other, read { note(other.id) })
        assertTrue(read { deletedLabelsSince(0) }.isEmpty())

        assertFalse(write { renameLabel("Job", "Home") })
        assertFalse(write { renameLabel("Missing", "Other") })
        assertTrue(write { renameLabel("Job", "Job") })
        assertEquals(before + 2, read { revision() })
    }

    @Test
    fun aLabelDeletedLeavesTheNotesAndATrace() {
        write { addLabel("Work") }
        val label = read { label("Work") }!!
        val noteId = write { createNote(Note(title = "n", labels = listOf("Work", "Home"))) }.id
        now = 9_000

        assertTrue(write { deleteLabel("Work") })
        assertFalse(write { deleteLabel("Work") })

        assertNull(read { label("Work") })
        assertEquals(listOf("Home"), read { note(noteId) }!!.note.labels)
        val trace = read { deletedLabel(label.id) }!!
        assertEquals("Work", trace.value)
        assertEquals(9_000, trace.deletedTimestamp)
        assertEquals(listOf(trace), read { deletedLabelsSince(0) })

        // Made again under the same name: another label
        write { addLabel("Work") }
        assertNotEquals(label.id, read { label("Work") }!!.id)
    }

    @Test
    fun labelsAreReordered() {
        write { listOf("a", "b", "c", "d").forEach { addLabel(it) } }
        assertEquals(listOf("d", "c", "b", "a"), read { labels() }.map { it.value })
        val before = read { revision() }

        write { reorderLabels(listOf("b", "d")) }
        assertEquals(listOf("b", "d", "c", "a"), read { labels() }.map { it.value })
        assertTrue(read { revision() } > before)

        val unchanged = read { revision() }
        write { reorderLabels(listOf("b", "d", "c", "a")) }
        assertEquals(unchanged, read { revision() })
    }

    @Test
    fun theLabelsOfAMergeReplaceThoseOfTheComputer() {
        write {
            addLabel("Work", "aaaaaaaaaaaaaaaa0001")
            addLabel("Home", "aaaaaaaaaaaaaaaa0002")
            addLabel("Gone", "aaaaaaaaaaaaaaaa0003")
            addLabel("Same", "aaaaaaaaaaaaaaaa0004")
        }
        val same = read { label("Same") }!!
        val merged =
            listOf(
                // Two labels swap their texts, one is new, one is gone, one doesn't change
                SyncLabel("aaaaaaaaaaaaaaaa0001", "Home", 7),
                SyncLabel("aaaaaaaaaaaaaaaa0002", "Work", 6),
                SyncLabel("aaaaaaaaaaaaaaaa0005", "New", 5),
                SyncLabel("aaaaaaaaaaaaaaaa0004", "Same", 3),
            )

        write(origin = phone) { replaceLabels(merged) }

        assertEquals(merged, read { labels() }.map { it.toSyncLabel() })
        assertEquals(same, read { label("Same") })
        assertEquals(phone, read { label("New") }!!.origin)
        assertEquals("Gone", read { deletedLabel("aaaaaaaaaaaaaaaa0003") }!!.value)
        // Nothing to send back to the phone, everything to another device
        assertTrue(read { labelChangesSince(same.revision, exceptOrigin = phone) }.isEmpty())
        assertEquals(3, read { labelChangesSince(same.revision) }.size)
        // Applied again: no change
        val revision = read { revision() }
        write(origin = phone) { replaceLabels(merged) }
        assertEquals(revision, read { revision() })

        assertThrows(IllegalArgumentException::class.java) {
            write {
                replaceLabels(
                    listOf(
                        SyncLabel("aaaaaaaaaaaaaaaa0001", "x"),
                        SyncLabel("aaaaaaaaaaaaaaaa0002", "x"),
                    )
                )
            }
        }
    }

    @Test
    fun labelsRenamedInAllTheNotesAtOnce() {
        val a = write { createNote(Note(labels = listOf("A", "B", "C"))) }.id
        val b = write { createNote(Note(labels = listOf("D"))) }
        // A and B swap, C is gone
        assertEquals(1, write { renameLabelsInNotes(mapOf("A" to "B", "B" to "A", "C" to null)) })
        assertEquals(listOf("B", "A"), read { note(a) }!!.note.labels)
        assertEquals(b, read { note(b.id) })
    }

    @Test
    fun twoDevicesAgreeOnTheIdentityOfALabel() {
        write { addLabel("Work") }
        write { addLabel("Home") }
        val home = read { label("Home") }!!
        val shared = "bbbbbbbbbbbbbbbbbbbb0001"

        assertTrue(write(origin = phone) { setLabelIdentity("Work", shared) })
        assertEquals(shared, read { label("Work") }!!.id)
        assertTrue(write { setLabelIdentity("Work", shared) })
        // Taken by another label, or no such label
        assertFalse(write { setLabelIdentity("Home", shared) })
        assertFalse(write { setLabelIdentity("Missing", "bbbbbbbbbbbbbbbbbbbb0002") })
        assertEquals(home, read { label("Home") })
    }

    @Test
    fun tracesArePurged() {
        val ids = (1..3).map { write { createNote(Note(title = "n$it")) }.id }
        write { listOf("a", "b").forEach { addLabel(it) } }
        now = 100
        write { deleteNote(ids[0]) }
        write { deleteLabel("a") }
        now = 200
        write { deleteNote(ids[1]) }
        write { deleteLabel("b") }
        val first = read { deletedNote(ids[0]) }!!

        assertEquals(1, write { purgeDeletedNotes(first.revision) })
        assertEquals(listOf(ids[1]), read { deletedNotesSince(0) }.map { it.id })
        assertEquals(0, write { purgeDeletedNotesOlderThan(200) })
        assertEquals(1, write { purgeDeletedNotesOlderThan(201) })
        assertEquals(1, write { purgeDeletedLabelsOlderThan(150) })
        assertEquals(1, write { purgeDeletedLabels(read { revision() }) })
        assertTrue(read { deletedLabelsSince(0) }.isEmpty())
    }

    // --- Paired devices ---

    @Test
    fun whatIsKeptForAPairedDevice() {
        val tablet = "fedcba9876543210fedcba9876543210"
        val noteId = write { createNote(Note(title = "n", labels = listOf("Old"))) }.id
        assertNull(read { device(phone) })
        assertNull(read { noteBase(phone, noteId) })
        assertNull(read { labelsBase(phone) })

        val state =
            DeviceSync(
                phone,
                "database-of-the-phone",
                receivedRevision = 12,
                acknowledgedRevision = 3,
                lastSyncTimestamp = 77,
            )
        val labels = listOf(SyncLabel("cccccccccccccccc0001", "Old", 2))
        write {
            putDevice(state)
            setNoteBase(phone, noteId, Note(title = "base", labels = listOf("Old", "Kept")))
            setNoteBase(phone, "another-note-0000000", Note(title = "other"))
            setLabelsBase(phone, labels)
            setNoteBase(tablet, noteId, Note(title = "base for the tablet"))
        }

        assertEquals(state, read { device(phone) })
        assertEquals(DeviceSync(tablet), read { device(tablet) })
        assertEquals(listOf(phone, tablet), read { devices() }.map { it.device })
        assertEquals("base", read { noteBase(phone, noteId) }!!.title)
        assertEquals("base for the tablet", read { noteBase(tablet, noteId) }!!.title)
        assertEquals(listOf("another-note-0000000", noteId).sorted(), read { noteBaseIds(phone) })
        assertEquals(labels, read { labelsBase(phone) })
        // Keeping where the synchronisation stands doesn't touch the bases, nor the notes
        write { putDevice(state.copy(receivedRevision = 13)) }
        assertEquals(13, read { device(phone) }!!.receivedRevision)
        assertEquals(labels, read { labelsBase(phone) })
        assertEquals(1L, read { note(noteId) }!!.revision)

        write { renameLabelsInBases(phone, mapOf("Old" to "New")) }
        assertEquals(listOf("New", "Kept"), read { noteBase(phone, noteId) }!!.labels)

        write { setNoteBase(phone, noteId, null) }
        assertNull(read { noteBase(phone, noteId) })

        // The phone is forgotten, or not paired any more at startup
        write { forgetDevice(phone) }
        assertNull(read { device(phone) })
        assertTrue(read { noteBaseIds(phone) }.isEmpty())
        assertNull(read { labelsBase(phone) })
        assertNotNull(read { noteBase(tablet, noteId) })
        write { retainDevices(setOf(phone)) }
        assertTrue(read { devices() }.isEmpty())
        assertNull(read { noteBase(tablet, noteId) })
    }

    // --- File ---

    @Test
    fun everythingIsThereAfterTheDatabaseIsOpenedAgain() {
        val file = File(dir, "again.db")
        val first = NotesDatabase.open(file, TEST_KEY)
        val id = first.writeBlocking { createNote(Note(title = "Kept", body = "é🌊\u0000x")) }.id
        first.writeBlocking { addLabel("Label") }
        val databaseId = first.readBlocking { databaseId() }
        first.checkpoint()
        first.close()
        assertThrows(IllegalStateException::class.java) { first.readBlocking { revision() } }

        NotesDatabase.open(file, TEST_KEY).use { second ->
            assertEquals("é🌊\u0000x", second.readBlocking { note(id) }!!.note.body)
            assertEquals(2L, second.readBlocking { revision() })
            assertEquals(databaseId, second.readBlocking { databaseId() })
            assertEquals(listOf("Label"), second.readBlocking { labels() }.map { it.value })
        }
    }
}
