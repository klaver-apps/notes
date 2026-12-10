package com.klaver.notes.desktop.editor.document

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.scan.ReworkPhoto
import com.klaver.notes.documentcrop.PageFrame
import com.klaver.notes.documentcrop.QuadEditingHandler
import com.klaver.notes.documentcrop.toQuad
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Rework the page" of the tab of a document (sous-étape 19 of `archive/document-scanning`, design
 * P3 A): the photo of the page with its frame ([frame], the same as the crop of the phone: handles
 * at the corners and in the middle of the edges, rotation), "Detect" (classical OpenCV, D10),
 * "Whole image", the colour mode with a preview of each, and the result. Nothing is written before
 * "Apply" ([settings], then `DocumentViewerState.applyRework`).
 *
 * Its functions are called on the thread of the interface; the photo is read and the previews made
 * in [scope], off it ([DocumentReworks]).
 */
@Stable
class PageReworkState(
    page: NotePage,
    number: Int,
    private val reworks: DocumentReworks,
    private val scope: CoroutineScope,
    /** Says that "Detect" found no page on the photo. */
    private val onNoPageFound: () -> Unit = {},
) {
    /** The frame and the rotation shown, as on the phone. */
    val frame = PageFrame(page, number)

    /** The photo once read, `null` while it is read (or when it can't be). */
    var photo: ReworkPhoto? by mutableStateOf(null)
        private set

    /** The photo could not be read: not on this computer yet, or unreadable. */
    var photoMissing by mutableStateOf(false)
        private set

    /** The colour mode chosen (`null`: automatic, the mode the photo called for). */
    var colorMode: PageColorMode? by mutableStateOf(frame.settings.colorMode)
        private set

    /** What the page would be in each colour mode, as the frame and the rotation are now. */
    var previews: Map<PageColorMode?, ImageBitmap> by mutableStateOf(emptyMap())
        private set

    /** The settings [previews] were made with (their colour mode aside). */
    private var previewed by mutableStateOf<PageSettings?>(null)

    /** Whether [previews] show the frame and the rotation as they are now (tests, images). */
    val previewsUpToDate: Boolean
        get() = previews.size == COLOR_MODES.size && previewed == settings.copy(colorMode = null)

    /** The handle the arrows of the keyboard move (0 to 3 a corner, 4 to 7 an edge), -1: none. */
    var selectedHandle by mutableIntStateOf(-1)
        private set

    private var previewJob: Job? = null
    private var closed = false

    private val handler = QuadEditingHandler()

    init {
        scope.launch {
            val opened = reworks.openPhoto(page)
            if (closed) {
                opened?.close()
                return@launch
            }
            photo = opened
            photoMissing = opened == null
            refreshPreviews(immediately = true)
        }
    }

    /**
     * The settings the page would have with what is shown: the frame and the rotation (when they
     * changed: a page without a frame keeps none while its frame is the whole photo) and the colour
     * mode.
     */
    val settings: PageSettings
        get() {
            val base = frame.settings
            val framed = frame.change()?.applyTo(base) ?: base
            return framed.copy(colorMode = colorMode)
        }

    /** Whether "Apply" changes the page. */
    val changed: Boolean
        get() = frame.change() != null || colorMode != frame.settings.colorMode

    /** The size of the photo as shown (turned), in pixels of the photo. */
    val shownSize: IntSize?
        get() {
            val photo = photo ?: return null
            return if (frame.rotation.quarters % 2 == 0) IntSize(photo.width, photo.height)
            else IntSize(photo.height, photo.width)
        }

    /** "Detect": the frame of the page found on the photo, else said so. */
    fun detect() {
        val photo = photo ?: return
        if (frame.detecting) return
        frame.detecting = true
        scope.launch {
            val quad = reworks.detect(photo)
            frame.detecting = false
            if (quad == null) onNoPageFound()
            else {
                frame.setQuad(quad.toQuad())
                refreshPreviews()
            }
        }
    }

    /** "Whole image": the frame on the whole photo. */
    fun wholeImage() {
        frame.wholeImage()
        refreshPreviews()
    }

    /** "Left", "Right": the photo and its frame turned a quarter. */
    fun rotate(clockwise: Boolean) {
        frame.rotate(clockwise)
        refreshPreviews()
    }

    fun chooseColor(mode: PageColorMode?) {
        colorMode = mode
    }

    /** The handle the arrows move (the last one taken with the pointer). */
    fun select(handle: Int) {
        selectedHandle = handle
    }

    /**
     * The arrows of the keyboard: the handle chosen (a corner by default, the first) moved by [dx],
     * [dy] pixels of the photo (an edge across itself).
     */
    fun nudge(dx: Int, dy: Int) {
        val size = shownSize ?: return
        val quad = frame.state.editableQuad ?: return
        if (selectedHandle < 0) selectedHandle = 0
        val moved =
            handler.updateQuadHandle(
                quad,
                selectedHandle,
                Offset(dx.toFloat(), dy.toFloat()),
                size,
            )
        frame.state.updateQuad(moved)
        refreshPreviews()
    }

    /** A drag of a handle ended: the previews follow the frame. */
    fun frameChanged() = refreshPreviews()

    /**
     * Makes the previews again (the four colour modes, and the result is the one chosen), a moment
     * after the last change so that a run of changes makes them once.
     */
    private fun refreshPreviews(immediately: Boolean = false) {
        val photo = photo ?: return
        previewJob?.cancel()
        previewJob = scope.launch {
            if (!immediately) delay(PREVIEW_DELAY_MILLIS)
            val settings = settings
            previews = reworks.previews(photo, settings, COLOR_MODES)
            previewed = settings.copy(colorMode = null)
        }
    }

    /** The crop closed: the photo let go. */
    fun close() {
        closed = true
        previewJob?.cancel()
        photo?.close()
    }

    companion object {
        /** The colour modes offered (P3), automatic first. */
        val COLOR_MODES: List<PageColorMode?> =
            listOf(
                null,
                PageColorMode.COLOR,
                PageColorMode.GRAYSCALE,
                PageColorMode.BLACK_AND_WHITE,
            )

        private const val PREVIEW_DELAY_MILLIS = 150L
    }
}
