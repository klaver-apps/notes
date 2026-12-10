package com.klaver.notes.desktop.scan

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.documentcrop.ReworkedPage
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.documentcrop.opticalMeasures
import com.klaver.notes.documentcrop.reworkPhoto
import com.klaver.notes.documentcrop.toColorMode
import com.klaver.notes.documentcrop.toPageQuad
import com.klaver.notes.documentcrop.toQuad
import com.klaver.notes.documentpdf.PdfDocumentText
import com.klaver.notes.documentpdf.PdfPageRemoval
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.findPageOnPhoto
import com.klaver.notes.scancore.reworkPage
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.pdfImportText
import com.klaver.notes.shared.model.withoutPage
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** What working a page again did ([DocumentReworks.rework]). */
enum class ReworkResult {
    /** The page was made again and written. */
    DONE,

    /** The settings asked are those of the page already: nothing to do. */
    UNCHANGED,

    /** The page or the document is gone, or the page is a PDF (D4: kept as it is). */
    GONE,

    /** The photo of the page is not on this computer yet (it comes with the synchronisation). */
    NO_ORIGINAL,

    /** The page waits for its first processing on the phone: its frame is not known yet. */
    PROCESSING,

    /** OpenCV could not be loaded, the photo could not be read, the file could not be written. */
    FAILED,
}

/**
 * The pages of a document worked again on the computer (sous-étape 19 of
 * `archive/document-scanning`, design P2 É and P3 A, D10, D25): rotation, colour mode, crop on the
 * photo of the page, "Detect", order and deletion. A page is always made again **from its photo**,
 * never from its processed file, by the same code as the phone ([reworkPhoto], `reworkPage` of
 * `:scan-core`, high quality): the same settings give the same page on both apps
 * (`PageReworkContract`).
 *
 * A page worked again gets a new processed file (a file is never changed) and keeps its text: the
 * search still finds it, and it is "to read again" by itself (its fingerprint changed,
 * `NotePage.needsText`): the phone reads it again in the background when it receives it (D25).
 *
 * One page at a time, in the order asked (two "Right" in a row make half a turn, each from the page
 * the one before wrote); a page that changed meanwhile (received from the phone) is made again from
 * the page as it is now, three times at most. Everything off the thread of the interface; the
 * photos in clear stay in memory, never on the disk.
 *
 * @param loadOpenCv loads OpenCV (`OpenCvNative`); throws when it can't
 * @param scope where the pages are made (off the thread of the interface): a page asked is made
 *   even when the tab that asked closes meanwhile
 */
