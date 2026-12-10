package com.klaver.notes.shared.model

/** The engine of a text taken out of an imported PDF itself (`PageTextFile.engine`). */
const val PDF_TEXT_ENGINE = "pdf"

/**
 * The text of an imported PDF as both apps write it (D36, sous-étapes 13 and 17 of
 * `archive/document-scanning`): [file] holds one page of text a page of the PDF, [partial] when
 * pages have none (scanned elsewhere), left to the OCR of the phone for the search.
 */
data class PdfImportText(val file: PageTextFile, val partial: Boolean)

/**
 * The text of a PDF of [pageCount] pages from the text taken out of each of its pages ([texts], in
 * order; missing or blank: a page without text, `PageTextOrigin.NONE`, to be read by the phone).
 */
fun pdfImportText(texts: List<String>, pageCount: Int, timestamp: Long): PdfImportText {
    val contents =
        List(pageCount) { index ->
            val text = texts.getOrNull(index).orEmpty()
            if (text.isBlank()) PageTextContent(text = "", origin = PageTextOrigin.NONE)
            else PageTextContent(text = text, origin = PageTextOrigin.PDF)
        }
    return PdfImportText(
        PageTextFile(engine = PDF_TEXT_ENGINE, timestamp = timestamp, pages = contents),
        partial = contents.any { it.origin == PageTextOrigin.NONE },
    )
}
