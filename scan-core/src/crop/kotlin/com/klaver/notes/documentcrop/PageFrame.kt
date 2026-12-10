package com.klaver.notes.documentcrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import kotlin.math.abs
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Quad

/*
 * The crop of a page, the same on both apps (`scan-core/src/crop/`, compiled by :android and by
 * :desktop over their Compose, sous-étapes 11 and 19 of `archive/document-scanning`): only the photo
 * itself is the app's (an Android `Bitmap`, an `ImageBitmap` of the computer).
 */

/**
 * The frame of a page being cropped (design M3 B on the phone, P3 A on the computer): the frame of
 * the page and the rotation, as the screen shows them. The frame the screen edits ([state]) is on
 * the photo **turned** as shown; the settings of the page keep it on the photo as its pixels are,
 * before rotation ([quad], [toShown], [toOriginal]).
 *
 * @property page the page cropped, as it was when the crop opened
 * @property number its number in the document ("Crop page 3")
 */
open class PageFrame(val page: NotePage, val number: Int) {
    /** The settings of the page when the crop opened (an image kept as it is has none yet). */
    val settings: PageSettings = page.settings ?: PageSettings()

    /** The rotation of the page when the crop opened. */
    private val initialRotation = Rotation.fromDegrees(settings.rotation)

    /** The frame of the page when the crop opened, on the photo; the whole photo without one. */
    private val initialQuad: Quad = settings.quad?.toQuad() ?: WHOLE_IMAGE

    /** The rotation shown, clockwise. */
    var rotation: Rotation by mutableStateOf(initialRotation)
        private set

    /** Whether the page is being looked for on the photo ("Detect"). */
    var detecting: Boolean by mutableStateOf(false)

    /** The frame, on the photo turned as shown, and the gestures on it. */
    val state = CropScreenState(mutableStateOf(toShown(initialQuad, initialRotation)))

    /** Turns the photo and its frame by a quarter of a turn. */
    fun rotate(clockwise: Boolean) {
        state.editableQuad?.let { state.updateQuad(it.rotate90(if (clockwise) 1 else 3, UNIT)) }
        rotation = rotation.turned(clockwise)
    }

    /** The frame on the whole photo ("Whole image"). */
    fun wholeImage() = setQuad(WHOLE_IMAGE)

    /** Shows [quad], a frame on the photo before rotation (found by "Detect"). */
    fun setQuad(quad: Quad) = state.updateQuad(toShown(quad, rotation))

    /** The frame of the page now, on the photo before rotation. */
    val quad: Quad?
        get() = state.editableQuad?.let { toOriginal(it, rotation) }

    /**
     * What "Apply" changes: the settings of the page with the frame and the rotation shown, `null`
     * when nothing changed. A page that had no frame (the camera found none) keeps none as long as
     * its frame is the whole photo: it stays the photo as it is.
     */
    fun change(): Change? {
        val shown = quad ?: return null
        val sameFrame = shown.isCloseTo(initialQuad)
        if (sameFrame && rotation == initialRotation) return null
        return Change(if (sameFrame) settings.quad else shown.toPageQuad(), rotation.degrees)
    }

    /** A frame (`null`: none) and a rotation for the settings of a page. */
    data class Change(val quad: PageQuad?, val rotation: Int) {
        fun applyTo(settings: PageSettings) = settings.copy(quad = quad, rotation = rotation)
    }

    companion object {
        private val UNIT = ImageSize(1, 1)

        /** How close two frames are to be the same (a thousandth of the photo). */
        private const val SAME = 0.001

        /** [quad] (on the photo, before rotation) on the photo turned by [rotation]. */
        fun toShown(quad: Quad, rotation: Rotation): Quad = quad.rotate90(rotation.quarters, UNIT)

        /** [quad] (on the photo turned by [rotation]) on the photo before rotation. */
        fun toOriginal(quad: Quad, rotation: Rotation): Quad =
            quad.rotate90((4 - rotation.quarters) % 4, UNIT)

        /** The same corners, in whatever order (a turn of the frame orders them again). */
        private fun Quad.isCloseTo(other: Quad): Boolean {
            val theirs = QuadEditingHandler.corners(other)
            return QuadEditingHandler.corners(this).all { a ->
                theirs.any { b -> abs(a.x - b.x) < SAME && abs(a.y - b.y) < SAME }
            }
        }
    }
}
