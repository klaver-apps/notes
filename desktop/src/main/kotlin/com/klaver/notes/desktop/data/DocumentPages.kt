package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteType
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
import com.klaver.notes.shared.sync.AttachmentKind
import java.security.SecureRandom

/**
 * What the screens and the imports of the computer write of the pages of the documents
 * (`Note.pages`), the same functions as `DocumentPages` of the Android app. The rules themselves
 * are those of the module shared (`NotePages.kt`).
 *
 * Each function reads the pages the database holds then writes them **in one transaction**
 * (`NotesWriter.updateNote`), and changes nothing else of the note: it never writes over a change
 * it has not seen. The files themselves (an image, a page processed, a PDF) are put in the store of
 * the attachments by the caller before ([AttachmentStore.add], under a new name each:
 * [AttachmentStore.newAttachmentName]): a file is never changed. A file no page names any more is
 * deleted here, unless another note names it.
 *
 * Adding, removing, moving or working a page again dates the document; writing the text read from a
 * page doesn't. What is received from another device never comes here (`DesktopSyncStore`).
 *
 * The functions block (database, files): never on the thread of the interface.
 */
class DocumentPages
internal constructor(
    private val database: NotesDatabase,
    private val attachments: AttachmentStore,
    private val texts: PageTexts,
) {
    /** Adds [note] as a new document (its type is made [NoteType.DOCUMENT]); returns it. */
    fun create(note: Note): StoredNote = database.writeBlocking {
        createNote(note.copy(type = NoteType.DOCUMENT))
    }

    /** The pages of the document [noteId], `null` if there is no such document. */
    fun pages(noteId: String): List<NotePage>? =
        database.readBlocking { note(noteId) }?.note?.takeIf { it.type == NoteType.DOCUMENT }?.pages

    /** Adds [pages] at [index] (at the end by default). Returns whether the document is there. */
    fun add(noteId: String, pages: List<NotePage>, index: Int = Int.MAX_VALUE): Boolean =
        change(noteId) { it.withPagesAdded(pages, index) } == PageTextWrite.WRITTEN

    /** Removes the entries [pageIds]; their files are deleted. */
    fun remove(noteId: String, pageIds: Collection<String>): Boolean =
        change(noteId) { it.withPagesRemoved(pageIds) } == PageTextWrite.WRITTEN

    /** Moves the entry [pageId] to [index] (its place once it is taken out). */
    fun move(noteId: String, pageId: String, index: Int): Boolean =
        change(noteId) { it.withPageMoved(pageId, index) } == PageTextWrite.WRITTEN

    /**
     * Replaces the processed file and the settings of the image page [pageId] (worked again: crop,
     * rotation, colour). The former file is deleted; the text stays, still searched, and is to read
     * again by the phone (the computer has no OCR): nothing else to mark.
     */
    fun replaceProcessed(
        noteId: String,
        pageId: String,
        processed: String?,
        settings: PageSettings?,
    ): Boolean =
        change(noteId) { it.withProcessed(pageId, processed, settings) } == PageTextWrite.WRITTEN

    /**
     * Replaces the processed file and the settings of the image page [from] worked again on this
     * computer (sous-étape 19 of `archive/document-scanning`: crop, rotation, colour), **only if
     * the page is still the one that was read** (same processed file, same settings), as
     * `DocumentPages.reworkProcessed` of Android: else nothing is written and
     * [PageTextWrite.CHANGED] is returned (changed meanwhile, by the synchronisation for instance:
     * the caller deletes [processed] and starts again from the page as it is now). The former file
     * is deleted; the text stays, still searched, and is to read again by the phone (D25).
     */
    fun reworkProcessed(
        noteId: String,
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
     * `archive/document-scanning`, as `DocumentPages.removePdfPage` of Android): the entry names
     * [pdf] now, the PDF written again without that page and put in the store by the caller, with
     * [text] as its text (read from [pdf]: `PageTextFile.withoutPage`, `null`: none, to read
     * again). The only page of a PDF takes the entry with it ([pdf] and [text] unused). Written
     * **only if the entry is still [from]**, else [PageTextWrite.CHANGED] (a page taken out, a text
     * written, by the synchronisation for instance: the caller deletes [pdf] and starts again from
     * the entry as it is now). The former PDF and its text are deleted; the text is indexed for the
     * search.
     */
    fun removePdfPage(
        noteId: String,
        from: NotePage,
        index: Int,
        pdf: String?,
        text: PageTextFile?,
    ): PageTextWrite {
        val name = text?.let { AttachmentStore.newAttachmentName(PageTextFile.EXTENSION) }
        val content = text?.copy(source = pdf.orEmpty())
        if (name != null && content != null) {
            attachments.add(
                AttachmentKind.FILE,
                name,
                content.encode().encodeToByteArray().inputStream(),
            )
        }
        val ref = name?.let { PageTextRef(it, pdf.orEmpty(), content?.isPartial == true) }
        val result = change(noteId) { it.withPdfPageRemoved(from, index, pdf, ref) }
        if (name != null && content != null) {
            if (result == PageTextWrite.WRITTEN && from.pageCount > 1) texts.index(name, content)
            else attachments.delete(AttachmentKind.FILE, name)
        }
        return result
    }

    /**
     * Writes [text] as the text of the entry [pageId], read from the page that had the fingerprint
     * [source] (`NotePage.fingerprint`, taken when the reading started): the text taken from a PDF
     * when it is imported, on the computer. As on Android:
     * - [PageTextWrite.CHANGED] if the page is not that one any more (or is gone): the text is
     *   thrown away, the page stays to read again;
     * - [PageTextWrite.HELD] if an editor holds the note (`NotesDatabase.editing`): nothing is
     *   written, to try again once it gave the note back. Never for [byEditor];
     * - [PageTextWrite.MISSING] if the document is gone.
     *
     * The file of the text is added to the files under a new name and indexed for the search; it is
     * deleted again when the text is not kept.
     *
     * @param partial pages of the PDF have no text yet (to be read by the phone)
     */
    fun writeText(
        noteId: String,
        pageId: String,
        source: String,
        text: PageTextFile,
        partial: Boolean = false,
        byEditor: Boolean = false,
    ): PageTextWrite {
        val name = AttachmentStore.newAttachmentName(PageTextFile.EXTENSION)
        val content = text.copy(source = source)
        attachments.add(
            AttachmentKind.FILE,
            name,
            content.encode().encodeToByteArray().inputStream(),
        )
        val result =
            change(noteId, dated = false, background = !byEditor) {
                it.withText(pageId, source, PageTextRef(name, source, partial))
            }
        if (result == PageTextWrite.WRITTEN) texts.index(name, content)
        else attachments.delete(AttachmentKind.FILE, name)
        return result
    }

    /**
     * Marks the text of the entry [pageId] to read again ([stale]) without changing the page, or
     * says that it is the text of the page as it is. Returns whether the page has a text.
     */
    fun markTextStale(noteId: String, pageId: String, stale: Boolean = true): Boolean =
        change(noteId, dated = false) { it.withTextStale(pageId, stale) } == PageTextWrite.WRITTEN

    private fun change(
        noteId: String,
        dated: Boolean = true,
        background: Boolean = false,
        transform: (List<NotePage>) -> List<NotePage>?,
    ): PageTextWrite {
        var dropped: List<NotePage> = emptyList()
        var kept: List<NotePage> = emptyList()
        val result = database.writeBlocking {
            val note = note(noteId)?.note
            if (note == null || note.type != NoteType.DOCUMENT) {
                return@writeBlocking PageTextWrite.MISSING
            }
            // Looked at in the transaction, as the synchronisation does
            if (background && noteId in database.editing) {
                return@writeBlocking PageTextWrite.HELD
            }
            val pages = transform(note.pages) ?: return@writeBlocking PageTextWrite.CHANGED
            if (pages != note.pages) {
                putNote(
                    noteId,
                    note.copy(
                        pages = pages,
                        modifiedTimestamp = if (dated) currentTime() else note.modifiedTimestamp,
                    ),
                )
                dropped = note.pages
                kept = pages
            }
            PageTextWrite.WRITTEN
        }
        if (result == PageTextWrite.WRITTEN && dropped.isNotEmpty()) {
            // After the pages are written: a file another note or another page names is kept
            val named = kept.attachmentKeys().toSet()
            val gone = dropped.attachmentKeys().filter { it !in named }
            if (gone.isNotEmpty()) {
                val referenced = database.readBlocking { referencedAttachments() }
                for ((kind, name) in gone) {
                    if ((kind to name) in referenced) continue
                    attachments.delete(kind, name)
                    if (kind == AttachmentKind.FILE)
                        database.writeBlocking { removePageTexts(name) }
                }
            }
        }
        return result
    }

    companion object {
        private val random = SecureRandom()

        /** A new identity for a page: 128 random bits, 32 hexadecimal characters. */
        fun newPageId(): String =
            ByteArray(PAGE_ID_BYTES).also(random::nextBytes).joinToString("") { "%02x".format(it) }

        private const val PAGE_ID_BYTES = 16
    }
}
