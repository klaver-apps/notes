package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.textFiles
import java.sql.SQLException

/**
 * The text read from the pages of the documents, for their cards (design P1, sous-étape 17 of
 * `archive/document-scanning`, as `DocumentCardTexts` of Android): the text of a document without a
 * text of its own, shown in grey, and the part of a page a search found. Read in the index of the
 * search (`PageTextIndex`), off the thread of the interface; kept for the next times by the names
 * of the files of the texts (which never change), never for a hidden document.
 */
class DocumentCardTexts(private val database: NotesDatabase, private val capacity: Int = CAPACITY) {
    private val cache =
        object : LinkedHashMap<List<String>, String>(capacity, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<String>, String>?) =
                size > capacity
        }

    /** The text of [note] already read, `null` if it is not known (or the note is hidden). */
    fun peek(note: Note): String? {
        if (note.hidden) return null
        val key = note.pages.textFiles()
        if (key.isEmpty()) return ""
        return synchronized(cache) { cache[key] }
    }

    /**
     * The text read from the pages of [note], page after page (empty when none was read yet). A
     * hidden document is read each time and never kept.
     */
    suspend fun of(note: Note): String {
        val key = note.pages.textFiles()
        if (key.isEmpty()) return ""
        if (!note.hidden)
            synchronized(cache) { cache[key] }
                ?.let {
                    return it
                }
        val text =
            try {
                database
                    .read { key.flatMap { pageTexts(it) }.filter { it.isNotBlank() } }
                    .joinToString("\n")
            } catch (_: IllegalStateException) {
                // The database closed meanwhile (the window goes away): nothing to show
                return ""
            } catch (_: SQLException) {
                return ""
            }
        if (!note.hidden) synchronized(cache) { cache[key] = text }
        return text
    }

    private companion object {
        const val CAPACITY = 200
        const val LOAD_FACTOR = 0.75f
    }
}

/**
 * What the card of a document shows at its top: the file of the first page, an image (the page as
 * shown: processed, else the original) or the first page of a PDF; `null` without pages.
 */
internal data class CardPage(val name: String, val pdf: Boolean)

internal fun List<NotePage>.cardPage(): CardPage? {
    val first = firstOrNull { it.original != null || it.processed != null } ?: return null
    return when (first.kind) {
        NotePageKind.PDF -> first.original?.let { CardPage(it.localName, pdf = true) }
        NotePageKind.IMAGE ->
            (first.processed ?: first.original?.localName)?.let { CardPage(it, pdf = false) }
    }
}
