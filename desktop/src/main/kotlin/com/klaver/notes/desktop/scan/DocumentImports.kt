package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.attachments.ImageType
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.DocumentPages
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.documentpdf.PdfDocumentText
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.processCapture
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.pdfImportText
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.io.IOException
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** What a file brings to a document: pages of an image, or a whole PDF (one block, Q5). */
enum class DocumentFileKind {
    IMAGE,
    PDF,
}

/**
 * What a file is for a document, by its first bytes (never by its name): a PDF, an image (any
 * format the computer decodes: the formats a note takes are kept as they are, the others written as
 * a JPEG), or `null`: a file a document doesn't take (a text, a video…).
 */
fun documentFileKind(file: File): DocumentFileKind? {
    val header =
        try {
            file.inputStream().use { it.readNBytes(ImageType.HEADER_BYTES) }
        } catch (_: IOException) {
            return null
        }
    return when {
        header.size >= PDF_SIGNATURE.size &&
            header.copyOfRange(0, PDF_SIGNATURE.size).contentEquals(PDF_SIGNATURE) ->
            DocumentFileKind.PDF
        ImageType.of(header) != null || ImageType.isOtherImage(header) -> DocumentFileKind.IMAGE
        else -> null
    }
}

private val PDF_SIGNATURE = "%PDF-".toByteArray()

/**
 * What an import of files into a document gave.
 *
 * @property noteId the document made or added to; `null` when nothing was added (no document is
 *   made of files it can't take)
 * @property pages the entries added, in the order of the files
 * @property failed images or PDFs that could not be read
 * @property leftOut files a document doesn't take (neither an image nor a PDF)
 */
data class DocumentImportResult(
    val noteId: String?,
    val pages: List<NotePage>,
    val failed: Int,
    val leftOut: Int,
)

/**
 * The imports of images and PDFs into the documents of the computer (sous-étape 17 of
 * `archive/document-scanning`), the rules of the imports of Android (13):
 * - an image is kept as it is in the attachments (JPEG, PNG, WebP; another format the computer
 *   decodes is written as a JPEG), upright by the orientation of its EXIF (counted from its pixels,
 *   as a photo of the camera), and processed by the module of both apps ([processCapture]) with the
 *   whole image as its frame: no detection by a model on the computer (D10), the frame is adjusted
 *   later (19). Its text is to be read by the phone (no OCR on the computer, D13);
 * - a PDF is kept byte for byte, as one entry of all its pages (D4, Q5), its text taken out of it
 *   ([PdfDocumentText], the same reading as Android) and written at once; its pages without text
 *   are left to the phone (D36).
 *
 * Every file goes through [AttachmentStore] (encrypted), the pages through [DocumentPages]
 * ([NotesStorage.documents]): nothing in clear on the disk. The functions block (files, OpenCV,
 * PDFBox, the database): never on the thread of the interface.
 */
