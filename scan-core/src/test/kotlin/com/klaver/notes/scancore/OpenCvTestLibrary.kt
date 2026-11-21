package com.klaver.notes.scancore

import java.io.File

/**
 * Loads the native library of OpenCV for the tests of this module, from the file that
 * `:scan-core:extractOpenCvNative` puts in `build/` (system property `notes.opencv.library`, set by
 * the Gradle test task). Replaces `nu.pattern.OpenCV.loadLocally()` of FairScan, which extracts the
 * library in the temporary folder.
 */
object OpenCvTestLibrary {
    private val loaded by lazy {
        val path =
            System.getProperty("notes.opencv.library")
                ?: error("notes.opencv.library is not set: run the tests with Gradle")
        val file = File(path)
        check(file.isFile) { "No native library of OpenCV at $file" }
        System.load(file.absolutePath)
    }

    fun load() = loaded
}
