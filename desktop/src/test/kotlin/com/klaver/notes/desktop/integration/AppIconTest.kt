package com.klaver.notes.desktop.integration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The icon of the app, drawn from its PNG. */
class AppIconTest {
    private fun alpha(argb: Int) = argb ushr 24

    private fun rgb(argb: Int) = argb and 0xFFFFFF

    @Test
    fun theRoundedSquareOfTheIcon() {
        val size = 64
        val pixels = AppIcon.pixels(size)
        assertEquals(size * size, pixels.size)
        fun at(x: Int, y: Int) = pixels[y * size + x]
        // Outside the rounded square: transparent
        assertEquals(0, alpha(at(0, 0)))
        assertEquals(0, alpha(at(size - 1, size - 1)))
        // Inside: opaque, the background near the edge, the motif in the middle
        val edge = at(size / 2, 3)
        val middle = at(size / 2, size / 2)
        assertEquals(0xFF, alpha(edge))
        assertEquals(0xFF, alpha(middle))
        assertNotEquals(rgb(edge), rgb(middle))
    }

    @Test
    fun theSizesOfTheWindowAndOfTheTray() {
        AppIcon.TRAY_SIZES.forEach { size ->
            val pixmap = AppIcon.pixmap(size)
            assertEquals(size, pixmap.width)
            assertEquals(size * size * 4, pixmap.argb.size)
            // Big-endian ARGB: the first byte of a pixel is its alpha
            val center = (size / 2 * size + size / 2) * 4
            assertEquals(0xFF.toByte(), pixmap.argb[center])
        }
        val image = AppIcon.image(48)
        assertEquals(48, image.width)
        assertTrue(alpha(image.getRGB(24, 2)) > 0)
    }
}
