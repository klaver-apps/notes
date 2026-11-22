package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind

/**
 * What the PDF of a document is made of (sous-étape 14 of `feat/document-scanning`), in the order
 * of the document: the same rules on both apps, which then make the PDF with the same writer
 * (`DocumentPdfWriter`, `scan-core/src/pdfbox/`). The PDF itself is never kept (D3): it is made at
 * the export or at the opening.
 *
 * @property entries the pages, in order; an imported PDF is one entry of all its pages
 */
data class DocumentPdfPlan(val entries: List<PdfEntry>) {

    /**
     * The imported PDF that is the whole document (nothing added to it): exported as it is, byte
     * for byte (D4), whatever the quality. `null` when the PDF has to be made.
     */
    val wholePdf: String?
        get() = (entries.singleOrNull() as? PdfEntry.ImportedPdf)?.file

    /** The files the PDF is made of, kind and name, each once (the files of the texts apart). */
    val files: List<Pair<AttachmentKind, String>>
        get() =
            entries
                .map {
                    when (it) {
                        is PdfEntry.Image -> AttachmentKind.IMAGE to it.file
                        is PdfEntry.ImportedPdf -> AttachmentKind.FILE to it.file
                    }
                }
                .distinct()

    /** The number of pages of the PDF: the pages of an imported PDF count each. */
    val pageCount: Int
        get() = entries.sumOf {
            when (it) {
                is PdfEntry.Image -> 1
                is PdfEntry.ImportedPdf -> it.pageCount.coerceAtLeast(1)
            }
        }
}

/** An entry of a [DocumentPdfPlan]. */
sealed class PdfEntry {
    abstract val pageId: String

    /**
     * A page made of an image: the image shown by the app, at the quality of the export, with a
     * text layer when its text was read.
     *
     * @property file the image ([AttachmentKind.IMAGE]): the processed page, else the original
     * @property processed whether [file] is the processed page (straightened, enhanced, turned)
     * @property rotation degrees clockwise to turn [file] by: 0 for a processed page (already
     *   turned); the rotation of the shot for an original that waits for its processing (shown
     *   turned by the app meanwhile)
     * @property bitonal a page in black and white, one bit a pixel in the PDF (CCITT G4)
     * @property settings what made the processed page (its frame gives the physical size of the
     *   page); `null` for an original shown as it is
     * @property text the file of the text read from the page ([PageTextFile]), `null` if none
     * @property textPlaced whether the words of [text] lie where they were read: read from [file]
     *   as it is put in the PDF. Otherwise (a page worked again since, D25) the text is put without
     *   its places: the PDF can still be searched, the selection is not on the words
     */
    data class Image(
        override val pageId: String,
        val file: String,
        val processed: Boolean,
        val rotation: Int,
        val bitonal: Boolean,
        val settings: PageSettings?,
        val text: String?,
        val textPlaced: Boolean,
    ) : PdfEntry()

    /**
     * The pages of an imported PDF, taken as they are, text and links included (D4), without any
     * text layer added (the text the phone read for its pages without any serves the search only,
     * D36).
     *
     * @property file the PDF ([AttachmentKind.FILE]), the bytes as imported
     */
    data class ImportedPdf(override val pageId: String, val file: String, val pageCount: Int) :
        PdfEntry()
}

/**
 * The PDF of these pages: each image page with the file the app shows, each imported PDF whole. An
 * entry without any file to show (never kept by the app: see [withFilesRenamed]) is left out.
 */
fun List<NotePage>.pdfPlan(): DocumentPdfPlan =
    DocumentPdfPlan(
        mapNotNull { page ->
            when (page.kind) {
                NotePageKind.PDF ->
                    page.original?.let {
                        PdfEntry.ImportedPdf(page.id, it.localName, page.pageCount)
                    }
                NotePageKind.IMAGE -> page.imageEntry()
            }
        }
    )

private fun NotePage.imageEntry(): PdfEntry.Image? {
    val processedFile = processed
    val file = processedFile ?: original?.localName ?: return null
    val settings = settings
    // A photo that waits for its processing is shown turned by the rotation of its shot; an image
    // kept as it is has no settings and is shown as its pixels are stored (never by its EXIF)
    val rotation = if (processedFile == null) settings?.rotation?.normalizedRotation() ?: 0 else 0
    val text = text?.file?.takeIf { it.isNotEmpty() }
    return PdfEntry.Image(
        pageId = id,
        file = file,
        processed = processedFile != null,
        rotation = rotation,
        // Only a processed page is in black and white: an original is never binarized
        bitonal =
            processedFile != null && settings?.colorModeOfPage() == PageColorMode.BLACK_AND_WHITE,
        settings = if (processedFile != null) settings else null,
        text = text,
        textPlaced = text != null && this.text?.source == file && rotation == 0,
    )
}

/**
 * The colour mode of the processed page these settings made, as `reworkPage` and `processCapture`
 * of `:scan-core` make it: without a frame nor a mode chosen, the page is the whole photo, only
 * reduced and turned, in colour; else the mode chosen, or the automatic one.
 */
fun PageSettings.colorModeOfPage(): PageColorMode =
    if (quad == null && colorMode == null) PageColorMode.COLOR
    else colorMode ?: autoColorMode ?: PageColorMode.COLOR

private fun Int.normalizedRotation(): Int = ((this % 360) + 360) % 360 / 90 * 90
