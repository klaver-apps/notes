package com.klaver.notes.data.document.ocr

import android.content.ContextWrapper
import android.util.Log
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.scan.awaitsProcessing
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.log
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How far the reading of the text of a document is (design M10 B, "Text: 1 page of 3"): the pages
 * of the document read since its reading started ([done], those of a PDF count each) out of
 * [total].
 */
data class TextReading(val done: Int, val total: Int)

/**
 * Reads the text of the pages of the documents on the phone (OCR, sous-étape 12 of
 * `feat/document-scanning`, D11, D25, D36): every page whose text is to read ("OCR to do again":
 * `NotePage.needsText`) is read, one at a time, by Tesseract ([TextRecognizer]), and its text is
 * written with the place of each word ([DocumentPages.writeReadText]).
 *
 * Which pages: those of the documents out of the bin whose image is on the phone and is the one
 * shown, that is a page processed after the camera (10), a page worked again (11, or on the
 * computer: D25), the second image of a page merged (06), an image imported as it is, and the pages
 * without text of an imported PDF (D36: the PDF itself never changes, its text serves the search).
 * Never a photo that waits for its processing, nor a page the scan works on ([busy]): it is read
 * once done.
 *
 * When: as long as the app lives, whatever changes the pages (the camera, a page worked again, a
 * page received from another device, a file just received) is looked at again ([start]), in the
 * background of the app, without notification nor service; when the app is not on screen, a job
 * makes sure the reading ends ([scheduleBackground], [PageTextWorker]). The same rule as the
 * synchronisation (`SyncManager`, D25).
 *
 * A text is written only if the page is still the one read: same image, same text as when the
 * reading started; else it is thrown away, and the page is read again if it still has to be. A
 * reading is stopped when its page is removed or changed, when its document goes, and by "Cancel"
 * ([cancel]). A document open in its editor ([attach]) has its texts written on behalf of the
 * editor, which shows them and whose save merges with them; else a note an editor holds is never
 * written into (`PageTextWrite.HELD`): the text waits until the editor gives the note back.
 *
 * A page that could not be read (not an image, the natives not loaded) or whose reading was
 * cancelled is not read again before the app starts again, unless its image changes.
 */
