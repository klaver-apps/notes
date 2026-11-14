package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Defects shown by the second review (sous-étape 22,
 * `archive/app-linux-synchro/22-rapport-revue.md`), corrected by the sous-étape 23: each test
 * failed on the code reviewed.
 */
class SyncReview22Test {

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    /**
     * Anomaly 1 of the report: an older copy of the database of the computer is put back (its
     * revisions go back), the user goes on writing, then the phone comes. Both devices start again
     * (`onHello`), but the computer then takes its own notes, up to the revision the phone had got
     * before, for notes the phone holds (`acknowledgeLost` after the reset): what the user wrote
     * after the copy was put back is written over by the version of the phone, and never sent.
     *
     * Small messages stand for a database of a few hundred notes (50 notes a message, 4 messages on
     * their way: the note changed last is read after the first notes of the phone are merged).
     */
    @Test
    fun whatIsWrittenAfterAnOlderCopyOfTheDatabaseIsPutBackIsKept() {
        val limits = SyncLimits(notesPerBatch = 1, batchesInFlight = 1)
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val first = Link(phone, computer, limits = limits)
        computer.put(noteId(1), shopping)
        repeat(9) { computer.put(noteId(9), Note(title = "Draft $it")) }
        first.run()
        first.assertSettled()
        phone.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70),
        )
        first.sync()
        first.assertSettled()
        first.assertSameNotes()

        // The same database (same identity) as it was earlier, then what the user does next
        val restored = MemorySyncStore("computer-database-1", ::testFingerprint)
        restored.put(noteId(1), shopping)
        restored.put(noteId(9), Note(title = "Draft 0"))
        for (number in 20..23) restored.put(noteId(number), Note(title = "New $number"))
        restored.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80),
        )
        assertTrue(restored.revision() < computer.revision(), "the revisions went back")

        val again = Link(phone, restored, limits = limits)
        again.run()

        again.assertSettled()
        again.assertSameNotes()
        val body = phone.note(noteId(1))?.body.orEmpty()
        assertTrue("Jam" in body, "what the phone wrote is lost: $body")
        assertTrue("Tea" in body, "what the computer wrote after the copy is lost: $body")
    }

    /**
     * The same copy put back, with what it kept for the phone, and so much written since that its
     * revisions passed those the phone had got: nothing in the two hellos tells that the revisions
     * the phone got are not those of this database any more. The computer must still know it (it
     * never sent that far), else what it wrote under those revisions is never sent, and is written
     * over by the next change of the phone.
     */
    @Test
    fun whatIsWrittenAfterAnOlderCopyIsKeptOnceItsRevisionsPassedThoseOfBefore() {
        olderCopyWrittenPastItsRevisions(phoneKeepsSent = true)
    }

    /** The same with a phone that doesn't keep how far it sent, as Notes Android. */
    @Test
    fun whatIsWrittenAfterAnOlderCopyIsKeptWithAPhoneThatKeepsLess() {
        olderCopyWrittenPastItsRevisions(phoneKeepsSent = false)
    }

    private fun olderCopyWrittenPastItsRevisions(phoneKeepsSent: Boolean) {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, phoneKeepsSent)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val first = Link(phone, computer)
        computer.put(noteId(1), shopping)
        first.run()
        first.assertSettled()
        val copy = computer.copy()
        repeat(5) { computer.put(noteId(9), Note(title = "Draft $it")) }
        first.sync()
        first.assertSettled()
        first.assertSameNotes()

        // The copy is put back; the user writes more than there was between the copy and the
        // last synchronisation
        copy.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80),
        )
        for (number in 20..26) copy.put(noteId(number), Note(title = "New $number"))
        assertTrue(copy.revision() > computer.revision(), "the revisions passed those of before")

        val again = Link(phone, copy)
        again.run()
        again.assertSettled()
        again.assertSameNotes()
        assertTrue("Tea" in phone.note(noteId(1))?.body.orEmpty(), "never sent to the phone")

        phone.put(
            noteId(1),
            checkNotNull(phone.note(noteId(1))).let {
                it.copy(body = it.body + "\nJam", modifiedTimestamp = 90)
            },
        )
        again.sync()
        again.assertSettled()
        again.assertSameNotes()
        val body = copy.note(noteId(1))?.body.orEmpty()
        assertTrue("Tea" in body && "Jam" in body, "a line is lost: $body")
    }

    /**
     * Anomaly 2 of the report: the session looks whether a note is open in an editor (`isEditing`),
     * computes its merge, then writes it (`applyIncoming`). An editor that opens the note in
     * between has read the version of before, and nothing stops the write: the editor then saves
     * its whole note over what was received (the editor of Notes Android), which is lost on both
     * devices.
     */
    @Test
    fun aNoteOpenedInItsEditorWhileItsMergeIsComputedIsNotWrittenOver() {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        var editorOpens = false
        var readByEditor: Note? = null
        // The phone, where the editor opens the note while the session computes its merge: after
        // the session looked whether it is open, before it writes
        val racing =
            object : SyncStore by phone {
                override fun localNote(id: String): LocalNote? {
                    if (editorOpens && id == noteId(1)) {
                        editorOpens = false
                        readByEditor = phone.note(id)
                        phone.editing += id
                    }
                    return phone.localNote(id)
                }
            }
        val onPhone = SyncSession(racing, Link.PHONE, Link.COMPUTER, { 1_000L })
        val onComputer = SyncSession(computer, Link.COMPUTER, Link.PHONE, { 1_000L })
        fun talk() {
            var moved = true
            while (moved) {
                moved = false
                while (true) {
                    val outgoing = onPhone.nextOutgoing() ?: break
                    onComputer.receive(outgoing.text)
                    outgoing.bytes?.let(onComputer::receive)
                    moved = true
                }
                while (true) {
                    val outgoing = onComputer.nextOutgoing() ?: break
                    onPhone.receive(outgoing.text)
                    outgoing.bytes?.let(onPhone::receive)
                    moved = true
                }
            }
        }
        phone.put(noteId(1), shopping)
        talk()
        assertEquals(shopping, computer.note(noteId(1)))

        // The computer adds a line; the phone opens the note as the change arrives
        computer.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 70),
        )
        editorOpens = true
        onComputer.localChanged()
        talk()

        assertEquals(shopping, readByEditor, "the editor read the note before the change")
        assertTrue(racing.isEditing(noteId(1)), "the editor holds the note")
        // What was received must wait for the editor: it holds the version of before
        assertEquals(
            shopping,
            phone.note(noteId(1)),
            "the note was written while its editor holds it",
        )

        // What follows on the code reviewed: the editor saves its note whole, then closes it
        phone.put(
            noteId(1),
            checkNotNull(readByEditor)
                .copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 80),
        )
        phone.editing -= noteId(1)
        onPhone.localChanged()
        talk()
        val body = computer.note(noteId(1))?.body.orEmpty()
        assertTrue("Tea" in body && "Jam" in body, "a line is lost on both devices: $body")
    }
}
