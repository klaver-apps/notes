package com.klaver.notes.documentpdf

// ONE SOURCE FOR BOTH APPS, as DocumentPdfWriter.kt (P9 of 21c of archive/document-scanning):
// compiled
// by :android over pdfbox-android and by :desktop over Apache PDFBox. Never import a class of
// PDFBox here: add its alias to both PdfBoxLibrary.kt.

import java.io.InputStream
import java.io.OutputStream

/**
 * "Delete" on a page of an imported PDF (P9 of 21c of `archive/document-scanning`): the PDF written
 * again without that page, the same on both apps. The file kept by the app is never changed: the
 * PDF written here is a new file, which the entry names instead (`withPdfPageRemoved` of the module
 * shared).
 *
 * Its other pages stay as they are (text, links, fonts, images). What only the page taken out held
 * goes with it: its dictionary is emptied once it is out of the pages, so that a bookmark, a link
 * or the structure of a tagged PDF that still names it doesn't carry its drawing, its text nor its
 * annotations into the file. A PDF protected by a password of its owner (read without any, as the
 * import reads it) is written in clear, as its export is.
 */
object PdfPageRemoval {
    /**
     * Writes the PDF [source] without its page [index] (from 0) to [output] (left open). Long for a
     * big PDF: never on the thread of an interface.
     *
     * @throws IllegalArgumentException when [index] is not a page of the PDF, or when it is its
     *   only page (the entry goes then, no file is written)
     * @throws java.io.IOException when the PDF can't be read or written
     */
    fun write(source: InputStream, index: Int, output: OutputStream) {
        PDDocument.load(source).use { pdf ->
            val count = pdf.numberOfPages
            require(count > 1) { "The only page of a PDF is never taken out of it" }
            require(index in 0 until count) { "Page $index of a PDF of $count pages" }
            val page = pdf.getPage(index)
            pdf.removePage(index)
            // Out of the pages: what still names it finds an empty page, without its content
            page.cosObject.clear()
            if (pdf.isEncrypted) pdf.isAllSecurityToBeRemoved = true
            pdf.save(output)
        }
    }
}
