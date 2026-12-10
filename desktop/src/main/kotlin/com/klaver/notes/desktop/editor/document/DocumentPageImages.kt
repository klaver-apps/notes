package com.klaver.notes.desktop.editor.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * The pages of a document drawn for its viewer (sous-étape 18 of `archive/document-scanning`): an
 * image page decrypted ([AttachmentStore]) and made the width asked, turned as the app shows it; a
 * page of an imported PDF drawn by PDFBox from its decrypted bytes, in memory only. Off the thread
 * of the interface, one at a time (PDFBox draws one page at a time).
 *
 * The images drawn are kept for the next times up to [budgetBytes], and the last PDF read stays
 * open, only while [mayKeep] says so: never for a hidden document, whose pages are read each time
 * and never kept (nothing of it stays in memory but what is on screen, as `Thumbnails`). The widths
 * asked are rounded up to a few steps ([widthStep]), so that the zoom doesn't draw a page again at
 * each step.
 *
 * An instance belongs to the tab shown (made by its composable, [close]d when it goes).
 */
class DocumentPageImages(
    private val attachments: AttachmentStore,
    /** The counter of changes of the database: a page missing is read again after a change. */
    val changes: StateFlow<Long>? = null,
    private val mayKeep: () -> Boolean = { true },
    private val budgetBytes: Long = BUDGET_BYTES,
) : AutoCloseable {
    /** What is known of a page: its image and its size in points, or [Missing]. */
    sealed interface Result {
        /**
         * @property width the width of the page in points (a page of a PDF: its own; an image: the
         *   width of an A4 page), [height] with it
         */
        data class Loaded(val image: ImageBitmap, val width: Float, val height: Float) : Result

        /** Its file is not here (not received yet) or can't be read. */
        data object Missing : Result
    }

    private val cache = LinkedHashMap<String, Result.Loaded>(INITIAL, LOAD_FACTOR, true)
    private var cacheBytes = 0L

    /**
     * The PDF read last, kept open while [mayKeep] ([PDDocument] is not thread-safe: [drawing]).
     */
    private var openPdf: Pair<String, PDDocument>? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val drawing = Dispatchers.IO.limitedParallelism(1)

    /** The page [page] drawn [widthPx] wide (at least), if it is known already. */
    fun peek(page: ViewerPage, widthPx: Int): Result.Loaded? =
        synchronized(cache) {
            if (!mayKeep()) {
                clear()
                return null
            }
            cache[key(page, widthStep(widthPx))]
        }

    /** The page [page] drawn [widthPx] wide (at least): read now, or kept from before. */
    suspend fun load(page: ViewerPage, widthPx: Int): Result {
        val width = widthStep(widthPx)
        val key = key(page, width)
        peek(page, widthPx)?.let {
            return it
        }
        val result = withContext(drawing) { draw(page, width) }
        if (result is Result.Loaded && mayKeep()) {
            synchronized(cache) {
                if (cache.put(key, result) == null) cacheBytes += result.bytes()
                trim()
            }
        }
        return result
    }

    /**
     * The number of pages of the PDF [file] of the attachments (a PDF joined to a note, shown by
     * the viewer of Notes: P10 of 21c), `null` when it is not here or can't be read. The PDF stays
     * open for its pages, while [mayKeep] says so.
     */
    suspend fun pdfPageCount(file: String): Int? =
        withContext(drawing) {
            try {
                if (!AttachmentStore.isSafeName(file)) return@withContext null
                if (!attachments.exists(AttachmentKind.FILE, file)) return@withContext null
                val kept = openPdf?.takeIf { it.first == file }?.second
                if (kept != null) return@withContext kept.numberOfPages
                val document = PDDocument.load(attachments.readBytes(AttachmentKind.FILE, file))
                val count = document.numberOfPages
                if (mayKeep()) {
                    openPdf?.second?.close()
                    openPdf = file to document
                } else document.close()
                count
            } catch (e: IOException) {
                AppLog.warning("PDF illisible : ${e.javaClass.simpleName}")
                null
            } catch (e: RuntimeException) {
                AppLog.warning("PDF illisible : ${e.javaClass.simpleName}")
                null
            }
        }

    private fun draw(page: ViewerPage, width: Int): Result =
        try {
            when (page.kind) {
                NotePageKind.IMAGE -> drawImage(page, width)
                NotePageKind.PDF -> drawPdf(page, width)
            }
        } catch (e: IOException) {
            // Never the content, only that the page could not be drawn
            AppLog.warning("Page d'un document illisible : ${e.javaClass.simpleName}")
            Result.Missing
        } catch (e: RuntimeException) {
            AppLog.warning("Page d'un document illisible : ${e.javaClass.simpleName}")
            Result.Missing
        }

    private fun drawImage(page: ViewerPage, width: Int): Result {
        if (!AttachmentStore.isSafeName(page.file)) return Result.Missing
        if (!attachments.exists(AttachmentKind.IMAGE, page.file)) return Result.Missing
        val image = Image.makeFromEncoded(attachments.readBytes(AttachmentKind.IMAGE, page.file))
        val turn = ((page.rotation % FULL_TURN) + FULL_TURN) % FULL_TURN
        val sideways = turn == QUARTER_TURN || turn == THREE_QUARTERS
        val shownWidth = if (sideways) image.height else image.width
        val shownHeight = if (sideways) image.width else image.height
        val targetWidth = minOf(width, shownWidth).coerceAtLeast(1)
        val targetHeight =
            (shownHeight.toLong() * targetWidth / shownWidth.coerceAtLeast(1))
                .toInt()
                .coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(targetWidth, targetHeight)
        val canvas = surface.canvas
        canvas.translate(targetWidth / 2f, targetHeight / 2f)
        canvas.rotate(turn.toFloat())
        val drawnWidth = if (sideways) targetHeight else targetWidth
        val drawnHeight = if (sideways) targetWidth else targetHeight
        canvas.drawImageRect(
            image,
            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            Rect.makeXYWH(
                -drawnWidth / 2f,
                -drawnHeight / 2f,
                drawnWidth.toFloat(),
                drawnHeight.toFloat(),
            ),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE),
            null,
            true,
        )
        val bitmap = surface.makeImageSnapshot().toComposeImageBitmap()
        return Result.Loaded(
            bitmap,
            A4_WIDTH_POINTS,
            A4_WIDTH_POINTS * shownHeight / shownWidth.coerceAtLeast(1),
        )
    }

    private fun drawPdf(page: ViewerPage, width: Int): Result {
        if (!AttachmentStore.isSafeName(page.file)) return Result.Missing
        if (!attachments.exists(AttachmentKind.FILE, page.file)) return Result.Missing
        val keep = mayKeep()
        val kept = openPdf?.takeIf { it.first == page.file }?.second
        val document =
            kept ?: PDDocument.load(attachments.readBytes(AttachmentKind.FILE, page.file))
        try {
            if (page.pdfIndex >= document.numberOfPages) return Result.Missing
            val pdfPage = document.getPage(page.pdfIndex)
            val box = pdfPage.cropBox
            val sideways = (pdfPage.rotation / QUARTER_TURN) % 2 != 0
            val pageWidth = (if (sideways) box.height else box.width).coerceAtLeast(1f)
            val pageHeight = (if (sideways) box.width else box.height).coerceAtLeast(1f)
            val scale = (width / pageWidth).coerceAtMost(MAX_PDF_SCALE)
            val image = PDFRenderer(document).renderImage(page.pdfIndex, scale, ImageType.RGB)
            return Result.Loaded(image.toComposeImageBitmap(), pageWidth, pageHeight)
        } finally {
            if (kept == null) {
                if (keep) {
                    openPdf?.second?.close()
                    openPdf = page.file to document
                } else document.close()
            }
        }
    }

    private fun trim() {
        val iterator = cache.entries.iterator()
        while (cacheBytes > budgetBytes && iterator.hasNext()) {
            val eldest = iterator.next()
            cacheBytes -= eldest.value.bytes()
            iterator.remove()
        }
    }

    private fun clear() {
        cache.clear()
        cacheBytes = 0
    }

    /** Forgets every page and closes the PDF kept (the tab goes, or its document was hidden). */
    override fun close() {
        synchronized(cache) { clear() }
        val pdf = openPdf
        openPdf = null
        try {
            pdf?.second?.close()
        } catch (_: IOException) {
            // Nothing to keep of it
        }
    }

    private fun Result.Loaded.bytes(): Long = image.width.toLong() * image.height * BYTES_A_PIXEL

    companion object {
        /** An image page is shown as wide as an A4 page (points) at 100 %. */
        const val A4_WIDTH_POINTS = 595f

        /** Height over width of an A4 page: the place of a page not drawn yet. */
        const val A4_RATIO = 297f / 210f

        private const val BUDGET_BYTES = 96L * 1024 * 1024
        private const val BYTES_A_PIXEL = 4
        private const val INITIAL = 16
        private const val LOAD_FACTOR = 0.75f
        private const val FULL_TURN = 360
        private const val QUARTER_TURN = 90
        private const val THREE_QUARTERS = 270
        private const val MAX_PDF_SCALE = 4f
        private const val MIN_WIDTH = 160
        private const val MAX_WIDTH = 2_400
        private const val STEP = 320

        /** [widthPx] rounded up to a step of [STEP] pixels, within 160 and 2400. */
        fun widthStep(widthPx: Int): Int {
            val clamped = widthPx.coerceIn(MIN_WIDTH, MAX_WIDTH)
            return ((clamped + STEP - 1) / STEP * STEP).coerceAtMost(MAX_WIDTH)
        }

        private fun key(page: ViewerPage, width: Int) =
            "${page.kind}:${page.file}:${page.pdfIndex}:${page.rotation}:$width"
    }
}

/**
 * The page [page] drawn [widthPx] wide, `null` while it is drawn; a page missing is read again when
 * the database changes (its file may have been received).
 */
@Composable
fun rememberPageImage(
    images: DocumentPageImages,
    page: ViewerPage,
    widthPx: Int,
): DocumentPageImages.Result? {
    val step = DocumentPageImages.widthStep(widthPx)
    // Kept while the page is drawn at another width (the zoom): the page doesn't blink
    var result by
        remember(images, page.key, page.file) {
            mutableStateOf<DocumentPageImages.Result?>(images.peek(page, step))
        }
    LaunchedEffect(images, page.key, page.file, step) {
        result = images.load(page, step)
        images.changes?.collect {
            if (result == DocumentPageImages.Result.Missing) result = images.load(page, step)
        }
    }
    return result
}
