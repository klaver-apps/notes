package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.hasPdf
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The set of notes of the trials: complete, valid, and always the same. */
class SampleDataTest {
    private val data = TestDataDir("notes-sample-test")
    private val storage = data.open()

    @After
    fun cleanUp() {
        storage.close()
        data.delete()
    }

    private fun titles(query: NoteQuery) =
        storage.database.readBlocking { notes(query) }.map { it.note.title }

    @Test
    fun theSetHasEveryKindOfNote() {
        assertEquals(23, SampleData.fill(storage))
        val all = storage.database.readBlocking { allNotes() }.map { it.note }

        assertEquals(23, all.size)
        assertEquals(14, titles(NoteQuery()).size)
        // The pinned notes first, the last created first
        assertEquals(
            listOf("Courses de la semaine", "Réunion d'équipe", ""),
            titles(NoteQuery()).take(3),
        )
        assertEquals(2, titles(NoteQuery(folders = setOf(NoteFolder.ARCHIVED))).size)
        assertEquals(2, titles(NoteQuery(folders = setOf(NoteFolder.DELETED))).size)
        assertEquals(
            listOf("Idées de cadeaux", "Carnet de santé de Moka", "Codes de la maison"),
            titles(NoteQuery(hidden = true)),
        )
        assertEquals(
            NoteFolder.entries.toSet(),
            storage.database.readBlocking { foldersOfHiddenNotes() },
        )
        assertTrue(
            all.any {
                it.type == NoteType.LIST && it.items.any { item -> item.isChild && item.checked }
            }
        )
        assertTrue(all.any { it.items.any { item -> item.collapsed } })
        assertTrue(all.any { it.type == NoteType.LIST && it.items.isEmpty() })
        assertTrue(all.any { it.title.isEmpty() })
        assertTrue(all.any { it.reminders.any { reminder -> reminder.repetition != null } })
        assertTrue(all.any { it.body.lines().size >= 40 })
        // The documents (sous-étape 17 of archive/document-scanning): image pages with their text,
        // an imported PDF and a page after it, a hidden one; their files are all here and the
        // text of their pages is searched
        val documents = all.filter { it.type == NoteType.DOCUMENT }
        assertEquals(3, documents.size)
        assertTrue(documents.any { it.hidden })
        assertTrue(documents.any { it.hasPdf && it.pages.size == 2 })
        for (document in documents) {
            for ((kind, name) in document.attachmentKeys()) {
                assertTrue(name, storage.attachments.exists(kind, name))
            }
        }
        assertEquals(listOf("Bail de l'appartement"), titles(NoteQuery(keyword = "garantie")))
        assertEquals(listOf("Contrat d'assurance"), titles(NoteQuery(keyword = "Exclusions")))
        assertTrue(all.map { it.color }.toSet().size >= 8)
        // The formatting is on the text it names
        val meeting = all.single { it.title == "Réunion d'équipe" }
        assertEquals(5, meeting.spans.size)
        assertTrue(
            meeting.spans.all {
                it.start >= 0 && it.end <= meeting.body.length && it.start < it.end
            }
        )
        val link = meeting.spans.single { it.link }
        assertEquals(link.linkData, meeting.body.substring(link.start, link.end))
        assertEquals(
            "Ordre du jour",
            meeting.body.substring(meeting.spans[0].start, meeting.spans[0].end),
        )

        // Labels in their order, one without note, one with a "/"
        assertEquals(SampleData.labels, storage.database.readBlocking { labels() }.map { it.value })
        assertEquals(
            listOf("Travaux du jardin", "Bivouac : matériel", "Déclaration d'impôts 2025"),
            titles(NoteQuery.ofLabel(SampleData.LABEL_HOME)),
        )
        assertTrue(titles(NoteQuery.ofLabel(SampleData.LABEL_UNUSED)).isEmpty())
        assertEquals(listOf("Courses de la semaine"), titles(NoteQuery(keyword = "LENTILLES")))
        assertEquals(
            listOf("Rendez-vous dentiste"),
            storage.database.readBlocking { notesWithReminders() }.map { it.note.title },
        )
        // A note deleted for good left its trace
        assertNotNull(storage.database.readBlocking { deletedNote(SampleData.deletedNoteId) })
    }

    @Test
    fun everyFileNamedByANoteIsThereAndValid() {
        SampleData.fill(storage)
        val referenced = storage.database.readBlocking { referencedAttachments() }

        assertEquals(SampleData.files.map { it.kind to it.name }.toSet(), referenced)
        for ((kind, name) in referenced) {
            val info = storage.attachments.info(kind, name)!!
            assertTrue(name, info.size > 0)
            assertEquals(info, storage.attachments.find(info.sha256))
        }
        for (name in
            listOf(SampleData.IMAGE_BEACH, SampleData.IMAGE_PHOTO, SampleData.IMAGE_HIDDEN)) {
            val image =
                ImageIO.read(
                    ByteArrayInputStream(storage.attachments.readBytes(AttachmentKind.IMAGE, name))
                )
            assertTrue(name, image.width >= 320 && image.height >= 320)
        }
        val audio = storage.attachments.readBytes(AttachmentKind.AUDIO, SampleData.AUDIO_MEMO)
        assertEquals("RIFF", String(audio, 0, 4, Charsets.US_ASCII))
        assertEquals(44 + 2 * 8000 * 2, audio.size)
        val pdf =
            String(
                storage.attachments.readBytes(AttachmentKind.FILE, SampleData.FILE_PDF),
                Charsets.US_ASCII,
            )
        assertTrue(pdf.startsWith("%PDF-1.4") && pdf.trimEnd().endsWith("%%EOF"))
        // Nothing of it in clear on the disk, the hidden notes no more than the others
        assertFalse(containsPlainText(data.dir, "Codes de la maison"))
        assertFalse(containsPlainText(data.dir, "Liste du matériel"))
        assertFalse(containsPlainText(data.dir, "%PDF-1.4"))
    }

    @Test
    fun theSetIsAlwaysTheSame() {
        SampleData.fill(storage)
        val notes = storage.database.readBlocking { allNotes() }.map { it.id to it.note }
        val files = storage.database.readBlocking { attachments() }
        val labels = storage.database.readBlocking { labels() }.map { it.toSyncLabel() }
        val revision = storage.database.readBlocking { revision() }

        // Written again over itself: no change
        SampleData.fill(storage)
        assertEquals(notes, storage.database.readBlocking { allNotes() }.map { it.id to it.note })
        assertEquals(revision + 2, storage.database.readBlocking { revision() })

        val other = TestDataDir("notes-sample-other")
        try {
            other.open().use { second ->
                SampleData.fill(second)
                assertEquals(
                    notes,
                    second.database.readBlocking { allNotes() }.map { it.id to it.note },
                )
                assertEquals(files, second.database.readBlocking { attachments() })
                assertEquals(
                    labels,
                    second.database.readBlocking { labels() }.map { it.toSyncLabel() },
                )
            }
        } finally {
            other.delete()
        }
        assertEquals(SampleData.noteId(1), notes.first().first)
        assertTrue(notes.all { it.first.isSyncId() })
        // Dates counted from the "now" of the set, whatever the day of the trial
        assertTrue(notes.all { it.second.timestamp <= SampleData.NOW })
    }
}
