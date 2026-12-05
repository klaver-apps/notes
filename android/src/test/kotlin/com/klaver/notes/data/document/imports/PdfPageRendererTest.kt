package com.klaver.notes.data.document.imports

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A28 of 21b: deleting a page in the review of a document whose PDF the system can't read (the
 * made-up PDF of a document of the trials) wrote `E document: Parse Document failed (err=3).` seven
 * times on several threads: each view of its pages (tile of the band, column, page behind the
 * review) asked the system again for it, each time the pages changed. A file never changes (a page
 * taken out of a PDF is a new file): one that the system can't read is asked once.
 */
class PdfPageRendererTest {

    private val folder: File = Files.createTempDirectory("pdf-pages").toFile()

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    /** A drawer that counts what it is asked, for each file: [unreadable] can't be read. */
    private class CountingDrawer(private val unreadable: Set<String>) : PdfPageDrawer {
        val asked = HashMap<String, Int>()

        override fun draw(file: File, index: Int, maxSide: Int): android.graphics.Bitmap? {
            asked.merge(file.name, 1, Int::plus)
            if (file.name in unreadable) throw UnreadablePdfException("Parse Document failed")
            return null
        }
    }

    @Test
    fun aPdfTheSystemCantReadIsAskedForOnce() {
        val damaged = File(folder, "damaged.pdf").apply { writeText("%PDF-1.4 made up") }
        val drawer = CountingDrawer(setOf(damaged.name))
        val renderer = UnreadablePdfsSkipped(drawer)

        // The tile of the band, the pages of the column, the page behind the review, twice
        repeat(2) { for (index in 0..3) assertNull(renderer.render(damaged, index, 400)) }

        assertEquals("the system asked once for a PDF it can't read", 1, drawer.asked[damaged.name])
    }

    @Test
    fun aPdfThatIsNotThereYetOrReadableIsAskedForEachTime() {
        // Not there yet (on its way from the other device): asked again, it may come
        val coming = File(folder, "coming.pdf")
        val readable = File(folder, "readable.pdf").apply { writeText("%PDF-1.4") }
        val drawer = CountingDrawer(emptySet())
        val renderer = UnreadablePdfsSkipped(drawer)

        repeat(3) {
            renderer.render(coming, 0, 400)
            renderer.render(readable, 0, 400)
        }

        assertEquals(3, drawer.asked[coming.name])
        assertEquals(3, drawer.asked[readable.name])
    }

    @Test
    fun anotherFileOfTheSameNameIsAskedForAgain() {
        // A file never changes; one put in place of it (restored, received) is another file
        val file = File(folder, "replaced.pdf").apply { writeText("%PDF-1.4 made up") }
        val unreadable = mutableSetOf(file.name)
        val drawer =
            object : PdfPageDrawer {
                var asked = 0

                override fun draw(file: File, index: Int, maxSide: Int): android.graphics.Bitmap? {
                    asked++
                    if (file.name in unreadable) throw UnreadablePdfException("damaged")
                    return null
                }
            }
        val renderer = UnreadablePdfsSkipped(drawer)
        renderer.render(file, 0, 400)
        renderer.render(file, 0, 400)
        assertEquals(1, drawer.asked)

        unreadable.clear()
        file.writeText("%PDF-1.4 a whole other file, longer")
        renderer.render(file, 0, 400)
        assertEquals("a file put in its place is read", 2, drawer.asked)
    }
}
