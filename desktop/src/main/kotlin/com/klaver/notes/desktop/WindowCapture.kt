package com.klaver.notes.desktop

import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import javax.swing.RootPaneContainer
import kotlin.math.ceil
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skiko.SkiaLayer

/** PNG capture of the content of the window, with its size in physical pixels. */
class WindowCaptureImage(val png: ByteArray, val width: Int, val height: Int)

/**
 * Captures the content of the app's window: Skia rendering of the app itself (last image drawn by
 * Compose), in physical pixels. It is not a screenshot: neither the rest of the screen nor the
 * other windows can appear in it (rule 3 of the spec). To call on the UI thread, after the first
 * rendering.
 */
fun captureWindowContent(window: Window): WindowCaptureImage {
    val layer = window.findSkiaLayer() ?: return paintWindowContent(window)
    return (layer.screenshot() ?: error("Aucune image rendue dans la fenêtre")).use { bitmap ->
        val png =
            Image.makeFromBitmap(bitmap).use { it.encodeToData(EncodedImageFormat.PNG)?.bytes }
                ?: error("Encodage PNG impossible")
        WindowCaptureImage(png, bitmap.width, bitmap.height)
    }
}

/**
 * Without a Skia surface (Swing window that carries Compose, under Wayland: [PanelWindow]): the
 * content of the window redrawn in an image, at the scale of the screen.
 */
private fun paintWindowContent(window: Window): WindowCaptureImage {
    val content =
        (window as? RootPaneContainer)?.contentPane ?: error("Aucun contenu dans la fenêtre")
    val scale = window.graphicsConfiguration.defaultTransform.scaleX
    val width = ceil(content.width * scale).toInt()
    val height = ceil(content.height * scale).toInt()
    check(width > 0 && height > 0) { "Fenêtre vide" }
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.scale(scale, scale)
        content.paint(graphics)
    } finally {
        graphics.dispose()
    }
    val png = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    return WindowCaptureImage(png, width, height)
}

/** Writes the capture, creating the parent folders. */
fun writePng(image: WindowCaptureImage, file: File) {
    file.absoluteFile.parentFile?.mkdirs()
    file.writeBytes(image.png)
}

/** Description of the window for the log: AWT toolkit, scale (HiDPI), rendering. */
fun describeWindow(window: Window): String {
    val transform = window.graphicsConfiguration.defaultTransform
    val layer = window.findSkiaLayer()
    return buildString {
        append("Fenêtre ${window.width}x${window.height} (unités AWT)")
        append(", échelle AWT ${transform.scaleX}x${transform.scaleY}")
        append(", boîte à outils ${Toolkit.getDefaultToolkit().javaClass.simpleName}")
        append(", DPI écran ${Toolkit.getDefaultToolkit().screenResolution}")
        if (layer != null) {
            append(", échelle Skia ${layer.contentScale}, rendu ${layer.renderApi}")
        } else {
            append(", rendu par Swing (Compose dans une fenêtre Swing)")
        }
    }
}

private fun Component.findSkiaLayer(): SkiaLayer? {
    if (this is SkiaLayer) return this
    if (this is Container) {
        for (child in components) child.findSkiaLayer()?.let {
            return it
        }
    }
    return null
}
