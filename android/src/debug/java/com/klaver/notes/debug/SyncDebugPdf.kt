package com.klaver.notes.debug

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import kotlin.random.Random

/**
 * The PDF "imported" of the command `document` of [SyncDebugReceiver] (`pdf`, `pdf-bytes`): a real
 * PDF of its pages, that the screens draw (A28 of 21b: bytes made up after `%PDF-1.4`, that the
 * system can't read, wrote `E document: Parse Document failed (err=3).` at each view of its pages).
 * Padded with bytes made up (a stream nothing draws) to about the size asked, for the trials of the
 * synchronisation: never the same twice.
 */
internal object SyncDebugPdf {

    private val PADDING = COSName.getPDFName("NotesDebugPadding")

    /** Writes to [file] a PDF of [pages] pages, of about [size] bytes. */
    fun write(context: Context, file: File, pages: Int, size: Int) {
        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument().use { document ->
            repeat(pages.coerceAtLeast(1)) { index ->
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { content ->
                    content.beginText()
                    content.setFont(PDType1Font.HELVETICA, 24f)
                    content.newLineAtOffset(72f, PDRectangle.A4.height - 96f)
                    content.showText("import.pdf - page ${index + 1}")
                    content.endText()
                    // Lines of a text, as a page of a contract
                    for (line in 0 until 24) {
                        val y = PDRectangle.A4.height - 150f - line * 24f
                        content.addRect(72f, y, if (line % 5 == 4) 260f else 450f, 4f)
                    }
                    content.fill()
                }
            }
            // Bytes made up, where nothing reads them: the size asked, never the same twice
            val padding = (size - PDF_WITHOUT_PADDING).coerceAtLeast(16)
            val stream = document.document.createCOSStream()
            stream.createRawOutputStream().use { it.write(Random.nextBytes(padding)) }
            document.documentCatalog.cosObject.setItem(PADDING, stream)
            document.save(file)
        }
    }

    /** About the bytes of the PDF without its padding. */
    private const val PDF_WITHOUT_PADDING = 4_000
}
