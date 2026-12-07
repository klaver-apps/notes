package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.pageCount
import com.klaver.notes.shared.model.withPageMoved
import com.klaver.notes.shared.model.withPagesAdded
import com.klaver.notes.shared.model.withPagesRemoved
import com.klaver.notes.shared.model.withProcessed
import com.klaver.notes.shared.model.withText
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentRequest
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

/**
 * The documents are exchanged as the notes are (format 3): a document with its pages, the files of
 * its pages by their fingerprint, the pages merged when both devices changed them, the text read by
 * the phone coming back to the computer. And a device whose app is of before the documents is
 * refused, each device saying which app is to update.
 */
class SyncDocumentsTest {

    private fun MemorySyncStore.file(kind: AttachmentKind, name: String, size: Int = 600) {
        addAttachment(kind, name, ByteArray(size) { (it * name.length + name.hashCode()).toByte() })
    }

    /** A page scanned on [store]: its photo and the page made from it. */
    private fun scan(store: MemorySyncStore, number: Int): NotePage {
        store.file(AttachmentKind.IMAGE, "original$number.jpg", 5_000)
        store.file(AttachmentKind.IMAGE, "page$number.jpg", 2_000)
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg"),
            processed = "page$number.jpg",
        )
    }

    /** The OCR of [store] reads the page [number] of the document [id], as it is now. */
    private fun read(store: MemorySyncStore, id: String, number: Int, name: String) {
        val note = store.note(id)!!
        val page = note.pages.first { it.id == "page$number".padEnd(32, '0') }
        store.file(AttachmentKind.FILE, name)
        store.put(
            id,
            note.copy(pages = note.pages.withText(page.id, page.fingerprint, PageTextRef(name))!!),
        )
    }

    private fun Link.assertEveryFileOnBothDevices() {
        for (store in listOf(phone, computer)) {
            for (note in store.notes.values) {
                for ((kind, name) in note.attachmentKeys()) {
                    assertNotNull(store.attachment(kind, name), "file $name missing")
                    assertContentEquals(
                        phone.attachment(kind, name),
                        computer.attachment(kind, name),
                    )
                }
            }
            assertEquals(emptyList(), store.pendingAttachments())
        }
    }

    @Test
    fun aDocumentGoesToTheOtherDeviceWithItsPagesAndTheirFiles() {
        val link = Link()
        val scanned =
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                body = "Contract",
                pages = listOf(scan(link.phone, 1), scan(link.phone, 2)),
            )
        link.phone.put(noteId(1), scanned)
        read(link.phone, noteId(1), 1, "text1.json")
        // Imported on the computer: a PDF kept as it is, with the text taken from it
        link.computer.file(AttachmentKind.FILE, "contract.pdf", 9_000)
        link.computer.file(AttachmentKind.FILE, "contract.json")
        val imported =
            Note(
                type = NoteType.DOCUMENT,
                title = "Invoice",
                pages =
                    listOf(
                        NotePage(
                            id = "pdf".padEnd(32, '0'),
                            kind = NotePageKind.PDF,
                            original = NoteFile("contract.pdf", "Contract.pdf", "application/pdf"),
                            pageCount = 12,
                            text = PageTextRef("contract.json", "contract.pdf", partial = true),
                        )
                    ),
            )
        link.computer.put(noteId(2), imported)
        link.phone.put(noteId(3), Note(title = "A note beside"))

        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(link.phone.note(noteId(1)), link.computer.note(noteId(1)))
        assertEquals(NoteType.DOCUMENT, link.computer.note(noteId(1))?.type)
        assertEquals(2, link.computer.note(noteId(1))?.pages?.size)
        assertEquals(imported, link.phone.note(noteId(2)))
        assertEquals(12, link.phone.note(noteId(2))?.pageCount)
        assertTrue(link.phone.note(noteId(2))!!.pages[0].needsText, "to read by the phone (D36)")
        // The photo, the page made from it, the text read, the PDF: every file is on both
        link.assertEveryFileOnBothDevices()
        assertNotNull(link.computer.attachment(AttachmentKind.IMAGE, "original1.jpg"))
        assertNotNull(link.computer.attachment(AttachmentKind.IMAGE, "page2.jpg"))
        assertNotNull(link.computer.attachment(AttachmentKind.FILE, "text1.json"))
        assertNotNull(link.phone.attachment(AttachmentKind.FILE, "contract.pdf"))
        assertNotNull(link.phone.attachment(AttachmentKind.FILE, "contract.json"))
    }

    @Test
    fun moreDocumentsThanAMessageTakesThenANote() {
        val link = Link()
        for (number in 1..120) {
            link.phone.put(
                noteId(number),
                Note(
                    type = NoteType.DOCUMENT,
                    title = "Document $number",
                    pages = listOf(NotePage(id = "p$number".padEnd(32, '0'))),
                ),
            )
        }
        link.phone.put(noteId(200), Note(title = "Last"))

        link.run()

        link.assertSettled()
        link.assertSameNotes()
        assertEquals(121, link.computer.notes.size)
    }

    @Test
    fun aDocumentChangedThenDeletedFollowsOnTheOtherDevice() {
        val link = Link()
        link.phone.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                pages = listOf(scan(link.phone, 1)),
            ),
        )
        link.run()

        val held = link.computer.note(noteId(1))!!
        link.computer.put(noteId(1), held.copy(title = "Home insurance", modifiedTimestamp = 50))
        link.sync()
        link.assertSettled()
        assertEquals("Home insurance", link.phone.note(noteId(1))?.title)
        assertEquals(1, link.phone.note(noteId(1))?.pages?.size)

        link.phone.delete(noteId(1))
        link.sync()
        link.assertSettled()
        assertNull(link.computer.note(noteId(1)))
    }

    @Test
    fun pagesChangedOnBothDevicesWhileApartAreMerged() {
        val link = Link()
        link.phone.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                pages = (1..4).map { scan(link.phone, it) },
                modifiedTimestamp = 10,
            ),
        )
        link.run()
        link.assertSettled()
        val start = link.phone.note(noteId(1))!!

        // The phone scans a fifth page and puts the fourth one first; it works the second again
        link.phone.file(AttachmentKind.IMAGE, "rotated2.jpg")
        link.phone.put(
            noteId(1),
            start.copy(
                pages =
                    start.pages
                        .withPagesAdded(listOf(scan(link.phone, 5)))
                        .withPageMoved(start.pages[3].id, 0)
                        .withProcessed(
                            start.pages[1].id,
                            "rotated2.jpg",
                            PageSettings(rotation = 90),
                        )!!,
                modifiedTimestamp = 20,
            ),
        )
        // The computer removes the first page, works the second one again too, and the third
        link.computer.file(AttachmentKind.IMAGE, "cropped2.jpg")
        link.computer.file(AttachmentKind.IMAGE, "cropped3.jpg")
        link.computer.put(
            noteId(1),
            start.copy(
                pages =
                    start.pages
                        .withPagesRemoved(listOf(start.pages[0].id))
                        .withProcessed(
                            start.pages[1].id,
                            "cropped2.jpg",
                            PageSettings(rotation = 180),
                        )!!
                        .withProcessed(
                            start.pages[2].id,
                            "cropped3.jpg",
                            PageSettings(rotation = 270),
                        )!!,
                modifiedTimestamp = 30,
            ),
        )

        link.connect()
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        val merged = link.phone.note(noteId(1))!!
        val images = merged.pages.map { it.processed }
        // 4 first, then 2 with the image made last (on the computer, C1 of 21e), 3 as the
        // computer made it, 5 at the end; 1 is removed
        assertEquals(listOf("page4.jpg", "cropped2.jpg", "cropped3.jpg", "page5.jpg"), images)
        assertFalse("page1.jpg" in images)
        // The image left out is gone from both devices' notes: nothing names it any more
        assertFalse(
            link.phone.notes.values.any { note ->
                note.pages.any { it.processed == "rotated2.jpg" }
            }
        )
        link.assertEveryFileOnBothDevices()
        // And it stays so
        link.sent.clear()
        link.connect()
        link.run()
        link.assertSettled()
        assertEquals(emptyList(), link.sent.filter { "\"type\":\"changes\"" in it })
    }

    /**
     * D25: a page worked again on the computer keeps its text (still searched) and is to read
     * again; the phone reads it and its text comes back to the computer, with its file.
     */
    @Test
    fun aPageWorkedAgainOnTheComputerIsReadAgainByThePhone() {
        val link = Link()
        link.phone.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                pages = listOf(scan(link.phone, 1)),
            ),
        )
        read(link.phone, noteId(1), 1, "text1.json")
        link.run()
        link.assertSettled()
        assertFalse(link.computer.note(noteId(1))!!.pages[0].needsText)

        val held = link.computer.note(noteId(1))!!
        link.computer.file(AttachmentKind.IMAGE, "cropped.jpg")
        link.computer.put(
            noteId(1),
            held.copy(
                pages = held.pages.withProcessed(held.pages[0].id, "cropped.jpg", PageSettings())!!,
                modifiedTimestamp = 40,
            ),
        )
        link.sync()
        link.assertSettled()
        val received = link.phone.note(noteId(1))!!.pages[0]
        assertEquals("cropped.jpg", received.processed)
        assertEquals(PageTextRef("text1.json", "page1.jpg"), received.text, "the text of before")
        assertTrue(received.needsText)
        assertNotNull(link.phone.attachment(AttachmentKind.IMAGE, "cropped.jpg"))

        read(link.phone, noteId(1), 1, "text2.json")
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        val page = link.computer.note(noteId(1))!!.pages[0]
        assertEquals(PageTextRef("text2.json", "cropped.jpg"), page.text)
        assertFalse(page.needsText)
        assertNotNull(link.computer.attachment(AttachmentKind.FILE, "text2.json"))
    }

    /**
     * D25: the computer works the page again while the phone reads it. The text read from the image
     * of before is not the text of the page any more: the page stays to read again on both devices,
     * until the phone has read the image it now shows.
     */
    @Test
    fun aTextReadWhileTheComputerWorkedThePageAgainLeavesThePageToReadAgain() {
        val link = Link()
        link.phone.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                pages = listOf(scan(link.phone, 1)),
            ),
        )
        link.run()
        link.assertSettled()

        val held = link.computer.note(noteId(1))!!
        link.computer.file(AttachmentKind.IMAGE, "cropped.jpg")
        link.computer.put(
            noteId(1),
            held.copy(
                pages = held.pages.withProcessed(held.pages[0].id, "cropped.jpg", PageSettings())!!,
                modifiedTimestamp = 40,
            ),
        )
        // The phone has not got it yet when its OCR ends
        read(link.phone, noteId(1), 1, "late.json")
        link.sync()

        link.assertSettled()
        link.assertSameNotes()
        val page = link.phone.note(noteId(1))!!.pages[0]
        assertEquals("cropped.jpg", page.processed)
        assertEquals(PageTextRef("late.json", "page1.jpg"), page.text)
        assertTrue(page.needsText, "read from the image of before")
        // A text read from an image that is not shown any more is thrown away where it is written
        assertNull(
            link.phone.note(noteId(1))!!.pages.withText(page.id, "page1.jpg", PageTextRef("x"))
        )
    }

    @Test
    fun theFileOfAPageCutOnItsWayGoesOnWhereItStopped() {
        val link = Link(limits = SyncLimits(fileChunkBytes = 512))
        link.phone.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Insurance",
                pages = listOf(scan(link.phone, 1)),
            ),
        )
        // Until the computer holds a part of a file, then the channel is cut
        var steps = 0
        while ((link.onComputer.filePercent ?: 0) < 30) {
            link.phoneSends()
            link.computerReceives()
            link.computerSends()
            link.phoneReceives()
            check(++steps < 1_000) { "the file never starts" }
        }
        assertTrue(link.onComputer.isTransferringFiles)
        link.connect()
        link.sent.clear()
        link.run()

        link.assertSettled()
        link.assertEveryFileOnBothDevices()
        val requests =
            link.sent.mapNotNull {
                (SyncFormat.decode(it) as? SyncDecoded.Message)?.message as? SyncAttachmentRequest
            }
        assertTrue(requests.any { it.offset >= 512 }, "asked again from where it stopped")
    }

    // --- A device that is not up to date (D15) ---

    private fun helloOf(
        session: Link.() -> Boolean,
        link: Link,
        queue: ArrayDeque<Outgoing>,
    ): SyncHello {
        link.session()
        return (SyncFormat.decode(queue.removeFirst().text) as SyncDecoded.Message).message
            as SyncHello
    }

    /** The hello of an app of the format [version], as that app writes it. */
    private fun helloOfVersion(hello: SyncHello, version: Int, readableSince: Int): String =
        SyncFormat.encode(hello.copy(version = version, readableSince = readableSince))
            .replace("\"format\":${SyncFormat.VERSION}", "\"format\":$version")
            .replace("\"since\":${SyncFormat.READABLE_SINCE}", "\"since\":$readableSince")

    @Test
    fun aDeviceOfBeforeTheDocumentsIsRefusedAndToldSo() {
        val link = Link()
        link.computer.put(
            noteId(1),
            Note(
                type = NoteType.DOCUMENT,
                title = "Invoice",
                pages = listOf(scan(link.computer, 1)),
            ),
        )
        link.computer.put(noteId(2), Note(title = "A note"))
        val hello = helloOf(Link::phoneSends, link, link.toComputer)

        // The phone still has the app of before the documents: format 2, readable since 1
        link.onComputer.receive(helloOfVersion(hello, version = 2, readableSince = 1))

        assertEquals(SyncFailure.UPDATE_OTHER_APP, link.onComputer.failure)
        // The computer says hello all the same (its first and only message): the app of before
        // can't read it ("since" is above its version) and says it is to update
        val parting = assertNotNull(link.onComputer.nextOutgoing())
        assertTrue("\"type\":\"hello\"" in parting.text && "\"since\":3" in parting.text)
        assertNull(link.onComputer.nextOutgoing())
        // Nothing was sent to it, nothing is changed
        assertNull(link.computer.peerState(Link.PHONE))
        assertEquals(2, link.computer.notes.size)
    }

    @Test
    fun aDeviceOfBeforeTheDocumentsIsRefusedWithTheHelloThatAppReallyWrites() {
        val link = Link()
        link.phone.put(noteId(1), Note(title = "A note"))
        val hello = helloOf(Link::computerSends, link, link.toPhone)

        // The computer still has the app of before the documents. It writes no default value, and
        // the version and "readableSince" of its hello are its defaults (2 and 1): only "format"
        // and "since" say them. Before, the phone read the defaults of its own version (3 and 3),
        // went on with the session, and its screen said nothing (seen on the Pixel 7, sub-step 21)
        val text =
            SyncFormat.encode(hello)
                .replace("\"format\":${SyncFormat.VERSION}", "\"format\":2")
                .replace("\"since\":${SyncFormat.READABLE_SINCE}", "\"since\":1")
        assertTrue("\"version\"" !in text && "\"readableSince\"" !in text)
        link.onPhone.receive(text)

        assertEquals(SyncFailure.UPDATE_OTHER_APP, link.onPhone.failure)
        // Its hello and nothing else: no labels, no notes for an app that would lose the pages
        val parting = assertNotNull(link.onPhone.nextOutgoing())
        assertTrue("\"type\":\"hello\"" in parting.text)
        assertNull(link.onPhone.nextOutgoing())
        assertNull(link.phone.peerState(Link.COMPUTER))
    }

    @Test
    fun aDeviceOfANewerFormatThatThisOneCanNotReadIsRefusedAndToldSo() {
        val link = Link()
        link.phone.put(noteId(1), Note(title = "A note"))
        val hello = helloOf(Link::computerSends, link, link.toPhone)

        // The computer has a newer app, whose format this one would get wrong
        val newer = SyncFormat.VERSION + 1
        link.onPhone.receive(helloOfVersion(hello, version = newer, readableSince = newer))

        assertEquals(SyncFailure.UPDATE_THIS_APP, link.onPhone.failure)
        // Its hello tells the newer app that this one is to update
        val parting = assertNotNull(link.onPhone.nextOutgoing())
        val told = (SyncFormat.decode(parting.text) as SyncDecoded.Message).message as SyncHello
        assertEquals(SyncFormat.VERSION, told.version)
        assertFalse(newer <= told.version, "the newer app can't be read by this one: it says so")
        assertNull(link.onPhone.nextOutgoing())
        assertNull(link.phone.peerState(Link.COMPUTER))
    }

    @Test
    fun aNewerDeviceThatStillWritesThisFormatIsNotRefused() {
        val link = Link()
        link.phone.put(noteId(1), Note(title = "A note"))
        val hello = helloOf(Link::computerSends, link, link.toPhone)

        link.onPhone.receive(
            helloOfVersion(hello, SyncFormat.VERSION + 1, SyncFormat.READABLE_SINCE)
        )

        assertNull(link.onPhone.failure)
        assertTrue(link.onPhone.isStarted)
    }

    @Test
    fun aHelloAlreadySentIsNotSentAgainWhenTheSessionFails() {
        val link = Link()
        val hello = helloOf(Link::phoneSends, link, link.toComputer)
        assertTrue(link.computerSends(), "its hello")

        link.onComputer.receive(helloOfVersion(hello, version = 2, readableSince = 1))

        assertEquals(SyncFailure.UPDATE_OTHER_APP, link.onComputer.failure)
        assertNull(link.onComputer.nextOutgoing())
    }

    @Test
    fun aSessionThatFailsOnSomethingElseSaysNothing() {
        val link = Link()
        link.onComputer.receive("not a message")
        assertEquals(SyncFailure.PROTOCOL, link.onComputer.failure)
        assertNull(link.onComputer.nextOutgoing())
    }
}
