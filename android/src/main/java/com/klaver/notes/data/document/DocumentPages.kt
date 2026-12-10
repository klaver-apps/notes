package com.klaver.notes.data.document

import android.content.ContextWrapper
import androidx.room.withTransaction
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.isPartial
import com.klaver.notes.shared.model.withPageMoved
import com.klaver.notes.shared.model.withPagesAdded
import com.klaver.notes.shared.model.withPagesRemoved
import com.klaver.notes.shared.model.withPdfPageRemoved
import com.klaver.notes.shared.model.withProcessed
import com.klaver.notes.shared.model.withText
import com.klaver.notes.shared.model.withTextStale
import com.klaver.notes.utils.asAttachments
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.log
import com.klaver.notes.utils.renameAtomicallyTo
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the screens, the imports and the OCR write of the pages of the documents ([BaseNote.pages]).
 * The rules themselves are those of the module shared (`NotePages.kt`), the same on the computer.
 *
 * Each function reads the pages the database holds then writes them, **in one transaction**, and
 * writes nothing else of the note (its title and its text stay those of the database): it never
 * writes over a change it has not seen, whatever writes at the same time (the editor, the
 * synchronisation, the OCR), as `WidgetProvider.checkItem`. The files themselves (a photo, a page
 * processed, a PDF) are put among the attachments by the caller before, under a new name each
 * ([com.klaver.notes.utils.getCurrentImagesDirectory], `getCurrentFilesDirectory`): a file is never
 * changed. A file no page names any more is deleted here, unless another note names it.
 *
 * Adding, removing, moving or working a page again dates the document; writing the text read from a
 * page doesn't (the phone reads, the user changes nothing).
 *
 * What is received from another device never comes here: `AndroidSyncStore` only.
 */
