package com.klaver.notes.data.imports

import android.content.ContextWrapper
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.getNoteTypeFromUrl
import com.klaver.notes.data.model.isNoteUrl
import com.klaver.notes.shared.model.PageDuplicates
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.textsByPage
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * The notes of the app that notes being restored or imported duplicate: the check for duplicates of
 * the restore of a backup and of every import, shared by both (BUG-10-02).
 *
 * A note duplicates a note of the app only if all of its contents are the same: type, title, text,
 * spans, items (text, checked, started, child, place in the list), labels, color, folder, pin,
 * reminders, and attachments (images, files and recordings, compared by the contents of their
 * files: their names change at each restore), and the pages of a document ([PageDuplicates]: their
 * files by their contents, the text read from each page). Only the date of creation and of change,
 * the view mode and the ids are left out, as is the id of the note a link points to (it changes at
 * each restore, see [contentKey]). When in doubt (a file missing or unreadable), the note is not a
 * duplicate: a duplicate kept costs a note to delete, a note taken for a duplicate is lost.
 *
 * The notes are compared to the notes of the app as they were before the import ([load]), never to
 * the notes the import has just added: two notes the same in the backup are both restored. Each
 * note of the app is the duplicate of one imported note at most ([claim]): a backup restored again
 * adds nothing, and the notes the same in it are all restored when the app has fewer of them.
 *
 * The notes of the app are indexed by a hash of their contents ([load]): a note to import is
 * compared only to the notes with the same hash, then with all their contents (no O(n²)).
 */
