package com.klaver.notes.documentpdf

import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * The PDF of a document (sous-étape 14), the same tests on both apps: this class is compiled by
 * :android over pdfbox-android and by :desktop over Apache PDFBox (`scan-core/src/pdfboxTest/`, the
 * classes of PDFBox by the aliases of `PdfBoxLibrary.kt` and `PdfBoxTestLibrary.kt`), and each app
 * runs it by a class of its own. Every case here is in high quality, which takes the pages as they
 * are, without OpenCV (not under Robolectric); the lower qualities are tested on the PC
 * (`DocumentPdfQualityTest`) and on the Pixel 7 (`DocumentPdfInstrumentedTest`).
 *
 * The fixtures (`scan-core/src/pdfboxTest/assets/documentpdf/`): pages of images with the text the
 * phone read, a PDF of a contract with its text and its links, a PDF without text.
 */
abstract class DocumentPdfWriterContract {

    /** Prepares PDFBox, if the app asks for it (pdfbox-android: its resources). */
    open fun preparePdfBox() {}

    @Before
    fun prepare() {
        preparePdfBox()
    }

    private val writer by lazy {
        DocumentPdfWriter(
            PdfImages {
                throw AssertionError("A page in high quality goes into the PDF without OpenCV")
            }
        )
    }

    /** The folder of the fixtures: in the sources (JVM), copied out of the assets (Pixel 7). */
    protected open val fixtures: File = File("../scan-core/src/pdfboxTest/assets/documentpdf")

    /** Where the PDFs made are kept, to look at them with other tools; `null`: nowhere. */
    protected open val made: File? = File("build/test-pdf")

    private val files =
        object : DocumentPdfFiles {
            override fun exists(kind: AttachmentKind, name: String) = File(fixtures, name).isFile

            override fun open(kind: AttachmentKind, name: String): InputStream =
                File(fixtures, name).inputStream()

            override fun text(name: String): PageTextFile? =
                File(fixtures, name)
                    .takeIf { it.isFile }
                    ?.let { PageTextFile.decode(it.readText()) }
        }

    private val date = 1763800000000L

    private val quad =
        PageQuad(
            PagePoint(0.1, 0.1),
            PagePoint(0.9, 0.12),
            PagePoint(0.88, 0.9),
            PagePoint(0.1, 0.88),
        )

    /** A page scanned, processed, its text read on it. */
    private val scanned =
        NotePage(
            id = "a1".padEnd(32, '0'),
            original = NoteFile("photo-color.jpg", "", "image/jpeg"),
            processed = "page-color.jpg",
            settings =
                PageSettings(
                    quad = quad,
                    autoColorMode = PageColorMode.COLOR,
                    sourceWidth = 4000,
                    sourceHeight = 3000,
                ),
            text = PageTextRef("text-color.json", "page-color.jpg"),
        )

    private val contract =
        NotePage(
            id = "b2".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
            pageCount = 2,
            text = PageTextRef("contract.json", "contract.pdf"),
        )

    /** A page in black and white worked again since its text was read (D25). */
    private val reworked =
        NotePage(
            id = "c3".padEnd(32, '0'),
            original = NoteFile("photo-bw.jpg", "", "image/jpeg"),
            processed = "page-bw.png",
            settings =
                PageSettings(
                    quad = quad,
                    colorMode = PageColorMode.BLACK_AND_WHITE,
                    autoColorMode = PageColorMode.COLOR,
                    sourceWidth = 4000,
                    sourceHeight = 3000,
                ),
            text = PageTextRef("text-bw.json", "page-bw-before.png"),
        )

    /** An image kept as it is: no settings, nothing read. */
    private val kept =
        NotePage(id = "d4".padEnd(32, '0'), original = NoteFile("page-grey.jpg", "", "image/jpeg"))

    private val scan =
        NotePage(
            id = "e5".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("scan.pdf", "scan.pdf", "application/pdf"),
        )

