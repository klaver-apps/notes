package com.klaver.notes.presentation.view.note.document.scan

import android.content.Context
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A22 of 21b: at each closing of the camera, the journal of the phone said "dequeueBuffer:
 * BufferQueue has been abandoned" for the surface of the preview: the camera of the editor is
 * hidden (its view gone) before CameraX has stopped the camera, and the surface of a `SurfaceView`
 * goes with its view while the camera still sends frames to it. The preview is a `TextureView`
 * (CameraX "compatible" mode), whose surface CameraX keeps until the camera is done with it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class CameraPreviewTest {

    @Test
    fun thePreviewKeepsItsSurfaceUntilTheCameraIsDoneWithIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = CameraXScanCamera.scanPreviewView(context)
        assertEquals(
            "a SurfaceView loses its surface with its view, the camera still using it",
            PreviewView.ImplementationMode.COMPATIBLE,
            view.implementationMode,
        )
        assertEquals(PreviewView.ScaleType.FIT_CENTER, view.scaleType)
    }
}
