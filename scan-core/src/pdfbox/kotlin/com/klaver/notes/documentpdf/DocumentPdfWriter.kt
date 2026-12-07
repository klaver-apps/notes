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
package com.klaver.notes.documentpdf

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `AndroidPdfWriter` of
// `app/…/platform/AndroidPdfWriter.kt` (pages of images, CCITT G4 in black and white, the text
// layer and its font, `OcrDocument`), for the documents of Notes: their pages as the app keeps
// them,
// the text read by the phone (no OCR here), the imported PDFs merged as they are (D4).
//
// ONE SOURCE FOR BOTH APPS (sous-étape 14 of feat/document-scanning): this file is compiled by
// :android over pdfbox-android (com.tom_roush.pdfbox) and by :desktop over Apache PDFBox
// (org.apache.pdfbox), both 2.0. It names the classes of PDFBox without importing them: each app
// gives them by type aliases of this package (PdfBoxLibrary.kt, android/… and desktop/…). Never
// import a class of PDFBox here: add its alias to both files.

import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.scancore.imageWithoutMetadata
import com.klaver.notes.scancore.pdf.GlyphLessFont
import com.klaver.notes.scancore.pdf.PdfImage
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.scancore.pdf.PdfPageSize
import com.klaver.notes.scancore.pdf.PdfTextLayer
import com.klaver.notes.scancore.pdf.pdfPageSize
import com.klaver.notes.scancore.pdf.physicalPageSize
import com.klaver.notes.shared.model.DocumentPdfPlan
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PdfEntry
import com.klaver.notes.shared.model.pdfPlan
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.IdentityHashMap
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.ImageRect
import org.fairscan.imageprocessing.OcrTextBox
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad

/** Where the writer reads the files of the pages of a document (each app has its own). */
interface DocumentPdfFiles {
    /** Whether the file [name] of [kind] is on this device. */
    fun exists(kind: AttachmentKind, name: String): Boolean

    /** The bytes of the file [name] of [kind] (decrypted on the PC). */
    fun open(kind: AttachmentKind, name: String): InputStream

    /** The text file [name] ([PageTextFile]), `null` if it is not here or can't be read. */
    fun text(name: String): PageTextFile?
}

/**
 * What the PDF is made from beyond its pages. Nothing of it is written in the PDF, which says
 * nothing of itself (no properties, no XMP: P8 of 21c of `feat/document-scanning`): it only makes
 * the identity of the PDF (`/ID`), the same for the same document.
 *
 * @property title the title of the document, empty if it has none
 * @property date when it was made, milliseconds
 */
data class DocumentPdfInfo(val title: String = "", val date: Long = System.currentTimeMillis())

/** Files of pages not on this device yet (not received by the synchronisation, or lost). */
class MissingPageFilesException(val files: List<Pair<AttachmentKind, String>>) :
    IOException("${files.size} files of the pages are missing")

/** An image or an imported PDF of a page that can't be read: nothing is written. */
class UnreadablePageException(val pageId: String, cause: Throwable) :
    IOException("A page can't be read", cause)

/**
 * Makes the PDF of a document, the same on both apps (sous-étape 14): its pages in the order of the
 * document ([pdfPlan]); each image page at the [ScanQuality] chosen (a page in black and white one
 * bit a pixel, CCITT G4) with its text as an invisible layer, word by word where it was read (or
 * without places for a page worked again since, D25); each imported PDF with its pages as they are,
 * text and links included, without any layer added (D4, D36), in clear. A document that is one
 * imported PDF is that PDF alone, its pages as they are. The PDF says nothing of itself nor of
 * where its pages come from (P8 of 21c): no properties (`/Info`), no XMP, nothing of an imported
 * PDF nor of a photo ([withoutMetadata], [imageWithoutMetadata]); the files kept by the app are
 * never changed. Except a document that is one imported PDF that is **signed** (C3 of 21e): that
 * PDF byte for byte, its signature valid and what it says of itself kept, at any quality.
 *
 * Long (decoding, encoding, merging): never on the main thread. The PDF itself is never kept (D3):
 * the caller writes it where it goes.
 *
 * @param images the images of the pages (OpenCV for a quality lower than the one kept)
 * @param scratchDirectory where PDFBox may put what doesn't fit in [memoryBytes]: the cache of the
 *   app on Android, `PrivateTemp` on the PC (a PDF in clear never goes elsewhere); `null`: memory
 *   only
 */