    private val document = listOf(scanned, contract, reworked, kept, scan)

    private fun pdf(pages: List<NotePage> = document, title: String = "Bail"): ByteArray =
        ByteArrayOutputStream()
            .also {
                writer.write(
                    pages,
                    files,
                    ScanQuality.HIGH,
                    it,
                    DocumentPdfInfo(title, date = date),
                )
            }
            .toByteArray()
            .also { bytes ->
                made?.let { folder ->
                    folder.mkdirs()
                    File(folder, "${pages.joinToString("-") { it.id.take(2) }}.pdf")
                        .writeBytes(bytes)
                }
            }

    private fun <T> read(bytes: ByteArray, block: (PDDocument) -> T): T =
        PDDocument.load(bytes).use(block)

    private fun PDDocument.textOf(page: Int): String =
        PDFTextStripper()
            .apply {
                startPage = page
                endPage = page
            }
            .getText(this)
            .trim()

    @Test
    fun thePagesAreThoseOfTheDocumentInItsOrder() {
        val progress = ArrayList<Int>()
        val bytes =
            ByteArrayOutputStream()
                .also {
                    writer.write(document, files, ScanQuality.HIGH, it, onPage = { progress += it })
                }
                .toByteArray()
        assertEquals(listOf(1, 3, 4, 5, 6), progress)
        read(bytes) { pdf ->
            assertEquals(6, pdf.numberOfPages)
            assertEquals(
                listOf("Facture", "EDF", "Mars", "2026", "Zanzibar"),
                pdf.textOf(1).words(),
            )
            assertEquals("Contrat de location\nVoir le site et l'article 2.", pdf.textOf(2))
            assertEquals("Article 2 Ornithorynque", pdf.textOf(3))
            assertEquals(
                listOf("Quittance", "de", "loyer", "Novembre", "Mandragore"),
                pdf.textOf(4).words(),
            )
            // Nothing read on the image kept as it is, nothing in the scan
            assertEquals("", pdf.textOf(5))
            assertEquals("", pdf.textOf(6))
            // The imported pages keep their size; the pages of images are within an A4 sheet
            assertEquals(Size(595f, 842f), pdf.getPage(1).mediaBox.size())
            assertEquals(Size(612f, 792f), pdf.getPage(5).mediaBox.size())
            for (index in listOf(0, 3, 4)) {
                val size = pdf.getPage(index).mediaBox.size()
                assertTrue(maxOf(size.width, size.height) <= 297 * 72 / 25.4f + 0.01f)
                assertTrue(minOf(size.width, size.height) <= 215.9f * 72 / 25.4f + 0.01f)
            }
            // A page of an image without a physical size: an A4 sheet on its longer side, the
            // ratio of its pixels
            val keptSize = pdf.getPage(4).mediaBox.size()
            assertEquals(297 * 72 / 25.4f, keptSize.height, 0.5f)
            assertEquals(500f / 700f, keptSize.width / keptSize.height, 0.002f)
        }
    }

    @Test
    fun theTextReadByThePhoneLiesOnItsWords() {
        read(pdf(listOf(scanned))) { pdf ->
            // Nothing of the document in the properties (P8 of 21c): no title
            assertEquals(null, pdf.document.trailer.getDictionaryObject(COSName.INFO))
            val page = pdf.getPage(0)
            val positions = positionsOf(pdf, 1)
            val text = files.text("text-color.json")!!.pages.single()
            val scale = page.mediaBox.width / text.width
            for (word in text.words) {
                val found = positions.firstOrNull { it.first == word.text }
                assertNotNull("${word.text} is in the text layer", found)
                // Where the phone read it: same left side, on the bottom of its line
                assertEquals(word.left * scale, found!!.second, 1f)
                assertEquals(word.lineBottom * scale, found.third, word.lineHeight * scale * 0.4f)
            }
            // Invisible: drawn in rendering mode 3, over the image
            val content = page.contents.use { it.readBytes() }.toString(Charsets.ISO_8859_1)
            assertTrue(content.contains("3 Tr"))
            assertTrue(content.indexOf("Do") < content.indexOf("3 Tr"))
        }
    }

