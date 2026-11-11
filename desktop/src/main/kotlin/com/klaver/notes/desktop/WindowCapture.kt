package com.klaver.notes.desktop

import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.Window
import java.io.File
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
    val layer = window.findSkiaLayer() ?: error("Aucune surface Skia dans la fenêtre")
    return (layer.screenshot() ?: error("Aucune image rendue dans la fenêtre")).use { bitmap ->
        val png =
            Image.makeFromBitmap(bitmap).use { it.encodeToData(EncodedImageFormat.PNG)?.bytes }
                ?: error("Encodage PNG impossible")
        WindowCaptureImage(png, bitmap.width, bitmap.height)
    }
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
