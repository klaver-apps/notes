package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.documentpdf.DocumentPdfFiles
import com.klaver.notes.documentpdf.DocumentPdfInfo
import com.klaver.notes.documentpdf.DocumentPdfWriter
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream

/**
 * The PDF of a document on the computer (sous-étape 14 of `archive/document-scanning`): the writer
 * of both apps ([DocumentPdfWriter], over Apache PDFBox) on the attachments of the data folder,
 * decrypted as they are read, OpenCV for a quality lower than the one kept ([OpenCvNative]). What
 * PDFBox can't keep in memory goes to a folder of [temp] only, emptied after each PDF: nothing of a
 * document in clear goes elsewhere (`/tmp` included). The PDF is never kept (D3): the caller (18)
 * writes it where it goes (a file of [temp] opened with the app of the system, a file chosen by the
 * user).
 */
class DocumentPdfs(
    private val storage: NotesStorage,
    private val temp: PrivateTemp,
    private val images: PdfImages = PdfImages { OpenCvNative.load() },
) {

    /**
     * Writes the PDF of the document of [pages] to [output] (left open). Blocks (files, OpenCV,
     * PDFBox): never on the thread of the interface. See [DocumentPdfWriter.write] for what it
     * holds and throws.
     *
     * @param title the title of the document, put in the properties of the PDF
     * @param onPage told the number of pages written so far; it may throw to stop
     */
    fun write(
        pages: List<NotePage>,
        title: String,
        quality: ScanQuality,
        output: OutputStream,
        onPage: (Int) -> Unit = {},
    ) {
        val scratch = temp.newDirectory()
        try {
            DocumentPdfWriter(images, scratch)
                .write(pages, files, quality, output, DocumentPdfInfo(title), onPage)
        } finally {
            scratch.deleteRecursively()
        }
    }

    private val files =
        object : DocumentPdfFiles {
            override fun exists(kind: AttachmentKind, name: String): Boolean =
                AttachmentStore.isSafeName(name) && storage.attachments.exists(kind, name)

            override fun open(kind: AttachmentKind, name: String): InputStream {
                if (!exists(kind, name)) throw FileNotFoundException(name)
                return storage.attachments.open(kind, name)
            }

            override fun text(name: String): PageTextFile? = storage.pageTexts.read(name)
        }
}