    @Test
    fun aPageWorkedAgainSinceItsTextWasReadKeepsItsTextWithoutPlaces() {
        read(pdf(listOf(reworked))) { pdf ->
            assertEquals(
                listOf("Quittance", "de", "loyer", "Novembre", "Mandragore"),
                pdf.textOf(1).words(),
            )
            val positions = positionsOf(pdf, 1)
            val page = pdf.getPage(0).mediaBox
            val margin = minOf(page.width, page.height) * 0.05f
            // Line after line from the top left of the page, across its width: not on the words
            assertEquals(margin, positions.first { it.first == "Quittance" }.second, 0.5f)
            assertEquals(margin, positions.first { it.first == "Novembre" }.second, 0.5f)
            assertTrue(positions.first { it.first == "Quittance" }.third < page.height * 0.1f)
        }
    }

    @Test
    fun aPageInBlackAndWhiteIsOneBitAPixel() {
        read(pdf(listOf(reworked))) { pdf ->
            val images = imagesOf(pdf.getPage(0))
            val image = images.single()
            assertEquals(COSName.CCITTFAX_DECODE.name, image.filter)
            assertEquals(1, image.bitsPerComponent)
            assertEquals(800 to 1131, image.width to image.height)
        }
        read(pdf(listOf(scanned, kept))) { pdf ->
            val colour = imagesOf(pdf.getPage(0)).single()
            assertEquals(COSName.DCT_DECODE.name, colour.filter)
            assertEquals("DeviceRGB", colour.colorSpace)
            // The page kept by the app goes as it is in high quality (D31)
            assertArrayEquals(File(fixtures, "page-color.jpg").readBytes(), colour.raw)
            val grey = imagesOf(pdf.getPage(1)).single()
            assertEquals("DeviceGray", grey.colorSpace)
            assertArrayEquals(File(fixtures, "page-grey.jpg").readBytes(), grey.raw)
        }
    }

    @Test
    fun theImportedPagesAreTakenAsTheyAreTextAndLinksIncluded() {
        val contractBytes = File(fixtures, "contract.pdf").readBytes()
        read(pdf(listOf(scanned, contract, scan))) { pdf ->
            read(contractBytes) { source ->
                for (index in 0 until 2) {
                    val from = source.getPage(index)
                    val to = pdf.getPage(index + 1)
                    assertArrayEquals(
                        from.contents.use { it.readBytes() },
                        to.contents.use { it.readBytes() },
                    )
                    assertEquals(source.textOf(index + 1), pdf.textOf(index + 2))
                    // No text layer added (D36): the same fonts, nothing more
                    assertEquals(fontsOf(from), fontsOf(to))
                    assertEquals(from.mediaBox.size(), to.mediaBox.size())
                }
            }
            val links = linksOf(pdf, pdf.getPage(1))
            assertEquals(listOf("uri https://example.org/bail", "page 2"), links)
            assertEquals(emptyList<String>(), linksOf(pdf, pdf.getPage(2)))
        }
    }

    @Test
    fun aDocumentThatIsOneImportedPdfIsThatPdfWithoutItsMetadata() {
        // D4: its pages as they are; P8 of 21c: without what it says of itself
        val contractBytes = File(fixtures, "contract.pdf").readBytes()
        val whole = pdf(listOf(contract))
        read(whole) { pdf ->
            read(contractBytes) { source -> assertSamePages(source, pdf) }
            assertEquals(
                listOf("uri https://example.org/bail", "page 1"),
                linksOf(pdf, pdf.getPage(0)),
            )
        }
        assertArrayEquals(whole, pdf(listOf(contract)))
        // An encrypted PDF too (a PDF of a bank with an owner password): in clear, as merged
        val encrypted = contractBytes.encrypted()
        val protected =
            object : DocumentPdfFiles by files {
                override fun open(kind: AttachmentKind, name: String): InputStream =
                    encrypted.inputStream()
            }
        val bytes =
            ByteArrayOutputStream()
                .also { writer.write(listOf(contract), protected, ScanQuality.LOW, it) }
                .toByteArray()
        read(bytes) { pdf ->
            assertFalse(pdf.isEncrypted)
            read(contractBytes) { source -> assertSamePages(source, pdf) }
        }
    }

