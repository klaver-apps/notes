package com.klaver.notes.utils

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ColorString
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NoteSplitUtilsDbTest {

    private lateinit var db: NotesDatabase
    private lateinit var dao: BaseNoteDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = db.getBaseNoteDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun base(body: String, spans: List<SpanRepresentation> = emptyList()): BaseNote =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = "DEFAULT" as ColorString,
            title = "T",
            pinned = false,
            timestamp = 0L,
            modifiedTimestamp = 0L,
            labels = emptyList(),
            body = body,
            spans = spans,
            items = emptyList<ListItem>(),
            images = emptyList<FileAttachment>(),
            files = emptyList<FileAttachment>(),
            audios = emptyList(),
            reminders = emptyList<Reminder>(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun splitAndInsertForImport_insertsTwoParts_andAddsLinkSpan() = runBlocking {
        val overBy = 25
        val body = "x".repeat(MAX_BODY_CHAR_LENGTH + overBy)
        val original = base(body)

        val (firstId, inserted) = NoteSplitUtils.splitAndInsertForImport(original, dao)

        // We expect two parts inserted
        assertEquals(2, inserted.size)

        // Load all notes and sort by id
        val notes = dao.getAll().sortedBy { it.id }
        assertEquals(2, notes.size)
        val finalPart = notes[0]
        val firstPart = notes[1]

        // First part body must end with the link text and have length == MAX
        assertTrue(firstPart.body.endsWith(NoteSplitUtils.LINK_TEXT))
        assertEquals(MAX_BODY_CHAR_LENGTH, firstPart.body.length)

        // Final part must not contain link text and be <= MAX
        assertFalse(finalPart.body.endsWith(NoteSplitUtils.LINK_TEXT))
        assertTrue(finalPart.body.length <= MAX_BODY_CHAR_LENGTH)

        // Link span should point to the id of the next (final) part
        val linkSpan = firstPart.spans.firstOrNull { it.link }
        assertTrue(linkSpan != null)
        val expectedUrl = finalPart.id.createNoteUrl(Type.NOTE)
        assertEquals(expectedUrl, linkSpan!!.linkData)

        // Link span position should map to "\n\nOpen next part" located at end
        val linkTextOnly = "Open next part"
        val linkStartExpected = firstPart.body.length - linkTextOnly.length
        val linkEndExpected = firstPart.body.length
        assertEquals(linkStartExpected, linkSpan.start)
        assertEquals(linkEndExpected, linkSpan.end)

        // Returned firstId should correspond to the first part's id (the one with link)
        assertEquals(firstPart.id, firstId)
    }

    private fun withAttachments(note: BaseNote) =
        note.copy(
            images = listOf(FileAttachment("image.jpg", "image.jpg", "image/jpeg")),
            files = listOf(FileAttachment("file.pdf", "file.pdf", "application/pdf")),
            audios = listOf(Audio("audio.m4a", 1000L, 0L)),
            reminders = listOf(Reminder(1, java.util.Date(), null)),
            isPinnedToStatus = true,
        )

    /** BUG-2-01: the parts sharing the files of the attachments, deleting one deleted them. */
    @Test
    fun splitAndInsertForImport_keepsTheAttachmentsInTheFirstPartOnly() = runBlocking {
        val original = withAttachments(base("x".repeat(2 * MAX_BODY_CHAR_LENGTH + 10)))

        val (firstId, _) = NoteSplitUtils.splitAndInsertForImport(original, dao)

        val notes = dao.getAll()
        assertEquals(3, notes.size)
        notes.forEach { note ->
            if (note.id == firstId) {
                assertEquals(original.images, note.images)
                assertEquals(original.files, note.files)
                assertEquals(original.audios, note.audios)
                assertEquals(original.reminders, note.reminders)
                assertTrue(note.isPinnedToStatus)
            } else {
                assertTrue(note.images.isEmpty() && note.files.isEmpty() && note.audios.isEmpty())
                assertTrue(note.reminders.isEmpty())
                assertFalse(note.isPinnedToStatus)
            }
        }
    }

    @Test
    fun splitOversizedExistingNoteForMigration_keepsTheAttachmentsInTheFirstPartOnly() =
        runBlocking {
            val inserted = withAttachments(base("x".repeat(2 * MAX_BODY_CHAR_LENGTH + 10)))
            val original = inserted.copy(id = dao.insert(inserted))

            assertEquals(2, NoteSplitUtils.splitOversizedExistingNoteForMigration(original, dao))

            val notes = dao.getAll()
            assertEquals(3, notes.size)
            notes.forEach { note ->
                if (note.id == original.id) {
                    assertEquals(original.images, note.images)
                    assertEquals(original.files, note.files)
                    assertEquals(original.audios, note.audios)
                    assertEquals(original.reminders, note.reminders)
                } else {
                    assertTrue(
                        note.images.isEmpty() && note.files.isEmpty() && note.audios.isEmpty()
                    )
                    assertTrue(note.reminders.isEmpty())
                    assertFalse(note.isPinnedToStatus)
                }
            }
        }
}
