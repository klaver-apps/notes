package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.readableLines
import com.klaver.notes.shared.model.readableStart
import com.klaver.notes.shared.model.textFiles
import java.sql.SQLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the card of a document shows of the text read from its pages: [all] of it, page after page
 * (a search shows the part that has the word: the search is never filtered), and the start of its
 * [readable] lines, shown otherwise.
 */
data class DocumentCardText(val all: String, val readable: String) {
    companion object {
        /** No page has a text (yet). */
        val NONE = DocumentCardText("", "")
    }
}

/**
 * The text read from the pages of the documents, for their cards (design P1, sous-étape 17 of
 * `archive/document-scanning`, as `DocumentCardTexts` of Android): the text of a document without a
 * text of its own, its readable lines shown in grey, and the part of a page a search found. The
 * whole text is read in the index of the search (`PageTextIndex`), the readable lines in the files
 * of the texts ([readText]: their words tell which lines are readable; `null`, tests of other
 * screens: the index alone, judged on the shape of its lines), off the thread of the interface;
 * kept for the next times by the names of the files of the texts (which never change), never for a
 * hidden document.
 */
class DocumentCardTexts(
    private val database: NotesDatabase,
    private val readText: ((String) -> PageTextFile?)? = null,
    private val capacity: Int = CAPACITY,
) {
    private val cache =
        object : LinkedHashMap<List<String>, DocumentCardText>(capacity, LOAD_FACTOR, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<List<String>, DocumentCardText>?
            ) = size > capacity
        }

    /**
     * The text of [note] already known: [DocumentCardText.NONE] without text, `null` if it is not
     * read yet (or the note is hidden).
     */
    fun peek(note: Note): DocumentCardText? {
        val key = note.pages.textFiles()
        if (key.isEmpty()) return DocumentCardText.NONE
        if (note.hidden) return null
        return synchronized(cache) { cache[key] }
    }

    /**
     * The text read from the pages of [note] ([DocumentCardText.NONE] when none was read yet). A
     * hidden document is read each time and never kept.
     */
    suspend fun of(note: Note): DocumentCardText {
        val key = note.pages.textFiles()
        if (key.isEmpty()) return DocumentCardText.NONE
        if (!note.hidden)
            synchronized(cache) { cache[key] }
                ?.let {
                    return it
                }
        val text =
            try {
                val texts = database.read { key.map { pageTexts(it) } }
                val all = texts.flatten().filter { it.isNotBlank() }.joinToString("\n")
                val readable =
                    withContext(Dispatchers.IO) {
                        val read = readText
                        if (read != null) note.pages.readableStart(read)
                        else
                            texts
                                .flatten()
                                .map { PageTextContent(text = it).readableLines().readable }
                                .filter { it.isNotBlank() }
                                .joinToString("\n")
                    }
                DocumentCardText(all, readable)
            } catch (_: IllegalStateException) {
                // The database closed meanwhile (the window goes away): nothing to show
                return DocumentCardText.NONE
            } catch (_: SQLException) {
                return DocumentCardText.NONE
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