class DocumentImporter(
    private val storage: NotesStorage,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Loads OpenCV (a fake in the tests that have none); throws when it can't. */
    private val loadOpenCv: () -> Unit = { OpenCvNative.load() },
) {
    private val attachments
        get() = storage.attachments

    /**
     * Makes a new document of [files], in their order (the images as pages, each PDF as one block),
     * titled [title], [hidden] among the hidden notes when it is imported there. No document when
     * none of the files could be added.
     */
    fun create(files: List<File>, title: String, hidden: Boolean = false): DocumentImportResult {
        val prepared = prepare(files)
        if (prepared.pages.isEmpty()) return prepared.result(null)
        val now = clock()
        val stored =
            try {
                storage.documents.create(
                    Note(
                        type = NoteType.DOCUMENT,
                        title = title,
                        timestamp = now,
                        modifiedTimestamp = now,
                        hidden = hidden,
                        pages = prepared.pages,
                    )
                )
            } catch (e: RuntimeException) {
                AppLog.warning("Document non créé : ${e.javaClass.simpleName}")
                prepared.discard()
                return DocumentImportResult(null, emptyList(), files.size, 0)
            }
        prepared.writeTexts(stored.id)
        return prepared.result(stored.id)
    }

    /**
     * Adds [files] at the end of the document [noteId], in their order ("Add to" of the drop on the
     * open tab, P4). Nothing is added when the document is gone.
     */
    fun add(noteId: String, files: List<File>): DocumentImportResult {
        val prepared = prepare(files)
        if (prepared.pages.isEmpty()) return prepared.result(null)
        val added =
            try {
                storage.documents.add(noteId, prepared.pages)
            } catch (e: RuntimeException) {
                AppLog.warning("Pages non ajoutées : ${e.javaClass.simpleName}")
                false
            }
        if (!added) {
            prepared.discard()
            return DocumentImportResult(null, emptyList(), prepared.pages.size + prepared.failed, 0)
        }
        prepared.writeTexts(noteId)
        return prepared.result(noteId)
    }

    /** The entries made of the files, their files already in the store, not in a document yet. */
    private inner class Prepared {
        val pages = ArrayList<NotePage>()
        /** The PDFs whose text is to be written once their entry is in the document. */
        val pdfs = HashMap<String, File>()
        var failed = 0
        var leftOut = 0

        fun result(noteId: String?) =
            DocumentImportResult(
                noteId,
                if (noteId == null) emptyList() else pages,
                failed,
                leftOut,
            )

        /** Deletes the files of the entries, which no document names. */
        fun discard() {
            for ((kind, name) in pages.flatMap { it.attachmentKeys() }) {
                attachments.delete(kind, name)
            }
        }

        /** The text of each PDF, taken out of it (D36), written as its text. */
        fun writeTexts(noteId: String) {
            for (page in pages) {
                val file = pdfs[page.id] ?: continue
                val texts =
                    try {
                        PdfDocumentText.pageTexts(file)
                    } catch (e: IOException) {
                        // Its pages are all left to the phone
                        AppLog.warning("Texte d'un PDF non extrait : ${e.javaClass.simpleName}")
                        continue
                    } catch (e: RuntimeException) {
                        AppLog.warning("Texte d'un PDF non extrait : ${e.javaClass.simpleName}")
                        continue
                    }
                val text = pdfImportText(texts, page.pageCount, clock())
                storage.documents.writeText(
                    noteId,
                    page.id,
                    page.fingerprint,
                    text.file,
                    partial = text.partial,
                    // Written as the page is added: an editor that holds the document merges it
                    byEditor = true,
                )
            }
        }
    }

    private fun prepare(files: List<File>): Prepared {
        val prepared = Prepared()
        for (file in files) {
            if (!file.isFile) {
                prepared.leftOut++
                continue
            }
            val page =
                when (documentFileKind(file)) {
                    DocumentFileKind.IMAGE -> image(file)
                    DocumentFileKind.PDF -> pdf(file)?.also { prepared.pdfs[it.id] = file }
                    null -> {
                        prepared.leftOut++
                        continue
                    }
                }
            if (page == null) prepared.failed++ else prepared.pages += page
        }
        return prepared
    }

    /** The page of the image [file], its files in the store; `null` when it can't be read. */
    private fun image(file: File): NotePage? {
        val names = ArrayList<String>(2)
        try {
            val read = file.readBytes()
            val type = ImageType.of(read.copyOfRange(0, minOf(read.size, ImageType.HEADER_BYTES)))
            // Kept as it is (D31), else decoded and written as a JPEG, which both apps read
            val bytes = if (type != null) read else toJpeg(read) ?: return null
            val mimeType = type?.mimeType ?: ImageType.JPEG.mimeType
            val rotation = if (type == ImageType.JPEG) jpegExifRotation(bytes) else 0
            val name = AttachmentStore.newAttachmentName((type ?: ImageType.JPEG).extension)
            attachments.add(AttachmentKind.IMAGE, name, bytes.inputStream())
            names += name
            val original = NoteFile(name, file.name, mimeType)
            val processed = process(bytes, rotation)
            if (processed == null) {
                // Kept as it is, its size read by the computer: the phone processes it (its
                // processing waits, `awaitsProcessing`)
                val image = Image.makeFromEncoded(bytes)
                return NotePage(
                    id = DocumentPages.newPageId(),
                    original = original,
                    settings =
                        PageSettings(
                            rotation = rotation,
                            sourceWidth = image.width,
                            sourceHeight = image.height,
                        ),
                )
            }
            val (encoded, width, height) = processed
            val processedName = AttachmentStore.newAttachmentName(encoded.extension)
            attachments.add(AttachmentKind.IMAGE, processedName, encoded.bytes.inputStream())
            names += processedName
            return NotePage(
                id = DocumentPages.newPageId(),
                original = original,
                processed = processedName,
                // As the camera of Android without a frame found: the whole image, in colour
                settings =
                    PageSettings(
                        quad = null,
                        rotation = rotation,
                        autoColorMode = PageColorMode.COLOR,
                        sourceWidth = width,
                        sourceHeight = height,
                    ),
            )
        } catch (e: IOException) {
            AppLog.warning("Image non importée : ${e.javaClass.simpleName}")
        } catch (e: IllegalArgumentException) {
            AppLog.warning("Image non importée : ${e.javaClass.simpleName}")
        } catch (e: OutOfMemoryError) {
            AppLog.warning("Image non importée : mémoire insuffisante")
        }
        names.forEach { attachments.delete(AttachmentKind.IMAGE, it) }
        return null
    }

    /**
     * The page processed from the photo [bytes] turned by [rotation] (the whole image as its frame,
     * [processCapture] in high quality), with the size of the photo; `null` when OpenCV can't be
     * loaded (the page is then kept as it is).
     */
    private fun process(
        bytes: ByteArray,
        rotation: Int,
    ): Triple<com.klaver.notes.scancore.EncodedPage, Int, Int>? {
        try {
            loadOpenCv()
        } catch (e: LinkageError) {
            AppLog.warning("OpenCV indisponible : page gardée telle quelle")
            return null
        } catch (e: IllegalStateException) {
            AppLog.warning("OpenCV indisponible : page gardée telle quelle")
            return null
        }
        val photo = decodeOriginal(bytes)
        try {
            val captured = processCapture(photo, mask = null, rotationDegrees = rotation)
            return Triple(captured.page, photo.width(), photo.height())
        } finally {
            photo.release()
        }
    }

    /** The entry of the PDF [file], copied byte for byte (D4); `null` when it can't be read. */
    private fun pdf(file: File): NotePage? {
        val count =
            try {
                PdfDocumentText.pageCount(file)
            } catch (e: IOException) {
                // Damaged, protected by a password, not a PDF
                AppLog.warning("PDF non importé : ${e.javaClass.simpleName}")
                return null
            } catch (e: RuntimeException) {
                AppLog.warning("PDF non importé : ${e.javaClass.simpleName}")
                return null
            }
        if (count <= 0) return null
        val name = AttachmentStore.newAttachmentName(PDF_EXTENSION)
        return try {
            attachments.add(AttachmentKind.FILE, name, file)
            NotePage(
                id = DocumentPages.newPageId(),
                kind = NotePageKind.PDF,
                original = NoteFile(name, file.name, PDF_MIME_TYPE),
                pageCount = count,
            )
        } catch (e: IOException) {
            AppLog.warning("PDF non importé : ${e.javaClass.simpleName}")
            attachments.delete(AttachmentKind.FILE, name)
            null
        }
    }

    companion object {
        const val PDF_MIME_TYPE = "application/pdf"
        private const val PDF_EXTENSION = "pdf"
        private const val CONVERTED_QUALITY = 95

        /** An image of another format (GIF, BMP…) as a JPEG; `null` when it can't be decoded. */
        internal fun toJpeg(bytes: ByteArray): ByteArray? =
            try {
                Image.makeFromEncoded(bytes)
                    .encodeToData(EncodedImageFormat.JPEG, CONVERTED_QUALITY)
                    ?.bytes
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

/**
 * The rotation that makes the JPEG [bytes] upright, from the orientation of its EXIF (0, 90, 180 or
 * 270, clockwise; 0 without one), as `exifRotation` of Android: the mirrored orientations count as
 * their rotation.
 */
fun jpegExifRotation(bytes: ByteArray): Int {
    val orientation = jpegExifOrientation(bytes) ?: return 0
    return when (orientation) {
        EXIF_ROTATE_90,
        EXIF_TRANSPOSE -> 90
        EXIF_ROTATE_180,
        EXIF_FLIP_VERTICAL -> 180
        EXIF_ROTATE_270,
        EXIF_TRANSVERSE -> 270
        else -> 0
    }
}

private const val EXIF_FLIP_VERTICAL = 4
private const val EXIF_TRANSPOSE = 5
private const val EXIF_ROTATE_90 = 6
private const val EXIF_TRANSVERSE = 7
private const val EXIF_ROTATE_270 = 8
private const val EXIF_ROTATE_180 = 3

/** The orientation tag of the EXIF of a JPEG (APP1 "Exif", IFD0, tag 0x0112), `null` if none. */
private fun jpegExifOrientation(bytes: ByteArray): Int? {
    fun u8(at: Int) = bytes[at].toInt() and 0xFF
    fun u16be(at: Int) = (u8(at) shl 8) or u8(at + 1)
    if (bytes.size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return null
    var at = 2
    while (at + 4 <= bytes.size) {
        if (u8(at) != 0xFF) return null
        val marker = u8(at + 1)
        // Start of the image data: no EXIF before it
        if (marker == 0xDA || marker == 0xD9) return null
        val length = u16be(at + 2)
        val start = at + 4
        if (marker == 0xE1 && start + 6 <= bytes.size && String(bytes, start, 4) == "Exif") {
            return tiffOrientation(bytes, start + 6, minOf(bytes.size, at + 2 + length))
        }
        at += 2 + length
    }
    return null
}

private fun tiffOrientation(bytes: ByteArray, tiff: Int, end: Int): Int? {
    if (tiff + 8 > end) return null
    val little =
        when (String(bytes, tiff, 2)) {
            "II" -> true
            "MM" -> false
            else -> return null
        }
    fun u8(at: Int) = bytes[at].toInt() and 0xFF
    fun u16(at: Int) = if (little) u8(at) or (u8(at + 1) shl 8) else (u8(at) shl 8) or u8(at + 1)
    fun u32(at: Int) =
        if (little) u16(at) or (u16(at + 2) shl 16) else (u16(at) shl 16) or u16(at + 2)
    val ifd = tiff + u32(tiff + 4)
    if (ifd < tiff || ifd + 2 > end) return null
    val count = u16(ifd)
    for (index in 0 until count) {
        val entry = ifd + 2 + index * 12
        if (entry + 12 > end) return null
        if (u16(entry) == 0x0112) return u16(entry + 8)
    }
    return null
}
