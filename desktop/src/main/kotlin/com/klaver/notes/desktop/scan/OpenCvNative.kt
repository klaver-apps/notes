package com.klaver.notes.desktop.scan

import java.io.File

/**
 * The native library of OpenCV, which the image processing of the documents (`:scan-core`) needs
 * (archive/document-scanning, sous-étape 03).
 *
 * It is loaded from a file given by the system property [LIBRARY_PROPERTY], never extracted from
 * the jar into the temporary folder as `nu.pattern.OpenCV.loadLocally()` does: the package gives
 * `/usr/lib/notes-desktop/lib/app/native/libopencv_java490.so`, `:desktop:run`, `launcher`,
 * `captureWindow` and the tests give the copy that `:desktop:extractOpenCvNative` puts in `build/`.
 * Loaded on first use only (the library is about 65 MB), by [load].
 */
object OpenCvNative {
    const val LIBRARY_PROPERTY = "notes.opencv.library"

    @Volatile private var loaded: File? = null

    /** The file the library was loaded from, or `null` before [load]. */
    val loadedFrom: File?
        get() = loaded

    /**
     * Loads the library once and returns its file. Throws [IllegalStateException] when the property
     * is missing, names no file, or names a file of the temporary folder.
     */
    @Synchronized
    fun load(): File {
        loaded?.let {
            return it
        }
        val file = libraryFile(System.getProperty(LIBRARY_PROPERTY))
        System.load(file.absolutePath)
        loaded = file
        return file
    }

    /** The file named by [property], checked; never one of the temporary folder. */
    internal fun libraryFile(
        property: String?,
        temporaryFolder: File = File(System.getProperty("java.io.tmpdir")),
    ): File {
        checkNotNull(property) { "$LIBRARY_PROPERTY is not set: no native library of OpenCV" }
        val file = File(property).canonicalFile
        check(file.isFile) { "No native library of OpenCV at $file ($LIBRARY_PROPERTY)" }
        val temporary = listOf(temporaryFolder.canonicalFile, File("/tmp").canonicalFile)
        check(temporary.none { file.startsWith(it) }) {
            "The native library of OpenCV must not be loaded from the temporary folder: $file"
        }
        return file
    }
}
