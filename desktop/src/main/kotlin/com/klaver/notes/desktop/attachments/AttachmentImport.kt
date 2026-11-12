package com.klaver.notes.desktop.attachments

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.io.IOException
import java.net.URLConnection
import java.nio.file.Files

/**
 * The image formats a note takes, as `mimeTypeToFileExtension` of Android: an image of another
 * format (GIF, BMP, HEIC…) is refused there, so here too (the phone would not show it).
 */
enum class ImageType(val mimeType: String, val extension: String) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp");

    companion object {
        /** The format of an image by its first bytes (not by its name), `null` if none of these. */
        fun of(header: ByteArray): ImageType? =
            when {
                header.startsWith(PNG_SIGNATURE) -> PNG
                header.startsWith(JPEG_SIGNATURE) -> JPEG
                header.size >= WEBP_HEADER &&
                    header.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
                    header.copyOfRange(8, WEBP_HEADER).contentEquals("WEBP".toByteArray()) -> WEBP
                else -> null
            }

        /** Whether [header] is the start of an image of another format (GIF, BMP…). */
        fun isOtherImage(header: ByteArray): Boolean =
            OTHER_SIGNATURES.any { header.startsWith(it) } ||
                (header.size >= HEIF_HEADER &&
                    header.copyOfRange(4, 8).contentEquals("ftyp".toByteArray()) &&
                    String(header.copyOfRange(8, HEIF_HEADER)) in HEIF_BRANDS)

        private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
            size >= prefix.size && copyOfRange(0, prefix.size).contentEquals(prefix)

        private val PNG_SIGNATURE =
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        private val JPEG_SIGNATURE = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private const val WEBP_HEADER = 12
        private const val HEIF_HEADER = 12
        private val HEIF_BRANDS = setOf("heic", "heix", "mif1", "avif", "hevc")
        private val OTHER_SIGNATURES =
            listOf(
                "GIF8".toByteArray(),
                "BM".toByteArray(),
                byteArrayOf(0x49, 0x49, 0x2A, 0x00),
                byteArrayOf(0x4D, 0x4D, 0x00, 0x2A),
            )

        /** Bytes enough to know the format. */
        const val HEADER_BYTES = 16
    }
}

/** A file that could not be added, and why: the dialog of Android (`FileError`). */
data class ImportError(val name: String, val reason: ImportErrorReason)

enum class ImportErrorReason {
    /** An image of a format Android refuses (`image_format_not_supported`). */
    FORMAT_NOT_SUPPORTED,
    /** Not an image (`invalid_image`). */
    INVALID_IMAGE,
    /** Unreadable, or the attachments can't be written (`unknown_error`). */
    UNKNOWN,
}

/** What an import gives: the attachments added (in the order of the files), the files refused. */
data class ImportResult(val added: List<NoteFile>, val errors: List<ImportError>)

/**
 * Adds files of the computer to the attachments of the notes, as `importFile` of Android: a new
 * random name with the extension of the format (an image) or of the file, the original name kept
 * for display, and the MIME type. The functions block (reading, encrypting): never on the thread of
 * the interface.
 */
class AttachmentImporter(private val store: AttachmentStore) {

    /**
     * Adds [files] as images; the files that are not an image of a format Android shows are
     * refused. [onProgress] is told after each file.
     */
    fun addImages(files: List<File>, onProgress: (done: Int) -> Unit = {}): ImportResult =
        import(files, onProgress) { file ->
            val header = readHeader(file)
            val type =
                ImageType.of(header)
                    ?: return@import Failure(
                        if (ImageType.isOtherImage(header)) ImportErrorReason.FORMAT_NOT_SUPPORTED
                        else ImportErrorReason.INVALID_IMAGE
                    )
            val name = AttachmentStore.newAttachmentName(type.extension)
            store.add(AttachmentKind.IMAGE, name, file)
            NoteFile(name, file.name, type.mimeType)
        }

    /** Adds [files] as files (any content). */
    fun addFiles(files: List<File>, onProgress: (done: Int) -> Unit = {}): ImportResult =
        import(files, onProgress) { file ->
            val name = AttachmentStore.newAttachmentName(file.extension)
            store.add(AttachmentKind.FILE, name, file)
            NoteFile(name, file.name, mimeTypeOf(file))
        }

    /**
     * Adds files dropped on a note: the images (of a format Android shows) as images, the rest as
     * files, as a note shared to Android with images and files.
     */
    fun addDropped(
        files: List<File>,
        onProgress: (done: Int) -> Unit = {},
    ): Pair<ImportResult, ImportResult> {
        val (images, others) =
            files
                .filter { it.isFile }
                .partition { file ->
                    try {
                        ImageType.of(readHeader(file)) != null
                    } catch (_: IOException) {
                        false
                    }
                }
        val imageResult = addImages(images) { onProgress(it) }
        val fileResult = addFiles(others) { onProgress(images.size + it) }
        return imageResult to fileResult
    }

    private class Failure(val reason: ImportErrorReason)

    private fun import(
        files: List<File>,
        onProgress: (Int) -> Unit,
        add: (File) -> Any,
    ): ImportResult {
        val added = ArrayList<NoteFile>()
        val errors = ArrayList<ImportError>()
        files.forEachIndexed { index, file ->
            try {
                when (val result = add(file)) {
                    is NoteFile -> added += result
                    is Failure -> errors += ImportError(file.name, result.reason)
                }
            } catch (e: IOException) {
                // Never the content, only that it failed
                AppLog.warning("Pièce jointe non ajoutée : ${e.javaClass.simpleName}")
                errors += ImportError(file.name, ImportErrorReason.UNKNOWN)
            } catch (e: IllegalStateException) {
                // The database is closed (the app stops)
                AppLog.warning("Pièce jointe non ajoutée : ${e.javaClass.simpleName}")
                errors += ImportError(file.name, ImportErrorReason.UNKNOWN)
            }
            onProgress(index + 1)
        }
        return ImportResult(added, errors)
    }

    companion object {
        private fun readHeader(file: File): ByteArray =
            file.inputStream().use { it.readNBytes(ImageType.HEADER_BYTES) }

        /**
         * The MIME type of [file]: what the system says of its content or its name, else by its
         * name, else `application/octet-stream` (as Android).
         */
        fun mimeTypeOf(file: File): String =
            try {
                Files.probeContentType(file.toPath())
            } catch (_: IOException) {
                null
            } ?: URLConnection.guessContentTypeFromName(file.name) ?: DEFAULT_MIME_TYPE

        const val DEFAULT_MIME_TYPE = "application/octet-stream"
    }
}
