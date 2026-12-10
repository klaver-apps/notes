package com.klaver.notes.data.document.pdf

import android.content.ContextWrapper
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.scan.ScanNatives
import com.klaver.notes.documentpdf.DocumentPdfFiles
import com.klaver.notes.documentpdf.DocumentPdfInfo
import com.klaver.notes.documentpdf.DocumentPdfWriter
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.resolveAttachmentFile
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The PDF of a document on the phone (sous-étape 14 of `archive/document-scanning`): the writer of
 * both apps ([DocumentPdfWriter], over pdfbox-android) on the files of the attachments, OpenCV
 * Android for a quality lower than the one kept, and a scratch folder in the cache, emptied after
 * each PDF. The PDF is never kept (D3): the export (15) writes it where it goes (a file shared, a
 * document of the system, a file to open with another app).
 *
 * @param images the images of the pages; OpenCV Android by default (a fake in the tests:
 *   Robolectric can't load it)
 */
class DocumentPdfs(
    private val context: ContextWrapper,
    private val images: PdfImages = PdfImages { ScanNatives.load() },
) {

    /**
     * Writes the PDF of the document of [pages] to [output] (left open), on a thread of the I/O:
     * see [DocumentPdfWriter.write] for what it holds and throws. Stopped between two pages when
     * the coroutine is cancelled.
     *
     * @param title the title of the document, put in the properties of the PDF
     * @param onPage told the number of pages written so far (a PDF imported counts all its pages)
     */
    suspend fun write(
        pages: List<NotePage>,
        title: String,
        quality: ScanQuality,
        output: OutputStream,
        onPage: (Int) -> Unit = {},
    ) =
        withContext(Dispatchers.IO) {
            PDFBoxResourceLoader.init(context.applicationContext)
            val scratch = File(context.cacheDir, "pdf-scratch/${UUID.randomUUID()}")
            try {
                DocumentPdfWriter(images, scratch).write(
                    pages,
                    files,
                    quality,
                    output,
                    DocumentPdfInfo(title),
                ) { written ->
                    ensureActive()
                    onPage(written)
                }
            } finally {
                scratch.deleteRecursively()
            }
        }

    private val files =
        object : DocumentPdfFiles {
            private fun file(kind: AttachmentKind, name: String): File? =
                context.resolveAttachmentFile(
                    if (kind == AttachmentKind.FILE) SUBFOLDER_FILES else SUBFOLDER_IMAGES,
                    name,
                )

            override fun exists(kind: AttachmentKind, name: String): Boolean =
                file(kind, name)?.isFile == true

            override fun open(kind: AttachmentKind, name: String): InputStream =
                file(kind, name)?.inputStream() ?: throw FileNotFoundException(name)

            override fun text(name: String): PageTextFile? = PageTexts.read(context, name)
        }
}
