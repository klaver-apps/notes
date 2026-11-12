package com.klaver.notes.desktop.integration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The icon of the app, drawn from the SVG generated from the launcher icon of Android. */
class AppIconTest {
    private fun alpha(argb: Int) = argb ushr 24

    private fun rgb(argb: Int) = argb and 0xFFFFFF

    @Test
    fun aDiscOfTheColourOfTheLauncherIcon() {
        val size = 64
        val pixels = AppIcon.pixels(size)
        assertEquals(size * size, pixels.size)
        fun at(x: Int, y: Int) = pixels[y * size + x]
        // Outside the disc: transparent
        assertEquals(0, alpha(at(0, 0)))
        assertEquals(0, alpha(at(size - 1, size - 1)))
        // The background of the launcher icon (#7184D0), between the edge and the sheet
        assertEquals(0xFF, alpha(at(size / 2, 3)))
        assertEquals(0x7184D0, rgb(at(size / 2, 3)))
        // The white sheet in the middle
        assertEquals(0xFFFFFF, rgb(at(size / 2 - 6, size / 2 + 6)))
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
