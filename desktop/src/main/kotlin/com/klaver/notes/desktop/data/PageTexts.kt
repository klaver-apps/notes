package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.IOException

/**
 * The text of the pages of the documents, for the search (table `PageTextIndex`): one row per page
 * of each file of a text (`PageTextFile`, an attachment among the files) that a page names. The
 * same thing as `PageTexts` of the Android app.
 *
 * Derived from the files: the file of a text is written once under a name of its own and never
 * changed, so a row is never wrong, only missing (a file just received, a restored backup) or left
 * over (a page deleted). A file is indexed when it is written ([DocumentPages.writeText]) or
 * received ([index]), and [refresh] completes and cleans the rest.
 *
 * The functions block (database, files): never on the thread of the interface.
 */
class PageTexts
internal constructor(
    private val database: NotesDatabase,
    private val attachments: AttachmentStore,
) {
    /** The file of the text [name], read; `null` if it is missing or is not the file of a text. */
    fun read(name: String): PageTextFile? {
        if (!AttachmentStore.isSafeName(name) || !attachments.exists(AttachmentKind.FILE, name)) {
            return null
        }
        return try {
            PageTextFile.decode(attachments.readBytes(AttachmentKind.FILE, name).decodeToString())
        } catch (_: IOException) {
            null
        }
    }

    /**
     * Reads the file of the text [name] into the index, if this computer holds it. Returns whether
     * it is indexed.
     */
    fun index(name: String): Boolean {
        val text = read(name) ?: return false
        index(name, text)
        return true
    }

    internal fun index(name: String, text: PageTextFile) {
        database.writeBlocking { putPageTexts(name, text.pages.map { it.text }) }
    }

    /**
     * Makes the index complete: reads the files of the texts that the pages name and that are not
     * in it yet, and forgets the rows of those no page names any more. Returns how many files were
     * read.
     */
    fun refresh(): Int {
        val (named, indexed) = database.readBlocking { referencedPageTexts() to pageTextNames() }
        val gone = indexed - named
        if (gone.isNotEmpty()) database.writeBlocking { gone.forEach { removePageTexts(it) } }
        var read = 0
        for (name in named - indexed) {
            try {
                if (index(name)) read++
            } catch (e: RuntimeException) {
                // Never the error itself: it may quote the text
                AppLog.warning("Texte d'une page non indexé (${e::class.simpleName})")
            }
        }
        return read
    }

    /**
     * The text read from each of [pages], in their order, page after page for a PDF: what the
     * viewer shows as "recognised text" and what the exports add. Empty for an entry whose text is
     * not here (not read yet, or its file not received yet).
     */
    fun of(pages: List<NotePage>): List<String> = database.readBlocking {
        pages.map { page ->
            val name = page.text?.file.orEmpty()
            if (name.isEmpty()) "" else pageTexts(name).joinToString("\n\n")
        }
    }
}
