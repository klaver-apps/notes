/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */

// Taken from FairScan v2.4.0 (commit 1f0fce5), app/…/domain/OcrService.kt, for Notes
// (archive/document-scanning, sous-étape 12): the languages come from OcrLanguages (no DataStore),
// the recognition runs on a thread of its own and stops when it is cancelled (TessBaseAPI.stop),
// the image is decoded here (a page file, or a page of a PDF rendered by PdfRenderer), and the
// result is the PageTextContent of Notes: the plain text with the words FairScan keeps for the text
// layer (confidence above 50), each with the box of its line.

package com.klaver.notes.data.document.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageWord
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Tesseract (`tesseract4android`), with the languages of [ocrLanguages]: one recognition at a time,
 * on a thread of its own (`TessBaseAPI` is not safe across threads), the models of the languages
 * kept between two pages and freed by [release].
 */
class TesseractTextRecognizer(private val ocrLanguages: OcrLanguages) : TextRecognizer {

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Notes OCR").apply { isDaemon = true }
    }

    // Touched on the thread of the executor only
    private var tess: TessBaseAPI? = null
    private var tessLanguages = ""

    override suspend fun recognize(image: OcrImage, languages: List<String>): PageTextContent {
        // The embedded languages out of the APK first: Tesseract reads files
        ocrLanguages.installed()
        return suspendCancellableCoroutine { continuation ->
            val reading = Reading(image, languages)
            val future = executor.submit { continuation.resumeWith(runCatching { reading.run() }) }
            continuation.invokeOnCancellation {
                reading.cancel()
                future.cancel(false)
            }
        }
    }

    override fun release() {
        executor.execute {
            tess?.recycle()
            tess = null
            tessLanguages = ""
        }
    }

    /** One recognition: cancelled, it stops Tesseract where it is. */
    private inner class Reading(val image: OcrImage, val languages: List<String>) {
        private val cancelled = AtomicBoolean(false)
        @Volatile private var running: TessBaseAPI? = null

        fun cancel() {
            cancelled.set(true)
            running?.stop()
        }

        private fun checkCancelled() {
            if (cancelled.get()) throw CancellationException("Reading cancelled")
        }

        fun run(): PageTextContent {
            checkCancelled()
            val bitmap = decode(image)
            try {
                checkCancelled()
                val api = api(languages)
                running = api
                try {
                    // Cancelled between the check and now: stop() was called on nothing
                    checkCancelled()
                    return read(api, bitmap)
                } finally {
                    running = null
                    api.clear()
                }
            } finally {
                bitmap.recycle()
            }
        }

        private fun read(api: TessBaseAPI, bitmap: Bitmap): PageTextContent {
            api.setImage(bitmap)
            // The recognition itself, with the monitor that stop() cancels (getUTF8Text has none)
            api.getHOCRText(0)
            checkCancelled()
            val text = api.getUTF8Text().orEmpty()
            val words = ArrayList<PageWord>()
            val iterator = api.resultIterator
            if (iterator != null) {
                try {
                    iterator.begin()
                    do {
                        val word =
                            iterator.getUTF8Text(PageIteratorLevel.RIL_WORD)?.takeIf {
                                it.isNotBlank()
                            } ?: continue
                        val confidence = iterator.confidence(PageIteratorLevel.RIL_WORD)
                        if (confidence > MIN_CONFIDENCE) {
                            val box = iterator.getBoundingRect(PageIteratorLevel.RIL_WORD)
                            val line = iterator.getBoundingRect(PageIteratorLevel.RIL_TEXTLINE)
                            words += word(word, box, line)
                        }
                    } while (iterator.next(PageIteratorLevel.RIL_WORD))
                } finally {
                    iterator.delete()
                }
            }
            return PageTextContent(
                text = text.trim(),
                origin = PageTextOrigin.OCR,
                width = bitmap.width,
                height = bitmap.height,
                words = words,
            )
        }
    }

    /**
     * Tesseract with [languages], made again only when they change. A language deleted by the user
     * since the list was made (sous-étape 16) is left out: Tesseract would not start without its
     * file (once started, it holds the models in memory).
     */
    private fun api(languages: List<String>): TessBaseAPI {
        val present = languages.filter { File(ocrLanguages.tessdataDir, "$it.traineddata").isFile }
        if (present.isEmpty()) throw IOException("No language to read in")
        val wanted = OcrLanguages.tesseractString(present)
        tess?.let { if (tessLanguages == wanted) return it }
        tess?.recycle()
        tess = null
        tessLanguages = ""
        val api = TessBaseAPI()
        if (!api.init(ocrLanguages.dataPath.path, wanted)) {
            api.recycle()
            throw IOException("Tesseract could not load the languages")
        }
        tess = api
        tessLanguages = wanted
        return api
    }

    companion object {
        /** The words kept for the text layer (FairScan): Tesseract is not sure of the others. */
        private const val MIN_CONFIDENCE = 50f

        /**
         * At most this many pixels given to Tesseract: a page in high quality (4 million pixels)
         * whole; a page in black and white (four times more) or a photo of the camera at half its
         * size, as FairScan reads its pages in black and white.
         */
        private const val MAX_PIXELS = 4_200_000L

        /** The resolution a page of a PDF is rendered at, for its text. */
        private const val PDF_DPI = 300f

        private fun word(text: String, box: Rect, line: Rect) =
            PageWord(
                text = text,
                left = box.left,
                top = box.top,
                right = box.right,
                bottom = box.bottom,
                lineHeight = line.height(),
                lineBottom = line.bottom,
            )

        /** The image to read, at most [MAX_PIXELS]. */
        internal fun decode(image: OcrImage): Bitmap =
            when (image) {
                is OcrImage.Picture -> decodePicture(image)
                is OcrImage.PdfPage -> renderPdfPage(image)
            }

        private fun decodePicture(image: OcrImage.Picture): Bitmap {
            val path = image.file.path
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not an image")
            var sample = 1
            while (
                bounds.outWidth.toLong() / sample * (bounds.outHeight.toLong() / sample) >
                    MAX_PIXELS
            ) {
                sample *= 2
            }
            val options =
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            val bitmap =
                BitmapFactory.decodeFile(path, options) ?: throw IOException("Not an image")
            if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
            // Tesseract reads 32 bits per pixel
            return bitmap.copy(Bitmap.Config.ARGB_8888, false).also { bitmap.recycle() }
        }

        private fun renderPdfPage(image: OcrImage.PdfPage): Bitmap =
            ParcelFileDescriptor.open(image.file, ParcelFileDescriptor.MODE_READ_ONLY).use {
                descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (image.index !in 0 until renderer.pageCount) {
                        throw IOException("No such page in the PDF")
                    }
                    renderer.openPage(image.index).use { page ->
                        var scale = PDF_DPI / POINTS_PER_INCH
                        val pixels = page.width * scale * page.height * scale
                        if (pixels > MAX_PIXELS) scale *= kotlin.math.sqrt(MAX_PIXELS / pixels)
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        // A page of a PDF is drawn on nothing: on white, as on paper
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        bitmap
                    }
                }
            }

        private const val POINTS_PER_INCH = 72f
    }
}
