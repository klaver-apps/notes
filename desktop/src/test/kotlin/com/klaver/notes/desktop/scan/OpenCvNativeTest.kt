package com.klaver.notes.desktop.scan

import java.io.File
import java.nio.file.Files
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.fairscan.imageprocessing.encodePng
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar

/**
 * OpenCV of the image processing of the documents (sous-étape 03): loaded from the file given by
 * the build, never from the temporary folder, and usable by `:scan-core`.
 */
class OpenCvNativeTest {

    @Test
    fun `OpenCV is loaded from the build folder and never from the temporary folder`() {
        val file = OpenCvNative.load()

        val temporaryFolders =
            listOf(File(System.getProperty("java.io.tmpdir")), File("/tmp")).map {
                it.canonicalFile
            }
        assertTrue(file.isFile)
        assertTrue("loaded from $file", temporaryFolders.none { file.startsWith(it) })
        assertEquals(file, OpenCvNative.loadedFrom)
        // What the process really mapped: one file of OpenCV, the one given, none of /tmp
        val mapped =
            File("/proc/self/maps")
                .readLines()
                .map { it.substringAfter('/', "").let { path -> "/$path" } }
                .filter { it.contains("libopencv_java") }
                .map { File(it).canonicalFile }
                .toSet()
        assertEquals(setOf(file), mapped)
        assertEquals("4.9.0", Core.VERSION)
    }

    @Test
    fun `the image processing of scan-core runs on the loaded library`() {
        OpenCvNative.load()
        val image = Mat(400, 300, CvType.CV_8UC3, Scalar(200.0, 120.0, 40.0))

        val small = resizeForMaxPixels(image, 30_000.0)
        val decoded = decodeJpegOrPng(encodePng(small))

        assertEquals(small.size(), decoded.size())
        assertArrayEquals(doubleArrayOf(200.0, 120.0, 40.0), decoded.get(0, 0), 0.0)
        assertTrue(small.width() * small.height() <= 30_000)
    }

    @Test
    fun `a missing library or one of the temporary folder is refused`() {
        val temporary = Files.createTempDirectory("opencv-test").toFile()
        try {
            val inTemporary = File(temporary, "libopencv_java490.so").apply { writeText("") }
            assertThrows(IllegalStateException::class.java) { OpenCvNative.libraryFile(null) }
            assertThrows(IllegalStateException::class.java) {
                OpenCvNative.libraryFile(File(temporary, "missing.so").path)
            }
            assertThrows(IllegalStateException::class.java) {
                OpenCvNative.libraryFile(inTemporary.path, temporaryFolder = temporary)
            }
        } finally {
            temporary.deleteRecursively()
        }
    }
}
