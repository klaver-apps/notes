package com.klaver.notes.data.document.export

import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.pdf.DocumentPdfs
import com.klaver.notes.data.document.scan.ScanNatives
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.documentpdf.UnreadablePageException
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImage
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PdfEntry
import com.klaver.notes.shared.model.pdfPlan
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.createFileSafe
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.wrapWithChooser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.fairscan.imageprocessing.ColorMode

/** What a document is exported to (design M6 B2: PDF | JPEG images). */
enum class DocumentExportFormat(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    JPEG("image/jpeg", "jpg"),
}

/**
 * The JPEG image of each page of a document (D8), at a quality of the export (D31).
 *
 * Never kept: written where it goes, as the PDF (D3).
 */
fun interface PageJpegs {
    /**
     * Gives [onImage] the JPEG of each page of [pages] in the order of the document, numbered from
     * 1 (an imported PDF gives one image a page). Every file is looked for before the first image:
     * [MissingPageFilesException] when one is not on the phone yet.
     *
     * @throws UnreadablePageException for an image or a PDF that can't be read
     * @throws IllegalArgumentException for a document without page
     */
    suspend fun write(
        pages: List<NotePage>,
        quality: ScanQuality,
        onImage: suspend (number: Int, jpeg: ByteArray) -> Unit,
    )
}

/**
 * [PageJpegs] on the phone: an image page is the image the PDF of this quality holds (a JPEG made
 * by [PdfImages], OpenCV Android for a lower quality; a page in black and white in grey, never one
 * bit a pixel); a page of an imported PDF is drawn by [renderer] on white, at the pixels of the
 * quality.
 */
