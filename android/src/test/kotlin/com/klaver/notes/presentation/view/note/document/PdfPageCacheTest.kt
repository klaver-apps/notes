package com.klaver.notes.presentation.view.note.document

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A29 of 21b: the pages of a PDF drawn on a screen are kept while it is open, the last ones as
 * drawn, the others compressed (a page of the Pixel 7 is about 13 MB drawn): a page drawn before is
 * never asked again of the system.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class PdfPageCacheTest {

    private val file = File("/notes/files/contract.pdf")

    private fun page(color: Int) =
        Bitmap.createBitmap(100, 141, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    @Test
    fun aPageDrawnIsKeptAndGivenBackWithoutDrawingItAgain() {
        val cache = PdfPageCache()
        var drawn = 0
        val first =
            cache.get(file, 0, 400) {
                drawn++
                page(Color.RED)
            }
        val again =
            cache.get(file, 0, 400) {
                drawn++
                page(Color.BLUE)
            }

        assertEquals(1, drawn)
        assertEquals(first, again)
        assertEquals("shown at once", first, cache.shown(file, 0, 400))
        assertNull("another size is another drawing", cache.shown(file, 0, 800))
        assertNull("another page", cache.kept(file, 1, 400))
    }

    @Test
    fun pagesBeyondTheLastOnesDrawnAreKeptCompressed() {
        // Room for one page as drawn (100 × 141 × 4 bytes)
        val cache = PdfPageCache(bitmapBytes = 60_000, compressedBytes = 1_000_000)
        for (index in 0 until 12) cache.get(file, index, 400) { page(Color.RED) }

        assertNull("page 1 no longer kept as drawn", cache.shown(file, 0, 400))
        val kept = cache.kept(file, 0, 400)
        assertNotNull("page 1 kept compressed", kept)
        val pixel = kept!!.getPixel(50, 70)
        assertEquals(255, Color.red(pixel), 8f)
        assertEquals(0, Color.green(pixel), 8f)
        assertEquals("made ready, then shown at once", kept, cache.shown(file, 0, 400))

        var drawn = 0
        cache.get(file, 5, 400) {
            drawn++
            page(Color.BLUE)
        }
        assertEquals("never drawn again", 0, drawn)
    }

    @Test
    fun nothingIsKeptOnceCleared() {
        val cache = PdfPageCache()
        cache.get(file, 0, 400) { page(Color.RED) }
        cache.clear()
        assertNull(cache.shown(file, 0, 400))
        assertNull(cache.kept(file, 0, 400))
    }

    private fun assertEquals(expected: Int, actual: Int, delta: Float) =
        org.junit.Assert.assertEquals(expected.toFloat(), actual.toFloat(), delta)
}
