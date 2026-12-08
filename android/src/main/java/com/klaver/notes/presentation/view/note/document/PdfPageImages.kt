package com.klaver.notes.presentation.view.note.document

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.shared.model.NotePage
import java.io.File

/**
 * The [PageImages] of the PDF [file] attached to a note (A26 of 21b), drawn by [renderer] and kept
 * by [cache] while the viewer is open (A29).
 */
fun attachedPdfImages(
    file: File,
    renderer: PdfPageRenderer,
    cache: PdfPageCache = PdfPageCache(),
): PageImages = documentPageImages({ null }, { file }, renderer, cache)

/**
 * The [PageImages] of the editor of a document: the image of a page given by [imageOf], the pages
 * of an imported PDF (the file [pdfOf] gives) drawn by [renderer] and kept by [cache] (A29 of 21b:
 * a page drawn before shows at once).
 */
fun documentPageImages(
    imageOf: (NotePage) -> File?,
    pdfOf: (NotePage) -> File?,
    renderer: PdfPageRenderer,
    cache: PdfPageCache = PdfPageCache(),
): PageImages =
    object : PageImages {
        override fun image(page: NotePage): File? = imageOf(page)

        override fun pdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? {
            val file = pdfOf(page)?.takeIf { it.exists() } ?: return null
            return cache
                .get(file, index, maxSide) { renderer.render(file, index, maxSide) }
                ?.asImageBitmap()
        }

        override fun shownPdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? =
            pdfOf(page)?.let { cache.shown(it, index, maxSide)?.asImageBitmap() }

        override fun keptPdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? =
            pdfOf(page)?.let { cache.kept(it, index, maxSide)?.asImageBitmap() }

        override fun pdfFile(page: NotePage): File? = pdfOf(page)
    }
