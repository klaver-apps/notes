package com.klaver.notes.data.document.imports

import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.scan.CaptureProcessor
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * The imports into a document (sous-étape 13): the files shared to the app read from the intent
 * (one, several, of mixed types, a type refused), the text of a PDF taken out of it with
 * pdfbox-android (a page with text, a page without), and what the scanner adds: the images kept as
 * they are and processed as photos of the camera, a PDF kept byte for byte as one entry of its
 * pages, its text written at once (its pages without text left to the OCR), said "processing" while
 * it is taken out.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentImportTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val app: ContextWrapper
        get() = context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(app)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val journalFile: File
        get() = File(app.noBackupFilesDir, "scan-journal-import.txt")

    private val work: File
        get() = File(app.cacheDir, "import-test").apply { mkdirs() }

    /** The photos given to the processing. */
    private val processed: MutableList<ByteArray> =
        java.util.Collections.synchronizedList(ArrayList())

    /** Whether each photo given to the processing was an image imported. */
    private val imported: MutableList<Boolean> = java.util.Collections.synchronizedList(ArrayList())

    private val processor = CaptureProcessor { original, settings, isImported ->
        processed += original
        imported += isImported
        ProcessedCapture(original.reversedArray(), "jpg", settings)
    }

    private fun scanner(reader: PdfReader = PdfBoxReader(app)) =
        DocumentScanner(
            app,
            databaseFlow,
            processor,
            ScanJournal(journalFile),
            pdfReader = reader,
            now = { 1_795_000_000_000 },
        )

    @Before
    fun setUp() {
        journalFile.delete()
        PDFBoxResourceLoader.init(app)
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(app.getCurrentImagesDirectory(), app.getCurrentFilesDirectory(), work).forEach {
            it.listFiles()?.forEach(File::delete)
        }
        journalFile.delete()
    }

    private fun document(): Long = runBlocking {
        DocumentPages(app, database).create(createBaseNote(type = Type.DOCUMENT, title = "Bail"))
    }

    private fun pagesOf(id: Long): List<NotePage> = runBlocking {
        DocumentPages(app, database).pages(id).orEmpty()
    }

    // --- Files shared to the app ---------------------------------------------------------------

    private val types =
        mapOf(
            "content://media/photo1" to "image/jpeg",
            "content://media/photo2" to "image/heic",
            "content://docs/contract" to "application/pdf",
            "content://media/video" to "video/mp4",
            "content://docs/notes" to "text/plain",
        )

    private fun mimeOf(uri: Uri) = types[uri.toString()]

    private fun send(uri: String, type: String) =
        Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))

    private fun sendMultiple(type: String, vararg uris: String) =
        Intent(Intent.ACTION_SEND_MULTIPLE)
            .setType(type)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris.map(Uri::parse)))

    @Test
    fun oneImageSharedIsOnePage() {
        val shared = send("content://media/photo1", "image/jpeg").sharedFiles(::mimeOf)

        assertThat(shared.sources)
            .containsExactly(
                ImportSource(Uri.parse("content://media/photo1"), ImportKind.IMAGE, "image/jpeg")
            )
        assertThat(shared.refused).isZero()
    }

    @Test
    fun onePdfSharedIsOnePdf() {
        val shared = send("content://docs/contract", "application/pdf").sharedFiles(::mimeOf)

        assertThat(shared.pdfs.map { it.uri.toString() }).containsExactly("content://docs/contract")
        assertThat(shared.images).isEmpty()
    }

    @Test
    fun severalFilesSharedKeepTheirOrderAndTheTypesRefusedAreCounted() {
        val shared =
            sendMultiple(
                    "*/*",
                    "content://media/photo1",
                    "content://docs/contract",
                    "content://media/video",
                    "content://media/photo2",
                    "content://docs/notes",
                )
                .sharedFiles(::mimeOf)

        assertThat(shared.sources.map { it.uri.toString() to it.kind })
            .containsExactly(
                "content://media/photo1" to ImportKind.IMAGE,
                "content://docs/contract" to ImportKind.PDF,
                "content://media/photo2" to ImportKind.IMAGE,
            )
        assertThat(shared.refused).isEqualTo(2)
    }

    @Test
    fun aTypeUnknownToTheSystemIsTakenFromTheIntentThenFromTheName() {
        val byIntent = send("content://unknown/1", "image/png").sharedFiles { null }
        assertThat(byIntent.sources.single().mimeType).isEqualTo("image/png")

        val byName =
            sendMultiple("*/*", "file:///sdcard/Download/scan.pdf", "file:///sdcard/a.mov")
                .sharedFiles { null }
        assertThat(byName.sources.map { it.kind }).containsExactly(ImportKind.PDF)
        assertThat(byName.refused).isEqualTo(1)

        // "image/*" for images the system can't name: images still
        val wildcard =
            sendMultiple("image/*", "content://unknown/1", "content://unknown/2").sharedFiles {
                null
            }
        assertThat(wildcard.images).hasSize(2)
    }

    @Test
    fun onlyRefusedTypesGiveNothing() {
        val shared = send("content://media/video", "video/mp4").sharedFiles(::mimeOf)
        assertThat(shared.sources).isEmpty()
        assertThat(shared.refused).isEqualTo(1)

        assertThat(Intent(Intent.ACTION_SEND).sharedFiles(::mimeOf).sources).isEmpty()
        assertThat(importKindOf("image/svg+xml")).isNull()
        assertThat(importKindOf("application/pdf; charset=binary")).isEqualTo(ImportKind.PDF)
    }

    // --- Text of a PDF ---------------------------------------------------------------------------

    /** A PDF whose pages hold [texts] (`null`: a page without any text, as a page scanned). */
    private fun pdf(name: String, vararg texts: String?): File {
        val file = File(work, name)
        PDDocument().use { document ->
            texts.forEach { text ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    if (text != null) {
                        stream.beginText()
                        stream.setFont(PDType1Font.HELVETICA, 14f)
                        stream.newLineAtOffset(72f, 700f)
                        stream.showText(text)
                        stream.endText()
                    } else {
                        // Something drawn, no text: as an image of a page
                        stream.addRect(72f, 600f, 300f, 100f)
                        stream.fill()
                    }
                }
            }
            document.save(file)
        }
        return file
    }

    @Test
    fun theTextOfEachPageIsTakenOutOfThePdf() {
        val file = pdf("lease.pdf", "Bail de location", null, "Article 3 Loyer")
        val reader = PdfBoxReader(app)

        assertThat(reader.pageCount(file)).isEqualTo(3)
        assertThat(reader.pageTexts(file))
            .containsExactly("Bail de location", "", "Article 3 Loyer")
    }

    @Test
    fun aFileThatIsNoPdfIsUnreadable() {
        val file = File(work, "fake.pdf").apply { writeText("%PDF-1.7 nothing") }
        val reader = PdfBoxReader(app)

        val thrown = runCatching { reader.pageCount(file) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(UnreadablePdfException::class.java)
    }

    // --- What the scanner adds -------------------------------------------------------------------

    private fun importFile(file: File, kind: ImportKind, type: String, name: String? = file.name) =
        ImportFile(kind, type, name) { file.inputStream() }

    @Test
    fun aPdfIsKeptByteForByteAsOneEntryWithItsText() {
        val id = document()
        val file = pdf("contrat.pdf", "Conditions générales", null, "Signature")
        val bytes = file.readBytes()

        val entry =
            runBlocking { scanner().addPdf(id, importFile(file, ImportKind.PDF, MIME_PDF)) }!!

        val stored = pagesOf(id).single()
        assertThat(stored.id).isEqualTo(entry.id)
        assertThat(stored.kind).isEqualTo(NotePageKind.PDF)
        assertThat(stored.pageCount).isEqualTo(3)
        assertThat(stored.original!!.originalName).isEqualTo("contrat.pdf")
        assertThat(stored.original!!.mimeType).isEqualTo(MIME_PDF)
        val kept = File(app.getCurrentFilesDirectory(), stored.original!!.localName)
        assertThat(kept.readBytes()).isEqualTo(bytes)
        // Its text, written at once: the page without text is left to the OCR (D36)
        val text = PageTexts.read(app, stored.text!!.file)!!
        assertThat(stored.text!!.source).isEqualTo(stored.fingerprint)
        assertThat(stored.text!!.partial).isTrue()
        assertThat(stored.needsText).isTrue()
        assertThat(text.engine).isEqualTo(DocumentScanner.PDF_TEXT_ENGINE)
        assertThat(text.pages.map { it.text to it.origin })
            .containsExactly(
                "Conditions générales" to PageTextOrigin.PDF,
                "" to PageTextOrigin.NONE,
                "Signature" to PageTextOrigin.PDF,
            )
        // Found by the search
        val found =
            runBlocking(Dispatchers.IO) {
                database.getBaseNoteDao().getPageTexts(listOf(stored.text!!.file))
            }
        assertThat(found.map { it.text }).contains("Conditions générales")
    }

    @Test
    fun aPdfAllOfTextIsNotLeftToTheOcr() {
        val id = document()
        val file = pdf("facture.pdf", "Facture 42")

        runBlocking { scanner().addPdf(id, importFile(file, ImportKind.PDF, MIME_PDF)) }

        val stored = pagesOf(id).single()
        assertThat(stored.text!!.partial).isFalse()
        assertThat(stored.needsText).isFalse()
    }

    @Test
    fun aPdfIsSaidProcessingWhileItsTextIsTakenOut() {
        val id = document()
        val file = pdf("long.pdf", "Page 1", "Page 2")
        val taking = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val real = PdfBoxReader(app)
        val reader =
            object : PdfReader {
                override fun pageCount(file: File) = real.pageCount(file)

                override fun pageTexts(file: File): List<String> {
                    taking.complete(Unit)
                    runBlocking { gate.await() }
                    return real.pageTexts(file)
                }

                override fun writeWithoutPage(file: File, index: Int, target: File) =
                    real.writeWithoutPage(file, index, target)
            }
        val scanner = scanner(reader)

        runBlocking {
            val added =
                async(Dispatchers.IO) {
                    scanner.addPdf(id, importFile(file, ImportKind.PDF, MIME_PDF))
                }
            withTimeout(10_000) { taking.await() }
            // In the document already, without its text yet: the OCR leaves it meanwhile
            val entry = pagesOf(id).single()
            assertThat(entry.text).isNull()
            assertThat(scanner.processing.value).containsExactly(entry.id)
            gate.complete(Unit)
            added.await()
        }
        assertThat(scanner.processing.value).isEmpty()
        assertThat(pagesOf(id).single().text).isNotNull()
    }

    @Test
    fun aPdfThatCantBeReadIsNotAdded() {
        val id = document()
        val file = File(work, "broken.pdf").apply { writeText("not a PDF at all") }

        val entry = runBlocking { scanner().addPdf(id, importFile(file, ImportKind.PDF, MIME_PDF)) }

        assertThat(entry).isNull()
        assertThat(pagesOf(id)).isEmpty()
        assertThat(app.getCurrentFilesDirectory().listFiles().orEmpty()).isEmpty()
        assertThat(journalFile.takeIf { it.exists() }?.readText().orEmpty()).isBlank()
    }

    /** A JPEG of [width] × [height] pixels, its EXIF orientation [orientation]. */
    private fun jpeg(
        name: String,
        width: Int = 12,
        height: Int = 9,
        orientation: Int? = null,
    ): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val file = File(work, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (orientation != null) {
            ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return file
    }

    private fun png(name: String): File {
        val bitmap = Bitmap.createBitmap(10, 14, Bitmap.Config.ARGB_8888)
        val file = File(work, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    @Test
    fun theImagesArePagesKeptAsTheyAreThenProcessedAsPhotos() {
        val id = document()
        val photo = jpeg("IMG_1.jpg", orientation = ExifInterface.ORIENTATION_ROTATE_90)
        val drawing = png("scan.png")
        val scanner = scanner()

        val result = runBlocking {
            scanner.addImages(
                id,
                listOf(
                    importFile(photo, ImportKind.IMAGE, "image/jpeg"),
                    importFile(drawing, ImportKind.IMAGE, "image/png"),
                ),
            )
        }

        assertThat(result.failed).isZero()
        val (first, second) = result.pages
        // Kept as they are, in their order, upright by their EXIF (counted from their pixels)
        assertThat(pagesOf(id).map { it.id }).containsExactly(first.id, second.id)
        assertThat(first.original!!.originalName).isEqualTo("IMG_1.jpg")
        assertThat(first.original!!.mimeType).isEqualTo("image/jpeg")
        assertThat(File(app.getCurrentImagesDirectory(), first.original!!.localName).readBytes())
            .isEqualTo(photo.readBytes())
        assertThat(first.settings!!.rotation).isEqualTo(90)
        assertThat(first.settings!!.sourceWidth).isEqualTo(12)
        assertThat(first.settings!!.sourceHeight).isEqualTo(9)
        assertThat(second.original!!.localName).endsWith(".png")
        assertThat(second.original!!.mimeType).isEqualTo("image/png")
        assertThat(second.settings!!.rotation).isZero()
        // Then processed as the photos of the camera (detection, frame, enhancement)
        assertThat(first.awaitsProcessing).isTrue()
        runBlocking { withTimeout(10_000) { scanner.processing.first { it.isEmpty() } } }
        assertThat(pagesOf(id).all { it.processed != null }).isTrue()
        assertThat(processed).hasSize(2)
    }

    /**
     * A9 of 21b: an image imported keeps the frame found on it only when it is sure (`Mode.IMPORT`
     * of `processCapture`), a photo of the camera keeps it as before. Told to the processing, even
     * for an image whose name is not known.
     */
    @Test
    fun anImageImportedIsProcessedAsAnImportAndAPhotoOfTheCameraAsAPhoto() {
        val id = document()
        val scanner = scanner()

        runBlocking {
            scanner.addImages(
                id,
                listOf(
                    importFile(jpeg("IMG_3.jpg"), ImportKind.IMAGE, "image/jpeg"),
                    importFile(jpeg("other.jpg"), ImportKind.IMAGE, "image/jpeg", name = null),
                ),
            )
            withTimeout(10_000) { scanner.processing.first { it.isEmpty() } }
        }
        assertThat(imported).containsExactly(true, true)
        assertThat(pagesOf(id).map { it.original!!.originalName })
            .containsExactly("IMG_3.jpg", "image.jpg")

        runBlocking {
            scanner.addCapture(id, CapturedPhoto(jpeg("camera.jpg").readBytes(), 90))
            withTimeout(10_000) { scanner.processing.first { it.isEmpty() } }
        }
        assertThat(imported).containsExactly(true, true, false)
    }

    @Test
    fun anImageThatCantBeReadIsCountedAndTheOthersAdded() {
        val id = document()
        val photo = jpeg("IMG_2.jpg")
        val notAnImage = File(work, "fake.jpg").apply { writeText("text") }
        val gone = ImportFile(ImportKind.IMAGE, "image/jpeg", "gone.jpg") { throw IOException() }

        val scanner = scanner()
        val result = runBlocking {
            scanner
                .addImages(
                    id,
                    listOf(
                        importFile(notAnImage, ImportKind.IMAGE, "image/jpeg"),
                        importFile(photo, ImportKind.IMAGE, "image/jpeg"),
                        gone,
                    ),
                )
                .also { withTimeout(10_000) { scanner.processing.first { it.isEmpty() } } }
        }

        assertThat(result.failed).isEqualTo(2)
        assertThat(result.pages).hasSize(1)
        val page = pagesOf(id).single()
        // Nothing of the files that could not be read is left: only the image added and the page
        // processed from it, once its processing (started by the import) is over
        assertThat(app.getCurrentImagesDirectory().listFiles().orEmpty().map { it.name })
            .containsOnly(page.original!!.localName, page.processed!!)
    }

    @Test
    fun filesOfMixedKindsAreImportedInTheirOrder() {
        val id = document()
        val scanner = scanner()

        val result = runBlocking {
            scanner.import(
                id,
                listOf(
                    importFile(jpeg("a.jpg"), ImportKind.IMAGE, "image/jpeg"),
                    importFile(jpeg("b.jpg"), ImportKind.IMAGE, "image/jpeg"),
                    importFile(pdf("c.pdf", "C"), ImportKind.PDF, MIME_PDF),
                    importFile(
                        File(work, "d.pdf").apply { writeText("no") },
                        ImportKind.PDF,
                        MIME_PDF,
                    ),
                    importFile(jpeg("e.jpg"), ImportKind.IMAGE, "image/jpeg"),
                ),
            )
        }

        assertThat(result.failed).isEqualTo(1)
        assertThat(pagesOf(id).map { it.original!!.originalName })
            .containsExactly("a.jpg", "b.jpg", "c.pdf", "e.jpg")
        assertThat(result.pages.map { it.id }).containsExactlyElementsOf(pagesOf(id).map { it.id })
        runBlocking { withTimeout(10_000) { scanner.processing.first { it.isEmpty() } } }
    }

    @Test
    fun nothingIsAddedToADocumentGone() {
        val scanner = scanner()

        val result = runBlocking {
            scanner.import(42, listOf(importFile(jpeg("a.jpg"), ImportKind.IMAGE, "image/jpeg")))
        }

        assertThat(result.pages).isEmpty()
        assertThat(app.getCurrentImagesDirectory().listFiles().orEmpty()).isEmpty()
    }
}