    /**
     * C3 of 21e of `archive/document-scanning` (14.4, the choice of the user): a document that is
     * one imported PDF that is **signed** is exported as it is, byte for byte, whatever the
     * quality: its signature stays valid and what it says of itself stays (it is the PDF signed).
     * The same bytes on both apps. `signed.pdf`: `contract.pdf` with an incremental update that
     * signs it (`/Sig`, `/ByteRange`, `adbe.pkcs7.detached`, a self-signed certificate made for the
     * test; `pdfsig` says "Signature is Valid", "Total document signed").
     */
    @Test
    fun aDocumentThatIsOneSignedImportedPdfIsThatPdfByteForByte() {
        val signed =
            contract.copy(
                id = "f6".padEnd(32, '0'),
                original = NoteFile("signed.pdf", "signed.pdf", "application/pdf"),
            )
        val bytes = File(fixtures, "signed.pdf").readBytes()
        for (quality in ScanQuality.entries) {
            val told = ArrayList<Int>()
            val exported =
                ByteArrayOutputStream()
                    .also { writer.write(listOf(signed), files, quality, it) { n -> told += n } }
                    .toByteArray()
            assertArrayEquals(quality.name, bytes, exported)
            assertEquals(quality.name, listOf(2), told)
        }
        // Mixed with other pages, it is merged as any imported PDF (its signature can't hold)
        read(pdf(listOf(scanned, signed))) { pdf ->
            assertEquals(3, pdf.numberOfPages)
            assertEquals(null, pdf.document.trailer.getDictionaryObject(COSName.INFO))
        }
        // Not signed: merged alone, without its metadata (P8 of 21c)
        assertFalse(File(fixtures, "contract.pdf").readBytes().contentEquals(pdf(listOf(contract))))
    }

    /**
     * A2 of the final review of `archive/document-scanning`: a signed PDF that lost a page
     * ("Delete" on a page, P9 of 21c: the PDF written again without it) keeps its `/Sig`, but its
     * signature no longer covers the file (its `/ByteRange` names the bytes of the PDF before). It
     * is not signed any more: exported as any other imported PDF, merged alone, without what it
     * says of itself (P8), never copied byte for byte with a broken signature. The same bytes on
     * both apps.
     */
    @Test
    fun aSignedPdfThatLostAPageIsMergedAsAnyOther() {
        val signed = File(fixtures, "signed.pdf").readBytes()
        for ((what, source) in
            listOf("signed" to signed, "signed, tagged" to signed.withMetadata())) {
            val rewritten =
                ByteArrayOutputStream()
                    .also { PdfPageRemoval.write(source.inputStream(), 1, it) }
                    .toByteArray()
            // Its signature is still there, with the /ByteRange of before
            read(rewritten) { pdf -> assertEquals(what, 1, pdf.signatureDictionaries.size) }
            val page =
                contract.copy(
                    id = "f7".padEnd(32, '0'),
                    original = NoteFile("signed-less.pdf", "signed.pdf", "application/pdf"),
                    pageCount = 1,
                )
            val withoutAPage =
                object : DocumentPdfFiles by files {
                    override fun exists(kind: AttachmentKind, name: String) =
                        name == "signed-less.pdf" || files.exists(kind, name)

                    override fun open(kind: AttachmentKind, name: String): InputStream =
                        if (name == "signed-less.pdf") rewritten.inputStream()
                        else files.open(kind, name)
                }
            fun export() =
                ByteArrayOutputStream()
                    .also {
                        writer.write(
                            listOf(page),
                            withoutAPage,
                            ScanQuality.HIGH,
                            it,
                            DocumentPdfInfo("Bail", date = date),
                        )
                    }
                    .toByteArray()
            val exported = export()
            assertFalse("$what: copied byte for byte", exported.contentEquals(rewritten))
            assertArrayEquals(what, exported, export())
            assertFalse(what, String(exported, Charsets.ISO_8859_1).contains("ImageMagick"))
            read(exported) { pdf ->
                assertEquals(what, 1, pdf.numberOfPages)
                assertEquals(what, null, pdf.document.trailer.getDictionaryObject(COSName.INFO))
                assertEquals(
                    what,
                    null,
                    pdf.documentCatalog.cosObject.getDictionaryObject(COSName.METADATA),
                )
                read(rewritten) { source -> assertSamePages(source, pdf) }
            }
        }
    }

