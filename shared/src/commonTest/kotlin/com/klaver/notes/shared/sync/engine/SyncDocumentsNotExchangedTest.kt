package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.SyncFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Until the format of the exchange is raised for them ([SyncFormat.DOCUMENTS_EXCHANGED]), a session
 * sends no document: an app of before would read one as a note and send it back without its pages.
 * The notes and the lists are exchanged as before.
 */
class SyncDocumentsNotExchangedTest {

    private fun document(title: String) =
        Note(
            type = NoteType.DOCUMENT,
            title = title,
            pages = listOf(NotePage(id = "a".repeat(32), original = NoteFile("scan.jpg"))),
        )

    @Test
    fun aDocumentStaysOnItsDeviceAndTheNotesAroundItAreExchanged() {
        assertFalse(SyncFormat.DOCUMENTS_EXCHANGED, "the documents are exchanged: test to rewrite")
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), Note(title = "Before"))
        phone.put(noteId(2), document("Insurance"))
        phone.put(noteId(3), Note(title = "After"))
        computer.put(noteId(4), document("Invoice"))
        computer.put(noteId(5), Note(title = "From the computer"))

        link.run()
        link.assertSettled()

        assertEquals("Before", computer.note(noteId(1))?.title)
        assertEquals("After", computer.note(noteId(3))?.title)
        assertEquals("From the computer", phone.note(noteId(5))?.title)
        assertNull(computer.note(noteId(2)))
        assertNull(phone.note(noteId(4)))
        assertEquals(document("Insurance"), phone.note(noteId(2)))
        assertEquals(document("Invoice"), computer.note(noteId(4)))
    }

    @Test
    fun manyDocumentsInARowDoNotStopTheNotesThatFollow() {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        // More documents than a message takes notes, then a note
        for (number in 1..120) phone.put(noteId(number), document("Document $number"))
        phone.put(noteId(200), Note(title = "Last"))

        link.run()
        link.assertSettled()

        assertEquals("Last", computer.note(noteId(200))?.title)
        assertNull(computer.note(noteId(1)))
        assertEquals(121, phone.notes.size)
    }

    @Test
    fun aDocumentChangedOrDeletedLaterIsStillNotSent() {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), document("Insurance"))
        link.run()
        link.assertSettled()

        phone.put(noteId(1), document("Home insurance"))
        link.sync()
        link.assertSettled()
        assertNull(computer.note(noteId(1)))

        phone.delete(noteId(1))
        link.sync()
        link.assertSettled()
        assertNull(computer.note(noteId(1)))
    }
}
