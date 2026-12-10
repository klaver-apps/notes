package com.klaver.notes.data.document.ocr

import com.klaver.notes.shared.model.PageTextContent
import java.io.File

/*
 * What the reading of the text of the pages asks of Tesseract (natives arm64 only, never under
 * Robolectric), behind an interface that the tests on the JVM replace with a fake (sous-étape 12 of
 * archive/document-scanning).
 */

/** An image whose text is read: an image file of a page, or one page of an imported PDF. */
sealed interface OcrImage {
    /** The file of an image page: its processed file, or the image kept as it is. */
    data class Picture(val file: File) : OcrImage

    /** The page [index] (from 0) of the PDF [file]. */
    data class PdfPage(val file: File, val index: Int) : OcrImage
}

/** Reads the text of an image (OCR). */
interface TextRecognizer {
    /**
     * The text read from [image] in [languages] (codes of Tesseract, the main one first): its plain
     * text and its words, each at its place on the image read ([PageTextContent.width] and
     * [PageTextContent.height]), for the text layer of the PDF (14). Long: never on the main
     * thread. Stops as soon as it can when cancelled. Throws when the image can't be read.
     */
    suspend fun recognize(image: OcrImage, languages: List<String>): PageTextContent

    /** Frees what the reading holds (the models of the languages) until the next one. */
    fun release() {}
}
