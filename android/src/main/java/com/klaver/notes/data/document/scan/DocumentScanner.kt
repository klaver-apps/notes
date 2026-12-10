package com.klaver.notes.data.document.scan

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.imports.ImportFile
import com.klaver.notes.data.document.imports.ImportKind
import com.klaver.notes.data.document.imports.MIME_PDF
import com.klaver.notes.data.document.imports.PdfReader
import com.klaver.notes.data.document.imports.UnreadablePdfException
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.documentcrop.withOptics
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.pdfImportText
import com.klaver.notes.shared.model.withoutPage
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.log
import com.klaver.notes.utils.newPageId
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.fairscan.imageprocessing.OpticalMeasures

/**
 * A photo as the camera gave it: the bytes of its JPEG, kept as they are (D31), the rotation that
 * makes it upright (clockwise, counted from its pixels: its EXIF orientation is never applied on
 * top), and the optical measures of the shot when the camera knows them.
 */
class CapturedPhoto(
    val jpeg: ByteArray,
    val rotationDegrees: Int,
    val optics: OpticalMeasures? = null,
)

/** What [DocumentScanner.addImages] added: the pages, and how many images could not be read. */
class ImportResult(val pages: List<NotePage>, val failed: Int)

/** What [DocumentScanner.rework] did. */
enum class ReworkResult {
    /** The page was made again from its photo and written. */
    DONE,
    /** Nothing to do: the page has the settings asked already. */
    UNCHANGED,
    /** The document or the page is gone, or the page is not an image (an imported PDF). */
    GONE,
    /** The photo of the page is not on this phone (not received yet by the synchronisation). */
    NO_ORIGINAL,
    /** The page could not be made again (logged, without content). */
    FAILED,
}

/**
 * The pages taken by the camera (sous-étape 10 of `archive/document-scanning`, decision Q1 of the
 * design): each photo is a page of the document **as soon as it is taken**, its original among the
 * attachments (the JPEG of the camera as it is, D31), without a processed file; the page is then
 * processed in the background, one at a time (segmentation, frame, perspective, enhancement, in
 * high quality: [CaptureProcessor]) and its processed file is set
 * ([DocumentPages.finishProcessing]). There is no scan to take up again: what is not processed yet
 * is a page that waits ([awaitsProcessing]), processed again when its document is opened
 * ([resume]).
 *
 * The processing goes on when the camera or the editor is closed, as long as the app lives (a scope
 * of its own, not that of a screen); [processing] tells the pages on the way, for the line
 * "processing…" of the editor (design M10) and the band of the camera (M2).
 *
 * A file written before a page names it is listed in a [ScanJournal] until it does: what an
 * interrupted scan left is deleted by [cleanUp], at the first photo of the next scan. Nothing of a
 * photo is ever kept outside of the attachments of Notes.
 *
 * A page is worked again (sous-étape 11: crop, rotation, colour mode) by [rework], from its photo
 * and its settings, one page at a time, in the same scope (a page left while it is worked again is
 * still written).
 *
 * The imports come in here too (sous-étape 13): an image of the gallery or shared to the app is a
 * photo of the camera ([addImages]: kept as it is, then processed the same way), a PDF is kept as
 * it is with its text ([addPdf]), said "processing" while its text is taken out of it.
 */
