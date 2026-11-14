package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Defects shown by the third review (sous-étape 24,
 * `archive/app-linux-synchro/24-rapport-revue.md`) and its evaluation (`25-evaluation.md`),
 * corrected by the sous-étape 25: each test failed on the code reviewed. What the review showed and
 * was left as it is, by choice: [SyncKnownLimitsTest].
 */
class SyncReview24Test {

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    /**
     * Remark 8 of the report: an older copy of the database of the phone is put back, its revisions
     * are below those the computer had received. Each device tells it from the two hellos; but the
     * phone used to look at its revision when it read the hello of the computer, not at the one it
     * had told in its own hello. A phone that wrote in between, enough to pass its revisions of
     * before, concluded that nothing had happened while the computer started again: what it wrote
     * after the copy was put back ("Tea") was taken for a version the computer holds, never sent,
     * and written over.
     */
    @Test
    fun aDeviceJudgesWithTheRevisionItToldInItsHello() {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent = false)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), shopping)
        link.run()
        val copy = phone.copy()
        phone.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        for (number in 30..33) phone.put(noteId(number), Note(title = "Old $number"))
        link.sync()
        link.assertSameNotes()

        link.putBack(phone, copy)
        copy.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        assertTrue(copy.revision() < phone.revision(), "the copy is below the revisions of before")
        // Both hellos leave…
        link.phoneSends()
        link.computerSends()
        // … then the phone passes its revisions of before, and only then reads the other hello
        for (number in 20..29) copy.put(noteId(number), Note(title = "New $number"))
        assertTrue(copy.revision() > phone.revision(), "the revisions passed those of before")
        link.run()
        link.sync()

        link.assertSettled()
        val body = copy.note(noteId(1))?.body.orEmpty()
        assertTrue("Tea" in body, "what the phone wrote after the copy is lost: $body")
        assertTrue("Jam" in body, "what the computer held is lost: $body")
        link.assertSameNotes()
    }
}
