package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncChanges
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncHello
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two devices in memory that talk through [SyncSession], message by message. */
class SyncSessionTest {

    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)
    private val trip =
        Note(title = "Trip", body = "Book the train", timestamp = 6, modifiedTimestamp = 11)

    private fun Link.messages(): List<Any> = sent.map {
        (SyncFormat.decode(it) as SyncDecoded.Message).message
    }

    @Test
    fun firstSynchronisationGivesEachDeviceTheNotesOfTheOther() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.computer.put(noteId(2), trip)

        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(setOf(noteId(1), noteId(2)), link.phone.notes.keys)
        assertEquals(shopping, link.phone.shownBase(Link.COMPUTER, noteId(1)))
        assertEquals(trip, link.computer.shownBase(Link.PHONE, noteId(2)))
        assertEquals(1_000L, link.phone.peerState(Link.COMPUTER)?.lastSyncTimestamp)
        assertEquals(1_000L, link.computer.peerState(Link.PHONE)?.lastSyncTimestamp)
    }

    @Test
    fun whatIsReceivedIsNotSentBack() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.sent.clear()

        // Nothing changed: the devices have nothing to say, in this session or in the next one
        link.sync()
        assertEquals(emptyList(), link.sent)
        link.connect()
        link.run()
        link.assertSettled()
        assertEquals(emptyList(), link.messages().filterIsInstance<SyncChanges>())
    }

    @Test
    fun changeMadeWhileConnectedReachesTheOtherDevice() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()

        link.computer.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea"))
        link.sync()

        link.assertSettled()
        assertEquals("Milk\nBread\nEggs\nTea", link.phone.note(noteId(1))?.body)
        // The phone took it as it is: it has nothing to send back
        assertEquals(Link.COMPUTER, link.phone.storedNote(noteId(1))?.origin)
    }

    @Test
    fun changesOfBothDevicesAreMerged() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()

        link.phone.put(
            noteId(1),
            shopping.copy(body = "Oat milk\nBread\nEggs", modifiedTimestamp = 20),
        )
        link.computer.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", pinned = true))
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        val merged = link.phone.note(noteId(1))
        assertEquals("Oat milk\nBread\nEggs\nTea", merged?.body)
        assertEquals(true, merged?.pinned)
        assertEquals(merged, link.phone.shownBase(Link.COMPUTER, noteId(1)))
        assertEquals(merged, link.computer.shownBase(Link.PHONE, noteId(1)))
    }

    @Test
    fun changesThatCrossOnTheChannelAreMergedAlike() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()

        link.phone.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 30),
        )
        link.computer.put(
            noteId(1),
            shopping.copy(body = "Butter\nMilk\nBread\nEggs", modifiedTimestamp = 31),
        )
        link.onPhone.localChanged()
        link.onComputer.localChanged()
        // Each one sends its version before it reads the one of the other
        while (link.phoneSends()) Unit
        while (link.computerSends()) Unit
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals("Butter\nMilk\nBread\nEggs\nJam", link.phone.note(noteId(1))?.body)
    }

    @Test
    fun deletionReachesTheOtherDevice() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.phone.put(noteId(2), trip)
        link.run()

        link.computer.delete(noteId(1))
        link.sync()

        link.assertSettled()
        assertEquals(setOf(noteId(2)), link.phone.notes.keys)
        assertTrue(link.phone.isDeleted(noteId(1)))
        assertNull(link.phone.shownBase(Link.COMPUTER, noteId(1)))
        assertNull(link.computer.shownBase(Link.PHONE, noteId(1)))
        // The phone doesn't tell the computer about a deletion that comes from it
        link.sent.clear()
        link.connect()
        link.run()
        link.assertSettled()
        assertEquals(emptyList(), link.messages().filterIsInstance<SyncChanges>())
    }

    @Test
    fun noteDeletedOnOneDeviceAndChangedOnTheOtherComesBack() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()

        link.computer.delete(noteId(1))
        link.phone.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nSalt", modifiedTimestamp = 40),
        )
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals("Milk\nBread\nEggs\nSalt", link.computer.note(noteId(1))?.body)
        assertFalse(link.computer.isDeleted(noteId(1)))
    }

    @Test
    fun noteBinnedOnOneDeviceIsBinnedOnTheOther() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.phone.put(noteId(1), shopping.copy(folder = NoteFolder.DELETED))
        link.sync()
        assertEquals(NoteFolder.DELETED, link.computer.note(noteId(1))?.folder)
        link.assertSettled()
    }

    @Test
    fun hiddenNoteIsHiddenOnTheOtherDevice() {
        val link = Link()
        link.phone.put(noteId(1), shopping.copy(hidden = true))
        link.run()
        assertEquals(true, link.computer.note(noteId(1))?.hidden)
        link.computer.put(noteId(1), shopping)
        link.sync()
        assertEquals(false, link.phone.note(noteId(1))?.hidden)
        link.assertSettled()
    }

    @Test
    fun listsAreMerged() {
        val list =
            Note(
                type = NoteType.LIST,
                title = "Chores",
                items = listOf(NoteItem("Kitchen"), NoteItem("Garden"), NoteItem("Garage")),
                modifiedTimestamp = 10,
            )
        val link = Link()
        link.phone.put(noteId(1), list)
        link.run()

        link.phone.put(
            noteId(1),
            list.copy(
                items =
                    listOf(
                        NoteItem("Kitchen", checked = true),
                        NoteItem("Garden"),
                        NoteItem("Garage"),
                    ),
                modifiedTimestamp = 20,
            ),
        )
        link.computer.put(
            noteId(1),
            list.copy(items = list.items + NoteItem("Attic"), modifiedTimestamp = 21),
        )
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(
            listOf(
                NoteItem("Kitchen", checked = true),
                NoteItem("Garden"),
                NoteItem("Garage"),
                NoteItem("Attic"),
            ),
            link.phone.note(noteId(1))?.items,
        )
    }

    @Test
    fun labelRenamedOnOneDeviceIsRenamedOnTheOtherAndInItsNotes() {
        val link = Link()
        link.phone.addLabel(labelId(1), "Work")
        link.phone.put(noteId(1), shopping.copy(labels = listOf("Work")))
        link.run()
        assertEquals(listOf("Work"), link.computer.labelTexts)

        link.computer.put(noteId(2), trip.copy(labels = listOf("Work")))
        link.sync()
        link.phone.renameLabel("Work", "Job")
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(listOf("Job"), link.computer.labelTexts)
        assertEquals(listOf("Job"), link.computer.note(noteId(1))?.labels)
        assertEquals(listOf("Job"), link.computer.note(noteId(2))?.labels)
        assertEquals(listOf("Job"), link.computer.shownBase(Link.PHONE, noteId(2))?.labels)
    }

    @Test
    fun labelsRenamedOnBothDevicesWhileConnectedTakeOneText() {
        val link = Link()
        link.phone.addLabel(labelId(1), "Work")
        link.phone.put(noteId(1), shopping.copy(labels = listOf("Work")))
        link.run()

        link.phone.renameLabel("Work", "Office")
        link.computer.renameLabel("Work", "Job")
        link.computer.put(noteId(2), trip.copy(labels = listOf("Job")))
        link.onPhone.localChanged()
        link.onComputer.localChanged()
        while (link.phoneSends()) Unit
        while (link.computerSends()) Unit
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(listOf("Job"), link.phone.labelTexts)
        assertEquals(listOf("Job"), link.phone.note(noteId(1))?.labels)
        assertEquals(listOf("Job"), link.phone.note(noteId(2))?.labels)
    }

    @Test
    fun sameLabelCreatedOnBothDevicesBecomesOne() {
        val link = Link()
        link.phone.addLabel(labelId(1), "Home")
        link.computer.addLabel(labelId(2), "Home")
        link.computer.addLabel(labelId(3), "Garden")
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(listOf("Garden", "Home"), link.phone.labelTexts.sorted())
        assertEquals(
            link.phone.labels().labels.map { it.id }.toSet(),
            link.computer.labels().labels.map { it.id }.toSet(),
        )
    }

    @Test
    fun labelDeletedOnOneDeviceIsDeletedOnTheOther() {
        val link = Link()
        link.phone.addLabel(labelId(1), "Work")
        link.phone.put(noteId(1), shopping.copy(labels = listOf("Work")))
        link.run()
        link.computer.deleteLabel("Work")
        link.sync()
        link.assertSettled()
        assertEquals(emptyList(), link.phone.labelTexts)
        assertEquals(emptyList(), link.phone.note(noteId(1))?.labels)
    }

    @Test
    fun manyNotesGoInSeveralMessages() {
        val link = Link(limits = SyncLimits(notesPerBatch = 7, batchesInFlight = 2))
        repeat(40) { link.phone.put(noteId(it), Note(title = "Note $it", body = "Text $it")) }
        repeat(5) { link.computer.put(noteId(100 + it), Note(title = "Other $it")) }
        link.phone.delete(noteId(3))
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(44, link.computer.notes.size)
        val batches = link.messages().filterIsInstance<SyncChanges>()
        assertTrue(batches.all { it.notes.size <= 7 })
        assertTrue(batches.count { it.more } >= 5)
    }

    @Test
    fun longNotesAreCutBySize() {
        val link = Link(limits = SyncLimits(charsPerBatch = 5_000))
        repeat(6) { link.phone.put(noteId(it), Note(title = "Long $it", body = "x".repeat(3_000))) }
        link.run()
        link.assertSettled()
        link.assertSameNotes()
        assertTrue(link.messages().filterIsInstance<SyncChanges>().all { it.notes.size <= 2 })
    }

    @Test
    fun sessionCutBeforeTheAcknowledgementIsTakenUpWithoutDoubles() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.phone.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nRice", modifiedTimestamp = 50),
        )
        link.computer.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nRice", modifiedTimestamp = 51, pinned = true),
        )
        link.onPhone.localChanged()
        while (link.phoneSends()) Unit
        // The computer merges what the phone sent, its answer is lost
        while (link.computerReceives()) Unit
        while (link.computerSends()) Unit

        link.connect()
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals("Milk\nBread\nEggs\nRice", link.phone.note(noteId(1))?.body)
        assertEquals(true, link.phone.note(noteId(1))?.pinned)
    }

    @Test
    fun noteChangedWhileItsMergeIsComputedIsMergedAgain() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.computer.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea"))
        link.phone.refusals = 3
        link.sync()
        link.assertSettled()
        link.assertSameNotes()
        assertEquals(0, link.phone.refusals)
    }

    @Test
    fun noteOpenInAnEditorWaitsUntilItIsClosed() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.phone.put(noteId(2), trip)
        link.run()

        // Open on the phone, as it was read: the editor will save it whole
        link.phone.editing += noteId(1)
        link.computer.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 60),
        )
        link.computer.put(noteId(2), trip.copy(body = "Book the train\nBook the hotel"))
        link.sync()

        // The other note came, this one waits and the session is not done
        assertEquals("Book the train\nBook the hotel", link.phone.note(noteId(2))?.body)
        assertEquals(shopping.body, link.phone.note(noteId(1))?.body)
        assertTrue(link.onPhone.isWaitingForEditor)
        assertFalse(link.onPhone.isSettled)
        assertFalse(link.onComputer.isSettled)
        // Nothing is acknowledged: cut here, the computer sends it all again
        val acknowledged = link.computer.peerState(Link.PHONE)?.acknowledgedRevision ?: 0
        assertTrue(acknowledged < link.computer.revision())

        // The editor saves what the user typed, then closes
        link.phone.put(
            noteId(1),
            shopping.copy(body = "Oat milk\nBread\nEggs", modifiedTimestamp = 61),
        )
        link.phone.editing -= noteId(1)
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals("Oat milk\nBread\nEggs\nTea", link.phone.note(noteId(1))?.body)
        assertFalse(link.onPhone.isWaitingForEditor)
    }

    @Test
    fun noteOpenInAnEditorWhenTheChannelIsCutIsMergedTheNextTime() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.phone.editing += noteId(1)
        link.computer.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 60),
        )
        link.sync()

        link.phone.put(
            noteId(1),
            shopping.copy(body = "Oat milk\nBread\nEggs", modifiedTimestamp = 61),
        )
        link.phone.editing -= noteId(1)
        link.connect()
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals("Oat milk\nBread\nEggs\nTea", link.computer.note(noteId(1))?.body)
    }

    @Test
    fun filesOfTheNotesAreSentWhenTheOtherDeviceDoesNotHaveThem() {
        val link = Link(limits = SyncLimits(fileChunkBytes = 1_000))
        val photo = ByteArray(4_500) { (it * 7).toByte() }
        val same = ByteArray(300) { it.toByte() }
        link.phone.addAttachment(AttachmentKind.IMAGE, "photo.jpg", photo)
        link.phone.addAttachment(AttachmentKind.FILE, "empty.txt", ByteArray(0))
        link.phone.addAttachment(AttachmentKind.FILE, "copy-a.bin", same)
        link.computer.addAttachment(AttachmentKind.FILE, "copy-b.bin", same)
        link.phone.put(
            noteId(1),
            shopping.copy(
                images = listOf(NoteFile("photo.jpg")),
                files = listOf(NoteFile("empty.txt"), NoteFile("copy-a.bin")),
            ),
        )
        link.run()

        link.assertSettled()
        assertContentEquals(photo, link.computer.attachment(AttachmentKind.IMAGE, "photo.jpg"))
        assertContentEquals(
            ByteArray(0),
            link.computer.attachment(AttachmentKind.FILE, "empty.txt"),
        )
        assertContentEquals(same, link.computer.attachment(AttachmentKind.FILE, "copy-a.bin"))
        assertEquals(emptyList(), link.computer.pendingAttachments())
        val requests = link.sent.count { "attachment-request" in it }
        // The content the computer already had under another name was not asked for
        assertEquals(2, requests)
        // 4 500 bytes in pieces of 1 000, and the empty file
        assertEquals(6, link.sent.count { "\"type\":\"attachment\"" in it })
    }

    @Test
    fun fileCutOnItsWayIsTakenUpWhereItStopped() {
        val link = Link(limits = SyncLimits(fileChunkBytes = 1_000))
        val photo = ByteArray(10_000) { (it * 3).toByte() }
        link.phone.addAttachment(AttachmentKind.IMAGE, "photo.jpg", photo)
        link.phone.put(noteId(1), shopping.copy(images = listOf(NoteFile("photo.jpg"))))
        // Until four pieces are on the computer
        var pieces = 0
        while (pieces < 4) {
            if (
                !link.phoneSends() &&
                    !link.computerSends() &&
                    link.toComputer.isEmpty() &&
                    link.toPhone.isEmpty()
            )
                break
            val next = link.toComputer.firstOrNull()
            if (next?.bytes != null) pieces++
            link.computerReceives()
            link.phoneReceives()
        }
        assertEquals(4, pieces)
        assertNull(link.computer.attachment(AttachmentKind.IMAGE, "photo.jpg"))
        assertEquals(1, link.computer.pendingAttachments().size)
        // Both devices can show how far the file is
        assertTrue(link.onComputer.isTransferringFiles)
        assertEquals(40, link.onComputer.filePercent)
        assertTrue(link.onPhone.filePercent in 40..60, "${link.onPhone.filePercent}")

        link.connect()
        link.sent.clear()
        link.run()

        link.assertSettled()
        assertNull(link.onComputer.filePercent)
        assertNull(link.onPhone.filePercent)
        assertContentEquals(photo, link.computer.attachment(AttachmentKind.IMAGE, "photo.jpg"))
        assertTrue(link.sent.any { "attachment-request" in it && "\"offset\":4000" in it })
        assertEquals(6, link.sent.count { "\"type\":\"attachment\"" in it })
    }

    @Test
    fun fileTheOtherDeviceDoesNotHaveDoesNotBlockTheSession() {
        val link = Link()
        link.run()
        val ref = link.phone.addAttachment(AttachmentKind.IMAGE, "photo.jpg", ByteArray(100) { 1 })
        link.phone.put(noteId(1), shopping.copy(images = listOf(NoteFile("photo.jpg"))))
        // The file disappears while the note is on its way
        link.onPhone.localChanged()
        while (link.phoneSends()) Unit
        link.phone.removeAttachment(AttachmentKind.IMAGE, "photo.jpg")
        link.run()

        link.assertSettled()
        assertEquals(listOf(ref), link.computer.pendingAttachments())
        // Asked again the next time, when the file is back
        link.phone.addAttachment(AttachmentKind.IMAGE, "photo.jpg", ByteArray(100) { 1 })
        link.connect()
        link.run()
        link.assertSettled()
        assertNotNull(link.computer.attachment(AttachmentKind.IMAGE, "photo.jpg"))
        assertEquals(emptyList(), link.computer.pendingAttachments())
    }

    @Test
    fun databaseMadeAnewIsComparedAgainWithoutLosingAnything() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.computer.put(noteId(2), trip)
        link.run()
        link.computer.put(noteId(2), trip.copy(body = "Book the train\nBook the hotel"))

        // The phone lost its data and comes back with one new note
        val newPhone = MemorySyncStore("phone-database-2", ::testFingerprint)
        newPhone.put(noteId(3), Note(title = "New"))
        val again = Link(newPhone, link.computer)
        again.run()

        again.assertSettled()
        again.assertSameNotes()
        assertEquals(setOf(noteId(1), noteId(2), noteId(3)), newPhone.notes.keys)
        assertEquals("phone-database-2", link.computer.peerState(Link.PHONE)?.databaseId)
    }

    @Test
    fun deviceThatForgotTheOtherStartsAgainOnBothSides() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.run()
        link.phone.forgetPeer(Link.COMPUTER)
        link.computer.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 70),
        )
        link.phone.put(
            noteId(1),
            shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 71),
        )

        link.connect()
        link.run()

        link.assertSettled()
        link.assertSameNotes()
        val body = link.phone.note(noteId(1))?.body.orEmpty()
        assertTrue("Tea" in body && "Jam" in body, body)
    }

    @Test
    fun deviceOfAVersionThatCanNotBeReadIsRefused() {
        val link = Link()
        link.phone.put(noteId(1), shopping)
        link.phoneSends()
        val hello =
            (SyncFormat.decode(link.toComputer.removeFirst().text) as SyncDecoded.Message).message
                as SyncHello
        val newer =
            hello.copy(version = SyncFormat.VERSION + 5, readableSince = SyncFormat.VERSION + 1)
        link.onComputer.receive(SyncFormat.encode(newer))
        assertEquals(SyncFailure.UPDATE_THIS_APP, link.onComputer.failure)
        // Its hello only, for the other device to know which app is to update
        assertTrue("\"type\":\"hello\"" in link.onComputer.nextOutgoing()!!.text)
        assertNull(link.onComputer.nextOutgoing())
        assertEquals(emptyMap(), link.computer.notes)

        val other = Link()
        other.onPhone.receive("""{"type":"changes","format":9,"since":9,"upTo":3}""")
        assertEquals(SyncFailure.UPDATE_THIS_APP, other.onPhone.failure)
        val third = Link()
        third.onPhone.receive("not a message")
        assertEquals(SyncFailure.PROTOCOL, third.onPhone.failure)
    }

    @Test
    fun messageOfAnotherDeviceThanTheOneOfTheChannelIsRefused() {
        val link = Link()
        link.onComputer.receive(
            SyncFormat.encode(SyncHello(device = "someone-else-0000000000", database = "x"))
        )
        assertEquals(SyncFailure.PROTOCOL, link.onComputer.failure)
    }
}