class DocumentReworks(
    private val storage: NotesStorage,
    private val loadOpenCv: () -> Unit = { OpenCvNative.load() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val attachments: AttachmentStore
        get() = storage.attachments

    private val reworks = Mutex()

    private val _working = MutableStateFlow<Set<String>>(emptySet())

    /** The pages (their identities) being made again or waiting to be, for the screens. */
    val working: StateFlow<Set<String>> = _working.asStateFlow()

    /**
     * Makes the page [pageId] of the document [noteId] again from its photo, with the settings
     * [change] gives from those it has (an image kept as it is has none yet: the whole image,
     * upright).
     */
    suspend fun rework(
        noteId: String,
        pageId: String,
        change: (PageSettings) -> PageSettings,
    ): ReworkResult =
        // In the scope of the reworks, not of the tab: a page asked is made even if its tab closes
        scope
            .async {
                _working.update { it + pageId }
                try {
                    reworks.withLock { reworkNow(noteId, pageId, change) }
                } finally {
                    _working.update { it - pageId }
                }
            }
            .await()

    private fun reworkNow(
        noteId: String,
        pageId: String,
        change: (PageSettings) -> PageSettings,
    ): ReworkResult {
        repeat(ATTEMPTS) {
            val page =
                storage.documents.pages(noteId)?.firstOrNull { it.id == pageId }
                    ?: return ReworkResult.GONE
            if (page.kind != NotePageKind.IMAGE || page.original == null) return ReworkResult.GONE
            if (page.awaitsProcessing) return ReworkResult.PROCESSING
            val from = page.settings ?: PageSettings()
            val settings = change(from)
            if (settings == from && page.processed != null) return ReworkResult.UNCHANGED
            val original = originalOf(page) ?: return ReworkResult.NO_ORIGINAL
            val made =
                try {
                    loadOpenCv()
                    reworkPhoto(original, settings)
                } catch (e: LinkageError) {
                    AppLog.warning("Page non retravaillée : OpenCV indisponible")
                    return ReworkResult.FAILED
                } catch (e: IllegalStateException) {
                    AppLog.warning("Page non retravaillée : OpenCV indisponible")
                    return ReworkResult.FAILED
                } catch (e: IllegalArgumentException) {
                    AppLog.warning("Page non retravaillée : photo illisible")
                    return ReworkResult.FAILED
                } catch (e: OutOfMemoryError) {
                    AppLog.warning("Page non retravaillée : mémoire insuffisante")
                    return ReworkResult.FAILED
                }
            when (write(noteId, page, made)) {
                PageTextWrite.WRITTEN -> return ReworkResult.DONE
                // Changed meanwhile (the phone): again, from the page as it is now
                PageTextWrite.CHANGED -> Unit
                null -> return ReworkResult.FAILED
                else -> return ReworkResult.GONE
            }
        }
        return ReworkResult.FAILED
    }

    /** Writes [made] as the new processed file of [page]; the file is deleted when not kept. */
    private fun write(noteId: String, page: NotePage, made: ReworkedPage): PageTextWrite? {
        val name = AttachmentStore.newAttachmentName(made.extension)
        try {
            attachments.add(AttachmentKind.IMAGE, name, made.bytes.inputStream())
        } catch (e: IOException) {
            AppLog.warning("Page non retravaillée : ${e.javaClass.simpleName}")
            attachments.delete(AttachmentKind.IMAGE, name)
            return null
        }
        val written = storage.documents.reworkProcessed(noteId, page, name, made.settings)
        if (written != PageTextWrite.WRITTEN) attachments.delete(AttachmentKind.IMAGE, name)
        return written
    }

    /** The bytes of the photo of [page], decrypted; `null` when it is not on this computer. */
    private fun originalOf(page: NotePage): ByteArray? {
        val name = page.original?.localName ?: return null
        if (!attachments.exists(AttachmentKind.IMAGE, name)) return null
        return try {
            attachments.readBytes(AttachmentKind.IMAGE, name)
        } catch (e: IOException) {
            AppLog.warning("Photo d'une page illisible : ${e.javaClass.simpleName}")
            null
        }
    }

    /** Moves the entry [pageId] of the document [noteId] to [index] (its place once taken out). */
    suspend fun move(noteId: String, pageId: String, index: Int): Boolean =
        withContext(Dispatchers.IO) { storage.documents.move(noteId, pageId, index) }

    /** Removes the entry [pageId] (a page, or an imported PDF whole); its files are deleted. */
    suspend fun remove(noteId: String, pageId: String): Boolean =
        withContext(Dispatchers.IO) { storage.documents.remove(noteId, listOf(pageId)) }

    /**
     * "Delete" on the page [index] (from 0) of the imported PDF [pageId] (P9 of 21c of
     * `archive/document-scanning`): that page only. The PDF is written again without it
     * ([PdfPageRemoval], the same as the phone) as a new file, which the entry names instead; its
     * text loses the text of that page (`PageTextFile.withoutPage`; taken out of the new PDF again
     * when the text of before is not here). The only page of a PDF takes the entry with it. An
     * entry changed meanwhile (received from the phone) is read again, three times at most. In the
     * scope of the reworks, as [rework]: written even when the tab closes meanwhile.
     */
    suspend fun removePdfPage(noteId: String, pageId: String, index: Int): ReworkResult =
        scope
            .async {
                _working.update { it + pageId }
                try {
                    reworks.withLock { removePdfPageNow(noteId, pageId, index) }
                } finally {
                    _working.update { it - pageId }
                }
            }
            .await()

    private fun removePdfPageNow(noteId: String, pageId: String, index: Int): ReworkResult {
        repeat(ATTEMPTS) {
            val entry =
                storage.documents.pages(noteId)?.firstOrNull { it.id == pageId }
                    ?: return ReworkResult.GONE
            if (entry.kind != NotePageKind.PDF || index !in 0 until entry.pageCount) {
                return ReworkResult.GONE
            }
            if (entry.pageCount <= 1) {
                return when (storage.documents.removePdfPage(noteId, entry, index, null, null)) {
                    PageTextWrite.WRITTEN -> ReworkResult.DONE
                    PageTextWrite.CHANGED -> return@repeat
                    else -> ReworkResult.GONE
                }
            }
            val source = entry.original?.localName ?: return ReworkResult.GONE
            if (!attachments.exists(AttachmentKind.FILE, source)) return ReworkResult.NO_ORIGINAL
            val name = AttachmentStore.newAttachmentName(PDF_EXTENSION)
            val written =
                try {
                    val bytes =
                        ByteArrayOutputStream()
                            .also { output ->
                                attachments.open(AttachmentKind.FILE, source).use {
                                    PdfPageRemoval.write(it, index, output)
                                }
                            }
                            .toByteArray()
                    attachments.add(AttachmentKind.FILE, name, bytes.inputStream())
                    val text =
                        entry.text
                            ?.file
                            ?.takeIf { it.isNotEmpty() }
                            ?.let(storage.pageTexts::read)
                            ?.takeIf { it.pages.size == entry.pageCount }
                            ?.withoutPage(index) ?: pdfText(bytes)
                    storage.documents.removePdfPage(noteId, entry, index, name, text)
                } catch (e: IOException) {
                    AppLog.warning("Page d'un PDF non retirée : ${e.javaClass.simpleName}")
                    attachments.delete(AttachmentKind.FILE, name)
                    return ReworkResult.FAILED
                } catch (e: RuntimeException) {
                    AppLog.warning("Page d'un PDF non retirée : ${e.javaClass.simpleName}")
                    attachments.delete(AttachmentKind.FILE, name)
                    return ReworkResult.FAILED
                }
            when (written) {
                PageTextWrite.WRITTEN -> return ReworkResult.DONE
                // Changed meanwhile (the phone): again, from the entry as it is now
                PageTextWrite.CHANGED -> attachments.delete(AttachmentKind.FILE, name)
                else -> {
                    attachments.delete(AttachmentKind.FILE, name)
                    return ReworkResult.GONE
                }
            }
        }
        return ReworkResult.FAILED
    }

    /** The text taken out of the PDF [bytes] (D36), as at its import; `null` if it can't be. */
    private fun pdfText(bytes: ByteArray): PageTextFile? =
        try {
            val texts = PdfDocumentText.pageTexts(bytes.inputStream())
            pdfImportText(texts, texts.size, System.currentTimeMillis()).file
        } catch (e: IOException) {
            AppLog.warning("Texte d'un PDF non extrait : ${e.javaClass.simpleName}")
            null
        }

    /**
     * The photo of [page] opened for its crop (design P3 A), `null` when it is not on this computer
     * or can't be read. To [ReworkPhoto.close] when the crop closes.
     */
    suspend fun openPhoto(page: NotePage): ReworkPhoto? =
        withContext(Dispatchers.IO) {
            val bytes = originalOf(page) ?: return@withContext null
            try {
                loadOpenCv()
                val photo = decodeOriginal(bytes)
                try {
                    val shown = reduced(photo, SHOWN_SIDE)
                    val image =
                        try {
                            shown.toImageBitmap()
                        } finally {
                            shown.release()
                        }
                    ReworkPhoto(photo.width(), photo.height(), image, reduced(photo, PREVIEW_SIDE))
                } finally {
                    photo.release()
                }
            } catch (e: LinkageError) {
                AppLog.warning("Photo non ouverte : OpenCV indisponible")
                null
            } catch (e: IllegalStateException) {
                AppLog.warning("Photo non ouverte : OpenCV indisponible")
                null
            } catch (e: IllegalArgumentException) {
                AppLog.warning("Photo non ouverte : illisible")
                null
            } catch (e: OutOfMemoryError) {
                AppLog.warning("Photo non ouverte : mémoire insuffisante")
                null
            }
        }

    /**
     * "Detect" (design P3, D10): the frame of the page found on [photo] by classical OpenCV (no
     * segmentation model on the computer), each point from 0 to 1 before rotation; `null` when none
     * is found.
     */
    suspend fun detect(photo: ReworkPhoto): PageQuad? =
        withContext(Dispatchers.IO) { photo.withSmall { findPageOnPhoto(it)?.toPageQuad() } }
            .getOrNull()

    /**
     * What the page would be with [settings] in each colour mode (`null`: automatic), small, for
     * the choice of the colour and the result (P3): made as the page will be, from the photo
     * reduced.
     */
    suspend fun previews(
        photo: ReworkPhoto,
        settings: PageSettings,
        modes: List<PageColorMode?>,
    ): Map<PageColorMode?, ImageBitmap> =
        withContext(Dispatchers.IO) {
                photo.withSmall { small ->
                    modes.associateWith { mode ->
                        val page =
                            reworkPage(
                                small,
                                settings.quad?.toQuad(),
                                settings.rotation,
                                mode?.toColorMode(),
                                settings.autoColorMode?.toColorMode(),
                                ScanQuality.LOW,
                                settings.opticalMeasures(),
                            )
                        Image.makeFromEncoded(page.bytes).toComposeImageBitmap()
                    }
                }
            }
            .getOrNull()
            .orEmpty()

    companion object {
        private const val ATTEMPTS = 3
        private const val PDF_EXTENSION = "pdf"

        /** The longer side of the photo shown by the crop (as the crop of the phone, 2048). */
        const val SHOWN_SIDE = 2048

        /** The longer side of the photo the previews and "Detect" are made from. */
        const val PREVIEW_SIDE = 1024

        private fun reduced(photo: Mat, side: Int): Mat {
            val scale = minOf(1.0, side.toDouble() / max(photo.width(), photo.height()))
            val small = Mat()
            if (scale >= 1.0) photo.copyTo(small)
            else
                Imgproc.resize(
                    photo,
                    small,
                    Size(photo.width() * scale, photo.height() * scale),
                    0.0,
                    0.0,
                    Imgproc.INTER_AREA,
                )
            return small
        }

        /** The pixels of [this] (BGR) as an image of Compose. */
        internal fun Mat.toImageBitmap(): ImageBitmap {
            val bgra = Mat()
            Imgproc.cvtColor(
                this,
                bgra,
                if (channels() == 1) Imgproc.COLOR_GRAY2BGRA else Imgproc.COLOR_BGR2BGRA,
            )
            val bytes = ByteArray((bgra.total() * 4).toInt())
            bgra.get(0, 0, bytes)
            val bitmap = Bitmap()
            bitmap.allocPixels(
                ImageInfo(bgra.width(), bgra.height(), ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
            )
            bitmap.installPixels(bytes)
            bitmap.setImmutable()
            bgra.release()
            return bitmap.asComposeImageBitmap()
        }
    }
}

/**
 * The photo of a page opened for its crop: its size, the image shown ([shown], at most
 * [DocumentReworks.SHOWN_SIDE]) and a smaller copy of its pixels for the previews and "Detect",
 * which [close] lets go. Never on the disk.
 */
class ReworkPhoto
internal constructor(
    val width: Int,
    val height: Int,
    val shown: ImageBitmap,
    private val small: Mat,
) : AutoCloseable {
    private var closed = false

    /** [block] on the small copy of the pixels; `null` once closed. */
    internal fun <T> withSmall(block: (Mat) -> T): Result<T> =
        synchronized(this) {
            if (closed) Result.failure(IllegalStateException("closed"))
            else
                try {
                    Result.success(block(small))
                } catch (e: OutOfMemoryError) {
                    Result.failure(e)
                }
        }

    override fun close() =
        synchronized(this) {
            if (!closed) {
                closed = true
                small.release()
            }
        }
}
