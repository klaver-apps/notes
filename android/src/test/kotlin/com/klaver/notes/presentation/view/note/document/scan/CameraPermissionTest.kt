package com.klaver.notes.presentation.view.note.document.scan

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * The answer to the request of the camera (design M11): refused once, the app can ask again ("Allow
 * access"); refused for good, only the settings can grant it ("Open the settings").
 */
class CameraPermissionTest {

    @Test
    fun grantedIsGranted() {
        assertThat(cameraAccessAfterAnswer(granted = true, showRationale = false))
            .isEqualTo(CameraAccess.GRANTED)
    }

    @Test
    fun refusedOnceCanBeAskedAgain() {
        assertThat(cameraAccessAfterAnswer(granted = false, showRationale = true))
            .isEqualTo(CameraAccess.TO_ASK)
    }

    @Test
    fun refusedWhileTheSystemNoLongerAsksIsForGood() {
        assertThat(cameraAccessAfterAnswer(granted = false, showRationale = false))
            .isEqualTo(CameraAccess.REFUSED_FOR_GOOD)
    }
}
