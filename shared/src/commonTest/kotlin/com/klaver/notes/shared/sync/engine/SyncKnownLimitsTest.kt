package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The two chains of events that were the known limits of the synchronisation until the version 16
 * of the database of Notes Android (sous-étapes 23 to 25 of the Linux app): the phone kept neither
 * how far it sent to the computer nor how far it saw of it (`SyncPeerState.sentRevision`,
 * `seenRevision`), and a change could be lost when
 * - an older copy of the database **of the phone** was put back (the file replaced by hand, or by a
 *   tool that synchronises files when the data is in the public folder), then written so much
 *   before the next synchronisation that its revisions passed those of before;
 * - an older copy of the data **of the computer** was put back while the phone held a message of
 *   notes applied in part (one of its notes was open in an editor when the channel was cut).
 *
 * The phone keeps both marks since its database 16 (`SyncDevice.sentRevision`, `seenRevision`,
 * decision D33 of `archive/document-scanning`): **the limits are closed**, and these are tests of
 * non-regression. Each chain is run with a phone that keeps its marks, which must lose nothing, and
 * with one that doesn't (a phone of before, or one whose row was just migrated and has no mark
 * yet), which shows the loss the marks prevent. The same chains over the real database of the
 * phone: `SyncPhoneMarksTest` of the Android app.
 *
 * What a device without marks still sees: `SyncSessionSimulationTest` (`…WithAPhoneWithoutMarks`).
 */
class SyncKnownLimitsTest {

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    /**
     * The first chain, with a phone without marks. "Jam" was written on the phone and received by
     * the computer; the copy of before is put back on the phone, where "Tea" and a few notes are
     * written. Both devices then say they are up to date and hold different lists; the next change
     * of the list on the phone replaces what the computer held.
     */
    @Test
    fun aPhoneWithoutMarksDoesNotSeeAnOlderCopyOfItsDatabaseWrittenPastItsRevisions() {
        val (onPhone, onComputer) = phoneCopy(phoneKeepsMarks = false)

        assertEquals("Milk Bread Eggs Tea Butter", onPhone)
        assertEquals("Milk Bread Eggs Tea Butter", onComputer, "what the computer held (Jam)")
    }

    @Test
    fun anOlderCopyOfThePhoneWrittenPastItsRevisionsLosesNothing() {
        val (onPhone, onComputer) = phoneCopy(phoneKeepsMarks = true)

        assertEquals(onPhone, onComputer)
        for (word in listOf("Jam", "Tea", "Butter")) assertTrue(word in onPhone, onPhone)
    }

    /** The list on the phone and on the computer, at the end. */
    private fun phoneCopy(phoneKeepsMarks: Boolean): Pair<String, String> {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, phoneKeepsMarks)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), shopping)
        link.run()
        link.assertSettled()
        val copy = phone.copy()
        // Written on the phone after the copy, received by the computer
        phone.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        link.sync()
        link.assertSameNotes()

        // The copy is put back; the user writes (away from the computer) more than before
        link.putBack(phone, copy)
        copy.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        for (number in 20..26) copy.put(noteId(number), Note(title = "New $number"))
        assertTrue(copy.revision() > phone.revision(), "the revisions passed those of before")
        link.run()
        link.assertSettled()
        if (!phoneKeepsMarks) {
            // Both say "up to date", and they differ
            assertEquals("Milk\nBread\nEggs\nJam", computer.note(noteId(1))?.body)
            assertEquals("Milk\nBread\nEggs\nTea", copy.note(noteId(1))?.body)
        }

        // The list is changed again on the phone
        val now = copy.note(noteId(1))!!
        copy.put(noteId(1), now.copy(body = now.body + "\nButter", modifiedTimestamp = 90))
        link.sync()
        link.assertSettled()
        link.assertSameNotes()
        return copy.note(noteId(1))!!.body.replace("\n", " ") to
            computer.note(noteId(1))!!.body.replace("\n", " ")
    }

    /**
     * The second chain, with a phone without marks. The computer changes two notes; the first one
     * is open in an editor of the phone, which writes the second one ("Coffee") and waits for the
     * first: the message is applied in part when the channel is cut. The data of the computer is
     * put back as it was before these changes, and the second note is changed there ("Tea"): the
     * phone takes that version, and "Coffee", that it was alone to hold, is lost.
     */
    @Test
    fun aPhoneWithoutMarksDoesNotSeeAComputerPutBackWhileItHeldAMessageInPart() {
        val body = computerCopy(phoneKeepsMarks = false)

        assertEquals("Milk Tea", body, "what the phone alone still held (Coffee)")
    }

    @Test
    fun aComputerPutBackWhileThePhoneHeldAMessageInPartLosesNothing() {
        val body = computerCopy(phoneKeepsMarks = true)

        for (word in listOf("Coffee", "Tea")) assertTrue(word in body, body)
    }

    /** The second note, the same on both devices at the end. */
    private fun computerCopy(phoneKeepsMarks: Boolean): String {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, phoneKeepsMarks)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        computer.put(noteId(1), Note(title = "Open", body = "x"))
        computer.put(noteId(2), Note(title = "Groceries", body = "Milk"))
        link.run()
        link.assertSettled()
        val copy = computer.copy()

        // The computer changes both notes; the first one is open in the editor of the phone
        computer.put(noteId(1), Note(title = "Open", body = "x y"))
        computer.put(noteId(2), Note(title = "Groceries", body = "Milk\nCoffee"))
        phone.editing += noteId(1)
        link.sync()
        assertEquals("Milk\nCoffee", phone.note(noteId(2))?.body, "written on the phone")

        // The channel is cut; the computer is put back as it was, the second note changed there
        link.putBack(computer, copy)
        copy.put(noteId(2), Note(title = "Groceries", body = "Milk\nTea"))
        phone.editing -= noteId(1)
        link.run()
        link.sync()
        link.assertSettled()
        link.assertSameNotes()
        return phone.note(noteId(2))!!.body.replace("\n", " ")
    }
}
