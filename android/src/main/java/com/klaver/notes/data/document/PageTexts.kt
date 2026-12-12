package com.klaver.notes.data.document

import android.content.ContextWrapper
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.sync.PageTextIndex
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.textFiles
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.log
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The text of the pages of the documents, for the search ([PageTextIndex]): one row per page of
 * each file of a text ([PageTextFile], an attachment among the files) that a page names.
 *
 * Derived from the files, as [com.klaver.notes.data.sync.AttachmentHashes] is: the file of a text
 * is written once under a name of its own and never changed, so a row is never wrong, only missing
 * (a file just received, a restored backup) or left over (a page deleted). A file is indexed when
 * it is written ([DocumentPages.writeText]) or received ([index]), and [refresh] completes and
 * cleans the rest. Always on [Dispatchers.IO].
 */
object PageTexts {

    private const val TAG = "PageTexts"

    /** The file of the text [name], read; `null` if it is missing or is not the file of a text. */
    fun read(context: ContextWrapper, name: String): PageTextFile? {
        val file = context.resolveAttachmentFile(SUBFOLDER_FILES, name)
        if (file == null || !file.isFile) return null
        return read(file)
    }

    /** The file of a text [file], read; `null` if it is not the file of a text. */
    internal fun read(file: File): PageTextFile? =
        try {
            PageTextFile.decode(file.readText())
        } catch (_: IOException) {
            null
        }

    /** The rows of the file of a text: at least one, so that an empty text is known as read. */
    internal fun rows(name: String, text: PageTextFile): List<PageTextIndex> =
        text.pages
            .mapIndexedNotNull { page, content ->
                content.text.takeIf { it.isNotBlank() }?.let { PageTextIndex(name, page, it) }
            }
            .ifEmpty { listOf(PageTextIndex(name, 0, "")) }

    /**
     * Reads the file of the text [name] into the index, if it is there: to call once such a file is
     * put in place (received from another device, restored). Returns whether it is indexed.
     */
    suspend fun index(context: ContextWrapper, name: String): Boolean =
        withContext(Dispatchers.IO) {
            val dao =
                NotesDatabase.getDatabase(context).value?.getBaseNoteDao()
                    ?: return@withContext false
            index(context, dao, name)
        }

    /**
     * Reads the files of the texts of [pages] into the index: to call once pages are written with
     * files of texts of their own (a copy of a document). Returns how many files were read.
     */
    suspend fun index(context: ContextWrapper, pages: List<NotePage>): Int =
        withContext(Dispatchers.IO) {
            val dao =
                NotesDatabase.getDatabase(context).value?.getBaseNoteDao() ?: return@withContext 0
            pages.textFiles().count { index(context, dao, it) }
        }

    private suspend fun index(context: ContextWrapper, dao: BaseNoteDao, name: String): Boolean {
        val text = read(context, name) ?: return false
        dao.insertPageTexts(rows(name, text))
        return true
    }

    /**
     * Makes the index complete: reads the files of the texts that the pages name and that are not
     * in it yet, and forgets the rows of those no page names any more. Can be stopped and started
     * again. Returns how many files were read.
     */
    suspend fun refresh(context: ContextWrapper): Int =
        withContext(Dispatchers.IO) {
            val dao =
                NotesDatabase.getDatabase(context).value?.getBaseNoteDao() ?: return@withContext 0
            val named =
                dao.getAllPages().flatMapTo(HashSet()) { Converters.jsonToPages(it).textFiles() }
            val indexed = dao.getPageTextNames().toHashSet()
            (indexed - named).forEach { dao.deletePageTexts(it) }
            var read = 0
            for (name in named - indexed) {
                ensureActive()
                try {
                    if (index(context, dao, name)) read++
                } catch (e: RuntimeException) {
                    context.log(TAG, "Could not index the text of a page", throwable = e)
                }
            }
            read
        }

    /**
     * The text read from each of [pages], in their order, page after page for a PDF: what the
     * editor shows as "recognised text" and what the exports add. Empty for an entry whose text is
     * not here (not read yet, or its file not received yet).
     */
    suspend fun of(context: ContextWrapper, pages: List<NotePage>): List<String> =
        withContext(Dispatchers.IO) {
            val names = pages.textFiles()
            val dao = NotesDatabase.getDatabase(context).value?.getBaseNoteDao()
            if (dao == null || names.isEmpty()) return@withContext pages.map { "" }
            val texts = dao.getPageTexts(names).groupBy { it.name }
            pages.map { page -> texts[page.text?.file].orEmpty().joinToString("\n\n") { it.text } }
        }
}
