package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A note deleted for good on one device while versions of it sent by the other one were not read
 * yet there (they waited for its editor, or were still on their way).
 *
 * The device that deleted the note brings it back when it reads these versions, if they are not the
 * note it knew ("deleted on one device, changed on the other: the note stays"), and takes them as
 * what the other device holds. So the device that sent them must not delete its note on the word of
 * that deletion, even when the note is, by then, back to what both held: it used to, and one device
 * ended with the note and the other one without it, both saying they were up to date (found by
 * `SyncSessionSimulationTest` once it held documents, sous-étape 06 of `archive/document-scanning`:
 * seed 3062 of `changesAndDeletionsInAnyOrder`; nothing in it is about documents).
 */
class SyncDeletionCrossedTest {

    private val plan =
        Note(title = "Plan", body = "Step one", timestamp = 5, modifiedTimestamp = 10)

    @Test
    fun aNoteDeletedBeforeVersionsOfTheOtherDeviceWereReadStaysOnBoth() {
        val link = Link()
        link.phone.put(noteId(1), plan)
        link.run()
        link.assertSettled()

        // The note is open on the computer: the version the phone sends waits there
        link.computer.editing += noteId(1)
        link.phone.put(noteId(1), plan.copy(hidden = true))
        link.sync()
        assertTrue(link.onComputer.isWaitingForEditor)

        // The phone comes back to the note both held; the computer deletes it for good, and its
        // deletion reaches the phone before the phone has said anything more
        link.phone.put(noteId(1), plan)
        link.computer.delete(noteId(1))
        link.onComputer.localChanged()
        while (link.computerSends()) Unit
        while (link.phoneReceives()) Unit

        // The editor of the computer gives the note back: the version that waited is read
        link.computer.editing.clear()
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        // Changed on the phone since the computer knew it: the note stays, as the phone holds it
        assertEquals(plan, assertNotNull(link.computer.note(noteId(1))))
    }

    @Test
    fun aNoteDeletedWhileAVersionWasOnItsWayStaysOnBoth() {
        val link = Link()
        link.phone.put(noteId(1), plan)
        link.run()
        link.assertSettled()

        // The phone changes the note and sends it, then comes back to what both held; the
        // computer deletes the note before it reads anything
        link.phone.put(noteId(1), plan.copy(pinned = true))
        link.onPhone.localChanged()
        while (link.phoneSends()) Unit
        link.phone.put(noteId(1), plan)
        link.computer.delete(noteId(1))
        link.onComputer.localChanged()
        while (link.computerSends()) Unit
        while (link.phoneReceives()) Unit
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(plan, assertNotNull(link.phone.note(noteId(1))))
    }

    @Test
    fun aNoteDeletedOnceEverythingWasReadIsDeletedOnBoth() {
        val link = Link()
        link.phone.put(noteId(1), plan)
        link.run()
        link.phone.put(noteId(1), plan.copy(hidden = true))
        link.sync()
        link.assertSettled()

        link.computer.delete(noteId(1))
        link.sync()

        link.assertSettled()
        assertEquals(emptyMap(), link.phone.notes)
        assertEquals(emptyMap(), link.computer.notes)
    }

    /**
     * A note sent again as it was (saved without a change) while the other device deletes it: the
     * versions that cross the deletion are the note both held, the other device won't bring it back
     * from them. It is deleted at once, as before; kept and sent again, the two devices would
     * answer each other for ever, one "here it is", the other "deleted".
     */
    @Test
    fun aNoteSentAgainUnchangedWhileItIsDeletedThereIsDeletedOnBoth() {
        val link = Link()
        link.phone.put(noteId(1), plan)
        link.run()
        link.assertSettled()

        // The same note under a new revision: sent again, unchanged
        link.phone.putTogether(mapOf(noteId(1) to plan))
        link.computer.delete(noteId(1))
        link.onPhone.localChanged()
        link.onComputer.localChanged()
        link.runCrossing(maxSteps = 30)

        link.assertSettled()
        assertEquals(emptyMap(), link.phone.notes)
        assertEquals(emptyMap(), link.computer.notes)
    }

    /** The first case again, the messages crossing round after round: it ends, the note stays. */
    @Test
    fun aNoteChangedThenChangedBackWhileItIsDeletedThereStaysWhenTheMessagesCross() {
        val link = Link()
        link.phone.put(noteId(1), plan)
        link.run()
        link.assertSettled()

        link.phone.put(noteId(1), plan.copy(pinned = true))
        link.onPhone.localChanged()
        while (link.phoneSends()) Unit
        link.phone.put(noteId(1), plan)
        link.computer.delete(noteId(1))
        link.onPhone.localChanged()
        link.onComputer.localChanged()
        link.runCrossing(maxSteps = 30)

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(plan, assertNotNull(link.phone.note(noteId(1))))
    }
}
