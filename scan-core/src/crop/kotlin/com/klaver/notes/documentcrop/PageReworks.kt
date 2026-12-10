package com.klaver.notes.documentcrop

import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.findPageOnPhoto
import com.klaver.notes.scancore.reworkPage
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings

/*
 * A page made again from its photo, the same on both apps (`scan-core/src/crop/`, sous-étapes 11
 * and 19 of `archive/document-scanning`): `reworkPage` of `:scan-core` on the settings of the page.
 * OpenCV must be loaded by the app first (`OpenCVLoader` on Android, `OpenCvNative` on the PC).
 */

/**
 * Whether this page waits for its processed file: a photo of the camera or an image imported (13:
 * processed as a photo, it has its settings) not processed yet. An image kept as it is, never
 * processed, has no settings. Such a page is not worked again before it is processed: its frame is
 * not found yet (Android processes it, sous-étape 10; the computer leaves it to the phone).
 */
val NotePage.awaitsProcessing: Boolean
    get() = kind == NotePageKind.IMAGE && processed == null && settings != null && original != null

/**
 * A page made again: its file (JPEG, or PNG in black and white) and the settings that made it, to
 * write together (`processed` and `settings` go together: the file is the image of these settings).
 */
class ReworkedPage(val bytes: ByteArray, val extension: String, val settings: PageSettings)

/**
 * The page of the photo [original] (its bytes, its EXIF orientation ignored: the rotation counts
 * from its pixels) made with [settings], in high quality (D31): the same page on the phone and on
 * the computer. The settings returned have the size of the photo.
 */
fun reworkPhoto(original: ByteArray, settings: PageSettings): ReworkedPage {
    val photo = decodeOriginal(original)
    try {
        val page =
            reworkPage(
                photo,
                settings.quad?.toQuad(),
                settings.rotation,
                settings.colorMode?.toColorMode(),
                settings.autoColorMode?.toColorMode(),
                ScanQuality.HIGH,
                settings.opticalMeasures(),
            )
        return ReworkedPage(
            page.bytes,
            page.extension,
            settings.copy(sourceWidth = photo.width(), sourceHeight = photo.height()),
        )
    } finally {
        photo.release()
    }
}

/**
 * The frame of the page found on the photo [original] by classical OpenCV ("Detect" of the
 * computer, D10: no segmentation model there), `null` when there is none.
 */
fun detectPageClassically(original: ByteArray): PageQuad? {
    val photo = decodeOriginal(original)
    try {
        return findPageOnPhoto(photo)?.toPageQuad()
    } finally {
        photo.release()
    }
}
