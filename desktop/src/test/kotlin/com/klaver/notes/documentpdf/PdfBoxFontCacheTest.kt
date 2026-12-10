package com.klaver.notes.documentpdf

import java.io.File
import org.apache.pdfbox.pdmodel.font.FontMappers
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A8 of the final review of `archive/document-scanning`: Apache PDFBox keeps the fonts of the
 * system it found in a cache, `~/.pdfbox.cache` unless told otherwise. The tests tell it a folder
 * of the build (`desktop/build.gradle.kts`), as the app tells it its own cache (`Main.kt`,
 * `usePdfBoxFontCache`): nothing is written in the home folder of the user.
 */
class PdfBoxFontCacheTest {
    @Test
    fun theTestsKeepTheFontCacheOfPdfBoxInTheBuildFolder() {
        val folder = System.getProperty("pdfbox.fontcache")
        assertNotNull("pdfbox.fontcache is not set: PDFBox writes ~/.pdfbox.cache", folder)
        val cache = File(folder!!).absoluteFile
        val build = File("build").absoluteFile
        assertTrue("$cache is not in $build", cache.startsWith(build))
        // A font that a PDF names without embedding it: PDFBox looks for it among those of the
        // system, and keeps what it found
        FontMappers.instance().getFontBoxFont("Helvetica", null)
        assertTrue("no cache in $cache", File(cache, ".pdfbox.cache").isFile)
    }
}
