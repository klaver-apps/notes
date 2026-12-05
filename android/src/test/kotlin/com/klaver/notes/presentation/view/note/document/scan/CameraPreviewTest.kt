package com.klaver.notes.presentation.view.note.document.scan

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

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

    /**
     * A24 of 21b: at each opening of the camera but the first one of the app, the journal of the
     * phone said "ConsumerBase is abandoned!" for the three readers of CameraX: the camera was
     * bound twice, the first binding thrown away at once. The view of the preview is made by the
     * first composition; the effect that binds it, started before the view was there, found it made
     * and bound it, then started again for the view, and bound it again. At the first opening, the
     * provider of CameraX was not ready yet: the first effect, cancelled while it waited for it,
     * never bound.
     */
    @Test
    fun theCameraIsBoundOnceEachTimeItOpens() {
        unstickComposeUiDispatchers()
        val views = mutableListOf<PreviewView>()
        var shown by mutableStateOf(true)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        // The provider of CameraX already there, as at each opening after the first
        activity.setContent {
            if (shown) {
                CameraXScanCamera.BoundPreviewView(
                    Modifier.fillMaxSize(),
                    create = { CameraXScanCamera.scanPreviewView(it) },
                    bind = { views += it },
                )
            }
        }
        settle()
        assertEquals("bindings at the opening", 1, views.size)

        shown = false
        settle()
        shown = true
        settle()
        assertEquals("bindings after the camera opened again", 2, views.size)
        assertEquals("one view a binding", 2, views.toSet().size)
    }

    private fun settle() {
        repeat(5) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
        }
    }
}
