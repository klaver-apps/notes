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

/** Capture PNG du contenu de la fenêtre, avec sa taille en pixels physiques. */
class WindowCaptureImage(val png: ByteArray, val width: Int, val height: Int)

/**
 * Capture le contenu de la fenêtre de l'app : rendu Skia de l'app elle-même (dernière image
 * dessinée par Compose), en pixels physiques. Ce n'est pas une capture d'écran : ni le reste de
 * l'écran ni les autres fenêtres ne peuvent y apparaître (règle 3 de la spec). À appeler sur le fil
 * de l'interface, après le premier rendu.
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
 * Sans surface Skia (fenêtre de Swing qui porte Compose, sous Wayland : [PanelWindow]) : le contenu
 * de la fenêtre redessiné dans une image, à l'échelle de l'écran.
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

/** Écrit la capture, en créant les dossiers parents. */
fun writePng(image: WindowCaptureImage, file: File) {
    file.absoluteFile.parentFile?.mkdirs()
    file.writeBytes(image.png)
}

/** Description de la fenêtre pour le journal : boîte à outils AWT, échelle (HiDPI), rendu. */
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