    /**
     * A PDF made says nothing of itself nor of where its pages come from (P8 of 21c): no properties
     * (`/Info`: author, producer, title, dates), no XMP (`/Metadata` of the catalog, of a page, of
     * an image), nothing of an imported PDF (ImageMagick here) nor of the photo of a page (EXIF,
     * XMP, comment), whether the document is one imported PDF or pages of all kinds.
     */
    @Test
    fun aPdfSaysNothingOfItselfNorOfWhereItsPagesComeFrom() {
        val contractTagged = File(fixtures, "contract.pdf").readBytes().withMetadata()
        val pageTagged = File(fixtures, "page-color.jpg").readBytes().jpegWithMetadata()
        val tagged =
            object : DocumentPdfFiles by files {
                override fun open(kind: AttachmentKind, name: String): InputStream =
                    when (name) {
                        "contract.pdf" -> contractTagged.inputStream()
                        "page-color.jpg" -> pageTagged.inputStream()
                        else -> files.open(kind, name)
                    }
            }
        for (pages in listOf(listOf(scanned, contract, scan), listOf(contract), listOf(scanned))) {
            val bytes =
                ByteArrayOutputStream()
                    .also {
                        writer.write(pages, tagged, ScanQuality.HIGH, it, DocumentPdfInfo("Bail"))
                    }
                    .toByteArray()
            val what = pages.joinToString { it.id.take(2) }
            assertFalse(what, String(bytes, Charsets.ISO_8859_1).contains("ImageMagick"))
            read(bytes) { pdf ->
                assertEquals(what, null, pdf.document.trailer.getDictionaryObject(COSName.INFO))
                val catalog = pdf.documentCatalog.cosObject
                assertEquals(what, null, catalog.getDictionaryObject(COSName.METADATA))
                for (page in pdf.pages) {
                    assertEquals(what, null, page.cosObject.getDictionaryObject(COSName.METADATA))
                    assertEquals(what, null, page.cosObject.getDictionaryObject(PIECE_INFO))
                    val xObjects =
                        page.resources.cosObject.getDictionaryObject(COSName.XOBJECT)
                            as? COSDictionary ?: continue
                    for (key in xObjects.keySet()) {
                        val xObject = xObjects.getDictionaryObject(key) as COSDictionary
                        assertEquals(what, null, xObject.getDictionaryObject(COSName.METADATA))
                    }
                }
                if (pages.first() == scanned) {
                    // The page as kept, without what the photo said of itself
                    val image = imagesOf(pdf.getPage(0)).single()
                    assertArrayEquals(File(fixtures, "page-color.jpg").readBytes(), image.raw)
                }
            }
        }
    }