class DocumentPages(
    private val context: ContextWrapper,
    private val database: NotesDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.getBaseNoteDao()

    /**
     * Adds [note] as a new document (its type is made [Type.DOCUMENT], its id is given by the
     * database); returns its id.
     */
    suspend fun create(note: BaseNote): Long =
        withContext(Dispatchers.IO) { dao.insert(note.copy(id = 0, type = Type.DOCUMENT)) }

    /** The pages of the document [noteId], `null` if there is no such document. */
    suspend fun pages(noteId: Long): List<NotePage>? =
        withContext(Dispatchers.IO) { dao.get(noteId)?.takeIf { it.type == Type.DOCUMENT }?.pages }

    /** Adds [pages] at [index] (at the end by default). Returns whether the document is there. */
    suspend fun add(noteId: Long, pages: List<NotePage>, index: Int = Int.MAX_VALUE): Boolean =
        change(noteId) { it.withPagesAdded(pages, index) } == PageTextWrite.WRITTEN

    /** Removes the entries [pageIds]; their files are deleted. */
    suspend fun remove(noteId: Long, pageIds: Collection<String>): Boolean =
        change(noteId) { it.withPagesRemoved(pageIds) } == PageTextWrite.WRITTEN

    /** Moves the entry [pageId] to [index] (its place once it is taken out). */
    suspend fun move(noteId: Long, pageId: String, index: Int): Boolean =
        change(noteId) { it.withPageMoved(pageId, index) } == PageTextWrite.WRITTEN

    /**
     * Replaces the processed file and the settings of the image page [pageId] (worked again: crop,
     * rotation, colour). The former file is deleted; the text stays and is to read again.
     */
    suspend fun replaceProcessed(
        noteId: Long,
        pageId: String,
        processed: String?,
        settings: PageSettings?,
    ): Boolean =
        change(noteId) { it.withProcessed(pageId, processed, settings) } == PageTextWrite.WRITTEN

    /**
     * Replaces the processed file and the settings of the image page [from], worked again from its
     * photo (crop, rotation, colour: sous-étape 11), only while the page is still [from] as it was
     * read (same processed file, same settings): else nothing is written and
     * [PageTextWrite.CHANGED] is returned (changed meanwhile, by the synchronisation for instance:
     * the caller deletes [processed] and starts again from the page as it is now). The former file
     * is deleted; the text stays and is to read again.
     */
    suspend fun reworkProcessed(
        noteId: Long,
        from: NotePage,
        processed: String,
        settings: PageSettings,
    ): PageTextWrite =
        change(noteId) { pages ->
            val page = pages.firstOrNull { it.id == from.id }
            if (page == null || page.processed != from.processed || page.settings != from.settings)
                null
            else pages.withProcessed(from.id, processed, settings)
        }

    /**
     * Takes the page [index] (from 0) out of the imported PDF [from] (P9 of 21c of
     * `archive/document-scanning`, as `DocumentPages.removePdfPage` of the computer): the entry
     * names [pdf] now, the PDF written again without that page and put among the files by the
     * caller, with [text] as its text (read from [pdf]: `PageTextFile.withoutPage`; `null`: none,
     * to read again). The only page of a PDF takes the entry with it ([pdf] and [text] unused).
     * Written **only if the entry is still [from]**, else [PageTextWrite.CHANGED] (a page taken
     * out, a text written meanwhile, by the synchronisation or the OCR: the caller deletes [pdf]
     * and starts again from the entry as it is now). The former PDF and its text are deleted; the
     * text is indexed for the search.
     */
    suspend fun removePdfPage(
        noteId: Long,
        from: NotePage,
        index: Int,
        pdf: String?,
        text: PageTextFile?,
    ): PageTextWrite =
        withContext(Dispatchers.IO) {
            val content = text?.copy(source = pdf.orEmpty())
            val file =
                if (content == null || from.pageCount <= 1) null
                else {
                    val name = "${UUID.randomUUID()}.${PageTextFile.EXTENSION}"
                    val file = File(context.getCurrentFilesDirectory(), name)
                    try {
                        val temporary = File(file.parentFile, "$name$TEMPORARY_SUFFIX")
                        try {
                            temporary.writeText(content.encode())
                            temporary.renameAtomicallyTo(file)
                        } finally {
                            temporary.delete()
                        }
                        file
                    } catch (e: IOException) {
                        // The PDF without its text: its pages are left to the OCR
                        context.log(TAG, "Could not write the text of a PDF", throwable = e)
                        null
                    }
                }
            val ref = file?.let { PageTextRef(it.name, pdf.orEmpty(), content?.isPartial == true) }
            val result = change(noteId) { it.withPdfPageRemoved(from, index, pdf, ref) }
            if (file != null && content != null) {
                if (result == PageTextWrite.WRITTEN) {
                    dao.insertPageTexts(PageTexts.rows(file.name, content))
                } else file.delete()
            }
            result
        }

    /**
     * Sets the first processed file of the image page [pageId], taken by the camera and processed
     * in the background since (sous-étape 10): only while the page is there without a processed
     * file, else nothing is written (the page was removed, or worked already) and `false` is
     * returned, the caller deleting [processed].
     */
    suspend fun finishProcessing(
        noteId: Long,
        pageId: String,
        processed: String,
        settings: PageSettings,
    ): Boolean =
        change(noteId) { pages ->
            val page = pages.firstOrNull { it.id == pageId }
            if (page == null || page.processed != null) null
            else pages.withProcessed(pageId, processed, settings)
        } == PageTextWrite.WRITTEN

    /**
     * Writes [text] as the text of the entry [pageId], read from the page that had the fingerprint
     * [source] (`NotePage.fingerprint`, taken when the reading started):
     * - [PageTextWrite.CHANGED] if the page is not that one any more (or is gone): the text is
     *   thrown away, the page stays to read again;
     * - [PageTextWrite.HELD] if an editor holds the note ([NotesBeingEdited]): nothing is written,
     *   to try again once it gave the note back ([NotesBeingEdited.addListener]). Never for
     *   [byEditor], the editor that holds the note itself;
     * - [PageTextWrite.MISSING] if the document is gone (or if the file could not be written).
     *
     * The file of the text is written among the files under a new name, and indexed for the search;
     * it is deleted again when the text is not kept.
     *
     * @param partial pages of the PDF have no text yet
     */
    suspend fun writeText(
        noteId: Long,
        pageId: String,
        source: String,
        text: PageTextFile,
        partial: Boolean = false,
        byEditor: Boolean = false,
    ): PageTextWrite = writeTextIf(noteId, pageId, source, text, partial, byEditor) { true }

    /**
     * Writes [text], read from the entry [from] as it was when the reading started, as its text: as
     * [writeText] from the fingerprint of [from], and only while the entry still has the text it
     * had then ([PageTextWrite.CHANGED] else): a text written meanwhile (received from another
     * device, taken from an imported PDF) is never written over by the OCR of the phone (sous-étape
     * 12).
     */
    suspend fun writeReadText(
        noteId: Long,
        from: NotePage,
        text: PageTextFile,
        partial: Boolean = false,
        byEditor: Boolean = false,
    ): PageTextWrite =
        writeTextIf(noteId, from.id, from.fingerprint, text, partial, byEditor) { page ->
            page.text == from.text
        }

    private suspend fun writeTextIf(
        noteId: Long,
        pageId: String,
        source: String,
        text: PageTextFile,
        partial: Boolean,
        byEditor: Boolean,
        still: (NotePage) -> Boolean,
    ): PageTextWrite =
        withContext(Dispatchers.IO) {
            val name = "${UUID.randomUUID()}.${PageTextFile.EXTENSION}"
            val file = File(context.getCurrentFilesDirectory(), name)
            val content = text.copy(source = source)
            try {
                val temporary = File(file.parentFile, "$name$TEMPORARY_SUFFIX")
                try {
                    temporary.writeText(content.encode())
                    temporary.renameAtomicallyTo(file)
                } finally {
                    temporary.delete()
                }
            } catch (e: IOException) {
                context.log(TAG, "Could not write the text of a page", throwable = e)
                return@withContext PageTextWrite.MISSING
            }
            val result =
                change(noteId, dated = false, background = !byEditor) { pages ->
                    val page = pages.firstOrNull { it.id == pageId }
                    if (page == null || !still(page)) null
                    else pages.withText(pageId, source, PageTextRef(name, source, partial))
                }
            if (result == PageTextWrite.WRITTEN) {
                dao.insertPageTexts(PageTexts.rows(name, content))
            } else {
                file.delete()
            }
            result
        }

    /**
     * Marks the text of the entry [pageId] to read again ([stale]) without changing the page, or
     * says that it is the text of the page as it is. Returns whether the page has a text.
     */
    suspend fun markTextStale(noteId: Long, pageId: String, stale: Boolean = true): Boolean =
        change(noteId, dated = false) { it.withTextStale(pageId, stale) } == PageTextWrite.WRITTEN

    /**
     * Applies [transform] to the pages the database holds, in one transaction. [transform] returns
     * `null` when what it changes is not there any more ([PageTextWrite.CHANGED]).
     */
    private suspend fun change(
        noteId: Long,
        dated: Boolean = true,
        background: Boolean = false,
        transform: (List<NotePage>) -> List<NotePage>?,
    ): PageTextWrite =
        withContext(Dispatchers.IO) {
            var dropped: List<NotePage> = emptyList()
            var kept: List<NotePage> = emptyList()
            val result = database.withTransaction {
                val note = dao.get(noteId)
                if (note == null || note.type != Type.DOCUMENT) {
                    return@withTransaction PageTextWrite.MISSING
                }
                // Looked at in the transaction: an editor declares the note it holds before it
                // reads it, in a transaction of its own (BaseNoteDao.getForEditing)
                if (background && noteId in NotesBeingEdited) {
                    return@withTransaction PageTextWrite.HELD
                }
                val pages = transform(note.pages) ?: return@withTransaction PageTextWrite.CHANGED
                if (pages != note.pages) {
                    if (dated) dao.updatePages(noteId, pages, now())
                    else dao.updatePages(noteId, pages)
                    dropped = note.pages
                    kept = pages
                }
                PageTextWrite.WRITTEN
            }
            if (result == PageTextWrite.WRITTEN && dropped.isNotEmpty()) {
                // After the pages are written: a file another note or another page names is kept
                val named = kept.attachmentKeys().mapTo(HashSet()) { it.second }
                val gone = dropped.asAttachments().filter { it.localName !in named }
                context.deleteAttachments(gone)
                dropped
                    .mapNotNull { it.text?.file }
                    .filter { it.isNotEmpty() && it !in named }
                    .forEach { dao.deletePageTexts(it) }
            }
            result
        }

    companion object {
        private const val TAG = "DocumentPages"
        private const val TEMPORARY_SUFFIX = ".text-tmp"
    }
}
