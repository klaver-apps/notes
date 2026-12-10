package com.klaver.notes.documentpdf

// ONE SOURCE FOR BOTH APPS, as DocumentPdfWriter.kt (sous-étape 17 of archive/document-scanning):
// compiled by :android over pdfbox-android and by :desktop over Apache PDFBox. Never import a
// class of PDFBox here: add its alias to both PdfBoxLibrary.kt.

import java.io.File
import java.io.InputStream

/**
 * What the documents read of a PDF imported, the same on both apps (D36): its number of pages and
 * the text of each page, taken out of the PDF itself. The PDF is never changed (D4).
 */
object PdfDocumentText {
    /** The number of pages of [file]. Throws an `IOException` when it can't be read. */
    fun pageCount(file: File): Int = PDDocument.load(file).use { it.numberOfPages }

    /**
     * The text of each page of [file], in order, trimmed (an empty text for a page without any: a
     * page scanned elsewhere). Long for a big PDF: never on the thread of an interface. Throws an
     * `IOException` when it can't be read.
     */
    fun pageTexts(file: File): List<String> = PDDocument.load(file).use(::pageTexts)

    /** [pageTexts] of the PDF read from [input] (a file decrypted on the PC). */
    fun pageTexts(input: InputStream): List<String> = PDDocument.load(input).use(::pageTexts)

    private fun pageTexts(document: PDDocument): List<String> {
        val stripper = PDFTextStripper()
        return (1..document.numberOfPages).map { number ->
            stripper.startPage = number
            stripper.endPage = number
            stripper.getText(document).trim()
        }
    }
}
