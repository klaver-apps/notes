package com.klaver.notes.shared.sync

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.RepetitionUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class SyncFormatTest {

    private val note =
        Note(
            type = NoteType.NOTE,
            folder = NoteFolder.ARCHIVED,
            color = "#FAAFA9",
            title = "Trip \"to\" Lyon \uD83D\uDE00",
            pinned = true,
            timestamp = 1_700_000_000_000,
            modifiedTimestamp = 1_700_000_100_000,
            labels = listOf("Travel", "Été"),
            body = "Line one\nLine two\ttab \\ backslash\u0000",
            spans =
                listOf(
                    NoteSpan(0, 4, bold = true),
                    NoteSpan(5, 8, link = true, linkData = "https://example.org"),
                ),
            images = listOf(NoteFile("a.jpg", "Photo.jpg", "image/jpeg")),
            files = listOf(NoteFile("b.pdf", "Ticket.pdf", "application/pdf")),
            audios = listOf(NoteAudio("c.m4a", null, 5), NoteAudio("d.m4a", 1200, 6)),
            reminders =
                listOf(
                    NoteReminder(1, 1_800_000_000_000),
                    NoteReminder(
                        2,
                        1_800_000_000_001,
                        NoteRepetition(2, RepetitionUnit.MONTHS, -1, 3),
                    ),
                ),
            viewMode = NoteViewMode.READ_ONLY,
            hidden = true,
        )

    private val list =
        Note(
            type = NoteType.LIST,
            title = "Groceries",
            items =
                listOf(
                    NoteItem("Dairy", collapsed = true),
                    NoteItem("Milk", checked = true, isChild = true, checkedTimestamp = 42),
                    NoteItem("Bread", startedTimestamp = 40),
                    NoteItem("Eggs", startedTimestamp = 0),
                ),
        )

    private val messages: List<SyncMessage> =
        listOf(
            SyncHello("phone-1", "db-1", revision = 12, received = 7, receivedDatabase = "db-2"),
            SyncHello("pc-1", "db-2"),
            SyncLabels(
                listOf(SyncLabel("aaaaaaaaaaaaaaaa", "Travel", 2)),
                listOf("bbbbbbbbbbbbbbbb"),
            ),
            SyncChanges(
                notes =
                    listOf(
                        SyncNoteChange(
                            "0123456789abcdef0123456789abcdef",
                            12,
                            note,
                            listOf(
                                SyncAttachmentRef(
                                    AttachmentKind.IMAGE,
                                    "a.jpg",
                                    "ab".repeat(32),
                                    852,
                                )
                            ),
                        ),
                        SyncNoteChange("fedcba9876543210fedcba9876543210", 11, list),
                    ),
                deleted = listOf(SyncNoteDeletion("00000000000000000000000000000000", 10, 99)),
                upTo = 12,
                more = true,
                left = 40,
            ),
            SyncChanges(upTo = 0),
            SyncAck(12, listOf("0123456789abcdef0123456789abcdef")),
            SyncAttachmentRequest("ab".repeat(32), 4096),
            SyncAttachmentRequest("cd".repeat(32), 0, size = 852, more = 3, moreBytes = 40_000),
            SyncAttachmentData("ab".repeat(32), 852, 0, 852),
        )

    @Test
    fun everyMessageIsReadAsItWasWritten() {
        for (message in messages) {
            val text = SyncFormat.encode(message)
            val decoded = SyncFormat.decode(text)
            assertEquals(SyncDecoded.Message(message, SyncFormat.VERSION), decoded, text)
        }
    }

    @Test
    fun messageCarriesItsTypeAndTheVersionOfTheFormat() {
        val text = SyncFormat.encode(SyncAck(5))
        assertEquals("""{"type":"ack","format":4,"since":3,"upTo":5}""", text)
    }

    @Test
    fun noteIsReadAsItWasWritten() {
        for (written in listOf(note, list, Note())) {
            val text = SyncFormat.encodeNote(written)
            assertEquals(written, SyncFormat.decodeNote(text))
            assertEquals(text, SyncFormat.encodeNote(SyncFormat.decodeNote(text)))
        }
        // Default values are not written
        assertEquals("{}", SyncFormat.encodeNote(Note()))
    }

    private val document =
        Note(
            type = NoteType.DOCUMENT,
            title = "Insurance",
            body = "Contract",
            spans = listOf(NoteSpan(0, 8, bold = true)),
            pages =
                listOf(
                    NotePage(
                        id = "0123456789abcdef0123456789abcdef",
                        original = NoteFile("photo.jpg", "IMG_1.jpg", "image/jpeg"),
                        processed = "page.jpg",
                        settings =
                            PageSettings(
                                quad =
                                    PageQuad(
                                        PagePoint(0.1, 0.1),
                                        PagePoint(0.9, 0.12),
                                        PagePoint(0.88, 0.95),
                                        PagePoint(0.08, 0.9),
                                    ),
                                rotation = 90,
                                colorMode = PageColorMode.GRAYSCALE,
                                autoColorMode = PageColorMode.COLOR,
                                sourceWidth = 4000,
                                sourceHeight = 3000,
                                focalLength = 6.8f,
                            ),
                        text = PageTextRef("text.json", "page.jpg"),
                    ),
                    NotePage(
                        id = "fedcba9876543210fedcba9876543210",
                        kind = NotePageKind.PDF,
                        original = NoteFile("contract.pdf", "Contract.pdf", "application/pdf"),
                        pageCount = 12,
                        text = PageTextRef("contract.json", "contract.pdf", partial = true),
                    ),
                ),
        )

    @Test
    fun documentIsReadAsItWasWritten() {
        val text = SyncFormat.encodeNote(document)
        assertEquals(document, SyncFormat.decodeNote(text))
        assertEquals(text, SyncFormat.encodeNote(SyncFormat.decodeNote(text)))
        // In a message, with the fingerprints of the files of its pages
        val changes =
            SyncChanges(
                notes =
                    listOf(
                        SyncNoteChange(
                            "00112233445566778899aabbccddeeff",
                            4,
                            document,
                            listOf(
                                SyncAttachmentRef(
                                    AttachmentKind.IMAGE,
                                    "photo.jpg",
                                    "ab".repeat(32),
                                    9,
                                ),
                                SyncAttachmentRef(
                                    AttachmentKind.IMAGE,
                                    "page.jpg",
                                    "cd".repeat(32),
                                    5,
                                ),
                                SyncAttachmentRef(
                                    AttachmentKind.FILE,
                                    "text.json",
                                    "ef".repeat(32),
                                    2,
                                ),
                            ),
                        )
                    ),
                upTo = 4,
            )
        assertEquals(
            SyncDecoded.Message(changes, SyncFormat.VERSION),
            SyncFormat.decode(SyncFormat.encode(changes)),
        )
    }

    /**
     * The format went up to 3 for the documents, with the oldest version able to read it: an app of
     * before would read a document as a note and send it back without its pages.
     */
    @Test
    fun theFormatOfTheDocumentsCanNotBeReadByAnAppOfBefore() {
        // (4 since C1 of 21f: what is left to exchange, read by the version 3 too)
        assertEquals(4, SyncFormat.VERSION)
        assertEquals(3, SyncFormat.READABLE_SINCE)
        // What an app of the version 2 does of anything this one writes, its hello first:
        // "since" is above its version, it reads nothing of it and says it is to update
        // (`SyncDecoded.TooNew`, this very code with VERSION = 2)
        for (message in messages + SyncSettled(3)) {
            val content = SyncFormat.json.parseToJsonElement(SyncFormat.encode(message)).jsonObject
            assertEquals(3, content.getValue("since").jsonPrimitive.int)
        }
        // And what this one makes of the hello of such an app: it could not read the answer
        assertFalse(SyncFormat.compatible(version = 2, readableSince = 1), "version 2")
        assertFalse(SyncFormat.compatible(version = 1, readableSince = 1), "version 1")
        assertTrue(SyncFormat.compatible(version = 3, readableSince = 3))
        // A newer app that still writes what this one reads, and one that doesn't
        assertTrue(SyncFormat.compatible(version = 5, readableSince = 3))
        assertFalse(SyncFormat.compatible(version = 6, readableSince = 5))
    }

    @Test
    fun theHelloOfAnAppOfBeforeTellsItsVersionAsThatAppWritesIt() {
        // An app writes no default value, and the defaults of the version and of "readableSince"
        // of its hello are its own format: an app of the version 2 leaves both out. Only "format"
        // and "since" tell them (seen on the Pixel 7 with an app of the computer built from the
        // commit before the documents, sub-step 21)
        val second =
            """{"type":"hello","format":2,"since":1,"device":"pc-1","database":"db-1","revision":4}"""
        val hello =
            assertIs<SyncHello>(assertIs<SyncDecoded.Message>(SyncFormat.decode(second)).message)
        assertEquals(2, hello.version)
        assertEquals(1, hello.readableSince)
        assertFalse(SyncFormat.compatible(hello.version, hello.readableSince))
        // The version 1 had no "since": readable since its own version
        val first = """{"type":"hello","format":1,"device":"pc-1","database":"db-1"}"""
        val oldest =
            assertIs<SyncHello>(assertIs<SyncDecoded.Message>(SyncFormat.decode(first)).message)
        assertEquals(1, oldest.version)
        assertEquals(1, oldest.readableSince)
        // This version writes its hello the same way, and is read back as it is
        val own = SyncFormat.encode(SyncHello("phone-1", "db-2"))
        assertFalse("\"version\"" in own)
        val read =
            assertIs<SyncHello>(assertIs<SyncDecoded.Message>(SyncFormat.decode(own)).message)
        assertEquals(SyncFormat.VERSION, read.version)
        assertEquals(SyncFormat.READABLE_SINCE, read.readableSince)
    }

    @Test
    fun whatTheVersionsOfBeforeWroteIsStillRead() {
        // A message of the version 2, and one of the version 1 (no "since", no marks)
        val second =
            """{"type":"hello","format":2,"since":1,"device":"phone-1","database":"db-1","version":2,"readableSince":1,"revision":12,"received":7,"receivedDatabase":"db-2","sent":12,"seen":7,"acknowledged":11}"""
        val hello = assertIs<SyncDecoded.Message>(SyncFormat.decode(second))
        assertEquals(2, hello.format)
        assertEquals(
            SyncHello(
                "phone-1",
                "db-1",
                2,
                1,
                12,
                7,
                "db-2",
                sent = 12,
                seen = 7,
                acknowledged = 11,
            ),
            hello.message,
        )
        val first =
            """{"type":"changes","format":1,"upTo":3,"notes":[{"id":"0123456789abcdef","revision":3,"note":{"title":"Old","type":"LIST","items":[{"body":"Milk","checked":true}]}}]}"""
        val changes = assertIs<SyncDecoded.Message>(SyncFormat.decode(first))
        assertEquals(1, changes.format)
        assertEquals(
            Note(title = "Old", type = NoteType.LIST, items = listOf(NoteItem("Milk", true))),
            assertIs<SyncChanges>(changes.message).notes.single().note,
        )
        // A note kept as JSON by a version of before the documents (the base of a merge, a note
        // of the computer): no pages, and the same text when it is written again
        val kept =
            """{"folder":"ARCHIVED","title":"Trip","body":"Line one","images":[{"localName":"a.jpg"}]}"""
        val note = SyncFormat.decodeNote(kept)
        assertEquals(emptyList(), note.pages)
        assertEquals(NoteType.NOTE, note.type)
        assertEquals(kept, SyncFormat.encodeNote(note))
        // The notes and the lists are written as before: nothing of the documents in them
        assertFalse("pages" in SyncFormat.encodeNote(this.note))
        assertFalse("pages" in SyncFormat.encodeNote(list))
    }

    @Test
    fun unknownPartsOfAPageAreReadAsTheDefault() {
        // A newer version adds a kind of page and a property: read as an image page, not refused
        val decoded =
            SyncFormat.decodeNote(
                """{"type":"DOCUMENT","pages":[{"id":"0123456789abcdef0123456789abcdef","kind":"SKETCH","layer":3,"original":{"localName":"a.jpg"},"settings":{"colorMode":"SEPIA","rotation":90}}]}"""
            )
        assertEquals(
            listOf(
                NotePage(
                    id = "0123456789abcdef0123456789abcdef",
                    original = NoteFile("a.jpg"),
                    settings = PageSettings(rotation = 90),
                )
            ),
            decoded.pages,
        )
    }

    @Test
    fun messageOfANewerVersionThatStaysReadable() {
        // A newer version added properties and a kind of message that this one can ignore
        val newer =
            """{"type":"changes","format":7,"since":1,"upTo":3,"priority":"high","notes":[{"id":"0123456789abcdef","revision":3,"mood":"happy","note":{"title":"New","extra":{"a":[1,2]}}}]}"""
        val decoded = assertIs<SyncDecoded.Message>(SyncFormat.decode(newer))
        assertEquals(7, decoded.format)
        val changes = assertIs<SyncChanges>(decoded.message)
        assertEquals(3, changes.upTo)
        assertEquals(Note(title = "New"), changes.notes.single().note)

        assertEquals(
            SyncDecoded.Unknown("presence", 7),
            SyncFormat.decode("""{"type":"presence","format":7,"since":1,"typing":true}"""),
        )
    }

    @Test
    fun messageOfANewerVersionThatThisOneWouldGetWrongIsRefused() {
        // A newer version changed the notes in a way an older one would lose: nothing is read
        val newer =
            """{"type":"changes","format":7,"since":5,"upTo":3,"notes":[{"id":"0123456789abcdef","note":{"title":"New"}}]}"""
        assertEquals(SyncDecoded.TooNew(7, 5), SyncFormat.decode(newer))
        // Even a kind of message this version doesn't know
        assertEquals(
            SyncDecoded.TooNew(7, 5),
            SyncFormat.decode("""{"type":"presence","format":7,"since":5}"""),
        )
        // The hello of such a device tells before anything is exchanged
        val hello =
            assertIs<SyncDecoded.Message>(
                SyncFormat.decode(
                    """{"type":"hello","format":7,"since":1,"device":"pc","database":"db","version":7,"readableSince":5}"""
                )
            )
        val peer = assertIs<SyncHello>(hello.message)
        assertFalse(SyncFormat.compatible(peer.version, peer.readableSince))
        assertTrue(SyncFormat.compatible(7, 1))
        assertTrue(SyncFormat.compatible(SyncFormat.VERSION, SyncFormat.READABLE_SINCE))
    }

    @Test
    fun messageOfAVersionTooOld() {
        assertEquals(
            SyncDecoded.TooOld(0),
            SyncFormat.decode("""{"type":"ack","format":0,"upTo":1}"""),
        )
        assertFalse(SyncFormat.compatible(0, 0))
    }

    @Test
    fun whatIsNotAMessageIsToldSo() {
        for (text in
            listOf(
                "",
                "hello",
                "[1,2]",
                "{",
                """{"format":1}""",
                """{"type":"ack"}""",
                """{"type":5,"format":1}""",
                """{"type":"ack","format":1}""",
                """{"type":"ack","format":1,"upTo":"many"}""",
                """{"type":"changes","format":1,"upTo":1,"notes":[{"id":"x"}]}""",
            )) {
            assertIs<SyncDecoded.Malformed>(SyncFormat.decode(text), text)
        }
    }

    @Test
    fun unknownValueOfAnEnumerationIsReadAsTheDefault() {
        val decoded =
            SyncFormat.decodeNote(
                """{"title":"T","folder":"SOMEWHERE","viewMode":"FANCY","type":"LIST"}"""
            )
        assertEquals(Note(title = "T", type = NoteType.LIST), decoded)
    }

    @Test
    fun itemStartedTimeIsWrittenOnlyWhenThereIsOne() {
        val text = SyncFormat.encodeNote(Note(items = listOf(NoteItem("Milk"))))
        assertFalse("startedTimestamp" in text, text)
        val started =
            SyncFormat.encodeNote(Note(items = listOf(NoteItem("Milk", startedTimestamp = 7))))
        assertTrue("\"startedTimestamp\":7" in started, started)
    }

    @Test
    fun itemWithoutStartedTimeIsNotStarted() {
        // As an older version writes it
        val decoded = SyncFormat.decodeNote("""{"type":"LIST","items":[{"body":"Milk"}]}""")
        assertEquals(listOf(NoteItem("Milk")), decoded.items)
        assertFalse(decoded.items[0].inProgress)
    }

    /**
     * C1 of 21f: the format 4 tells what is left to exchange, for the progress shown on both
     * devices. Information only: an app of the format 3 reads every message of the format 4 (it
     * ignores what it doesn't know), and what an app of the format 3 writes is read without it.
     */
    @Test
    fun whatIsLeftToExchangeIsReadByAnAppOfTheFormat3() {
        val changes = SyncChanges(upTo = 12, more = true, left = 40)
        val request = SyncAttachmentRequest("ab".repeat(32), size = 852, more = 3, moreBytes = 9)
        for (message in listOf(changes, request)) {
            val content = SyncFormat.json.parseToJsonElement(SyncFormat.encode(message)).jsonObject
            // "since" is not above 3: an app of the format 3 doesn't refuse it
            assertEquals(3, content.getValue("since").jsonPrimitive.int)
            assertTrue(SyncFormat.compatible(version = 3, readableSince = 3))
        }
        // As an app of the format 3 writes them
        val third = """{"type":"changes","format":3,"since":3,"upTo":12,"more":true}"""
        assertEquals(
            SyncChanges(upTo = 12, more = true, left = null),
            assertIs<SyncDecoded.Message>(SyncFormat.decode(third)).message,
        )
        val asked =
            """{"type":"attachment-request","format":3,"since":3,"sha256":"${"ab".repeat(32)}"}"""
        assertEquals(
            SyncAttachmentRequest("ab".repeat(32)),
            assertIs<SyncDecoded.Message>(SyncFormat.decode(asked)).message,
        )
    }
}
