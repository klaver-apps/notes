package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.settings.SettingKey
import com.klaver.notes.desktop.settings.booleanSetting
import com.klaver.notes.desktop.settings.choiceSetting
import com.klaver.notes.desktop.settings.intSetting
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.documentpdf.UnreadablePageException
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.imageWithoutMetadata
import com.klaver.notes.scancore.pdf.PdfImage
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PdfEntry
import com.klaver.notes.shared.model.ReadableLines
import com.klaver.notes.shared.model.linesByPage
import com.klaver.notes.shared.model.pdfPlan
import com.klaver.notes.shared.model.textsByPage
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.fairscan.imageprocessing.ColorMode

/**
 * The settings of the exports of a document (sous-étape 18 of `archive/document-scanning`, design
 * P5 C, D31): the default quality under the key and in the values of Android
 * (`NotesPreferences.documentExportQuality`: a file of settings exported by one app is imported by
 * the other), and whether the PC asks for it at each export (its own).
 */
object DocumentSettings {
    /** Low, Balanced (the default, as Android) or High: `low`, `balanced`, `high`. */
    val ExportQuality =
        choiceSetting(
            "documentExportQuality",
            ScanQuality.BALANCED,
            mapOf(
                ScanQuality.LOW to "low",
                ScanQuality.BALANCED to "balanced",
                ScanQuality.HIGH to "high",
            ),
        )

    /**
     * Whether "Export as PDF…" asks for the quality (the dialog of P5 B) before the file is chosen;
     * otherwise the default quality is used without a question. "Open with the default app" never
     * asks. Proper to the PC (Android shows the quality on its screen "Export").
     */
    val AskQuality = booleanSetting("desktopAskExportQuality", true)

    /**
     * The width of the panel of the note in the tab of a document (dp), chosen by dragging its edge
     * (P15 of 21c); 0: the width of the design. A state of the window, proper to the PC: not
     * exported, as `desktopLabelsFolded`.
     */
    val PanelWidth = intSetting("desktopDocumentPanelWidth", 0, 0..MAX_PANEL_WIDTH_SETTING)

    /** What "Export / Import / Reset settings…" handle. */
    val exported: List<SettingKey<*>> = listOf(ExportQuality, AskQuality)

    private const val MAX_PANEL_WIDTH_SETTING = 4000
}

/** How an export of a document ended. */
sealed interface DocumentExportResult {
    /** Written: the files made ([files] has one file for a PDF, one a page for the JPEG). */
    data class Done(val files: List<File>) : DocumentExportResult

    /** The document has no page: nothing to export. */
    data object NoPages : DocumentExportResult

    /** Files of its pages are not on this computer yet (the synchronisation brings them). */
    data object MissingFiles : DocumentExportResult

    /** A page can't be read (an image or a PDF damaged). */
    data object Unreadable : DocumentExportResult

    /** Nothing could be written (a folder that refuses, a full disk). */
    data object Failed : DocumentExportResult

    /** "Open with the default app": the PDF is made, but no application took it. */
    data object NoApp : DocumentExportResult
}

/**
 * The exports of a document on the computer (sous-étape 18 of `archive/document-scanning`, D9, P5):
 * its PDF ([DocumentPdfs], the same as on the phone) to a file chosen by the user or opened with
 * the default application of the desktop, the JPEG of its pages, the image of one page, the PDF
 * beside its export as a text (D29), and the text read from its pages for the viewer.
 *
 * Nothing of a document goes in clear elsewhere than where the user asks, or [temp] (the memory of
 * the session): the PDF opened with another application is a file of [temp], kept until the app
 * stops (the other application reads it when it wants).
 *
 * Every function runs off the thread of the interface (`Dispatchers.IO`).
 */
