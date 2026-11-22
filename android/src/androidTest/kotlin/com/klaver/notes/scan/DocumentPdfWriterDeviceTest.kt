package com.klaver.notes.scan

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.documentpdf.DocumentPdfWriterContract
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import org.junit.After
import org.junit.runner.RunWith

/**
 * The tests of the PDF of a document of both apps (`DocumentPdfWriterContract`) on the phone
 * itself: pdfbox-android on Android, not on the JVM; the same PDF as the PC
 * (`document-pdf.digest`). The fixtures are assets of the tests, copied to the cache of the test.
 */
@RunWith(AndroidJUnit4::class)
class DocumentPdfWriterDeviceTest : DocumentPdfWriterContract() {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    override val fixtures: File by lazy {
        val folder = File(instrumentation.targetContext.cacheDir, "documentpdf-fixtures")
        folder.mkdirs()
        val assets = instrumentation.context.assets
        for (name in assets.list("documentpdf").orEmpty()) {
            assets.open("documentpdf/$name").use { input ->
                File(folder, name).outputStream().use { input.copyTo(it) }
            }
        }
        folder
    }

    override val made: File? = null

    @After
    fun removeFixtures() {
        File(instrumentation.targetContext.cacheDir, "documentpdf-fixtures").deleteRecursively()
    }

    override fun preparePdfBox() {
        PDFBoxResourceLoader.init(instrumentation.targetContext)
    }
}
