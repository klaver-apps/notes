package com.klaver.notes.scan

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.ocr.OcrImage
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.data.document.ocr.PageTextReader
import com.klaver.notes.data.document.ocr.TesseractTextRecognizer
import com.klaver.notes.data.model.Type
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.newPageId
import java.io.File
import java.text.Normalizer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * The text of the pages read by Tesseract for real (sous-étape 12 of `archive/document-scanning`,
 * D11, D12): pages drawn here with a known text, in French and in English, read with the languages
 * embedded in the APK; the place of each word; a page of a PDF; a reading stopped; and a page of a
 * document read by the app by itself, then found by the search. Pixel 7 only (arm64).
 */
@RunWith(AndroidJUnit4::class)
class PageTextInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ContextWrapper(instrumentation.targetContext)
    private val drawn = File(app.cacheDir, "ocr-test").apply { mkdirs() }

    @After
    fun tearDown() {
        drawn.deleteRecursively()
    }

    /** A line of text drawn on a page, and where it is. */
    private class Line(val text: String, val x: Float, val baseline: Float, val size: Float)

    /** Where [word] of [line] was drawn, in pixels of the page. */
    private fun Line.boundsOf(word: String): Rect {
        val paint = paint(size)
        val start = text.indexOf(word)
        val left = x + paint.measureText(text, 0, start)
        val right = left + paint.measureText(word)
        val metrics = paint.fontMetrics
        return Rect(
            left.toInt(),
            (baseline + metrics.ascent).toInt(),
            right.toInt(),
            (baseline + metrics.descent).toInt(),
        )
    }

    private fun paint(size: Float) =
        Paint().apply {
            color = Color.rgb(30, 30, 36)
            isAntiAlias = true
            textSize = size
            typeface = Typeface.SERIF
        }

    /** A white page of A4 at 150 dpi with [lines], as a processed page is. */
    private fun page(lines: List<Line>): Bitmap =
        Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).apply {
                drawColor(Color.WHITE)
                lines.forEach { drawText(it.text, it.x, it.baseline, paint(it.size)) }
            }
        }

    private fun Bitmap.saved(file: File): File {
        file.outputStream().use { compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    private val french =
        listOf(
            Line("Facture d’électricité", 110f, 220f, 64f),
            Line("Montant à régler : 120 euros", 110f, 340f, 44f),
            Line("Échéance du paiement le 14 novembre", 110f, 420f, 44f),
        )

    private val english =
        listOf(
            Line("Electricity bill", 110f, 220f, 64f),
            Line("The quick brown fox jumps over the lazy dog", 110f, 340f, 44f),
            Line("Amount due within thirty days", 110f, 420f, 44f),
        )

    private fun recognizer() = TesseractTextRecognizer(OcrLanguages(app))

    private fun String.plain() =
        Normalizer.normalize(this, Normalizer.Form.NFC).replace('’', '\'').lowercase()

    private fun String.unaccented() =
        Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    private fun PageTextContent.word(text: String): PageWord? = words.firstOrNull {
        it.text.plain().trim(',', '.', ':') == text.plain()
    }

    /** The box of the word read is where it was drawn, to [tolerance] pixels. */
    private fun assertPlaced(read: PageTextContent, line: Line, word: String, tolerance: Int = 12) {
        val found = read.word(word)
        assertNotNull("“$word” among the words: ${read.words.map { it.text }}", found)
        val drawn = line.boundsOf(word)
        val box = Rect(found!!.left, found.top, found.right, found.bottom)
        assertTrue(
            "“$word” read at $box, drawn at $drawn",
            kotlin.math.abs(box.left - drawn.left) <= tolerance &&
                kotlin.math.abs(box.right - drawn.right) <= tolerance &&
                box.top >= drawn.top - tolerance &&
                box.bottom <= drawn.bottom + tolerance,
        )
        assertTrue("its line: ${found.lineHeight}", found.lineHeight > 0)
        assertTrue("bottom of its line: ${found.lineBottom}", found.lineBottom >= box.bottom)
    }

    @Test
    fun theEmbeddedLanguagesAreFrenchAndEnglish(): Unit = runBlocking {
        val languages = OcrLanguages(app)
        assertEquals(setOf("fra", "eng"), languages.installed())
        // Out of the attachments and of the backups of the system
        assertTrue(languages.tessdataDir.path.startsWith(app.noBackupFilesDir.path))
        Log.i(TAG, "Languages read in: ${languages.active()}")
    }

    @Test
    fun aPageInFrenchIsRead(): Unit = runBlocking {
        val recognizer = recognizer()
        val file = page(french).saved(File(drawn, "facture.jpg"))
        val start = SystemClock.uptimeMillis()
        val read = recognizer.recognize(OcrImage.Picture(file), listOf("fra", "eng"))
        Log.i(TAG, "French page read in ${SystemClock.uptimeMillis() - start} ms")
        recognizer.release()

        // Every word, and the accents of French (Tesseract may miss one of them)
        val text = read.text.plain()
        listOf("facture", "d'electricite", "montant", "regler", "120", "echeance", "novembre")
            .forEach { assertTrue("“$it” in “$text”", text.unaccented().contains(it)) }
        val accented = listOf("électricité", "à", "régler", "échéance").count { text.contains(it) }
        assertTrue("accents read in “$text”", accented >= 2)
        assertEquals(1240, read.width)
        assertEquals(1754, read.height)
        assertPlaced(read, french[0], "Facture")
        assertPlaced(read, french[1], "régler")
        assertPlaced(read, french[2], "novembre")
    }

    @Test
    fun aPageInEnglishIsRead(): Unit = runBlocking {
        val recognizer = recognizer()
        val file = page(english).saved(File(drawn, "bill.jpg"))
        val start = SystemClock.uptimeMillis()
        val read = recognizer.recognize(OcrImage.Picture(file), listOf("eng", "fra"))
        Log.i(TAG, "English page read in ${SystemClock.uptimeMillis() - start} ms")
        recognizer.release()

        val text = read.text.plain()
        listOf("electricity", "quick brown fox", "lazy dog", "thirty days").forEach {
            assertTrue("“$it” in “$text”", text.contains(it))
        }
        assertPlaced(read, english[1], "quick")
        assertPlaced(read, english[1], "lazy")
    }

    @Test
    fun aPageOfAPdfIsRenderedAndRead(): Unit = runBlocking {
        val file = File(drawn, "contrat.pdf")
        PdfDocument().apply {
            // A4 in points
            val page = startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            page.canvas.drawText("Contrat d’assurance habitation", 60f, 120f, paint(24f))
            page.canvas.drawText("Article 1 · Objet du contrat", 60f, 170f, paint(16f))
            finishPage(page)
            file.outputStream().use { writeTo(it) }
            close()
        }
        val recognizer = recognizer()

        val read = recognizer.recognize(OcrImage.PdfPage(file, 0), listOf("fra", "eng"))
        recognizer.release()

        val text = read.text.plain()
        listOf("contrat", "assurance", "habitation", "article").forEach {
            assertTrue("“$it” in “$text”", text.contains(it))
        }
        // Rendered at 300 dpi, at most 4.2 million pixels: the shape of the page kept
        assertTrue("${read.width} × ${read.height}", read.width.toLong() * read.height <= 4_200_000)
        assertTrue("${read.width} × ${read.height}", read.width.toLong() * read.height > 4_000_000)
        assertEquals(842.0 / 595.0, read.height.toDouble() / read.width, 0.01)
    }

    /** A dense page, long to read: 40 lines. */
    private fun densePage(): File {
        val lines =
            List(40) {
                Line(
                    "Ligne $it : le présent bail est consenti pour une durée de trois ans",
                    60f,
                    120f + it * 40f,
                    30f,
                )
            }
        return page(lines).saved(File(drawn, "dense.jpg"))
    }

    @Test
    fun aReadingCancelledStopsTesseract(): Unit = runBlocking {
        val recognizer = recognizer()
        val dense = densePage()
        val small = page(english).saved(File(drawn, "small.jpg"))
        val languages = listOf("fra", "eng")
        // Once, to load the languages and to know how long the page takes
        var start = SystemClock.uptimeMillis()
        recognizer.recognize(OcrImage.Picture(dense), languages)
        val whole = SystemClock.uptimeMillis() - start
        Log.i(TAG, "Dense page read in $whole ms")

        start = SystemClock.uptimeMillis()
        val reading = async { recognizer.recognize(OcrImage.Picture(dense), languages) }
        delay(whole / 5)
        reading.cancel()
        // The next reading starts once Tesseract stopped: well before the dense page would end
        val next = recognizer.recognize(OcrImage.Picture(small), languages)
        val elapsed = SystemClock.uptimeMillis() - start
        Log.i(TAG, "Cancelled after ${whole / 5} ms, next page read after $elapsed ms")
        recognizer.release()

        assertTrue(next.text.plain().contains("quick"))
        assertTrue("stopped: $elapsed ms against $whole ms", elapsed < whole)
    }

    /**
     * A document whose page has no text yet (a page received from the computer, or processed after
     * the camera): the app reads it by itself, writes its text without dating the document, and the
     * search finds it.
     */
    @Test
    fun theAppReadsThePagesOfADocumentByItself() {
        val database = NotesDatabase.getDatabase(app).value!!
        val documents = DocumentPages(app, database)
        val processed = "${newPageId()}.jpg"
        page(french).saved(File(app.getCurrentImagesDirectory(), processed))
        val page =
            NotePage(
                id = newPageId(),
                original = NoteFile(processed, "IMG.jpg", "image/jpeg"),
                processed = processed,
                settings = PageSettings(),
            )
        val id = runBlocking {
            documents.create(
                createBaseNote(type = Type.DOCUMENT, title = "Essai OCR")
                    .copy(pages = listOf(page), modifiedTimestamp = 1_700_000_000_000)
            )
        }
        try {
            val reader = GlobalContext.get().get<PageTextReader>()
            val start = SystemClock.uptimeMillis()
            runBlocking {
                reader.look()
                withTimeout(60_000) {
                    while (documents.pages(id)!!.single().text == null) delay(100)
                }
            }
            Log.i(TAG, "Page read by the app in ${SystemClock.uptimeMillis() - start} ms")

            val read = runBlocking { documents.pages(id) }!!.single()
            assertEquals(processed, read.text!!.source)
            val file = PageTexts.read(app, read.text!!.file)!!
            assertEquals("tesseract", file.engine)
            assertTrue(file.pages.single().words.isNotEmpty())
            runBlocking {
                val dao = database.getBaseNoteDao()
                assertEquals(1_700_000_000_000, dao.get(id)!!.modifiedTimestamp)
                val indexed = dao.getPageTexts(listOf(read.text!!.file)).joinToString { it.text }
                assertTrue(indexed, indexed.plain().contains("facture"))
            }
        } finally {
            // Left as it was: the document, its page and its text gone, for good (A6 of the final
            // review)
            runBlocking {
                documents.pages(id)?.let { pages -> documents.remove(id, pages.map { it.id }) }
                database.getBaseNoteDao().delete(id)
            }
        }
    }

    companion object {
        private const val TAG = "PageTextTest"
    }
}