class AndroidPageJpegs(
    private val renderer: PdfPageRenderer,
    private val images: PdfImages = PdfImages { ScanNatives.load() },
    private val file: (AttachmentKind, String) -> File?,
) : PageJpegs {

    /** On the files of the attachments of the app. */
    constructor(
        context: ContextWrapper,
        renderer: PdfPageRenderer,
        images: PdfImages = PdfImages { ScanNatives.load() },
    ) : this(
        renderer,
        images,
        { kind, name ->
            context.resolveAttachmentFile(
                if (kind == AttachmentKind.FILE) SUBFOLDER_FILES else SUBFOLDER_IMAGES,
                name,
            )
        },
    )

    override suspend fun write(
        pages: List<NotePage>,
        quality: ScanQuality,
        onImage: suspend (Int, ByteArray) -> Unit,
    ) {
        val plan = pages.pdfPlan()
        require(plan.entries.isNotEmpty()) { "A document without page" }
        val missing = plan.files.filter { (kind, name) -> file(kind, name)?.isFile != true }
        if (missing.isNotEmpty()) throw MissingPageFilesException(missing)
        var number = 0
        for (entry in plan.entries) {
            when (entry) {
                is PdfEntry.Image -> {
                    val jpeg =
                        withContext(Dispatchers.IO) {
                            try {
                                val bytes = file(AttachmentKind.IMAGE, entry.file)!!.readBytes()
                                // Grey for a page in black and white: a JPEG has no bit a pixel
                                val image = images.image(bytes, false, entry.rotation, quality)
                                (image as PdfImage.Jpeg).bytes
                            } catch (e: IOException) {
                                throw UnreadablePageException(entry.pageId, e)
                            } catch (e: IllegalArgumentException) {
                                throw UnreadablePageException(entry.pageId, e)
                            }
                        }
                    onImage(++number, jpeg)
                }
                is PdfEntry.ImportedPdf -> {
                    val pdf = file(AttachmentKind.FILE, entry.file)!!
                    for (index in 0 until entry.pageCount.coerceAtLeast(1)) {
                        val jpeg =
                            withContext(Dispatchers.IO) {
                                ensureActive()
                                val bitmap =
                                    renderer.render(pdf, index, quality.pdfPageSide())
                                        ?: throw UnreadablePageException(
                                            entry.pageId,
                                            IOException("Page ${index + 1} can't be drawn"),
                                        )
                                try {
                                    bitmap.jpeg(quality.jpegQuality)
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        onImage(++number, jpeg)
                    }
                }
            }
        }
    }

    private fun Bitmap.jpeg(quality: Int): ByteArray =
        ByteArrayOutputStream()
            .also { compress(Bitmap.CompressFormat.JPEG, quality, it) }
            .toByteArray()
}

/**
 * The longer side a page of an imported PDF is drawn with in [this] quality: the pixels of the
 * quality on a sheet of A4 (as a scanned page of this quality).
 */
internal fun ScanQuality.pdfPageSide(): Int = sqrt(maxPixels(ColorMode.COLOR) * A4_RATIO).toInt()

private const val A4_RATIO = 297.0 / 210.0

/**
 * The exports of a document on the phone (sous-étape 15 of `archive/document-scanning`, D8): its
 * PDF ([DocumentPdfs], the same on both apps) or the JPEG of its pages ([PageJpegs]), at a quality
 * of the export (D31), to share, to open with another app, to save by the selector of the system.
 *
 * The files shared or opened are copies in the cache ([SHARED_FOLDER], served by the FileProvider
 * of the app, under the name of the export): kept while the screen of the export is open (the other
 * app may read them later), deleted when it closes ([deleteShared]), and at the next start when the
 * app was stopped meanwhile.
 */
open class DocumentExports(
    private val context: ContextWrapper,
    private val pdfs: DocumentPdfs,
    private val jpegs: PageJpegs,
) {

    /** Writes the PDF of [pages] to [output] (left open). See [DocumentPdfs.write]. */
    suspend fun writePdf(
        pages: List<NotePage>,
        title: String,
        quality: ScanQuality,
        output: OutputStream,
    ) = pdfs.write(pages, title, quality, output)

    /** See [PageJpegs.write]. */
    suspend fun writeJpegs(
        pages: List<NotePage>,
        quality: ScanQuality,
        onImage: suspend (number: Int, jpeg: ByteArray) -> Unit,
    ) = jpegs.write(pages, quality, onImage)

    /**
     * The bytes the export of [pages] to [format] in [quality] takes: what is written, counted, not
     * kept. The same errors as the export.
     */
    open suspend fun size(
        pages: List<NotePage>,
        title: String,
        format: DocumentExportFormat,
        quality: ScanQuality,
    ): Long =
        when (format) {
            DocumentExportFormat.PDF -> {
                val counter = CountingOutputStream()
                writePdf(pages, title, quality, counter)
                counter.count
            }
            DocumentExportFormat.JPEG -> {
                var count = 0L
                writeJpegs(pages, quality) { _, jpeg -> count += jpeg.size }
                count
            }
        }

    /**
     * Writes the export of [pages] to new files of the cache, to share or open: `<name>.pdf`, or
     * one JPEG a page ([jpegNames]). An export that fails leaves nothing.
     */
    suspend fun sharedFiles(
        pages: List<NotePage>,
        name: String,
        title: String,
        format: DocumentExportFormat,
        quality: ScanQuality,
    ): List<File> =
        withContext(Dispatchers.IO) {
            val folder = File(sharedFolder(context), UUID.randomUUID().toString())
            if (!folder.mkdirs()) throw IOException("Can't create '$folder'")
            try {
                when (format) {
                    DocumentExportFormat.PDF -> {
                        val file = File(folder, "${fileName(name)}.pdf")
                        file.outputStream().buffered().use { writePdf(pages, title, quality, it) }
                        listOf(file)
                    }
                    DocumentExportFormat.JPEG -> {
                        val names = jpegNames(name, pages.pdfPlan().pageCount)
                        val files = ArrayList<File>()
                        writeJpegs(pages, quality) { number, jpeg ->
                            val file = File(folder, names[number - 1])
                            withContext(Dispatchers.IO) { file.writeBytes(jpeg) }
                            files += file
                        }
                        files
                    }
                }
            } catch (e: Throwable) {
                folder.deleteRecursively()
                throw e
            }
        }

    /**
     * Saves the JPEG of each page of [pages] in [folder] (chosen by the selector of the system), a
     * file of its own each: `<name> - 01.jpg`… A name already there is never written over: the file
     * is made beside it by the provider of the folder.
     *
     * @return the files written
     */
    suspend fun saveJpegs(
        pages: List<NotePage>,
        name: String,
        quality: ScanQuality,
        folder: DocumentFile,
    ): Int {
        val names = jpegNames(name, pages.pdfPlan().pageCount)
        var written = 0
        writeJpegs(pages, quality) { number, jpeg ->
            withContext(Dispatchers.IO) {
                val fileName = names[number - 1].removeSuffix(".jpg")
                val file =
                    folder.createFileSafe(DocumentExportFormat.JPEG.mimeType, fileName, ".jpg")
                (context.contentResolver.openOutputStream(file.uri)
                        ?: throw IOException("Can not open '${file.uri}'"))
                    .use { it.write(jpeg) }
            }
            written++
        }
        return written
    }

    /** Deletes the files shared or opened by the exports ([sharedFiles]). */
    fun deleteShared() {
        val folder = sharedFolder(context)
        if (folder.exists() && !folder.deleteRecursively()) {
            Log.w(TAG, "Deleting the files of the exports of documents failed")
        }
    }

    companion object {
        private const val TAG = "DocumentExports"

        /** In the folder of the exports, which the FileProvider serves (`cache/exported`). */
        const val SHARED_FOLDER = "exported/documents"

        fun sharedFolder(context: Context) = File(context.cacheDir, SHARED_FOLDER)

        /**
         * [name] as the name of a file: without the characters a folder of the phone refuses, never
         * empty ([fallback]).
         */
        fun fileName(name: String, fallback: String = "Document"): String =
            name.replace(FORBIDDEN, "_").trim().trim('.').take(MAX_NAME).ifBlank { fallback }

        /**
         * The names of the JPEG of [count] pages: `<name> - 01.jpg`… (in their order once sorted).
         */
        fun jpegNames(name: String, count: Int): List<String> {
            val base = fileName(name)
            val width = count.toString().length.coerceAtLeast(2)
            return (1..count).map { "$base - ${it.toString().padStart(width, '0')}.jpg" }
        }

        private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
        private const val MAX_NAME = 120
    }
}

/** Counts what is written to it, keeps nothing. */
private class CountingOutputStream : OutputStream() {
    var count = 0L
        private set

    override fun write(b: Int) {
        count++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        count += len
    }
}

/**
 * Shares [uris] (files of [format] given by [DocumentExports.sharedFiles]) to another app: `SEND`
 * for one, `SEND_MULTIPLE` for several, read only, in the chooser of the system.
 */
fun Context.documentShareIntent(
    uris: List<Uri>,
    format: DocumentExportFormat,
    title: String,
): Intent {
    require(uris.isNotEmpty())
    val intent =
        Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = format.mimeType
            if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            else putExtra(Intent.EXTRA_STREAM, uris.first())
            if (title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TITLE, title)
            }
            clipData =
                ClipData.newRawUri(null, uris.first()).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return intent.wrapWithChooser(this)
}

/** Opens [uri] (a file of [format]) with another app, read only, chosen in the system's chooser. */
fun Context.documentViewIntent(uri: Uri, format: DocumentExportFormat): Intent =
    Intent(Intent.ACTION_VIEW)
        .apply {
            setDataAndType(uri, format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        .wrapWithChooser(this)

/** The URIs the FileProvider gives to [files]. */
fun Context.sharedUris(files: List<File>): List<Uri> = files.map { getUriForFile(it) }