class DocumentPdfWriter(
    private val images: PdfImages,
    private val scratchDirectory: File? = null,
    private val memoryBytes: Long = 64L * 1024 * 1024,
) {

    /**
     * Writes the PDF of [pages] to [output] (left open).
     *
     * @param onPage told the number of pages written so far, after each; it may throw to stop (a
     *   cancelled export)
     * @throws MissingPageFilesException before anything is written, when files of the pages are not
     *   on this device
     * @throws UnreadablePageException when the file of a page can't be read
     * @throws IllegalArgumentException for a document without any page
     */
    fun write(
        pages: List<NotePage>,
        files: DocumentPdfFiles,
        quality: ScanQuality,
        output: OutputStream,
        info: DocumentPdfInfo = DocumentPdfInfo(),
        onPage: (Int) -> Unit = {},
    ) {
        val plan = pages.pdfPlan()
        require(plan.entries.isNotEmpty()) { "A document without pages has no PDF" }
        val missing = plan.files.filterNot { (kind, name) -> files.exists(kind, name) }
        if (missing.isNotEmpty()) throw MissingPageFilesException(missing)

        // A document that is one signed PDF: that PDF as it is, byte for byte, its signature valid
        // (C3 of 21e). One that is another imported PDF: that PDF merged alone, its pages as they
        // are (D4) without what it says of itself (P8 of 21c). The same bytes on both apps
        val whole = plan.entries.singleOrNull() as? PdfEntry.ImportedPdf
        if (whole != null && isSigned(whole.file, files)) {
            files.open(AttachmentKind.FILE, whole.file).use { it.copyTo(output) }
            onPage(plan.pageCount)
            return
        }
        Assembly(plan, files, quality, info, onPage).use { it.write(output) }
    }

    /**
     * Whether the PDF [file] is signed: a signature field that holds a signature, or a signature of
     * its permissions (`/Perms`: certification, rights of the reader), each a `/Sig` dictionary
     * with the `/ByteRange` it signs. A PDF that can't be read is not (the merge says it can't be
     * read).
     */
    private fun isSigned(file: String, files: DocumentPdfFiles): Boolean {
        val pdf =
            try {
                files.open(AttachmentKind.FILE, file).use { PDDocument.load(it, memory()) }
            } catch (_: IOException) {
                return false
            } catch (_: RuntimeException) {
                return false
            } catch (_: LinkageError) {
                return false
            }
        return pdf.use { document ->
            val byteRange = COSName.getPDFName("ByteRange")
            if (document.signatureDictionaries.any { it.cosObject.containsKey(byteRange) }) {
                return@use true
            }
            val permissions =
                document.documentCatalog.cosObject.getDictionaryObject(COSName.getPDFName("Perms"))
                    as? COSDictionary ?: return@use false
            permissions.keySet().any {
                (permissions.getDictionaryObject(it) as? COSDictionary)?.containsKey(byteRange) ==
                    true
            }
        }
    }

    private fun memory(): MemoryUsageSetting {
        val directory = scratchDirectory ?: return MemoryUsageSetting.setupMainMemoryOnly()
        directory.mkdirs()
        return MemoryUsageSetting.setupMixed(memoryBytes).setTempDir(directory)
    }

    /** One PDF being made: the document and the imported PDFs it takes pages from. */
    private inner class Assembly(
        private val plan: DocumentPdfPlan,
        private val files: DocumentPdfFiles,
        private val quality: ScanQuality,
        private val info: DocumentPdfInfo,
        private val onPage: (Int) -> Unit,
    ) : Closeable {
        private val document = PDDocument(memory())
        // Kept open until the document is saved, as PDFBox asks of the merged documents
        private val sources = ArrayList<PDDocument>()
        private val font = TextLayerFont(document)
        private var written = 0

        fun write(output: OutputStream) {
            for (entry in plan.entries) {
                when (entry) {
                    is PdfEntry.Image -> addImage(entry)
                    is PdfEntry.ImportedPdf -> addPdf(entry)
                }
            }
            save(document, output)
        }

        private fun save(pdf: PDDocument, output: OutputStream) {
            withoutMetadata(pdf)
            pdf.document.documentID = documentId()
            pdf.save(output)
        }

        private fun load(pageId: String, file: String): PDDocument =
            try {
                files.open(AttachmentKind.FILE, file).use { PDDocument.load(it, memory()) }
            } catch (e: IOException) {
                throw UnreadablePageException(pageId, e)
            } catch (e: RuntimeException) {
                throw UnreadablePageException(pageId, e)
            } catch (e: LinkageError) {
                // A PDF encrypted by certificates asks for Bouncy Castle (left out on Android)
                throw UnreadablePageException(pageId, e)
            }

        private fun addImage(entry: PdfEntry.Image) {
            val image =
                try {
                    val bytes = files.open(AttachmentKind.IMAGE, entry.file).use { it.readBytes() }
                    images.image(bytes, entry.bitonal, entry.rotation, quality)
                } catch (e: IOException) {
                    throw UnreadablePageException(entry.pageId, e)
                } catch (e: IllegalArgumentException) {
                    throw UnreadablePageException(entry.pageId, e)
                }
            val size = pageSize(entry, image)
            val page = PDPage(PDRectangle(size.width, size.height))
            document.addPage(page)
            PDPageContentStream(document, page, AppendMode.OVERWRITE, false).use {
                it.drawImage(imageObject(image), 0f, 0f, size.width, size.height)
            }
            textLayer(entry, size)?.let { font.addText(page, it) }
            onPage(++written)
        }

        private fun imageObject(image: PdfImage): PDImageXObject =
            when (image) {
                is PdfImage.Jpeg ->
                    PDImageXObject(
                        document,
                        ByteArrayInputStream(image.bytes),
                        COSName.DCT_DECODE,
                        image.width,
                        image.height,
                        8,
                        if (image.components == 1) PDDeviceGray.INSTANCE else PDDeviceRGB.INSTANCE,
                    )
                is PdfImage.Bitonal -> ccittG4Image(image)
            }

        // Same sequence of calls as PDFBox's own CCITTFactory, which is not usable here because it
        // insists on an ALPHA_8 bitmap. The filter reads a set bit as black, so /BlackIs1 is left
        // out.
        private fun ccittG4Image(bitonal: PdfImage.Bitonal): PDImageXObject {
            val encoded = ByteArrayOutputStream()
            val decodeParms =
                COSDictionary().apply {
                    setInt(COSName.COLUMNS, bitonal.width)
                    setInt(COSName.ROWS, bitonal.height)
                }
            FilterFactory.INSTANCE.getFilter(COSName.CCITTFAX_DECODE)
                .encode(ByteArrayInputStream(bitonal.bits), encoded, decodeParms, 0)
            val image =
                PDImageXObject(
                    document,
                    ByteArrayInputStream(encoded.toByteArray()),
                    COSName.CCITTFAX_DECODE,
                    bitonal.width,
                    bitonal.height,
                    1,
                    PDDeviceGray.INSTANCE,
                )
            decodeParms.setInt(COSName.K, -1)
            image.cosObject.setItem(COSName.DECODE_PARMS, decodeParms)
            return image
        }

        private fun pageSize(entry: PdfEntry.Image, image: PdfImage): PdfPageSize {
            val settings = entry.settings
            val sourceWidth = settings?.sourceWidth
            val sourceHeight = settings?.sourceHeight
            val physical =
                if (sourceWidth != null && sourceHeight != null) {
                    physicalPageSize(
                        settings.quad?.toQuad() ?: WHOLE_IMAGE,
                        sourceWidth,
                        sourceHeight,
                        settings.opticalMeasures(),
                        settings.rotation,
                    )
                } else {
                    null
                }
            return pdfPageSize(image.shownWidth, image.shownHeight, physical)
        }

        /** The operators of the text layer of [entry], `null` without a text. */
        private fun textLayer(entry: PdfEntry.Image, size: PdfPageSize): String? {
            val name = entry.text ?: return null
            val content = files.text(name)?.pages?.firstOrNull() ?: return null
            if (entry.textPlaced && content.words.isNotEmpty()) {
                val words =
                    content.words.map {
                        OcrTextBox(
                            it.text,
                            ImageRect(it.left, it.top, it.right, it.bottom),
                            it.lineHeight,
                            it.lineBottom,
                        )
                    }
                PdfTextLayer.placed(words, content.width, content.height, size)
                    .takeIf { it.isNotEmpty() }
                    ?.let {
                        return it
                    }
            }
            return PdfTextLayer.unplaced(content.text, size).takeIf { it.isNotEmpty() }
        }

        private fun addPdf(entry: PdfEntry.ImportedPdf) {
            val source = load(entry.pageId, entry.file)
            sources += source
            // The merge keeps the pages as they are, their links, their outlines and their names
            PDFMergerUtility().appendDocument(document, source)
            written += source.numberOfPages
            onPage(written)
        }

        /**
         * The identity of the PDF (`/ID` of its trailer), made from what it is made of: the same
         * PDF for the same document, the same date and quality (PDFBox would draw it from the
         * clock).
         */
        private fun documentId(): COSArray {
            val digest = MessageDigest.getInstance("MD5")
            digest.update(info.date.toString().toByteArray())
            digest.update(info.title.toByteArray())
            digest.update(quality.name.toByteArray())
            for (entry in plan.entries) {
                digest.update(entry.pageId.toByteArray())
                val file =
                    when (entry) {
                        is PdfEntry.Image -> entry.file
                        is PdfEntry.ImportedPdf -> entry.file
                    }
                digest.update(file.toByteArray())
            }
            val id = COSString(digest.digest())
            return COSArray().apply {
                add(id)
                add(id)
            }
        }

        override fun close() {
            try {
                document.close()
            } finally {
                sources.forEach {
                    try {
                        it.close()
                    } catch (_: IOException) {
                        // Read only: nothing to lose
                    }
                }
            }
        }
    }

    /**
     * The font of the text layers of a document ([GlyphLessFont]), made once for all its pages
     * (`OcrDocument` of FairScan).
     */
    private class TextLayerFont(private val document: PDDocument) {
        private val fontDict: COSDictionary by lazy { create() }

        private fun create(): COSDictionary {
            val fontBytes = GlyphLessFont.bytes
            // -- Object 1 : embedded TTF --
            val fontFileStream = PDStream(document)
            fontFileStream.createOutputStream().use { it.write(fontBytes) }
            fontFileStream.cosObject.setInt(COSName.LENGTH1, fontBytes.size)

            // -- Object 2 : CIDToGIDMap stream --
            val cidToGidStream = PDStream(document)
            cidToGidStream.createOutputStream(COSName.FLATE_DECODE).use {
                it.write(GlyphLessFont.cidToGidMap)
            }

            // -- Object 3 : FontDescriptor --
            val fontDescriptor = PDFontDescriptor(COSDictionary())
            fontDescriptor.fontName = GlyphLessFont.NAME
            fontDescriptor.flags = 5
            fontDescriptor.fontBoundingBox = PDRectangle(0f, 0f, 500f, 750f)
            fontDescriptor.italicAngle = 0f
            fontDescriptor.ascent = 750f
            fontDescriptor.descent = 0f
            fontDescriptor.capHeight = 750f
            fontDescriptor.stemV = 80f
            fontDescriptor.cosObject.setItem(COSName.FONT_FILE2, fontFileStream)

            // -- Object 4 : CIDFont descendant --
            val cidFont = COSDictionary()
            cidFont.setName(COSName.TYPE, "Font")
            cidFont.setName(COSName.SUBTYPE, "CIDFontType2")
            cidFont.setName(COSName.BASE_FONT, GlyphLessFont.NAME)
            val cidSystemInfo = COSDictionary()
            cidSystemInfo.setString(COSName.getPDFName("Registry"), "Adobe")
            cidSystemInfo.setString(COSName.getPDFName("Ordering"), "Identity")
            cidSystemInfo.setInt(COSName.getPDFName("Supplement"), 0)
            cidFont.setItem(COSName.getPDFName("CIDSystemInfo"), cidSystemInfo)
            cidFont.setItem(COSName.FONT_DESC, fontDescriptor)
            cidFont.setInt(COSName.getPDFName("DW"), 500)
            cidFont.setItem(COSName.getPDFName("CIDToGIDMap"), cidToGidStream)

            // -- Object 5 : ToUnicode CMap --
            val toUnicodeStream = PDStream(document)
            toUnicodeStream.createOutputStream().use {
                it.write(GlyphLessFont.toUnicodeCMap.toByteArray(Charsets.US_ASCII))
            }

            // -- Object 6 : Font Type0 --
            val fontDict = COSDictionary()
            fontDict.setName(COSName.TYPE, "Font")
            fontDict.setName(COSName.SUBTYPE, "Type0")
            fontDict.setName(COSName.BASE_FONT, GlyphLessFont.NAME)
            fontDict.setName(COSName.ENCODING, "Identity-H")
            val descendants = COSArray()
            descendants.add(cidFont)
            fontDict.setItem(COSName.DESCENDANT_FONTS, descendants)
            fontDict.setItem(COSName.TO_UNICODE, toUnicodeStream)
            return fontDict
        }

        /** Adds [operators] (of [PdfTextLayer]) to the content of [page], after its image. */
        fun addText(page: PDPage, operators: String) {
            val resources = page.resources ?: PDResources().also { page.resources = it }
            val fontResources =
                resources.cosObject.getDictionaryObject(COSName.FONT) as? COSDictionary
                    ?: COSDictionary().also { resources.cosObject.setItem(COSName.FONT, it) }
            fontResources.setItem(COSName.getPDFName(PdfTextLayer.FONT_NAME), fontDict)

            val pdTextStream = PDStream(document)
            pdTextStream.createOutputStream(COSName.FLATE_DECODE).use {
                it.write(operators.toByteArray(Charsets.US_ASCII))
            }
            val contentsArray = COSArray()
            val iter = page.contentStreams
            while (iter.hasNext()) contentsArray.add(iter.next().cosObject)
            contentsArray.add(pdTextStream.cosObject)
            page.cosObject.setItem(COSName.CONTENTS, contentsArray)
        }
    }

    private companion object {
        fun PageQuad.toQuad(): Quad =
            Quad(
                Point(topLeft.x, topLeft.y),
                Point(topRight.x, topRight.y),
                Point(bottomRight.x, bottomRight.y),
                Point(bottomLeft.x, bottomLeft.y),
            )

        fun PageSettings.opticalMeasures(): OpticalMeasures? {
            val focal = focalLength ?: return null
            val sensor = sensorWidth ?: return null
            return OpticalMeasures(CameraIntrinsics(focal, sensor), subjectDistance)
        }

        val PIECE_INFO: COSName = COSName.getPDFName("PieceInfo")

        /**
         * Removes from [pdf] what it says of itself and of where its pages come from (P8 of 21c):
         * its properties (`/Info`: author, producer, title, dates…), its XMP (`/Metadata`) and the
         * private data of applications (`/PieceInfo`) of the catalog, of the pages and of what they
         * draw (images, forms, and the forms in them).
         */
        fun withoutMetadata(pdf: PDDocument) {
            pdf.document.trailer.removeItem(COSName.INFO)
            pdf.documentCatalog.cosObject.strip()
            val seen = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
            for (page in pdf.pages) {
                page.cosObject.strip()
                page.resources?.cosObject?.let { stripResources(it, seen) }
            }
        }

        private fun COSDictionary.strip() {
            removeItem(COSName.METADATA)
            removeItem(PIECE_INFO)
        }

        private fun stripResources(resources: COSDictionary, seen: MutableSet<COSDictionary>) {
            if (!seen.add(resources)) return
            val xObjects =
                resources.getDictionaryObject(COSName.XOBJECT) as? COSDictionary ?: return
            for (key in xObjects.keySet()) {
                val xObject = xObjects.getDictionaryObject(key) as? COSDictionary ?: continue
                if (!seen.add(xObject)) continue
                xObject.strip()
                (xObject.getDictionaryObject(COSName.RESOURCES) as? COSDictionary)?.let {
                    stripResources(it, seen)
                }
            }
        }
    }
}