    private fun assertSamePages(source: PDDocument, pdf: PDDocument) {
        assertEquals(source.numberOfPages, pdf.numberOfPages)
        for (index in 0 until source.numberOfPages) {
            val from = source.getPage(index)
            val to = pdf.getPage(index)
            assertArrayEquals(
                from.contents.use { it.readBytes() },
                to.contents.use { it.readBytes() },
            )
            assertEquals(source.textOf(index + 1), pdf.textOf(index + 1))
            assertEquals(fontsOf(from), fontsOf(to))
            assertEquals(from.mediaBox.size(), to.mediaBox.size())
        }
    }

    /**
     * The PDF with what ImageMagick or a scanner writes in it: properties, XMP of the catalog and
     * of a page, `/PieceInfo`, an image with its own XMP.
     */
    private fun ByteArray.withMetadata(): ByteArray =
        PDDocument.load(this).use { document ->
            fun xmp(where: String) =
                document.document.createCOSStream().apply {
                    setItem(COSName.TYPE, COSName.METADATA)
                    setItem(COSName.SUBTYPE, COSName.getPDFName("XML"))
                    createOutputStream().use {
                        it.write("<x:xmpmeta>ImageMagick $where</x:xmpmeta>".toByteArray())
                    }
                }
            document.documentInformation =
                PDDocumentInformation().apply {
                    author = "ImageMagick"
                    producer = "ImageMagick 7.1"
                    title = "scan0001"
                }
            document.documentCatalog.cosObject.setItem(COSName.METADATA, xmp("catalog"))
            val page = document.getPage(0).cosObject
            page.setItem(COSName.METADATA, xmp("page"))
            page.setItem(
                PIECE_INFO,
                COSDictionary().apply { setString(COSName.getPDFName("Private"), "ImageMagick") },
            )
            val image =
                document.document.createCOSStream().apply {
                    setItem(COSName.TYPE, COSName.XOBJECT)
                    setItem(COSName.SUBTYPE, COSName.IMAGE)
                    setInt(COSName.WIDTH, 1)
                    setInt(COSName.HEIGHT, 1)
                    setInt(COSName.BITS_PER_COMPONENT, 8)
                    setItem(COSName.COLORSPACE, COSName.DEVICEGRAY)
                    setItem(COSName.METADATA, xmp("image"))
                    createOutputStream().use { it.write(byteArrayOf(0)) }
                }
            val resources = document.getPage(0).resources.cosObject
            val xObjects =
                resources.getDictionaryObject(COSName.XOBJECT) as? COSDictionary
                    ?: COSDictionary().also { resources.setItem(COSName.XOBJECT, it) }
            xObjects.setItem(COSName.getPDFName("ImTagged"), image)
            ByteArrayOutputStream().also { document.save(it) }.toByteArray()
        }

