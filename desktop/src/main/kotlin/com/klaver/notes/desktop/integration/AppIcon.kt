package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.integration.tray.IconPixmap
import java.awt.image.BufferedImage
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.CubicResampler
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * The icon of the app (`com.klaver.notes.png`, 512 px, the same design as the launcher icon of
 * Notes Android), drawn at the sizes the window and the system tray want.
 */
object AppIcon {
    /** The name of the icon in the icon theme of the desktop, once the package installed it. */
    const val NAME = "com.klaver.notes"

    /** The icon in the resources of the app. */
    const val RESOURCE = "/$NAME.png"

    /** The sizes of the icon of the window (the task bar picks one). */
    val WINDOW_SIZES = listOf(16, 24, 32, 48, 64, 128, 256)

    /** The sizes of the icon of the system tray (Plasma picks the closest, 22 px at scale 1). */
    val TRAY_SIZES = listOf(16, 22, 24, 32, 44, 48, 64)

    private val png: ByteArray by lazy {
        checkNotNull(AppIcon::class.java.getResourceAsStream(RESOURCE)) { "No $RESOURCE" }
            .use { it.readBytes() }
    }

    /** The icon drawn at [size] × [size] pixels: ARGB, not premultiplied, a row after the other. */
    fun pixels(size: Int): IntArray {
        val surface = Surface.makeRasterN32Premul(size, size)
        surface.use {
            Image.makeFromEncoded(png).use { image ->
                it.canvas.drawImageRect(
                    image,
                    Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                    Rect.makeWH(size.toFloat(), size.toFloat()),
                    CubicResampler(1 / 3f, 1 / 3f),
                    null,
                    true,
                )
            }
            val info = ImageInfo(size, size, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
            val bytes =
                Bitmap().use { bitmap ->
                    check(bitmap.allocPixels(info) && it.readPixels(bitmap, 0, 0)) {
                        "Icon not drawn"
                    }
                    requireNotNull(bitmap.readPixels(info, size * 4, 0, 0)) { "Icon not drawn" }
                }
            // BGRA in memory: one little-endian ARGB int a pixel
            return IntArray(size * size) { index ->
                val b = bytes[index * 4].toInt() and 0xFF
                val g = bytes[index * 4 + 1].toInt() and 0xFF
                val r = bytes[index * 4 + 2].toInt() and 0xFF
                val a = bytes[index * 4 + 3].toInt() and 0xFF
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /** The icon for AWT (the window), at [size]. */
    fun image(size: Int): BufferedImage =
        BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(0, 0, size, size, pixels(size), 0, size)
        }

    /** The icon for the system tray, at [size]: ARGB32, big-endian (network byte order). */
    fun pixmap(size: Int): IconPixmap {
        val pixels = pixels(size)
        val bytes = ByteArray(pixels.size * 4)
        pixels.forEachIndexed { index, argb ->
            bytes[index * 4] = (argb ushr 24).toByte()
            bytes[index * 4 + 1] = (argb ushr 16).toByte()
            bytes[index * 4 + 2] = (argb ushr 8).toByte()
            bytes[index * 4 + 3] = argb.toByte()
        }
        return IconPixmap(size, size, bytes)
    }
}
