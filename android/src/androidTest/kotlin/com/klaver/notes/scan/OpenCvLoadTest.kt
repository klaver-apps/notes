package com.klaver.notes.scan

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.fairscan.imageprocessing.encodePng
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar

/**
 * OpenCV Android loads on the phone (arm64 only, not under Robolectric) and runs the image
 * processing of `:scan-core` (archive/document-scanning, sous-étape 03).
 */
@RunWith(AndroidJUnit4::class)
class OpenCvLoadTest {

    @Test
    fun openCvLoadsFromTheApkAndRunsTheImageProcessing() {
        assertTrue(OpenCVLoader.initLocal())
        // The library is read from the APK itself (stored uncompressed, never extracted)
        assertTrue(Core.VERSION, Core.VERSION.startsWith("4.12."))

        val image = Mat(400, 300, CvType.CV_8UC3, Scalar(200.0, 120.0, 40.0))
        val small = resizeForMaxPixels(image, 30_000.0)
        val decoded = decodeJpegOrPng(encodePng(small))

        assertEquals(small.size(), decoded.size())
        assertArrayEquals(doubleArrayOf(200.0, 120.0, 40.0), decoded.get(0, 0), 0.0)
        assertTrue(small.width() * small.height() <= 30_000)
    }
}