class DocumentExports(
    private val storage: NotesStorage,
    private val temp: PrivateTemp,
    private val pdfs: DocumentPdfs = DocumentPdfs(storage, temp),
    private val images: PdfImages = PdfImages { OpenCvNative.load() },
) {
    /** The attachments the pages are read from (the viewer draws them). */
    val attachments: AttachmentStore
        get() = storage.attachments

    /** The counter of changes of the database: a page not received yet is read again after one. */
    val changes: StateFlow<Long>
        get() = storage.database.changes

    /**
     * The text read from each page of [pages], page after page (`textsByPage`: a PDF gives one a
     * page), read from the files of the texts; empty for a page without one.
     */
    suspend fun pageTexts(pages: List<NotePage>): List<String> =
        withContext(Dispatchers.IO) { pages.textsByPage(storage.pageTexts::read) }

    /**
     * The lines of the text read from each page of [pages], page after page as [pageTexts]: all of
     * them and the readable ones (`readableLines`); empty for a page without text.
     */
    suspend fun pageLines(pages: List<NotePage>): List<ReadableLines> =
        withContext(Dispatchers.IO) { pages.linesByPage(storage.pageTexts::read) }

    /** The PDF of [note] in [quality] to [output] (left open); throws as [DocumentPdfs.write]. */
    private fun writePdf(note: Note, quality: ScanQuality, output: OutputStream) {
        pdfs.write(note.pages, note.title, quality, output)
    }

    /**
     * How many bytes the PDF of [note] weighs in [quality], measured by writing it without keeping
     * it (as Android does); `null` if it can't be made (pages missing or unreadable, none).
     */
    suspend fun pdfSize(note: Note, quality: ScanQuality): Long? =
        withContext(Dispatchers.IO) {
            if (note.pages.pdfPlan().entries.isEmpty()) return@withContext null
            try {
                val counter = CountingOutputStream()
                writePdf(note, quality, counter)
                counter.count
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    /**
     * "Export as PDF…": the PDF of [note] in [quality] written to [target] (the file the user
     * chose). Nothing is left there when it fails.
     */
    suspend fun exportPdf(note: Note, quality: ScanQuality, target: File): DocumentExportResult =
        withContext(Dispatchers.IO) {
            if (note.pages.pdfPlan().entries.isEmpty()) return@withContext NoPagesResult
            guarded(target) {
                target.outputStream().buffered().use { writePdf(note, quality, it) }
                DocumentExportResult.Done(listOf(target))
            }
        }

    /**
     * "Open with the default app": the PDF of [note] in [quality], named after its title, in a
     * folder of [temp] (never elsewhere), then given to [opener] (`xdg-open`).
     */
    suspend fun openWithDefaultApp(
        note: Note,
        quality: ScanQuality,
        opener: FileOpener,
    ): DocumentExportResult {
        val made =
            withContext(Dispatchers.IO) {
                if (note.pages.pdfPlan().entries.isEmpty()) return@withContext NoPagesResult
                val folder =
                    try {
                        temp.newDirectory()
                    } catch (e: IOException) {
                        AppLog.warning(
                            "Dossier temporaire indisponible : ${e.javaClass.simpleName}"
                        )
                        return@withContext DocumentExportResult.Failed
                    }
                val file = File(folder, pdfFileName(note.title))
                guarded(file) {
                    file.outputStream().buffered().use { writePdf(note, quality, it) }
                    DocumentExportResult.Done(listOf(file))
                }
            }
        if (made !is DocumentExportResult.Done) return made
        return if (opener.open(made.files.single())) made else DocumentExportResult.NoApp
    }

    /**
     * "Save the pages as JPEG…": one JPEG a page of [note] in [quality] in [folder], named
     * `<title> - 01.jpg`… (as Android), never over a file already there (` (1)` added to the
     * title). An image page is the image of the PDF of this quality (grey for a page in black and
     * white); a page of an imported PDF is drawn on white by PDFBox. Nothing is left when it fails.
     */
    suspend fun exportJpegs(note: Note, quality: ScanQuality, folder: File): DocumentExportResult =
        withContext(Dispatchers.IO) {
            val plan = note.pages.pdfPlan()
            if (plan.entries.isEmpty()) return@withContext NoPagesResult
            val missing = plan.files.filterNot { (kind, name) -> exists(kind, name) }
            if (missing.isNotEmpty()) return@withContext DocumentExportResult.MissingFiles
            val names = freeJpegNames(folder, note.title, plan.pageCount)
            val written = ArrayList<File>()
            try {
                var number = 0
                for (entry in plan.entries) {
                    when (entry) {
                        is PdfEntry.Image -> {
                            val jpeg = imageJpeg(entry, quality)
                            written += write(File(folder, names[number++]), jpeg)
                        }
                        is PdfEntry.ImportedPdf -> {
                            val bytes =
                                storage.attachments.readBytes(AttachmentKind.FILE, entry.file)
                            val pages = pdfPageJpegs(entry.pageId, bytes, entry.pageCount, quality)
                            for (jpeg in pages) written +=
                                write(File(folder, names[number++]), jpeg)
                        }
                    }
                }
                DocumentExportResult.Done(written)
            } catch (e: UnreadablePageException) {
                written.forEach(File::delete)
                AppLog.warning(
                    "Page illisible à l'export en JPEG : ${e.cause?.javaClass?.simpleName}"
                )
                DocumentExportResult.Unreadable
            } catch (e: IOException) {
                written.forEach(File::delete)
                AppLog.warning("Export en JPEG impossible : ${e.javaClass.simpleName}")
                DocumentExportResult.Failed
            }
        }

    /**
     * "Save the image…" of a page in the edition mode: the file the page shows ([name], an image of
     * the attachments), written to [target] without what it says of itself (EXIF of a photo kept as
     * it is, texts of a PNG: [imageWithoutMetadata], P8 of 21c); the file kept is unchanged.
     */
    suspend fun savePageImage(name: String, target: File): DocumentExportResult =
        withContext(Dispatchers.IO) {
            if (!exists(AttachmentKind.IMAGE, name))
                return@withContext DocumentExportResult.MissingFiles
            try {
                val bytes = storage.attachments.readBytes(AttachmentKind.IMAGE, name)
                target.writeBytes(imageWithoutMetadata(bytes))
                DocumentExportResult.Done(listOf(target))
            } catch (e: IOException) {
                target.delete()
                AppLog.warning("Image d'une page non enregistrée : ${e.javaClass.simpleName}")
                DocumentExportResult.Failed
            }
        }

    /**
     * The PDF of [document] beside [file], its export as a text (D29, as `exportDocumentPdfBeside`
     * of Android): `<name>.pdf` in the same folder, the name of [file] without its extension, or
     * the first free name after it (`Bail (1).pdf`). `false` when it can't be made (pages missing
     * or unreadable): nothing is left then.
     */
    fun writePdfBeside(document: Note, file: File, quality: ScanQuality): Boolean {
        val folder = file.parentFile ?: return false
        if (document.pages.pdfPlan().entries.isEmpty()) return false
        val taken = folder.list().orEmpty().toHashSet()
        val base = file.nameWithoutExtension
        var name = "$base.pdf"
        var index = 0
        while (name in taken) name = "$base (${++index}).pdf"
        val target = File(folder, name)
        return try {
            target.outputStream().buffered().use { writePdf(document, quality, it) }
            true
        } catch (e: IOException) {
            target.delete()
            AppLog.warning(
                "PDF d'un document non fait à côté de son export : ${e.javaClass.simpleName}"
            )
            false
        } catch (e: IllegalArgumentException) {
            target.delete()
            false
        }
    }

    private inline fun guarded(
        target: File,
        write: () -> DocumentExportResult,
    ): DocumentExportResult =
        try {
            write()
        } catch (_: MissingPageFilesException) {
            target.delete()
            DocumentExportResult.MissingFiles
        } catch (e: UnreadablePageException) {
            target.delete()
            AppLog.warning("Page illisible à l'export : ${e.cause?.javaClass?.simpleName}")
            DocumentExportResult.Unreadable
        } catch (e: IOException) {
            target.delete()
            AppLog.warning("Export du PDF impossible : ${e.javaClass.simpleName}")
            DocumentExportResult.Failed
        } catch (_: IllegalArgumentException) {
            target.delete()
            NoPagesResult
        }

    private fun exists(kind: AttachmentKind, name: String): Boolean =
        AttachmentStore.isSafeName(name) && storage.attachments.exists(kind, name)

    private fun imageJpeg(entry: PdfEntry.Image, quality: ScanQuality): ByteArray =
        try {
            val bytes = storage.attachments.readBytes(AttachmentKind.IMAGE, entry.file)
            // Grey for a page in black and white: a JPEG has no bit a pixel
            (images.image(bytes, false, entry.rotation, quality) as PdfImage.Jpeg).bytes
        } catch (e: IOException) {
            throw UnreadablePageException(entry.pageId, e)
        } catch (e: IllegalArgumentException) {
            throw UnreadablePageException(entry.pageId, e)
        } catch (e: UnsatisfiedLinkError) {
            throw UnreadablePageException(entry.pageId, IOException(e))
        }

    /**
     * The pages of the PDF [bytes] drawn on white, each a JPEG of [quality] whose longest side is
     * the one of an A4 page of the pixels of the quality (as `pdfPageSide` of Android).
     */
    private fun pdfPageJpegs(
        pageId: String,
        bytes: ByteArray,
        count: Int,
        quality: ScanQuality,
    ): List<ByteArray> =
        try {
            PDDocument.load(bytes).use { document ->
                val renderer = PDFRenderer(document)
                val side = sqrt(quality.maxPixels(ColorMode.COLOR) * A4_RATIO).toFloat()
                (0 until minOf(count.coerceAtLeast(1), document.numberOfPages)).map { index ->
                    val box = document.getPage(index).mediaBox
                    val longest = maxOf(box.width, box.height).coerceAtLeast(1f)
                    val image = renderer.renderImage(index, side / longest, ImageType.RGB)
                    jpeg(image, quality.jpegQuality)
                }
            }
        } catch (e: IOException) {
            throw UnreadablePageException(pageId, e)
        } catch (e: RuntimeException) {
            throw UnreadablePageException(pageId, IOException(e))
        }

    private fun jpeg(image: java.awt.image.BufferedImage, quality: Int): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val output = ByteArrayOutputStream()
        try {
            ImageIO.createImageOutputStream(output).use { stream ->
                writer.output = stream
                val param =
                    writer.defaultWriteParam.apply {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = quality / PERCENT
                    }
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return output.toByteArray()
    }

    private fun write(file: File, bytes: ByteArray): File = file.also { it.writeBytes(bytes) }

    companion object {
        private val NoPagesResult = DocumentExportResult.NoPages
        private const val A4_RATIO = 297.0 / 210.0
        private const val PERCENT = 100f
        private const val MAX_NAME = 120
        private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")

        /**
         * [title] as the name of a file: without the characters a folder refuses, never empty
         * ("Document"), as `DocumentExports.fileName` of Android.
         */
        fun fileName(title: String): String =
            title.replace(FORBIDDEN, "_").trim().trim('.').take(MAX_NAME).ifBlank { "Document" }

        /** The name of the PDF of a document titled [title]: `<title>.pdf`. */
        fun pdfFileName(title: String): String = fileName(title) + ".pdf"

        /** The names of the JPEG of [count] pages: `<title> - 01.jpg`… (as Android). */
        fun jpegNames(title: String, count: Int): List<String> {
            val base = fileName(title)
            val width = count.toString().length.coerceAtLeast(2)
            return (1..count).map { "$base - ${it.toString().padStart(width, '0')}.jpg" }
        }

        /** [jpegNames] that are not in [folder] yet: ` (1)`, ` (2)`… after the title if needed. */
        internal fun freeJpegNames(folder: File, title: String, count: Int): List<String> {
            val taken = folder.list().orEmpty().toHashSet()
            var index = 0
            var names = jpegNames(title, count)
            while (names.any { it in taken }) names =
                jpegNames("${fileName(title)} (${++index})", count)
            return names
        }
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
