package com.klaver.notes.desktop.main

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
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * The images of the cards (and of the editor, [maxWidth] wider): decrypted ([AttachmentStore]) and
 * made small off the thread of the interface, kept for the next times (the last [capacity] ones).
 *
 * An image whose file is not here yet (it comes from another device) is read again after the next
 * change of the database ([changes]): the card shows it once it has arrived.
 */
class Thumbnails(
    private val attachments: AttachmentStore,
    /**
     * The counter of changes of the database ([NotesDatabase.changes]), `null`: never read again.
     */
    val changes: StateFlow<Long>? = null,
    private val maxWidth: Int = MAX_WIDTH,
    private val capacity: Int = CAPACITY,
    /**
     * Whether the images may be kept at all, asked each time: `false` for the images of a hidden
     * note (the editor of one, sous-étape 23), which are read each time and never kept.
     */
    private val mayKeep: () -> Boolean = { true },
) {
    /** What is known of an image: its thumbnail, or [Missing] if it can't be read. */
    sealed interface Result {
        data class Loaded(val image: ImageBitmap) : Result

        data object Missing : Result
    }

    private val cache =
        object : LinkedHashMap<String, Result>(capacity, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Result>?) =
                size > capacity
        }

    /** When each image found missing was read ([changes]). */
    private val missingAt = HashMap<String, Long>()

    /**
     * The thumbnail of [name] if it is known already; not a missing image the database changed
     * since (it may have arrived).
     */
    fun peek(name: String): Result? =
        synchronized(cache) {
            if (!mayKeep()) {
                // (the note was hidden since they were read)
                cache.clear()
                missingAt.clear()
                return null
            }
            val result = cache[name]
            if (result == Result.Missing && (missingAt[name] ?: 0) < (changes?.value ?: 0)) null
            else result
        }

    /**
     * The thumbnail of the image [name], read once (again if it was missing). Not [keep]: read each
     * time and never kept (the images of the hidden notes: nothing of them stays here once their
     * cards are gone, sous-étape 21).
     */
    suspend fun load(name: String, keep: Boolean = true): Result {
        if (!keep || !mayKeep()) {
            synchronized(cache) {
                cache.remove(name)
                missingAt.remove(name)
            }
            return withContext(Dispatchers.IO) { read(name) }
        }
        peek(name)?.let {
            return it
        }
        val version = changes?.value ?: 0
        val result = withContext(Dispatchers.IO) { read(name) }
        synchronized(cache) {
            cache[name] = result
            if (result == Result.Missing) missingAt[name] = version else missingAt.remove(name)
        }
        return result
    }

    /**
     * Forgets the images [names]: those of a note that has just been hidden (its thumbnail, read
     * while it was shown among the other notes, must not stay here once it is hidden).
     */
    fun forget(names: Collection<String>) {
        synchronized(cache) {
            for (name in names) {
                for (key in listOf(name, pdfKey(name))) {
                    cache.remove(key)
                    missingAt.remove(key)
                }
            }
        }
    }

    private fun read(name: String): Result =
        if (name.startsWith(PDF_PREFIX)) readPdf(name.removePrefix(PDF_PREFIX))
        else
            try {
                readImage(name)
            } catch (e: IOException) {
                // Never the content, only that the image could not be read
                AppLog.warning("Image d'une carte illisible : ${e.javaClass.simpleName}")
                Result.Missing
            } catch (_: IllegalArgumentException) {
                Result.Missing
            }

    private fun readImage(name: String): Result =
        if (!attachments.exists(AttachmentKind.IMAGE, name)) Result.Missing
        else
            scaled(attachments.readBytes(AttachmentKind.IMAGE, name))?.let(Result::Loaded)
                ?: Result.Missing

    /**
     * The first page of the PDF [name] (an imported PDF, the first page of a document: sous-étape
     * 17 of `archive/document-scanning`), drawn by PDFBox from the decrypted bytes, in memory only,
     * [maxWidth] pixels wide at most.
     */
    private fun readPdf(name: String): Result =
        try {
            if (
                !AttachmentStore.isSafeName(name) || !attachments.exists(AttachmentKind.FILE, name)
            ) {
                Result.Missing
            } else {
                val bytes = attachments.readBytes(AttachmentKind.FILE, name)
                PDDocument.load(bytes).use { document ->
                    if (document.numberOfPages == 0) return Result.Missing
                    val width = document.getPage(0).mediaBox.width.coerceAtLeast(1f)
                    val scale = (maxWidth / width).coerceAtMost(MAX_PDF_SCALE)
                    Result.Loaded(
                        PDFRenderer(document).renderImage(0, scale).toComposeImageBitmap()
                    )
                }
            }
        } catch (e: IOException) {
            // Damaged, protected by a password: never the content, only that it could not be drawn
            AppLog.warning("PDF d'une carte illisible : ${e.javaClass.simpleName}")
            Result.Missing
        } catch (e: RuntimeException) {
            AppLog.warning("PDF d'une carte illisible : ${e.javaClass.simpleName}")
            Result.Missing
        }

    private fun scaled(bytes: ByteArray): ImageBitmap? {
        val image =
            try {
                Image.makeFromEncoded(bytes)
            } catch (_: IllegalArgumentException) {
                return null
            }
        if (image.width <= maxWidth) return image.toComposeImageBitmap()
        val width = maxWidth
        val height = (image.height.toLong() * maxWidth / image.width).toInt().coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()))
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }

    companion object {
        private const val PDF_PREFIX = "pdf:"

        /** A PDF is drawn at twice its size at most (a small page of a PDF on a wide card). */
        private const val MAX_PDF_SCALE = 2f

        /**
         * The name to give [load] and [rememberThumbnail] for the first page of the PDF [name] (a
         * file of the attachments) rather than an image.
         */
        fun pdfKey(name: String): String = PDF_PREFIX + name

        private const val CAPACITY = 96
        private const val LOAD_FACTOR = 0.75f
        /** Wide enough for a card of the widest window. */
        const val MAX_WIDTH = 720

        /** Wide enough for the images of the editor (640dp, at twice the scale). */
        const val EDITOR_WIDTH = 1_400
        const val EDITOR_CAPACITY = 16

        /** The image shown alone, in the whole window: big, few kept. */
        const val VIEWER_WIDTH = 3_000
        const val VIEWER_CAPACITY = 3
    }
}

/**
 * The thumbnail of [name], `null` while it is read; a missing image is read again when the database
 * changes (it may have been received).
 */
@Composable
fun rememberThumbnail(
    thumbnails: Thumbnails,
    name: String,
    /** `false`: the image of a hidden note, never kept by [thumbnails] ([Thumbnails.load]). */
    keep: Boolean = true,
): Thumbnails.Result? {
    var result by
        remember(thumbnails, name, keep) {
            mutableStateOf(if (keep) thumbnails.peek(name) else null)
        }
    LaunchedEffect(thumbnails, name, keep) {
        if (result == null) result = thumbnails.load(name, keep)
        thumbnails.changes?.collect {
            if (result == Thumbnails.Result.Missing) result = thumbnails.load(name, keep)
        }
    }
    return result
}
