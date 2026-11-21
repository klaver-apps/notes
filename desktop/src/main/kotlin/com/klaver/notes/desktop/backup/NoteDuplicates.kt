package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.PageDuplicates
import com.klaver.notes.shared.model.textsByPage
import com.klaver.notes.shared.sync.AttachmentKind
import java.security.MessageDigest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray

/**
 * The notes of this computer that notes being restored or imported duplicate: the check for
 * duplicates of the restore of a backup and of every import, as Notes Android does it
 * (`DuplicateNotes`).
 *
 * A note duplicates a note of this computer only if all of its contents are the same: type, title,
 * text, formatting, items, labels, colour, folder, pin, hidden or not, reminders, and attachments
 * (compared by the content of their files: their names can change at each restore), and the pages
 * of a document (`PageDuplicates`: their files by their content, the text read from each page).
 * Only the dates of creation and of change, the view mode and the identities are left out, as is
 * the note a link points to (only its type is compared). When in doubt (a file missing), the note
 * is not a duplicate: a duplicate kept costs a note to delete, a note taken for a duplicate is
 * lost.
 *
 * The notes are compared to the notes of this computer as they were before the import ([load]),
 * never to the notes the import has just added: two notes the same in a backup are both restored.
 * Each note of this computer is the duplicate of one imported note at most ([claim]): a backup
 * restored again adds nothing.
 */
class NoteDuplicates(private val storage: NotesStorage) {
    /** Hash of the contents -> the notes of this computer not yet taken by [claim]. */
    private var unclaimed: HashMap<String, ArrayDeque<StoredNote>>? = null

    /** Indexes [notes], the notes of this computer as they are before the first note is added. */
    fun load(notes: List<StoredNote>) {
        if (unclaimed != null) return
        val index = HashMap<String, ArrayDeque<StoredNote>>(notes.size)
        for (stored in notes.sortedBy { it.id }) {
            index.getOrPut(contentKey(stored.note).hash()) { ArrayDeque() }.addLast(stored)
        }
        unclaimed = index
    }

    /**
     * The identity of a note of this computer with the same contents as [note], `null` if there is
     * none left. The note returned is taken: it is the duplicate of no other note.
     */
    fun claim(note: Note): String? {
        val key = contentKey(note)
        val candidates = checkNotNull(unclaimed) { "load() first" }[key.hash()] ?: return null
        val iterator = candidates.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            if (contentKey(existing.note) == key && sameFiles(existing.note, note)) {
                iterator.remove()
                return existing.id
            }
        }
        return null
    }

    /** All the contents of [note] compared, in a text without ambiguity (JSON). */
    private fun contentKey(note: Note): String = buildJsonArray {
        add(note.type.name)
        add(note.folder.name)
        add(note.color)
        add(note.pinned)
        add(note.hidden)
        add(note.title)
        add(note.body)
        addJsonArray { note.labels.sorted().forEach { add(it) } }
        addJsonArray {
            for (span in note.spans) {
                addJsonArray {
                    add(span.start)
                    add(span.end)
                    add(span.bold)
                    add(span.italic)
                    add(span.monospace)
                    add(span.strikethrough)
                    add(span.link)
                    add(span.linkData?.let { JsonPrimitive(it.linkKey()) } ?: JsonNull)
                }
            }
        }
        addJsonArray {
            for (item in note.items) {
                addJsonArray {
                    add(item.body)
                    add(item.checked)
                    add(item.isChild)
                    add(item.checkedTimestamp?.let { JsonPrimitive(it) } ?: JsonNull)
                    add(item.startedTimestamp?.let { JsonPrimitive(it) } ?: JsonNull)
                }
            }
        }
        addJsonArray {
            for (image in note.images) {
                addJsonArray {
                    add(image.originalName)
                    add(image.mimeType)
                    add(sizeOf(AttachmentKind.IMAGE, image.localName))
                }
            }
        }
        addJsonArray {
            for (file in note.files) {
                addJsonArray {
                    add(file.originalName)
                    add(file.mimeType)
                    add(sizeOf(AttachmentKind.FILE, file.localName))
                }
            }
        }
        addJsonArray {
            for (audio in note.audios) {
                addJsonArray {
                    add(audio.duration?.let { JsonPrimitive(it) } ?: JsonNull)
                    add(sizeOf(AttachmentKind.AUDIO, audio.name))
                }
            }
        }
        // The pages of a document, the names of their files left out
        add(PageDuplicates.key(note.pages, ::sizeOf))
        addJsonArray {
            for (reminder in note.reminders) {
                addJsonArray {
                    add(reminder.dateTime)
                    val repetition = reminder.repetition
                    if (repetition == null) add(JsonNull)
                    else
                        addJsonArray {
                            add(repetition.value)
                            add(repetition.unit.name)
                            add(repetition.occurrence?.let { JsonPrimitive(it) } ?: JsonNull)
                            add(repetition.dayOfWeek?.let { JsonPrimitive(it) } ?: JsonNull)
                        }
                }
            }
        }
    }
        .toString()

    private fun info(kind: AttachmentKind, name: String) =
        try {
            storage.attachments.info(kind, name)
        } catch (_: IllegalArgumentException) {
            null
        }

    /** The size of the file of an attachment, -1 if this computer doesn't have it. */
    private fun sizeOf(kind: AttachmentKind, name: String): Long = info(kind, name)?.size ?: -1

    /** A link to a note: its note changes at each restore, only its type is compared. */
    private fun String.linkKey(): String =
        if (startsWith("note://")) "note:${substringAfterLast('/')}" else this

    /** Whether the attachments of [a] and of [b], in the same order, have the same files. */
    private fun sameFiles(a: Note, b: Note): Boolean {
        fun same(kind: AttachmentKind, first: List<String>, second: List<String>) =
            first.size == second.size &&
                first.indices.all { index ->
                    val one = info(kind, first[index])
                    val other = info(kind, second[index])
                    one != null && other != null && one.sha256 == other.sha256
                }
        return same(
            AttachmentKind.IMAGE,
            a.images.map { it.localName },
            b.images.map { it.localName },
        ) &&
            same(AttachmentKind.FILE, a.files.map { it.localName }, b.files.map { it.localName }) &&
            same(AttachmentKind.AUDIO, a.audios.map { it.name }, b.audios.map { it.name }) &&
            PageDuplicates.sameFiles(
                a.pages,
                b.pages,
                { kind, one, other -> same(kind, listOf(one), listOf(other)) },
                { pages -> pages.textsByPage(storage.pageTexts::read) },
            )
    }

    private fun String.hash(): String =
        MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString("") {
            "%02x".format(it)
        }
}