class DocumentScanner(
    private val context: ContextWrapper,
    private val database: StateFlow<NotesDatabase?>,
    private val processor: CaptureProcessor,
    private val journal: ScanJournal = ScanJournal(File(context.noBackupFilesDir, JOURNAL)),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val reworker: PageReworker? = null,
    private val pdfReader: PdfReader? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Pending(val noteId: Long, val pageId: String)

    /** The pages queued or being processed now, by their ids. */
    val processing: StateFlow<Set<String>>
        field = MutableStateFlow<Set<String>>(emptySet())

    /** The pages to process, in order; [worker] runs while there are some. */
    private val queue = ArrayDeque<Pending>()
    private var worker: Job? = null

    /** Held while a file is written and until a page names it (or it is deleted). */
    private val files = Mutex()

    private var cleaned = false

    /** Held while a page is worked again: one at a time, in the order they are asked. */
    private val reworks = Mutex()

    /** The pages whose processing failed: not tried again before the app starts again. */
    private val failed: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    /**
     * Adds [photo] to the document [noteId] as a new page, at its end, then queues its processing.
     * Returns the page, `null` if the document is gone or the photo could not be written.
     */
    suspend fun addCapture(noteId: Long, photo: CapturedPhoto): NotePage? =
        withContext(Dispatchers.IO) {
            val database = database.value ?: return@withContext null
            val page =
                files.withLock {
                    if (!cleaned) {
                        cleaned = true
                        cleanUpLocked()
                    }
                    val name = "${UUID.randomUUID()}.$JPEG"
                    val file = File(context.getCurrentImagesDirectory(), name)
                    journal.add(name)
                    try {
                        file.writeBytes(photo.jpeg)
                    } catch (e: IOException) {
                        context.log(TAG, "Could not write a photo", throwable = e)
                        file.delete()
                        journal.remove(name)
                        return@withLock null
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    val page =
                        NotePage(
                            id = newPageId(),
                            original = NoteFile(name, "", MIME_JPEG),
                            settings =
                                PageSettings(
                                        rotation = (photo.rotationDegrees % 360 + 360) % 360,
                                        sourceWidth = bounds.outWidth.takeIf { it > 0 },
                                        sourceHeight = bounds.outHeight.takeIf { it > 0 },
                                    )
                                    .withOptics(photo.optics),
                        )
                    // Said "processing" before the editor sees the page, then queued
                    processing.update { it + page.id }
                    val added =
                        try {
                            DocumentPages(context, database).add(noteId, listOf(page))
                        } catch (e: RuntimeException) {
                            context.log(TAG, "Could not add a page", throwable = e)
                            false
                        }
                    if (!added) {
                        file.delete()
                        processing.update { it - page.id }
                    }
                    journal.remove(name)
                    page.takeIf { added }
                } ?: return@withContext null
            push(Pending(noteId, page.id))
            page
        }

    /**
     * Imports [files] into the document [noteId], at its end and in their order (sous-étape 13):
     * the images by [addImages] (those that follow each other at once), each PDF by [addPdf]. In
     * the scope of the scanner: it goes on when the caller is gone. Returns the pages added and how
     * many files could not be read.
     */
    suspend fun import(noteId: Long, files: List<ImportFile>): ImportResult =
        scope
            .async {
                val added = ArrayList<NotePage>()
                var failed = 0
                var at = 0
                while (at < files.size) {
                    if (files[at].kind == ImportKind.PDF) {
                        val entry = addPdf(noteId, files[at])
                        if (entry == null) failed++ else added += entry
                        at++
                    } else {
                        val run = files.drop(at).takeWhile { it.kind == ImportKind.IMAGE }
                        val result = addImages(noteId, run)
                        added += result.pages
                        failed += result.failed
                        at += run.size
                    }
                }
                ImportResult(added, failed)
            }
            .await()

    /**
     * Adds [images] (of the gallery, or shared to the app) to the document [noteId] as new pages,
     * at its end, in their order, then queues their processing: each is a photo of the camera, its
     * file kept as it is (D31; a format other than JPEG, PNG and WebP is written as a JPEG),
     * upright by the rotation of its EXIF (counted from its pixels, as a photo of the camera).
     * Returns the pages added and how many images could not be read; no page when the document is
     * gone.
     */
    suspend fun addImages(noteId: Long, images: List<ImportFile>): ImportResult =
        withContext(Dispatchers.IO) {
            val database = database.value ?: return@withContext ImportResult(emptyList(), 0)
            var failed = 0
            val pages = files.withLock {
                if (!cleaned) {
                    cleaned = true
                    cleanUpLocked()
                }
                val written = ArrayList<Pair<NotePage, File>>(images.size)
                images.forEach { image ->
                    val page = writeImage(image)
                    if (page == null) failed++ else written += page
                }
                if (written.isEmpty()) return@withLock emptyList()
                val pages = written.map { it.first }
                // Said "processing" before the editor sees the pages, then queued
                processing.update { busy -> busy + pages.map { it.id } }
                val added =
                    try {
                        DocumentPages(context, database).add(noteId, pages)
                    } catch (e: RuntimeException) {
                        context.log(TAG, "Could not add imported pages", throwable = e)
                        false
                    }
                if (!added) {
                    written.forEach { it.second.delete() }
                    processing.update { busy -> busy - pages.mapTo(HashSet()) { it.id } }
                }
                written.forEach { journal.remove(it.second.name) }
                if (added) pages else emptyList()
            }
            pages.forEach { push(Pending(noteId, it.id)) }
            ImportResult(pages, failed)
        }

    /**
     * Writes [image] among the images, listed in the journal; returns its page (not added yet) and
     * its file, `null` when it can't be read (logged without its content).
     */
    private fun writeImage(image: ImportFile): Pair<NotePage, File>? {
        val type = image.mimeType.lowercase()
        val kept = type in KEPT_IMAGES
        val extension = KEPT_IMAGES[type] ?: JPEG
        val name = "${UUID.randomUUID()}.$extension"
        val file = File(context.getCurrentImagesDirectory(), name)
        journal.add(name)
        try {
            if (kept) {
                val input = image.open() ?: throw IOException("The image can't be opened")
                input.use { stream -> file.outputStream().use { stream.copyTo(it) } }
            } else {
                // HEIC, AVIF, GIF…: decoded (upright, as the system shows it) then written as a
                // JPEG, which both apps and OpenCV read
                val bytes =
                    image.open()?.use { it.readBytes() }
                        ?: throw IOException("The image can't be opened")
                val bitmap =
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) {
                        decoder,
                        _,
                        _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                file.outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, CONVERTED_QUALITY, it)
                }
                bitmap.recycle()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IOException("Not an image")
            }
            val page =
                NotePage(
                    id = newPageId(),
                    original =
                        NoteFile(
                            name,
                            // Never empty: it tells an image imported from a photo of the
                            // camera (its frame kept only when it is sure, A9 of 21b)
                            image.name?.takeIf { it.isNotBlank() }
                                ?: "image.${name.substringAfterLast('.')}",
                            if (kept) type else MIME_JPEG,
                        ),
                    settings =
                        PageSettings(
                            rotation = if (kept) exifRotation(file) else 0,
                            sourceWidth = bounds.outWidth,
                            sourceHeight = bounds.outHeight,
                        ),
                )
            return page to file
        } catch (e: Exception) {
            context.log(TAG, "Could not import an image", throwable = e)
        } catch (e: OutOfMemoryError) {
            context.log(TAG, "Not enough memory to import an image", throwable = e)
        }
        file.delete()
        journal.remove(name)
        return null
    }

    /**
     * Adds the PDF [pdf] to the document [noteId] as one entry, at its end (one block, Q5), its
     * bytes kept as they are (D4), then writes the text of each of its pages taken out of it (D36):
     * a page without text is left to the OCR of the phone (its text empty, `origin = NONE`, the
     * text of the PDF `partial`), for the search only. While its text is taken, the entry is said
     * "processing" ([processing]): the OCR doesn't read it meanwhile. Returns the entry, `null`
     * when the PDF can't be read or the document is gone.
     */
    suspend fun addPdf(noteId: Long, pdf: ImportFile): NotePage? =
        withContext(Dispatchers.IO) {
            val reader = pdfReader ?: return@withContext null
            val database = database.value ?: return@withContext null
            val pages = DocumentPages(context, database)
            val entry =
                files.withLock {
                    val name = "${UUID.randomUUID()}.$PDF"
                    val file = File(context.getCurrentFilesDirectory(), name)
                    journal.add(name)
                    try {
                        val input = pdf.open() ?: throw IOException("The PDF can't be opened")
                        input.use { stream -> file.outputStream().use { stream.copyTo(it) } }
                        val count = reader.pageCount(file)
                        if (count <= 0) throw UnreadablePdfException("A PDF without pages")
                        val entry =
                            NotePage(
                                id = newPageId(),
                                kind = NotePageKind.PDF,
                                original = NoteFile(name, pdf.name.orEmpty(), MIME_PDF),
                                pageCount = count,
                            )
                        processing.update { it + entry.id }
                        if (pages.add(noteId, listOf(entry))) entry
                        else {
                            processing.update { it - entry.id }
                            file.delete()
                            null
                        }
                    } catch (e: IOException) {
                        context.log(TAG, "Could not import a PDF", throwable = e)
                        file.delete()
                        null
                    } catch (e: RuntimeException) {
                        context.log(TAG, "Could not import a PDF", throwable = e)
                        file.delete()
                        null
                    } finally {
                        journal.remove(name)
                    }
                } ?: return@withContext null
            try {
                writePdfText(noteId, entry, reader, pages)
            } finally {
                processing.update { it - entry.id }
            }
            entry
        }

    /**
     * "Delete" on the page [index] (from 0) of the imported PDF [pageId] (P9 of 21c of
     * `archive/document-scanning`): that page only. The PDF is written again without it
     * ([PdfReader.writeWithoutPage], the same as the computer) as a new file, which the entry names
     * instead ([DocumentPages.removePdfPage]); its text loses the text of that page
     * (`PageTextFile.withoutPage`; taken out of the new PDF again when the text of before is not
     * here). The only page of a PDF takes the entry with it. An entry changed meanwhile (the
     * synchronisation, the OCR) is read again, a few times at most. Said "processing" meanwhile:
     * the OCR doesn't read it. Goes on when the caller is gone.
     */
    suspend fun removePdfPage(noteId: Long, pageId: String, index: Int): ReworkResult =
        scope
            .async {
                processing.update { it + pageId }
                try {
                    removePdfPageNow(noteId, pageId, index)
                } catch (e: IOException) {
                    context.log(TAG, "Could not take a page out of a PDF", throwable = e)
                    ReworkResult.FAILED
                } catch (e: RuntimeException) {
                    context.log(TAG, "Could not take a page out of a PDF", throwable = e)
                    ReworkResult.FAILED
                } catch (e: OutOfMemoryError) {
                    context.log(TAG, "Not enough memory to take a page out of a PDF", throwable = e)
                    ReworkResult.FAILED
                } finally {
                    processing.update { it - pageId }
                }
            }
            .await()

    private suspend fun removePdfPageNow(noteId: Long, pageId: String, index: Int): ReworkResult {
        val reader = pdfReader ?: return ReworkResult.FAILED
        val database = database.value ?: return ReworkResult.GONE
        val pages = DocumentPages(context, database)
        repeat(REWORK_ATTEMPTS) {
            val entry =
                pages.pages(noteId)?.firstOrNull { it.id == pageId } ?: return ReworkResult.GONE
            if (entry.kind != NotePageKind.PDF || index !in 0 until entry.pageCount) {
                return ReworkResult.GONE
            }
            val written =
                if (entry.pageCount <= 1) pages.removePdfPage(noteId, entry, index, null, null)
                else {
                    val source =
                        withContext(Dispatchers.IO) {
                            entry.original?.localName?.let {
                                context.resolveAttachmentFile(SUBFOLDER_FILES, it)
                            }
                        }
                    if (source == null || !source.isFile) return ReworkResult.NO_ORIGINAL
                    withContext(Dispatchers.IO) {
                        files.withLock {
                            val name = "${UUID.randomUUID()}.$PDF"
                            val file = File(context.getCurrentFilesDirectory(), name)
                            journal.add(name)
                            try {
                                reader.writeWithoutPage(source, index, file)
                                val text =
                                    entry.text
                                        ?.file
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { PageTexts.read(context, it) }
                                        ?.takeIf { it.pages.size == entry.pageCount }
                                        ?.withoutPage(index) ?: pdfText(reader, file)
                                pages.removePdfPage(noteId, entry, index, name, text).also {
                                    if (it != PageTextWrite.WRITTEN) file.delete()
                                }
                            } catch (e: IOException) {
                                file.delete()
                                throw e
                            } catch (e: RuntimeException) {
                                file.delete()
                                throw e
                            } finally {
                                journal.remove(name)
                            }
                        }
                    }
                }
            when (written) {
                PageTextWrite.WRITTEN -> return ReworkResult.DONE
                // Changed meanwhile: again, from the entry as it is now
                PageTextWrite.CHANGED -> Unit
                else -> return ReworkResult.GONE
            }
        }
        return ReworkResult.FAILED
    }

    /** The text taken out of the PDF [file] (D36), as at its import; `null` when it can't be. */
    private fun pdfText(reader: PdfReader, file: File): PageTextFile? =
        try {
            val texts = reader.pageTexts(file)
            pdfImportText(texts, texts.size, now()).file
        } catch (e: UnreadablePdfException) {
            context.log(TAG, "Could not take the text out of a PDF", throwable = e)
            null
        }

    /** The text taken out of the PDF [entry], written as its text (D36). */
    private suspend fun writePdfText(
        noteId: Long,
        entry: NotePage,
        reader: PdfReader,
        pages: DocumentPages,
    ) {
        val file =
            context.resolveAttachmentFile(SUBFOLDER_FILES, entry.original!!.localName) ?: return
        val texts =
            try {
                reader.pageTexts(file)
            } catch (e: UnreadablePdfException) {
                // Its pages are all left to the OCR
                context.log(TAG, "Could not take the text out of a PDF", throwable = e)
                return
            } catch (e: OutOfMemoryError) {
                context.log(TAG, "Not enough memory to take the text out of a PDF", throwable = e)
                return
            }
        // The same text as the computer writes for a PDF it imports (D36)
        val text = pdfImportText(texts, entry.pageCount, now())
        pages.writeText(
            noteId,
            entry.id,
            entry.fingerprint,
            text.file,
            partial = text.partial,
            // Written as a page is added: an editor that holds the document merges it
            byEditor = true,
        )
    }

    /** The rotation that makes the image of [file] upright, from its EXIF orientation. */
    private fun exifRotation(file: File): Int =
        try {
            when (
                ExifInterface(file.path)
                    .getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90,
                ExifInterface.ORIENTATION_TRANSPOSE -> 90
                ExifInterface.ORIENTATION_ROTATE_180,
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180
                ExifInterface.ORIENTATION_ROTATE_270,
                ExifInterface.ORIENTATION_TRANSVERSE -> 270
                else -> 0
            }
        } catch (_: IOException) {
            0
        }

    /**
     * Queues the processing of the pages of the document [noteId] that wait for it (a photo taken
     * while the app was stopped before its page was processed), unless they are on their way or
     * failed already.
     */
    fun resume(noteId: Long, pages: List<NotePage>) {
        pages
            .filter { it.awaitsProcessing && it.id !in processing.value && it.id !in failed }
            .forEach { enqueue(noteId, it.id) }
    }

    /**
     * Makes the image page [pageId] of the document [noteId] again from its photo, with the
     * settings [change] gives from those it has (the crop, the rotation or the colour mode
     * changed): the new file replaces the processed one ([DocumentPages.reworkProcessed]), the
     * former is deleted, the text read from the page stays and is to read again
     * (`NotePage.needsText`). A photo just taken is processed first, then changed. The changes
     * asked one after the other are made one after the other, each from the page the former one
     * wrote (two turns to the right make a half turn); a page changed meanwhile by another device
     * is read again and [change] applied to it. Goes on when the caller is gone.
     */
    suspend fun rework(
        noteId: Long,
        pageId: String,
        change: (PageSettings) -> PageSettings,
    ): ReworkResult = scope.async { reworkInOrder(noteId, pageId, change) }.await()

    /**
     * The frame of the page found on the photo of [page] ("Detect" of the crop), `null` when there
     * is none or when the photo can't be read. Asked from the main thread: the photo is decoded and
     * segmented (OpenCV, LiteRT) in the background, the screen is never frozen (A1 of the final
     * review: 0.3 s and more on the Pixel 7).
     */
    suspend fun detect(page: NotePage): PageQuad? {
        val reworker = reworker ?: return null
        val bytes = originalOf(page) ?: return null
        return try {
            withContext(Dispatchers.Default) { reworker.detect(bytes) }
        } catch (e: Exception) {
            context.log(TAG, "Could not find the page on a photo", throwable = e)
            null
        } catch (e: OutOfMemoryError) {
            context.log(TAG, "Not enough memory to find the page on a photo", throwable = e)
            null
        } catch (e: LinkageError) {
            context.log(TAG, "Could not load the processing of the pages", throwable = e)
            null
        }
    }

    private suspend fun reworkInOrder(
        noteId: Long,
        pageId: String,
        change: (PageSettings) -> PageSettings,
    ): ReworkResult = reworks.withLock {
        // A photo just taken: its first processing first, the change is made on its page
        processing.first { pageId !in it }
        processing.update { it + pageId }
        try {
            reworkPage(noteId, pageId, change)
        } catch (e: Exception) {
            context.log(TAG, "Could not work a page again", throwable = e)
            ReworkResult.FAILED
        } catch (e: OutOfMemoryError) {
            context.log(TAG, "Not enough memory to work a page again", throwable = e)
            ReworkResult.FAILED
        } catch (e: LinkageError) {
            context.log(TAG, "Could not load the processing of the pages", throwable = e)
            ReworkResult.FAILED
        } finally {
            processing.update { it - pageId }
        }
    }

    private suspend fun reworkPage(
        noteId: Long,
        pageId: String,
        change: (PageSettings) -> PageSettings,
    ): ReworkResult {
        val reworker = reworker ?: return ReworkResult.FAILED
        val database = database.value ?: return ReworkResult.GONE
        val pages = DocumentPages(context, database)
        for (attempt in 0 until REWORK_ATTEMPTS) {
            val page =
                pages.pages(noteId)?.firstOrNull { it.id == pageId } ?: return ReworkResult.GONE
            if (page.kind != NotePageKind.IMAGE || page.original == null) return ReworkResult.GONE
            // An image kept as it is (imports) has no settings yet: the whole image, upright
            val from = page.settings ?: PageSettings()
            val settings = change(from)
            if (settings == from && page.processed != null) return ReworkResult.UNCHANGED
            val original = originalOf(page) ?: return ReworkResult.NO_ORIGINAL
            val result = reworker.rework(original, settings)
            val written =
                withContext(Dispatchers.IO) {
                    files.withLock {
                        val name = "${UUID.randomUUID()}.${result.extension}"
                        val file = File(context.getCurrentImagesDirectory(), name)
                        journal.add(name)
                        try {
                            file.writeBytes(result.bytes)
                            pages.reworkProcessed(noteId, page, name, result.settings).also {
                                if (it != PageTextWrite.WRITTEN) file.delete()
                            }
                        } catch (e: IOException) {
                            file.delete()
                            throw e
                        } finally {
                            journal.remove(name)
                        }
                    }
                }
            when (written) {
                PageTextWrite.WRITTEN -> return ReworkResult.DONE
                // Changed meanwhile (another device): again, from the page as it is now
                PageTextWrite.CHANGED -> continue
                else -> return ReworkResult.GONE
            }
        }
        return ReworkResult.FAILED
    }

    /** The bytes of the photo of [page], `null` when it is not on this phone. */
    private suspend fun originalOf(page: NotePage): ByteArray? =
        withContext(Dispatchers.IO) {
            val name = page.original?.localName ?: return@withContext null
            context.resolveAttachmentFile(SUBFOLDER_IMAGES, name)?.takeIf { it.isFile }?.readBytes()
        }

    /** Waits until no page is processed or queued (tests, instrumented tests). */
    suspend fun awaitProcessed() {
        processing.first { it.isEmpty() }
    }

    /**
     * Deletes the files an interrupted scan left (written, never named by a page): those of the
     * journal that no note names. Nothing while the database is not there.
     */
    suspend fun cleanUp() = withContext(Dispatchers.IO) { files.withLock { cleanUpLocked() } }

    private fun cleanUpLocked() {
        if (database.value == null) return
        val names = journal.names()
        if (names.isEmpty()) return
        // A file still named by a page (the app stopped after the page was added) is kept
        context.deleteAttachments(names.map { FileAttachment(it, it, "") })
        journal.clear()
    }

    private fun enqueue(noteId: Long, pageId: String) {
        processing.update { it + pageId }
        push(Pending(noteId, pageId))
    }

    /**
     * Queues [pending]; the worker runs only while pages wait (never kept alive for nothing: it
     * would keep this scanner and its context too).
     */
    private fun push(pending: Pending) {
        synchronized(queue) {
            queue.addLast(pending)
            if (worker == null) worker = scope.launch { work() }
        }
    }

    private suspend fun work() {
        while (true) {
            val pending =
                synchronized(queue) {
                    queue.removeFirstOrNull().also { if (it == null) worker = null }
                } ?: return
            process(pending)
        }
    }

    private suspend fun process(pending: Pending) {
        try {
            processPage(pending)
        } catch (e: Exception) {
            failed += pending.pageId
            context.log(TAG, "Could not process a page", throwable = e)
        } catch (e: OutOfMemoryError) {
            failed += pending.pageId
            context.log(TAG, "Not enough memory to process a page", throwable = e)
        } catch (e: LinkageError) {
            // The natives (OpenCV, LiteRT) could not be loaded
            failed += pending.pageId
            context.log(TAG, "Could not load the processing of the pages", throwable = e)
        } finally {
            processing.update { it - pending.pageId }
        }
    }

    private suspend fun processPage(pending: Pending) {
        val database = database.value ?: return
        val pages = DocumentPages(context, database)
        val page = pages.pages(pending.noteId)?.firstOrNull { it.id == pending.pageId } ?: return
        if (!page.awaitsProcessing) return
        val original =
            withContext(Dispatchers.IO) {
                context
                    .resolveAttachmentFile(SUBFOLDER_IMAGES, page.original!!.localName)
                    ?.takeIf { it.isFile }
                    ?.readBytes()
            } ?: throw IOException("The photo of the page is missing")
        // An image imported has the name of its file; a photo of the camera has none
        val imported = page.original!!.originalName.isNotEmpty()
        val result = processor.process(original, page.settings!!, imported)
        withContext(Dispatchers.IO) {
            files.withLock {
                val name = "${UUID.randomUUID()}.${result.extension}"
                val file = File(context.getCurrentImagesDirectory(), name)
                journal.add(name)
                try {
                    file.writeBytes(result.bytes)
                    val set =
                        pages.finishProcessing(
                            pending.noteId,
                            pending.pageId,
                            name,
                            result.settings,
                        )
                    if (!set) file.delete()
                } catch (e: IOException) {
                    file.delete()
                    throw e
                } finally {
                    journal.remove(name)
                }
            }
        }
    }

    companion object {
        private const val TAG = "DocumentScanner"
        /** How many times a page changed meanwhile by another device is worked again. */
        private const val REWORK_ATTEMPTS = 3
        private const val JOURNAL = "scan-journal.txt"
        private const val JPEG = "jpg"
        private const val MIME_JPEG = "image/jpeg"
        private const val PDF = "pdf"
        /** The engine of the text taken out of an imported PDF (`PageTextFile.engine`). */
        const val PDF_TEXT_ENGINE = com.klaver.notes.shared.model.PDF_TEXT_ENGINE
        /** The JPEG an image of another format is written as. */
        private const val CONVERTED_QUALITY = 95
        /** The images kept as they are, with the extension of their file: the others are JPEGs. */
        private val KEPT_IMAGES =
            mapOf("image/jpeg" to JPEG, "image/png" to "png", "image/webp" to "webp")
    }
}
