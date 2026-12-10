package com.klaver.notes.data.document.imports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.klaver.notes.documentpdf.PdfDocumentText
import com.klaver.notes.documentpdf.PdfPageRemoval
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.IOException

/*
 * What the documents ask of a PDF imported (sous-étape 13 of archive/document-scanning): its number of
 * pages and the text of each page (D36, read with pdfbox-android), and the image of a page
 * (`PdfRenderer` of the system, natives that Robolectric doesn't have: the tests replace it). The
 * PDF itself is never changed (D4).
 */

/** A PDF that can't be read (damaged, protected by a password, not a PDF). */
class UnreadablePdfException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/** Reads the number of pages and the text of a PDF, and writes it again without a page. */
interface PdfReader {
    /** The number of pages of [file]. Throws [UnreadablePdfException]. */
    fun pageCount(file: File): Int

    /**
     * The text of each page of [file], in order (an empty text for a page without any: a page
     * scanned elsewhere). Long for a big PDF: never on the main thread. Throws
     * [UnreadablePdfException].
     */
    fun pageTexts(file: File): List<String>

    /**
     * Writes [file] without its page [index] (from 0) to [target] (P9 of 21c: "Delete" on a page of
     * an imported PDF): a new file, [file] is never changed. Never on the main thread. Throws
     * [UnreadablePdfException], or `IllegalArgumentException` for its only page.
     */
    fun writeWithoutPage(file: File, index: Int, target: File)
}

/** [PdfReader] on pdfbox-android (as FairScan, without the encryption by certificates). */
class PdfBoxReader(private val context: Context) : PdfReader {

    @Volatile private var initialized = false

    private fun <T> read(block: () -> T): T {
        if (!initialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            initialized = true
        }
        return try {
            block()
        } catch (e: IOException) {
            throw UnreadablePdfException("The PDF can't be read", e)
        } catch (e: RuntimeException) {
            throw UnreadablePdfException("The PDF can't be read", e)
        } catch (e: LinkageError) {
            // A PDF encrypted by certificates asks for Bouncy Castle, left out of the app
            throw UnreadablePdfException("The PDF can't be read", e)
        }
    }

    // The same reading as the computer (PdfDocumentText, one source for both apps)
    override fun pageCount(file: File): Int = read { PdfDocumentText.pageCount(file) }

    override fun pageTexts(file: File): List<String> = read { PdfDocumentText.pageTexts(file) }

    // The same PDF as the computer writes (PdfPageRemoval, one source for both apps)
    override fun writeWithoutPage(file: File, index: Int, target: File) {
        require(index >= 0) { "Page $index" }
        read {
            file.inputStream().use { input ->
                target.outputStream().use { PdfPageRemoval.write(input, index, it) }
            }
        }
    }
}

/** Draws a page of a PDF. */
fun interface PdfPageRenderer {
    /**
     * The page [index] (from 0) of [file], drawn on white with [maxSide] pixels at most on its
     * longer side; `null` when it can't be drawn. Never on the main thread.
     */
    fun render(file: File, index: Int, maxSide: Int): Bitmap?
}

/**
 * Draws a page of a PDF, as [PdfPageRenderer], but tells apart a file the system can't read as a
 * PDF.
 */
fun interface PdfPageDrawer {
    /**
     * The page [index] (from 0) of [file], as [PdfPageRenderer.render]; `null` when it can't be
     * drawn now (the file not there yet, no such page, not enough memory). Throws
     * [UnreadablePdfException] when the system can't read [file] as a PDF (damaged, not a PDF,
     * protected by a password). Never on the main thread.
     */
    fun draw(file: File, index: Int, maxSide: Int): Bitmap?
}

/** [PdfPageDrawer] by the `PdfRenderer` of the system. */
object SystemPdfPages : PdfPageDrawer {
    override fun draw(file: File, index: Int, maxSide: Int): Bitmap? =
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                open(file, descriptor).use { renderer ->
                    if (index !in 0 until renderer.pageCount) return null
                    renderer.openPage(index).use { page ->
                        val side = maxOf(page.width, page.height).coerceAtLeast(1)
                        val scale = maxSide.coerceAtLeast(1).toFloat() / side
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        // A page of a PDF is drawn on nothing: on white, as on paper
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        } catch (e: UnreadablePdfException) {
            throw e
        } catch (_: IOException) {
            // Not there (yet: a file on its way from the other device)
            null
        } catch (_: RuntimeException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: LinkageError) {
            null
        }

    /** The system reading [file]: [UnreadablePdfException] when it can't. */
    private fun open(file: File, descriptor: ParcelFileDescriptor): PdfRenderer =
        try {
            PdfRenderer(descriptor)
        } catch (e: IOException) {
            // "Parse Document failed": not a PDF, or damaged
            throw UnreadablePdfException("The system can't read '${file.name}'", e)
        } catch (e: SecurityException) {
            // Protected by a password
            throw UnreadablePdfException("The system can't read '${file.name}'", e)
        }
}

/**
 * A [PdfPageRenderer] that draws with [drawer] and never asks it again for a file it could not read
 * as a PDF (A28 of 21b): each view of its pages (tile of the band, column, card, page behind the
 * review) asked again, each time the pages changed, and the system wrote `E document: Parse
 * Document failed (err=3).` each time. A file never changes (a page taken out of a PDF is a new
 * file): one put in place of it (another size or date) is read again; one not there yet is asked
 * again (it may come from the other device). Only names, sizes and dates are kept, nothing of the
 * files.
 */
class UnreadablePdfsSkipped(private val drawer: PdfPageDrawer) : PdfPageRenderer {

    private data class Unreadable(val path: String, val length: Long, val modified: Long)

    private val unreadable =
        object : LinkedHashMap<Unreadable, Unit>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Unreadable, Unit>?) =
                size > MAX_UNREADABLE
        }

    override fun render(file: File, index: Int, maxSide: Int): Bitmap? {
        val key = Unreadable(file.path, file.length(), file.lastModified())
        if (synchronized(unreadable) { key in unreadable }) return null
        return try {
            drawer.draw(file, index, maxSide)
        } catch (_: UnreadablePdfException) {
            synchronized(unreadable) { unreadable[key] = Unit }
            null
        }
    }

    private companion object {
        const val MAX_UNREADABLE = 64
    }
}

/** [PdfPageRenderer] by the `PdfRenderer` of the system. */
object AndroidPdfPageRenderer : PdfPageRenderer by UnreadablePdfsSkipped(SystemPdfPages)
