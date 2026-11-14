package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.sync.SyncChanges
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Notes that share a revision (sous-étape 26). The notes of an Android database of before the
 * tracking of the changes were all given the same revision at its migration; a message took the
 * first fifty, what followed was asked "after the revision of the last note sent", and the others
 * were never sent, while both devices said they were up to date (seen on a real
 * phone).
 */
class SyncSharedRevisionTest {

    private fun notes(range: IntRange, body: String = "Text") = range.associate {
        noteId(it) to Note(title = "Note $it", body = "$body $it")
    }

    private fun Link.changes(): List<SyncChanges> = sent.mapNotNull {
        (SyncFormat.decode(it) as SyncDecoded.Message).message as? SyncChanges
    }

    @Test
    fun notesThatShareARevisionAreAllSent() {
        val link = Link()
        link.phone.putTogether(notes(1..120))

        link.run()

        link.assertSettled()
        assertEquals(120, link.computer.notes.size)
        link.assertSameNotes()
        for (id in link.phone.notes.keys) assertNotNull(link.phone.base(Link.COMPUTER, id), id)
    }

    @Test
    fun aMessageIsCutBetweenTwoRevisionsNeverInsideOne() {
        val link = Link(limits = SyncLimits(notesPerBatch = 3, batchesInFlight = 2))
        repeat(4) { link.phone.put(noteId(it), Note(title = "Before $it")) }
        link.phone.putTogether(notes(10..17))
        repeat(4) { link.phone.put(noteId(20 + it), Note(title = "After $it")) }
        link.phone.putTogether(notes(30..31))
        link.phone.put(noteId(40), Note(title = "Last"))
        link.computer.putTogether(notes(50..56))

        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(26, link.computer.notes.size)
        assertEquals(26, link.phone.notes.size)
        // Notes of different revisions still go three by three
        val sizes = link.changes().map { it.notes.size }
        assertTrue(sizes.count { it == 3 } >= 3, "messages of $sizes notes")
    }

    @Test
    fun longNotesThatShareARevisionAreAllSent() {
        val link = Link(limits = SyncLimits(charsPerBatch = 5_000))
        link.phone.put(noteId(1), Note(title = "Before", body = "x".repeat(3_000)))
        link.phone.putTogether(notes(10..15, body = "x".repeat(3_000)))
        link.phone.put(noteId(20), Note(title = "After", body = "x".repeat(3_000)))

        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(8, link.computer.notes.size)
    }

    @Test
    fun notesThatShareARevisionAreAllSentAfterACut() {
        val link = Link(limits = SyncLimits(notesPerBatch = 3))
        link.phone.putTogether(notes(10..17))
        link.phone.put(noteId(20), Note(title = "After"))
        // Hello, labels, then the notes, that the computer applies; the channel is cut before the
        // phone reads its acknowledgements
        while (link.phoneSends()) Unit
        while (link.computerReceives()) Unit
        while (link.computerSends()) Unit
        while (link.phoneReceives()) Unit
        while (link.phoneSends()) Unit
        while (link.computerReceives()) Unit
        assertEquals(9, link.computer.notes.size)

        link.connect()
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(9, link.computer.notes.size)
        // What the computer held when the channel was cut is the base, as its acknowledgement
        // would have made it
        for (id in link.phone.notes.keys) assertNotNull(link.phone.base(Link.COMPUTER, id), id)
    }
}