    /** The JPEG with an EXIF (a place), an XMP and a comment after its JFIF segment. */
    private fun ByteArray.jpegWithMetadata(): ByteArray {
        fun segment(marker: Int, payload: String): ByteArray {
            val bytes = payload.toByteArray(Charsets.ISO_8859_1)
            val length = bytes.size + 2
            return byteArrayOf(-1, marker.toByte(), (length shr 8).toByte(), length.toByte()) +
                bytes
        }
        val afterJfif = 4 + (((this[4].toInt() and 0xFF) shl 8) or (this[5].toInt() and 0xFF))
        return copyOfRange(0, afterJfif) +
            segment(0xE1, "Exif\u0000\u0000MM\u0000*GPS 48.85N 2.35E ImageMagick") +
            segment(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta>ImageMagick</x:xmpmeta>") +
            segment(0xFE, "ImageMagick") +
            copyOfRange(afterJfif, size)
    }

    @Test
    fun anEncryptedImportedPdfIsMergedInClear() {
        val encrypted = File(fixtures, "contract.pdf").readBytes().encrypted()
        val protected =
            object : DocumentPdfFiles by files {
                override fun open(kind: AttachmentKind, name: String): InputStream =
                    if (name == "contract.pdf") encrypted.inputStream() else files.open(kind, name)
            }
        val bytes =
            ByteArrayOutputStream()
                .also { writer.write(listOf(scanned, contract), protected, ScanQuality.HIGH, it) }
                .toByteArray()
        read(bytes) { pdf ->
            assertFalse(pdf.isEncrypted)
            assertEquals(3, pdf.numberOfPages)
            assertEquals("Article 2 Ornithorynque", pdf.textOf(3))
        }
    }

    @Test
    fun missingFilesAreToldBeforeAnythingIsWritten() {
        val absent = scanned.copy(processed = "not-here.jpg")
        val pdf = contract.copy(original = NoteFile("not-here.pdf"))
        val output = ByteArrayOutputStream()
        try {
            writer.write(listOf(absent, pdf, kept), files, ScanQuality.HIGH, output)
            fail("Missing files")
        } catch (e: MissingPageFilesException) {
            assertEquals(
                listOf(
                    AttachmentKind.IMAGE to "not-here.jpg",
                    AttachmentKind.FILE to "not-here.pdf",
                ),
                e.files,
            )
        }
        assertEquals(0, output.size())
        // A text not received yet: the page without its text layer
        read(pdf(listOf(scanned.copy(text = PageTextRef("not-here.json", "page-color.jpg"))))) {
            assertEquals("", it.textOf(1))
        }
    }

    @Test
    fun aFileThatIsNotAnImageOrNotAPdfIsTold() {
        val notAnImage = scanned.copy(processed = "text-color.json")
        try {
            pdf(listOf(notAnImage, contract))
            fail("Not an image")
        } catch (e: UnreadablePageException) {
            assertEquals(scanned.id, e.pageId)
        }
        val notAPdf = contract.copy(original = NoteFile("page-color.jpg"))
        try {
            pdf(listOf(scanned, notAPdf))
            fail("Not a PDF")
        } catch (e: UnreadablePageException) {
            assertEquals(contract.id, e.pageId)
        }
        try {
            pdf(emptyList())
            fail("No page")
        } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun theSameDocumentGivesTheSameBytes() {
        assertArrayEquals(pdf(), pdf())
    }

    /**
     * The same document gives the same PDF on Android and on the PC: what the PDF is made of
     * (pages, sizes, contents, images, fonts, links, text), recorded in `document-pdf.digest` of
     * the fixtures, is found the same by both apps. To record it again (after a change of what the
     * PDF is made of), on one app, then check it on the other:
     * ```
     * NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*DocumentPdfWriterTest*'
     * ./gradlew testDebugUnitTest --tests '*DocumentPdfWriterTest*'
     * ```
     */
    @Test
    fun theSameDocumentGivesTheSamePdfOnBothApps() {
        val digest = digestOf(pdf())
        val recorded = File(fixtures, "document-pdf.digest")
        if (System.getenv("NOTES_RECORD_FIXTURES") == "1") recorded.writeText(digest)
        assertEquals(recorded.readText(), digest)
    }

    // --- What a PDF is made of ---

    private fun String.words() = split(Regex("\\s+")).filter { it.isNotEmpty() }

    private data class Size(val width: Float, val height: Float)

    private fun PDRectangle.size() = Size(width, height)

    private class Image(
        val filter: String,
        val width: Int,
        val height: Int,
        val bitsPerComponent: Int,
        val colorSpace: String,
        val raw: ByteArray,
    )

    private fun imagesOf(page: PDPage): List<Image> {
        val xObjects =
            page.resources.cosObject.getDictionaryObject(COSName.XOBJECT) as? COSDictionary
                ?: return emptyList()
        return xObjects
            .keySet()
            .sortedBy { it.name }
            .mapNotNull { key ->
                val stream =
                    xObjects.getDictionaryObject(key) as? COSStream ?: return@mapNotNull null
                if (stream.getCOSName(COSName.SUBTYPE) != COSName.IMAGE) return@mapNotNull null
                Image(
                    filter =
                        (stream.getDictionaryObject(COSName.FILTER) as? COSName)?.name.orEmpty(),
                    width = stream.getInt(COSName.WIDTH),
                    height = stream.getInt(COSName.HEIGHT),
                    bitsPerComponent = stream.getInt(COSName.BITS_PER_COMPONENT),
                    colorSpace =
                        (stream.getDictionaryObject(COSName.COLORSPACE) as? COSName)
                            ?.name
                            .orEmpty(),
                    raw = stream.createRawInputStream().use { it.readBytes() },
                )
            }
    }

    private fun fontsOf(page: PDPage): List<String> {
        val fonts =
            page.resources.cosObject.getDictionaryObject(COSName.FONT) as? COSDictionary
                ?: return emptyList()
        return fonts
            .keySet()
            .sortedBy { it.name }
            .map { key ->
                val font = fonts.getDictionaryObject(key) as COSDictionary
                "${key.name} ${font.getNameAsString(COSName.SUBTYPE)} ${font.getNameAsString(COSName.BASE_FONT)}"
            }
    }

    private fun linksOf(pdf: PDDocument, page: PDPage): List<String> =
        page.annotations.mapNotNull { annotation ->
            val link = annotation as? PDAnnotationLink ?: return@mapNotNull null
            when (val action = link.action) {
                is PDActionURI -> "uri ${action.uri}"
                else -> {
                    val destination = link.destination as? PDPageDestination
                    val target = destination?.page
                    if (target == null) "nowhere"
                    else
                        "page ${pdf.pages.indexOf(target).let { if (it < 0) "outside" else it.toString() }}"
                }
            }
        }

    /** Each word of the page [number] with its left side and its baseline from the top, points. */
    private fun positionsOf(pdf: PDDocument, number: Int): List<Triple<String, Float, Float>> {
        val words = ArrayList<Triple<String, Float, Float>>()
        val stripper =
            object : PDFTextStripper() {
                override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                    val positions = textPositions.orEmpty()
                    var start = 0
                    for (index in 0..positions.size) {
                        val space = index == positions.size || positions[index].unicode.isBlank()
                        if (space) {
                            if (index > start) {
                                val word = positions.subList(start, index)
                                words +=
                                    Triple(
                                        word.joinToString("") { it.unicode },
                                        word.first().xDirAdj,
                                        word.first().yDirAdj,
                                    )
                            }
                            start = index + 1
                        }
                    }
                }
            }
        stripper.startPage = number
        stripper.endPage = number
        stripper.getText(pdf)
        return words
    }

    private fun ByteArray.encrypted(): ByteArray =
        PDDocument.load(this).use { document ->
            document.protect(StandardProtectionPolicy("owner", "", AccessPermission()))
            ByteArrayOutputStream().also { document.save(it) }.toByteArray()
        }

    private fun digestOf(bytes: ByteArray): String =
        read(bytes) { pdf ->
            buildString {
                appendLine("pages ${pdf.numberOfPages}")
                for ((index, page) in pdf.pages.withIndex()) {
                    val box = page.mediaBox
                    appendLine(
                        String.format(
                            Locale.US,
                            "page %d %.2f %.2f rotation %d",
                            index,
                            box.width,
                            box.height,
                            page.rotation,
                        )
                    )
                    appendLine("  contents ${sha(page.contents.use { it.readBytes() })}")
                    for (image in imagesOf(page)) {
                        appendLine(
                            "  image ${image.filter} ${image.width}x${image.height} ${image.bitsPerComponent} " +
                                "${image.colorSpace} ${sha(image.raw)}"
                        )
                    }
                    for (font in fontsOf(page)) appendLine("  font $font")
                    for (link in linksOf(pdf, page)) appendLine("  link $link")
                    appendLine("  text ${sha(pdf.textOf(index + 1).toByteArray())}")
                }
            }
        }

    private companion object {
        val PIECE_INFO: COSName = COSName.getPDFName("PieceInfo")
    }

    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
            .take(16)
}
