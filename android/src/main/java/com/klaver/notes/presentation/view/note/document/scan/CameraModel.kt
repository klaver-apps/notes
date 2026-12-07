/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.presentation.view.note.document.scan

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5),
// `app/…/ui/screens/camera/CameraViewModel.kt`
// and `CameraUiState.kt`: the live analysis and its stabilisation, the capture and the torch are
// those of FairScan. A photo becomes a page of the document at once (decision Q1 of the design:
// DocumentScanner); the processed page is shown big a moment once processed, without holding the
// shutter (10.2 of 21e); the import of photos is that of the editor (sous-étape 13).

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.FrameAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Quad

/** What the live analysis found on the last frame. */
@Immutable
data class LiveAnalysisState(
    /** The size of the image [stableQuad] is in, turned as the preview shows it. */
    val size: ImageSize? = null,
    /** The frame of the page, once it stayed in place a few frames ([QuadStabilizer]). */
    val stableQuad: Quad? = null,
)

sealed class CaptureState {
    open val frozenImage: Bitmap? = null

    object Idle : CaptureState()

    /** The photo is being taken: the preview stays as it was when the shutter was pressed. */
    data class Capturing(override val frozenImage: Bitmap?) : CaptureState()

    /** The photo could not be taken or kept: said a moment, then [Idle] again. */
    object Error : CaptureState()
}

/**
 * The state of the camera of a document (design M2): the frame of the page found on the preview,
 * the photo being taken, the torch, and the pages taken since the camera opened (the band of the
 * pages and "Finish · N"). Kept while the editor is turned (a model of the activity).
 */
class CameraModel(
    private val scanner: DocumentScanner,
    private val analyzer: FrameAnalyzer,
) : ViewModel() {

    /** Whether the camera is shown, over the editor. */
    val isOpen: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** The pages taken since the camera opened, by their ids, in order. */
    val taken: StateFlow<List<String>>
        field = MutableStateFlow<List<String>>(emptyList())

    val liveAnalysisState: StateFlow<LiveAnalysisState>
        field = MutableStateFlow(LiveAnalysisState())

    private var quadStabilizer = QuadStabilizer()

    val captureState: StateFlow<CaptureState>
        field = MutableStateFlow<CaptureState>(CaptureState.Idle)

    val isTorchEnabled: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /**
     * The page taken whose processed image is shown big over the preview a moment (A4 of 21e,
     * 10.2), by its id: the last one processed. `null`: none.
     */
    val shownProcessed: StateFlow<String?>
        field = MutableStateFlow<String?>(null)

    /** The pages taken since the camera opened whose processed image was shown, or is. */
    private val processedSeen = mutableSetOf<String>()

    /** Shows the camera, for a new series of pages. */
    fun open() {
        CameraLog.d { "model: open (already open ${isOpen.value})" }
        if (isOpen.value) return
        taken.value = emptyList()
        processedSeen.clear()
        shownProcessed.value = null
        captureState.value = CaptureState.Idle
        resetLiveAnalysis()
        isOpen.value = true
    }

    /** Hides the camera; the pages taken stay in the document. The torch goes off with it. */
    fun close() {
        CameraLog.d { "model: close (open ${isOpen.value}, taken ${taken.value.size})" }
        isOpen.value = false
        isTorchEnabled.value = false
        shownProcessed.value = null
        resetLiveAnalysis()
    }

    fun resetLiveAnalysis() {
        quadStabilizer = QuadStabilizer()
        liveAnalysisState.value = LiveAnalysisState()
    }

    /**
     * Looks for the page on [frame] (the preview, as the sensor gives it). Frames are dropped while
     * a photo is taken.
     */
    suspend fun liveAnalysis(frame: Bitmap, rotationDegrees: Int) {
        if (captureState.value !is CaptureState.Idle || !isOpen.value) return
        val result =
            try {
                analyzer.analyze(frame, rotationDegrees)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                null
            } ?: return
        val stableQuad = quadStabilizer.update(result.quad)
        liveAnalysisState.value = LiveAnalysisState(size = result.size, stableQuad = stableQuad)
    }

    /**
     * The shutter is pressed: returns whether a photo is to be taken (not while one is), the
     * preview [frozenImage] kept on screen until it is.
     */
    fun onCapturePressed(frozenImage: Bitmap?): Boolean {
        if (captureState.value !is CaptureState.Idle) return false
        captureState.value = CaptureState.Capturing(frozenImage)
        resetLiveAnalysis()
        return true
    }

    /**
     * The photo is taken ([photo], `null` if it failed): it becomes a page at the end of the
     * document [noteId] at once, processed in the background ([DocumentScanner]).
     */
    fun onPhotoTaken(noteId: Long, photo: CapturedPhoto?) {
        viewModelScope.launch {
            val page = photo?.let { scanner.addCapture(noteId, it) }
            if (page == null) {
                captureState.value = CaptureState.Error
            } else {
                taken.value = taken.value + page.id
                captureState.value = CaptureState.Idle
            }
        }
    }

    /**
     * The pages taken whose processing ended, [processed] by their ids, in order: the last one not
     * shown yet is shown big a moment (each page once, a page arriving while another is shown takes
     * its place).
     */
    fun onPagesProcessed(processed: List<String>) {
        val new = processed.filter { processedSeen.add(it) }
        new.lastOrNull()?.let { shownProcessed.value = it }
    }

    /** The page processed [id] was shown, and has gone into the band. */
    fun afterProcessedShown(id: String) {
        shownProcessed.compareAndSet(id, null)
    }

    /** After the error was shown. */
    fun afterCaptureError() {
        if (captureState.value is CaptureState.Error) captureState.value = CaptureState.Idle
    }

    fun setTorchEnabled(enabled: Boolean) {
        isTorchEnabled.value = enabled
    }
}
