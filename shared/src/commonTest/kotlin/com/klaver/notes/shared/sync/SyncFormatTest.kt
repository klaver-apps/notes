package com.klaver.notes.shared.sync

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.RepetitionUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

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
            ),
            SyncChanges(upTo = 0),
            SyncAck(12, listOf("0123456789abcdef0123456789abcdef")),
            SyncAttachmentRequest("ab".repeat(32), 4096),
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
        assertEquals("""{"type":"ack","format":2,"since":1,"upTo":5}""", text)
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
            """{"type":"changes","format":7,"since":4,"upTo":3,"notes":[{"id":"0123456789abcdef","note":{"title":"New"}}]}"""
        assertEquals(SyncDecoded.TooNew(7, 4), SyncFormat.decode(newer))
        // Even a kind of message this version doesn't know
        assertEquals(
            SyncDecoded.TooNew(7, 4),
            SyncFormat.decode("""{"type":"presence","format":7,"since":4}"""),
        )
        // The hello of such a device tells before anything is exchanged
        val hello =
            assertIs<SyncDecoded.Message>(
                SyncFormat.decode(
                    """{"type":"hello","format":7,"since":1,"device":"pc","database":"db","version":7,"readableSince":4}"""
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
}
