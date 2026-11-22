package com.klaver.notes.data.document.scan

import android.content.ContextWrapper
import android.graphics.BitmapFactory
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.log
import com.klaver.notes.utils.newPageId
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import java.io.IOException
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
 * Whether this page waits for its processed file: a photo of the camera (it has its settings) not
 * processed yet. An image kept as it is (imports, 13) has no settings.
 */
val NotePage.awaitsProcessing: Boolean
    get() = kind == NotePageKind.IMAGE && processed == null && settings != null && original != null

/**
 * The pages taken by the camera (sous-étape 10 of `feat/document-scanning`, decision Q1 of the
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
 */
class DocumentScanner(
    private val context: ContextWrapper,
    private val database: StateFlow<NotesDatabase?>,
    private val processor: CaptureProcessor,
    private val journal: ScanJournal = ScanJournal(File(context.noBackupFilesDir, JOURNAL)),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val reworker: PageReworker? = null,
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
     * is none or when the photo can't be read.
     */
    suspend fun detect(page: NotePage): PageQuad? {
        val reworker = reworker ?: return null
        val bytes = originalOf(page) ?: return null
        return try {
            reworker.detect(bytes)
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
        val result = processor.process(original, page.settings!!)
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
    }
}
