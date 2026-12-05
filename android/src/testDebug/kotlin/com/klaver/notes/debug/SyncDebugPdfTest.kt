package com.klaver.notes.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A28 of 21b: the PDF of a document made by the debug receiver (`document … pdf=4`, "Bail essai 09"
 * of the trials) was bytes made up after `%PDF-1.4`: the system can't read it, and each view of its
 * pages wrote `E document: Parse Document failed (err=3).` (the user saw seven at a deletion in its
 * review). It is a real PDF of its pages now, that the screens draw, of about the size asked (for
 * the trials of the synchronisation), never the same twice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncDebugPdfTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val folder: File = Files.createTempDirectory("sync-debug-pdf").toFile()

    @After
    fun tearDown() {
        folder.deleteRecursively()
        stopKoin()
    }

    @Test
    fun thePdfOfADocumentOfTheTrialsIsAPdfOfItsPages() {
        PDFBoxResourceLoader.init(context)
        val first = File(folder, "first.pdf")
        val second = File(folder, "second.pdf")
        SyncDebugPdf.write(context, first, pages = 4, size = 200_000)
        SyncDebugPdf.write(context, second, pages = 4, size = 200_000)

        val pages = PDDocument.load(first).use { it.numberOfPages }
        assertEquals("a PDF of its 4 pages", 4, pages)
        assertTrue("about the size asked: ${first.length()}", first.length() in 190_000..230_000)
        assertFalse("never the same twice", first.readBytes().contentEquals(second.readBytes()))
    }
}