class DuplicateNotes(
    private val dao: BaseNoteDao,
    private val attachmentFile: (subFolder: String, name: String) -> File?,
) {

    /** Hash of the contents -> ids of the notes of the app not yet taken by [claim]. */
    private var unclaimed: HashMap<String, ArrayDeque<Long>>? = null

    /**
     * Indexes the notes of the app as they are now. Called before the first note is added, else at
     * the first [claim].
     */
    fun load() {
        if (unclaimed != null) return
        val ids = dao.getAllIds().sorted()
        val index = HashMap<String, ArrayDeque<Long>>(ids.size)
        // By parts: never all the notes of the app in memory at once
        ids.chunked(LOAD_CHUNK).forEach { chunk ->
            dao.getByIds(chunk.toLongArray())
                .sortedBy { it.id }
                .forEach { note ->
                    index.getOrPut(contentKey(note).hash()) { ArrayDeque() }.addLast(note.id)
                }
        }
        unclaimed = index
    }

    /**
     * The id of a note of the app, as it was at [load], with the same contents as [note], `null` if
     * there is none left. The note returned is taken: it is the duplicate of no other note.
     */
    fun claim(note: BaseNote): Long? {
        load()
        val key = contentKey(note)
        val candidates = unclaimed!![key.hash()] ?: return null
        val iterator = candidates.iterator()
        while (iterator.hasNext()) {
            // Read again: the note may have changed since, or have been deleted
            val existing = dao.get(iterator.next())
            if (existing == null) {
                iterator.remove()
                continue
            }
            if (contentKey(existing) == key && sameAttachmentFiles(existing, note)) {
                iterator.remove()
                return existing.id
            }
        }
        return null
    }

    /**
     * All the contents of [note] compared, in a text without ambiguity (JSON). The attachments by
     * their original names, types and sizes, their names on the device left out: [claim] then
     * compares the contents of their files.
     */
    private fun contentKey(note: BaseNote): String =
        JSONArray()
            .put(note.type.name)
            .put(note.folder.name)
            .put(note.color)
            .put(note.pinned)
            .put(note.isPinnedToStatus)
            .put(note.hidden)
            .put(note.title)
            .put(note.body)
            .put(JSONArray(note.labels.sorted()))
            .put(
                JSONArray().apply {
                    note.spans.forEach { span ->
                        put(
                            JSONArray()
                                .put(span.start)
                                .put(span.end)
                                .put(span.bold)
                                .put(span.italic)
                                .put(span.monospace)
                                .put(span.strikethrough)
                                .put(span.link)
                                .put(span.linkData?.linkKey() ?: JSONObject.NULL)
                        )
                    }
                }
            )
            .put(
                JSONArray().apply {
                    val ranks = note.items.orderRanks()
                    note.items.forEachIndexed { index, item ->
                        put(
                            JSONArray()
                                .put(item.body)
                                .put(item.checked)
                                .put(item.isChild)
                                .put(ranks[index] ?: JSONObject.NULL)
                                .put(item.checkedTimestamp ?: JSONObject.NULL)
                                .put(item.startedTimestamp ?: JSONObject.NULL)
                        )
                    }
                }
            )
            .put(
                JSONArray().apply {
                    note.images.forEach {
                        put(
                            attachmentKey(
                                it.originalName,
                                it.mimeType,
                                SUBFOLDER_IMAGES,
                                it.localName,
                            )
                        )
                    }
                }
            )
            .put(
                JSONArray().apply {
                    note.files.forEach {
                        put(
                            attachmentKey(
                                it.originalName,
                                it.mimeType,
                                SUBFOLDER_FILES,
                                it.localName,
                            )
                        )
                    }
                }
            )
            .put(
                JSONArray().apply {
                    note.audios.forEach {
                        put(
                            JSONArray()
                                .put(it.duration ?: JSONObject.NULL)
                                .put(sizeOf(SUBFOLDER_AUDIOS, it.name))
                        )
                    }
                }
            )
            // The pages of a document, the names of their files left out (PageDuplicates)
            .put(PageDuplicates.key(note.pages) { kind, name -> sizeOf(kind.subFolder, name) })
            .put(
                JSONArray().apply {
                    note.reminders.forEach { reminder ->
                        put(
                            JSONArray()
                                .put(reminder.dateTime.time)
                                .put(
                                    reminder.repetition?.let {
                                        JSONArray()
                                            .put(it.value)
                                            .put(it.unit.name)
                                            .put(it.occurrence ?: JSONObject.NULL)
                                            .put(it.dayOfWeek ?: JSONObject.NULL)
                                    } ?: JSONObject.NULL
                                )
                        )
                    }
                }
            )
            .toString()

    /**
     * The place each item has in its list, by its [ListItem.order]: its rank among the orders of
     * the list, not the number itself. The same list is saved with other numbers by another
     * version, or by the Linux app (a backup made there numbers the items from 0): 1, 2, 3 and 0,
     * 1, 2 are the same order.
     */
    private fun List<ListItem>.orderRanks(): List<Int?> {
        val orders = mapNotNull { it.order }.distinct().sorted()
        return map { item -> item.order?.let { orders.binarySearch(it) } }
    }

    private fun attachmentKey(
        originalName: String,
        mimeType: String,
        subFolder: String,
        name: String,
    ) = JSONArray().put(originalName).put(mimeType).put(sizeOf(subFolder, name))

    /** The size of the file of an attachment, -1 if it has none. */
    private fun sizeOf(subFolder: String, name: String): Long =
        attachmentFile(subFolder, name)?.takeIf { it.isFile }?.length() ?: -1

    /**
     * A link to a note: the id of the note changes at each restore (remapped to the note restored),
     * only the type of the note is compared.
     */
    private fun String.linkKey(): String =
        if (isNoteUrl()) {
            try {
                "note:${getNoteTypeFromUrl().name}"
            } catch (_: IllegalArgumentException) {
                this
            }
        } else this

    /** Whether the attachments of [a] and of [b], in the same order, have the same files. */
    private fun sameAttachmentFiles(a: BaseNote, b: BaseNote): Boolean {
        return a.images.size == b.images.size &&
            a.files.size == b.files.size &&
            a.audios.size == b.audios.size &&
            a.images.indices.all {
                sameFile(SUBFOLDER_IMAGES, a.images[it].localName, b.images[it].localName)
            } &&
            a.files.indices.all {
                sameFile(SUBFOLDER_FILES, a.files[it].localName, b.files[it].localName)
            } &&
            a.audios.indices.all {
                sameFile(SUBFOLDER_AUDIOS, a.audios[it].name, b.audios[it].name)
            } &&
            PageDuplicates.sameFiles(
                a.pages,
                b.pages,
                { kind, one, other -> sameFile(kind.subFolder, one, other) },
                { pages -> pages.textsByPage(::readText) },
            )
    }

    /** The file of the text of a page, `null` if it is missing or can't be read. */
    private fun readText(name: String): PageTextFile? =
        try {
            attachmentFile(SUBFOLDER_FILES, name)
                ?.takeIf { it.isFile }
                ?.let { PageTextFile.decode(it.readText()) }
        } catch (_: IOException) {
            null
        }

    private val AttachmentKind.subFolder: String
        get() =
            when (this) {
                AttachmentKind.IMAGE -> SUBFOLDER_IMAGES
                AttachmentKind.FILE -> SUBFOLDER_FILES
                AttachmentKind.AUDIO -> SUBFOLDER_AUDIOS
            }

    /** Whether the files [a] and [b] have the same contents; `false` if one can't be read. */
    private fun sameFile(subFolder: String, a: String, b: String): Boolean {
        val fileA = attachmentFile(subFolder, a)?.takeIf { it.isFile } ?: return false
        val fileB = attachmentFile(subFolder, b)?.takeIf { it.isFile } ?: return false
        if (fileA.length() != fileB.length()) return false
        return try {
            fileA.inputStream().use { streamA ->
                fileB.inputStream().use { streamB -> sameContents(streamA, streamB) }
            }
        } catch (_: IOException) {
            false
        }
    }

    private fun sameContents(a: InputStream, b: InputStream): Boolean {
        val bufferA = ByteArray(BUFFER_SIZE)
        val bufferB = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = a.readNBytes(bufferA, 0, BUFFER_SIZE)
            if (b.readNBytes(bufferB, 0, BUFFER_SIZE) != read) return false
            if (read == 0) return true
            if (!bufferA.equalsUpTo(bufferB, read)) return false
        }
    }

    private fun ByteArray.equalsUpTo(other: ByteArray, count: Int): Boolean {
        for (i in 0 until count) if (this[i] != other[i]) return false
        return true
    }

    private fun String.hash(): String =
        MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString("") {
            "%02x".format(it)
        }

    companion object {
        private const val LOAD_CHUNK = 200
        private const val BUFFER_SIZE = 64 * 1024
    }
}

/** The check for duplicates of [dao], the files of the attachments in the folders of the app. */
fun ContextWrapper.duplicateNotes(dao: BaseNoteDao) =
    DuplicateNotes(dao) { subFolder, name -> resolveAttachmentFile(subFolder, name) }
