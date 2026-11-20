package com.klaver.notes.data.sync

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Color
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.toColorString
import com.klaver.notes.data.model.toDarkColorString
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.splitByChecked
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.shared.merge.MergeAction
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.shared.model.MAX_NOTE_TEXT_LENGTH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncChanges
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.shared.sync.SyncNoteChange
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import java.util.Date
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The notes of the app as the module shared knows them ([toNote], [toBaseNote]): what the
 * synchronisation exchanges and merges is the note of the database, nothing lost and nothing added,
 * and the enumerations and the colours of both sides are the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class SharedModelsTest {

    private fun item(
        body: String,
        order: Int?,
        checked: Boolean = false,
        isChild: Boolean = false,
        checkedTimestamp: Long? = if (checked) 1_000L + (order ?: 0) else null,
        collapsed: Boolean = false,
        startedTimestamp: Long? = null,
    ) =
        ListItem(
            body,
            checked,
            isChild,
            order,
            mutableListOf(),
            -1,
            checkedTimestamp,
            collapsed,
            startedTimestamp,
        )

    private val textNote =
        BaseNote(
            id = 42,
            type = Type.NOTE,
            folder = Folder.ARCHIVED,
            color = "#FAAFA9",
            title = "Trip \"to\" Lyon 😀",
            pinned = true,
            timestamp = 1_700_000_000_000,
            modifiedTimestamp = 1_700_000_100_000,
            labels = listOf("Travel", "Été"),
            body = "Book the train\nPack the bags\u0000",
            spans =
                listOf(
                    SpanRepresentation(0, 4, bold = true, italic = true),
                    SpanRepresentation(5, 8, link = true, linkData = "https://example.org"),
                    SpanRepresentation(9, 14, monospace = true, strikethrough = true),
                ),
            items = emptyList(),
            images = listOf(FileAttachment("a.jpg", "Photo.jpg", "image/jpeg")),
            files = listOf(FileAttachment("b.pdf", "Ticket.pdf", "application/pdf")),
            audios = listOf(Audio("c.m4a", null, 5), Audio("d.m4a", 1200, 6)),
            reminders =
                listOf(
                    Reminder(1, Date(1_800_000_000_000), null, isNotificationVisible = true),
                    Reminder(
                        2,
                        Date(1_800_000_000_001),
                        Repetition(2, RepetitionTimeUnit.MONTHS, -1, 3),
                    ),
                ),
            viewMode = NoteViewMode.READ_ONLY,
            isPinnedToStatus = true,
            hidden = true,
        )

    private val listNote =
        textNote.copy(
            id = 43,
            type = Type.LIST,
            body = "",
            spans = emptyList(),
            items =
                listOf(
                    item("Kitchen", 0, collapsed = true),
                    item("Sink", 1, checked = true, isChild = true, startedTimestamp = 700),
                    item("Oven", 2, isChild = true, startedTimestamp = 800),
                    item("Garage", 3),
                ),
        )

    @Test
    fun `a note comes back as it was`() {
        for (note in listOf(textNote, listNote)) {
            val back = note.toNote().toBaseNote(existing = note)
            assertEquals(note, back)
            assertEquals(note.id, back.id)
            assertEquals(note.modifiedTimestamp, back.modifiedTimestamp)
            assertEquals(note.items.map { it.order }, back.items.map { it.order })
            assertTrue(back.reminders[0].isNotificationVisible)
        }
    }

    @Test
    fun `what belongs to the device is not in the shared note`() {
        val shared = textNote.toNote()
        // The same note on another device, with another id and its own state
        val elsewhere =
            textNote.copy(
                id = 7,
                isPinnedToStatus = false,
                reminders = textNote.reminders.map { it.copy(isNotificationVisible = false) },
            )
        assertEquals(shared, elsewhere.toNote())
        // A note received is a new note, without the state of another device
        val received = shared.toBaseNote()
        assertEquals(0L, received.id)
        assertFalse(received.isPinnedToStatus)
        assertTrue(received.reminders.none { it.isNotificationVisible })
        // Over a note of this device, it keeps the id and the state of this device
        val over =
            shared
                .copy(title = "Changed")
                .toBaseNote(existing = elsewhere.copy(isPinnedToStatus = true))
        assertEquals(7L, over.id)
        assertTrue(over.isPinnedToStatus)
        assertEquals("Changed", over.title)
    }

    @Test
    fun `a shared note survives the exchange format`() {
        val shared = listNote.toNote()
        val message =
            SyncChanges(notes = listOf(SyncNoteChange("0123456789abcdef", 3, shared)), upTo = 3)
        val decoded = SyncFormat.decode(SyncFormat.encode(message)) as SyncDecoded.Message
        val received = (decoded.message as SyncChanges).notes.single().note
        assertEquals(listNote, received.toBaseNote(existing = listNote))
    }

    @Test
    fun `items are exchanged in the order of the list wherever the checked ones are kept`() {
        // As the editor saves them with "checked items at the bottom": the checked task last,
        // its order telling where it is in the list
        val saved =
            listNote.copy(
                items =
                    listOf(
                        item("Kitchen", 0),
                        item("Sink", 1, checked = true, isChild = true),
                        item("Garage", 4),
                        item("Garden", 2, checked = true),
                        item("Lawn", 3, checked = true, isChild = true),
                    )
            )
        val shared = saved.toNote()
        assertEquals(
            listOf("Kitchen", "Sink", "Garden", "Lawn", "Garage"),
            shared.items.map { it.body },
        )
        assertEquals(listOf(false, true, false, true, false), shared.items.map { it.isChild })
        // The same list saved without the setting is the same shared note
        val inOrder = saved.copy(items = saved.items.sortedBy { it.order })
        assertEquals(shared, inOrder.toNote())

        // Back with the setting: as the editor saved it; without: in the order of the list
        assertEquals(saved.items, shared.toBaseNote(saved, ListItemSort.AUTO_SORT_BY_CHECKED).items)
        assertEquals(inOrder.items, shared.toBaseNote(saved, ListItemSort.NO_AUTO_SORT).items)
        assertEquals(
            saved.items.map { it.order },
            shared.toBaseNote(saved, ListItemSort.AUTO_SORT_BY_CHECKED).items.map { it.order },
        )
    }

    @Test
    fun `items with orders an older version left are exchanged as the editor shows them`() {
        val noOrders =
            listNote.copy(
                items = listOf(item("A", null), item("B", null, isChild = true), item("C", null))
            )
        assertEquals(listOf("A", "B", "C"), noOrders.toNote().items.map { it.body })
        val sameOrders = listNote.copy(items = listOf(item("A", 1), item("B", 1), item("C", 0)))
        assertEquals(listOf("A", "B", "C"), sameOrders.toNote().items.map { it.body })
        // A subtask without a task before it is a task, as in the editor
        val orphan =
            listNote.copy(
                items = listOf(item("A", 0, isChild = true), item("B", 1, isChild = true))
            )
        assertEquals(listOf(NoteItem("A"), NoteItem("B", isChild = true)), orphan.toNote().items)
    }

    @Test
    fun `random lists are laid out as the editor lays them out`() {
        val random = Random(4)
        repeat(300) {
            // A list in the order of the user, as the editor holds it once opened
            val items = ArrayList<ListItem>()
            repeat(random.nextInt(0, 9)) { index ->
                val isChild = index > 0 && random.nextInt(3) == 0
                val parentChecked = items.lastOrNull { !it.isChild }?.checked == true
                val checked = (isChild && parentChecked) || random.nextBoolean()
                items.add(item("item $index", index, checked = checked, isChild = isChild))
            }
            // A checked task has only checked subtasks (the editor unchecks it otherwise)
            val opened = items.init(resetIds = true)
            val (checked, unchecked) = opened.splitByChecked()
            val saved = listNote.copy(items = unchecked + checked.sortedBy { it.order })
            val shared = saved.toNote()
            assertEquals(opened.sortedBy { it.order }.map { it.body }, shared.items.map { it.body })
            val back = shared.toBaseNote(saved, ListItemSort.AUTO_SORT_BY_CHECKED)
            assertEquals(
                saved.items.map { it.body to it.order },
                back.items.map { it.body to it.order },
            )
            assertEquals(saved.items, back.items)
        }
    }

    @Test
    fun `enumerations and colours are the same on both sides`() {
        assertEquals(Type.entries.map { it.name }, NoteType.entries.map { it.name })
        assertEquals(Folder.entries.map { it.name }, NoteFolder.entries.map { it.name })
        assertEquals(
            NoteViewMode.entries.map { it.name },
            com.klaver.notes.shared.model.NoteViewMode.entries.map { it.name },
        )
        assertEquals(
            RepetitionTimeUnit.entries.map { it.name },
            RepetitionUnit.entries.map { it.name },
        )
        assertEquals(Color.entries.map { it.name }, NoteColor.entries.map { it.name })
        for (color in Color.entries) {
            val shared = NoteColor.valueOf(color.name)
            assertEquals(color.toColorString(), shared.light)
            assertEquals(color.toDarkColorString(), shared.dark)
        }
        assertEquals(BaseNote.COLOR_DEFAULT, Note.COLOR_DEFAULT)
        assertEquals(SUBFOLDER_IMAGES, AttachmentKind.IMAGE.subfolder)
        assertEquals(SUBFOLDER_FILES, AttachmentKind.FILE.subfolder)
        assertEquals(SUBFOLDER_AUDIOS, AttachmentKind.AUDIO.subfolder)
        // The longest text the editor of the PC keeps is the one of this app
        assertEquals(BaseNoteDao.MAX_BODY_CHAR_LENGTH, MAX_NOTE_TEXT_LENGTH)
    }

    @Test
    fun `labels`() {
        val label = Label("Travel", 3)
        assertEquals("Travel", label.toNoteLabel().toLabel().value)
        assertEquals(3, label.toNoteLabel().toLabel().order)
        assertEquals(
            SyncLabel("0123456789abcdef", "Travel", 3),
            label.toSyncLabel("0123456789abcdef"),
        )
    }

    @Test
    fun `a note changed on the phone and on another device is merged into a note of the app`() {
        val base = listNote.toNote()
        // On the phone: "Oven" checked; on the PC: an item added and the title changed
        val phone =
            listNote.copy(
                items =
                    listNote.items.map {
                        if (it.body == "Oven") item("Oven", 2, checked = true, isChild = true)
                        else it
                    },
                modifiedTimestamp = listNote.modifiedTimestamp + 1,
            )
        val pc =
            base.copy(
                title = "Chores",
                items = base.items + NoteItem("Attic"),
                modifiedTimestamp = base.modifiedTimestamp + 2,
            )
        val merge = mergeNote("0123456789abcdef", base, phone.toNote(), false, pc)
        assertEquals(MergeAction.WRITE, merge.local)
        assertTrue(merge.sendBack)
        val merged = merge.note!!.toBaseNote(phone, ListItemSort.NO_AUTO_SORT)
        assertEquals(43L, merged.id)
        assertEquals("Chores", merged.title)
        assertEquals(
            listOf("Kitchen", "Sink", "Oven", "Garage", "Attic"),
            merged.items.map { it.body },
        )
        assertEquals(listOf(false, true, true, false, false), merged.items.map { it.checked })
        assertEquals(listOf(0, 1, 2, 3, 4), merged.items.map { it.order })
        assertTrue(merged.isPinnedToStatus)
    }

    private fun Random.text(): String =
        List(nextInt(0, 4)) {
                listOf(
                        "Plain",
                        "Accents éèàù",
                        "Emoji 😀",
                        "Quote \" and \\",
                        "Line\nbreak",
                        "NUL \u0000",
                        "日本語",
                    )
                    .random(this)
            }
            .joinToString(" ")

    private fun Random.sharedNote(): Note {
        val list = nextBoolean()
        val body = if (list) "" else text()
        return Note(
            type = if (list) NoteType.LIST else NoteType.NOTE,
            folder = NoteFolder.entries.random(this),
            color = listOf(Note.COLOR_DEFAULT, "#FAAFA9", "#80123456").random(this),
            title = text(),
            pinned = nextBoolean(),
            timestamp = nextLong(0, 2_000_000_000_000),
            modifiedTimestamp = nextLong(0, 2_000_000_000_000),
            labels = List(nextInt(0, 3)) { "Label $it ${text()}" }.distinct(),
            body = body,
            spans =
                if (body.isEmpty()) emptyList()
                else
                    List(nextInt(0, 3)) {
                        val start = nextInt(body.length)
                        val link = nextBoolean()
                        NoteSpan(
                            start,
                            nextInt(start + 1, body.length + 1),
                            bold = nextBoolean(),
                            link = link,
                            linkData = if (link) "https://example.org/$it" else null,
                            italic = nextBoolean(),
                            monospace = nextBoolean(),
                            strikethrough = nextBoolean(),
                        )
                    },
            items =
                if (!list) emptyList()
                else
                    List(nextInt(0, 8)) { index ->
                        val checked = nextBoolean()
                        NoteItem(
                            "item $index ${text()}",
                            checked = checked,
                            isChild = index > 0 && nextInt(3) == 0,
                            checkedTimestamp = if (checked) nextLong(1, 5_000) else null,
                            collapsed = nextInt(4) == 0,
                            startedTimestamp = if (nextInt(3) == 0) nextLong(0, 5_000) else null,
                        )
                    },
            images =
                List(nextInt(0, 2)) { NoteFile("image$it.jpg", "Photo $it.jpg", "image/jpeg") },
            files = List(nextInt(0, 2)) { NoteFile("file$it.pdf", text(), "application/pdf") },
            audios =
                List(nextInt(0, 2)) {
                    NoteAudio(
                        "audio$it.m4a",
                        if (nextBoolean()) nextLong(1, 9_000) else null,
                        nextLong(1, 9_000),
                    )
                },
            reminders =
                List(nextInt(0, 3)) {
                    NoteReminder(
                        it + 1L,
                        nextLong(0, 2_000_000_000_000),
                        if (nextBoolean())
                            NoteRepetition(nextInt(1, 9), RepetitionUnit.entries.random(this))
                        else null,
                    )
                },
            viewMode = com.klaver.notes.shared.model.NoteViewMode.entries.random(this),
            hidden = nextBoolean(),
        )
    }

    @Test
    fun `a note received is read back from the database as it was received`() = runBlocking {
        val application: Application = ApplicationProvider.getApplicationContext()
        val database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        try {
            val sync = database.getSyncDao()
            val random = Random(8)
            repeat(150) { index ->
                val id = "0123456789abcdef%04d".format(index)
                val note = random.sharedNote()
                val sorting = ListItemSort.entries.random(random)
                // Received from another device, written as the synchronisation writes it
                database.applyRemoteChanges("pc") {
                    sync.upsertNoteBySyncId(id, note.toBaseNote(sorting = sorting))
                }
                val read = sync.getNoteBySyncId(id)!!
                assertEquals("note $index ($sorting)", note, read.toNote())
                // Written again over itself: the same note, and no change to send back
                val revision = sync.getRevision()
                database.applyRemoteChanges("pc") {
                    sync.upsertNoteBySyncId(id, read.toNote().toBaseNote(read, sorting))
                }
                assertEquals(revision, sync.getRevision())
            }
        } finally {
            database.close()
        }
    }
}