class PageTextReader(
    private val context: ContextWrapper,
    private val database: StateFlow<NotesDatabase?>,
    private val recognizer: TextRecognizer,
    /** The languages to read in, the main one first; none: nothing is read. */
    private val languages: suspend () -> List<String>,
    /** The pages the scan works on (`DocumentScanner.processing`). */
    private val busy: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val now: () -> Long = System::currentTimeMillis,
    /** Has the job that reads while the app is not on screen run ([PageTextWorker]). */
    private val scheduleBackground: () -> Unit = {},
    /** The time between two looks at the pages, while they change. */
    private val settleMillis: Long = 300,
) {
    /** A page to read, as it was when it was found. */
    private data class Key(val noteId: Long, val pageId: String, val fingerprint: String)

    /** A page to read and how many pages of the document it reads (those of a PDF). */
    private class Task(val key: Key, val pages: Int)

    /** A text read for a note an editor held: written once it gives the note back. */
    private class Held(val from: NotePage, val text: PageTextFile)

    private val lock = Any()
    private val queue = ArrayList<Task>()
    private var current: Task? = null
    /** The pages of [current] read already (a PDF is read page after page). */
    private var currentRead = 0
    private var currentJob: Job? = null
    private var worker: Job? = null
    private val skipped = HashSet<Key>()
    private val held = HashMap<Key, Held>()
    private val done = HashMap<Long, Int>()
    private val editors = HashMap<Long, Int>()
    private var foreground = false
    private var started = false

    /** Only one look at the pages at a time. */
    private val looking = Mutex()

    /** The page whose text is being read now, by its id; `null` while none is. */
    val readingPage: StateFlow<String?>
        field = MutableStateFlow<String?>(null)

    /** The documents whose pages are being read, by their ids (design M10 B). */
    val progress: StateFlow<Map<Long, TextReading>>
        field = MutableStateFlow<Map<Long, TextReading>>(emptyMap())

    /** Whether pages are being read or wait to be. */
    private val active = MutableStateFlow(false)

    private val released: () -> Unit = { scope.launch { writeHeld() } }

    /**
     * Follows the pages from now on: to call once, when the app starts. Every change of the notes
     * and every file put in place looks at the pages again.
     */
    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
        }
        NotesBeingEdited.addListener(released)
        scope.launch {
            database.filterNotNull().collectLatest { database ->
                try {
                    val sync = database.getSyncDao()
                    merge(
                            sync.observeRevision().map {},
                            sync.observeAttachmentCount().map {},
                            busy.map {},
                        )
                        .conflate()
                        .collect {
                            look()
                            delay(settleMillis)
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    // The database was closed to be replaced: the next one is followed
                    Log.i(TAG, "Pages not followed any more: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    /** A screen of the app is shown. */
    fun onForeground() {
        synchronized(lock) { foreground = true }
    }

    /** No screen of the app is shown: a job ends what is left to read. */
    fun onBackground() {
        val left =
            synchronized(lock) {
                foreground = false
                queue.isNotEmpty() || current != null
            }
        if (left) scheduleBackground()
    }

    /**
     * The editor of the document [noteId] is open: its pages are read first, and their texts
     * written on its behalf (it shows them, its save merges with them). Until [detach].
     */
    fun attach(noteId: Long) {
        if (noteId == 0L) return
        synchronized(lock) {
            editors[noteId] = (editors[noteId] ?: 0) + 1
            // Its pages first
            val (own, others) = queue.partition { it.key.noteId == noteId }
            queue.clear()
            queue += own + others
        }
        scope.launch { writeHeld() }
    }

    fun detach(noteId: Long) {
        synchronized(lock) {
            val count = editors[noteId] ?: return
            if (count <= 1) editors.remove(noteId) else editors[noteId] = count - 1
        }
    }

    /**
     * "Cancel" (design M10 B): the reading of the pages of the document [noteId] stops; they are
     * not read again before the app starts again (unless their image changes).
     */
    fun cancel(noteId: Long) {
        synchronized(lock) {
            queue
                .filter { it.key.noteId == noteId }
                .forEach {
                    skipped += it.key
                    queue -= it
                }
            current
                ?.takeIf { it.key.noteId == noteId }
                ?.let {
                    skipped += it.key
                    currentJob?.cancel()
                }
            updateProgress()
        }
    }

    /**
     * Looks at the pages now, then waits until every page found is read or [timeoutMillis] went by,
     * for the job ([PageTextWorker]). Returns whether nothing is left to read.
     */
    suspend fun readAll(timeoutMillis: Long): Boolean {
        look()
        return withTimeoutOrNull(timeoutMillis) { active.first { !it } } != null
    }

    /** Looks at the pages now: those to read are queued, those gone or changed are dropped. */
    suspend fun look() = looking.withLock {
        val database = database.value ?: return@withLock
        val found =
            try {
                withContext(Dispatchers.IO) {
                    val busyNow = busy.value
                    database.getBaseNoteDao().getDocumentPages().flatMap { document ->
                        document.pages.mapNotNull { task(document.id, it, busyNow) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                Log.w(TAG, "Pages not read: ${e.javaClass.simpleName}")
                return@withLock
            }
        queueFound(found)
    }

    private fun queueFound(found: List<Task>) {
        val schedule: Boolean
        synchronized(lock) {
            val keys = found.associateBy { it.key }
            // What changed or went is dropped; what is read now and gone is stopped
            queue.retainAll { it.key in keys }
            current?.let { if (it.key !in keys) currentJob?.cancel() }
            val queued = queue.mapTo(HashSet()) { it.key }
            current?.let { queued += it.key }
            val new = found.filter {
                it.key !in queued && it.key !in skipped && it.key !in held.keys
            }
            val (own, others) = new.partition { it.key.noteId in editors }
            queue.addAll(queue.count { it.key.noteId in editors }, own)
            queue += others
            updateProgress()
            if (queue.isNotEmpty() && worker == null) worker = scope.launch { work() }
            schedule = queue.isNotEmpty() && !foreground
        }
        if (schedule) scheduleBackground()
    }

    /**
     * The page [page] of the document [noteId] to read, `null` if its text is read already, if it
     * waits for the scan, or if its file is not on the phone yet (looked at again when it comes).
     */
    private fun task(noteId: Long, page: NotePage, busy: Set<String>): Task? {
        if (!page.needsText || page.awaitsProcessing || page.id in busy) return null
        val key = Key(noteId, page.id, page.fingerprint)
        synchronized(lock) { if (key in skipped || key in held) return null }
        return when (page.kind) {
            NotePageKind.IMAGE -> if (imageOf(page) == null) null else Task(key, 1)
            NotePageKind.PDF -> {
                if (pdfOf(page) == null) return null
                val toRead = pdfPagesToRead(page) ?: return null
                Task(key, toRead.size)
            }
        }
    }

    private fun imageOf(page: NotePage): File? =
        context.resolveAttachmentFile(SUBFOLDER_IMAGES, page.fingerprint)?.takeIf { it.isFile }

    private fun pdfOf(page: NotePage): File? =
        page.original
            ?.localName
            ?.let { context.resolveAttachmentFile(SUBFOLDER_FILES, it) }
            ?.takeIf { it.isFile }

    /**
     * The text of the PDF [page] as it is now, `null` when it has none to keep (none read yet, or
     * read from another file); what is read keeps the text taken from the PDF itself.
     */
    private fun pdfText(page: NotePage): PageTextFile? {
        val text = page.text ?: return null
        if (text.file.isEmpty() || text.source != page.fingerprint) return null
        return PageTexts.read(context, text.file)
    }

    /**
     * The pages (from 0) of the PDF [page] to read: those without a text taken from the PDF; all of
     * them when it has no text yet. `null` while the file of its text is not on the phone.
     */
    private fun pdfPagesToRead(page: NotePage): List<Int>? {
        val count = page.pageCount.coerceAtLeast(1)
        val text = page.text
        if (text == null || text.file.isEmpty() || text.source != page.fingerprint) {
            return (0 until count).toList()
        }
        val file = PageTexts.read(context, text.file) ?: return null
        return (0 until count).filter { index ->
            val content = file.pages.getOrNull(index)
            content == null || content.origin == PageTextOrigin.NONE
        }
    }

    private suspend fun work() {
        while (true) {
            val task =
                synchronized(lock) {
                    val next = queue.removeFirstOrNull()
                    current = next
                    if (next == null) {
                        worker = null
                        updateProgress()
                    }
                    next
                } ?: break
            readingPage.value = task.key.pageId
            // Started once it is known: "Cancel" or a change of the page may stop it at once
            val job = scope.launch(start = CoroutineStart.LAZY) { read(task) }
            synchronized(lock) {
                currentJob = job
                updateProgress()
            }
            job.start()
            job.join()
            synchronized(lock) {
                current = null
                currentJob = null
                currentRead = 0
            }
            readingPage.value = null
        }
        recognizer.release()
    }

    private suspend fun read(task: Task) {
        val database = database.value ?: return
        val documents = DocumentPages(context, database)
        val page =
            documents.pages(task.key.noteId)?.firstOrNull { it.id == task.key.pageId } ?: return
        if (page.fingerprint != task.key.fingerprint || !page.needsText) return
        try {
            val languages = languages()
            if (languages.isEmpty()) {
                skip(task.key)
                return
            }
            val contents =
                when (page.kind) {
                    NotePageKind.IMAGE -> {
                        val file = imageOf(page) ?: return
                        listOf(recognizer.recognize(OcrImage.Picture(file), languages)).also {
                            readOne(task.key.noteId)
                        }
                    }
                    NotePageKind.PDF -> readPdf(task.key.noteId, page, languages) ?: return
                }
            val text =
                PageTextFile(
                    engine = ENGINE,
                    languages = OcrLanguages.tesseractString(languages),
                    timestamp = now(),
                    pages = contents,
                )
            withContext(NonCancellable) { write(task.key, page, text) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            skip(task.key)
            context.log(TAG, "Could not read the text of a page", throwable = e)
        } catch (e: OutOfMemoryError) {
            skip(task.key)
            context.log(TAG, "Not enough memory to read the text of a page", throwable = e)
        } catch (e: LinkageError) {
            // The natives of Tesseract could not be loaded
            skip(task.key)
            context.log(TAG, "Could not load the reading of the text", throwable = e)
        }
    }

    /** The texts of every page of the PDF [page]: read where it had none, else kept. */
    private suspend fun readPdf(
        noteId: Long,
        page: NotePage,
        languages: List<String>,
    ): List<PageTextContent>? {
        val file = pdfOf(page) ?: return null
        val toRead = withContext(Dispatchers.IO) { pdfPagesToRead(page) } ?: return null
        val kept = withContext(Dispatchers.IO) { pdfText(page) }?.pages.orEmpty()
        val count = page.pageCount.coerceAtLeast(1)
        return (0 until count).map { index ->
            if (index in toRead) {
                recognizer.recognize(OcrImage.PdfPage(file, index), languages).also {
                    readOne(noteId)
                }
            } else kept[index]
        }
    }

    private suspend fun write(key: Key, page: NotePage, text: PageTextFile) {
        val database = database.value ?: return
        val byEditor = synchronized(lock) { key.noteId in editors }
        val result =
            DocumentPages(context, database)
                .writeReadText(key.noteId, page, text, partial = false, byEditor = byEditor)
        Log.i(TAG, "Text of a page read: ${text.pages.sumOf { it.words.size }} words, $result")
        if (result == PageTextWrite.HELD) synchronized(lock) { held[key] = Held(page, text) }
    }

    /** Writes the texts read for notes an editor held, that it may have given back now. */
    private suspend fun writeHeld() {
        val waiting = synchronized(lock) { held.toMap() }
        if (waiting.isEmpty()) return
        val database = database.value ?: return
        val documents = DocumentPages(context, database)
        var changed = false
        for ((key, text) in waiting) {
            val byEditor = synchronized(lock) { key.noteId in editors }
            val result =
                withContext(NonCancellable) {
                    documents.writeReadText(key.noteId, text.from, text.text, byEditor = byEditor)
                }
            if (result != PageTextWrite.HELD) {
                synchronized(lock) { held -= key }
                changed = true
            }
        }
        // A text thrown away (the page changed meanwhile): the page is read again
        if (changed) look()
    }

    private fun skip(key: Key) {
        synchronized(lock) { skipped += key }
    }

    /** One more page of the document [noteId] read. */
    private fun readOne(noteId: Long) {
        synchronized(lock) {
            done[noteId] = (done[noteId] ?: 0) + 1
            if (current?.key?.noteId == noteId) currentRead++
            updateProgress()
        }
    }

    /** Called with [lock] held. */
    private fun updateProgress() {
        val left = HashMap<Long, Int>()
        current?.let { left[it.key.noteId] = (it.pages - currentRead).coerceAtLeast(0) }
        queue.forEach { left[it.key.noteId] = (left[it.key.noteId] ?: 0) + it.pages }
        // A document with nothing left to read: its reading is over, the next one starts at 0
        done.keys.retainAll(left.keys)
        progress.value = left.mapValues { (noteId, pages) ->
            val read = done[noteId] ?: 0
            TextReading(read, read + pages)
        }
        active.value = queue.isNotEmpty() || current != null
    }

    /** Waits until nothing is read nor left to read (tests). */
    suspend fun awaitIdle() {
        active.first { !it }
    }

    companion object {
        private const val TAG = "NotesOcr"
        /** The engine said in the files of the texts. */
        const val ENGINE = "tesseract"
    }
}
