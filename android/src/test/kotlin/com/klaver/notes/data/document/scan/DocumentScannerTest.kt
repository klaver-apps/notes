package com.klaver.notes.data.document.scan

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.documentcrop.Rotation
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.newPageId
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.OpticalMeasures
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The pages taken by the camera (sous-étape 10, decision Q1 of the design): a photo is a page of
 * the document at once, its JPEG kept as it is; it is processed in the background, its processed
 * file set then; a page that waits is processed again when its document opens; what an interrupted
 * scan left is deleted. The processing itself (OpenCV, LiteRT) is a fake here: the natives don't
 * load on the JVM (`PageCaptureTest` of `:scan-core`, `DocumentScanInstrumentedTest` on the phone).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentScannerTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private val QUAD =
            PageQuad(
                PagePoint(0.1, 0.1),
                PagePoint(0.9, 0.1),
                PagePoint(0.9, 0.9),
                PagePoint(0.1, 0.9),
            )
    }

    private val app: ContextWrapper
        get() = context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(app)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val images: File
        get() = app.getCurrentImagesDirectory()

    private val journalFile: File
        get() = File(app.noBackupFilesDir, "scan-journal-test.txt")

    private val journal
        get() = ScanJournal(journalFile)

    /** The pages given to the processing, and what it waits for before it answers. */
    private val processed: MutableList<PageSettings> =
        java.util.Collections.synchronizedList(ArrayList())
    private var gate: CompletableDeferred<Unit>? = null
    private var failing = false

    private val processor = CaptureProcessor { original, settings, _ ->
        gate?.await()
        if (failing) throw IOException("Not an image")
        processed += settings
        ProcessedCapture(
            original.reversedArray(),
            "jpg",
            settings.copy(quad = QUAD, autoColorMode = PageColorMode.GRAYSCALE),
        )
    }

    /** The settings given to the rework, what it waits for, and what it does meanwhile. */
    private val reworked: MutableList<PageSettings> =
        java.util.Collections.synchronizedList(ArrayList())
    private var reworkGate: CompletableDeferred<Unit>? = null
    private var reworkFailing = false
    private var duringRework: (suspend () -> Unit)? = null

    /** The looper of the thread the frame of a page was looked for on, `null` for none. */
    private var detectedOn: Looper? = null

    private val reworker =
        object : PageReworker {
            override suspend fun rework(
                original: ByteArray,
                settings: PageSettings,
            ): ProcessedCapture {
                reworkGate?.await()
                duringRework?.let {
                    duringRework = null
                    it()
                }
                if (reworkFailing) throw IOException("Not an image")
                reworked += settings
                return ProcessedCapture(original + settings.rotation.toByte(), "jpg", settings)
            }

            override suspend fun detect(original: ByteArray): PageQuad? {
                detectedOn = Looper.myLooper()
                return QUAD
            }
        }

    private fun scanner() =
        DocumentScanner(app, databaseFlow, processor, journal, reworker = reworker)

    @Before
    fun setUp() {
        journalFile.delete()
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        images.listFiles()?.forEach { it.delete() }
        journalFile.delete()
    }

    private fun document(pages: List<NotePage> = emptyList()): Long = runBlocking {
        DocumentPages(app, database)
            .create(createBaseNote(type = Type.DOCUMENT, title = "Bail").copy(pages = pages))
    }

    private fun pagesOf(id: Long): List<NotePage> = runBlocking {
        DocumentPages(app, database).pages(id).orEmpty()
    }

    /** A small JPEG, as the camera gives one (12 × 9 pixels). */
    private fun jpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(12, 9, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream()
            .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            .toByteArray()
    }

    private fun DocumentScanner.awaitIdle() = runBlocking {
        withTimeout(10_000) { awaitProcessed() }
    }

    @Test
    fun aPhotoIsAPageAtOnceThenItIsProcessed() {
        val id = document()
        gate = CompletableDeferred()
        val scanner = scanner()
        val photo = jpeg()
        val optics = OpticalMeasures(CameraIntrinsics(6.8f, 8.2f), 280f)

        val page = runBlocking { scanner.addCapture(id, CapturedPhoto(photo, 90, optics)) }!!

        // In the document as soon as it is taken, the photo as the camera gave it, not processed
        val waiting = pagesOf(id).single()
        assertThat(waiting).isEqualTo(page)
        assertThat(waiting.processed).isNull()
        assertThat(waiting.awaitsProcessing).isTrue()
        assertThat(waiting.original!!.mimeType).isEqualTo("image/jpeg")
        assertThat(File(images, waiting.original!!.localName).readBytes()).isEqualTo(photo)
        assertThat(waiting.settings)
            .isEqualTo(
                PageSettings(
                    rotation = 90,
                    sourceWidth = 12,
                    sourceHeight = 9,
                    focalLength = 6.8f,
                    sensorWidth = 8.2f,
                    subjectDistance = 280f,
                )
            )
        assertThat(scanner.processing.value).containsExactly(page.id)

        gate!!.complete(Unit)
        scanner.awaitIdle()

        val done = pagesOf(id).single()
        assertThat(done.processed).isNotNull()
        assertThat(done.awaitsProcessing).isFalse()
        assertThat(File(images, done.processed!!).readBytes()).isEqualTo(photo.reversedArray())
        assertThat(done.settings!!.quad).isEqualTo(QUAD)
        assertThat(done.settings!!.autoColorMode).isEqualTo(PageColorMode.GRAYSCALE)
        assertThat(done.settings!!.rotation).isEqualTo(90)
        assertThat(done.original).isEqualTo(waiting.original)
        assertThat(scanner.processing.value).isEmpty()
        assertThat(journal.names()).isEmpty()
    }

    @Test
    fun thePagesAreAddedAtTheEndInTheOrderTheyAreTaken() {
        val first = NotePage(newPageId(), original = NoteFile("first.jpg"))
        val id = document(listOf(first))
        val scanner = scanner()

        val taken = runBlocking {
            List(3) { scanner.addCapture(id, CapturedPhoto(jpeg(), 0))!!.id }
        }
        scanner.awaitIdle()

        assertThat(pagesOf(id).map { it.id }).containsExactlyElementsOf(listOf(first.id) + taken)
        assertThat(processed).hasSize(3)
    }

    @Test
    fun aPhotoForADocumentThatIsGoneLeavesNothing() {
        val scanner = scanner()

        val page = runBlocking { scanner.addCapture(4242, CapturedPhoto(jpeg(), 0)) }

        assertThat(page).isNull()
        assertThat(images.listFiles().orEmpty()).isEmpty()
        assertThat(journal.names()).isEmpty()
        assertThat(scanner.processing.value).isEmpty()
    }

    @Test
    fun aPageRemovedWhileItIsProcessedLeavesNoProcessedFile() {
        val id = document()
        gate = CompletableDeferred()
        val scanner = scanner()
        val page = runBlocking { scanner.addCapture(id, CapturedPhoto(jpeg(), 0)) }!!

        runBlocking { DocumentPages(app, database).remove(id, listOf(page.id)) }
        gate!!.complete(Unit)
        scanner.awaitIdle()

        assertThat(pagesOf(id)).isEmpty()
        // The photo went with its page, the processed file was never kept
        assertThat(images.listFiles().orEmpty()).isEmpty()
        assertThat(journal.names()).isEmpty()
    }

    @Test
    fun aPageThatWaitsIsProcessedWhenItsDocumentOpens() {
        // A photo taken while the app was stopped before its page was processed
        File(images, "taken.jpg").writeBytes(jpeg())
        val waiting =
            NotePage(
                newPageId(),
                original = NoteFile("taken.jpg", "", "image/jpeg"),
                settings = PageSettings(rotation = 270),
            )
        val kept = NotePage(newPageId(), original = NoteFile("kept.png", "", "image/png"))
        val id = document(listOf(waiting, kept))
        val scanner = scanner()

        scanner.resume(id, pagesOf(id))
        scanner.awaitIdle()

        val pages = pagesOf(id)
        assertThat(pages[0].processed).isNotNull()
        assertThat(pages[0].settings!!.rotation).isEqualTo(270)
        // An image kept as it is (no settings) is not processed
        assertThat(pages[1]).isEqualTo(kept)
        assertThat(processed).hasSize(1)
    }

    @Test
    fun aPageWhoseProcessingFailsKeepsItsPhotoAndIsNotTriedAgain() {
        val id = document()
        failing = true
        val scanner = scanner()
        val page = runBlocking { scanner.addCapture(id, CapturedPhoto(jpeg(), 0)) }!!
        scanner.awaitIdle()

        val pages = pagesOf(id)
        assertThat(pages.single().processed).isNull()
        assertThat(File(images, page.original!!.localName)).exists()

        failing = false
        scanner.resume(id, pages)
        scanner.awaitIdle()
        assertThat(processed).isEmpty()
        assertThat(pagesOf(id).single().processed).isNull()
    }

    @Test
    fun whatAnInterruptedScanLeftIsDeleted() {
        // The app stopped after writing a photo, before its page was added
        File(images, "left.jpg").writeBytes(jpeg())
        journal.add("left.jpg")
        // ... and after the page of another one was added, before the journal said so
        File(images, "named.jpg").writeBytes(jpeg())
        journal.add("named.jpg")
        val id = document(listOf(NotePage(newPageId(), original = NoteFile("named.jpg"))))
        // A file of a note that the journal doesn't name is never looked at
        File(images, "other.jpg").writeBytes(jpeg())

        runBlocking { scanner().cleanUp() }

        assertThat(File(images, "left.jpg")).doesNotExist()
        assertThat(File(images, "named.jpg")).exists()
        assertThat(File(images, "other.jpg")).exists()
        assertThat(journal.names()).isEmpty()
        assertThat(pagesOf(id)).hasSize(1)
    }

    @Test
    fun theFirstPhotoOfAScanCleansUpFirst() {
        File(images, "left.jpg").writeBytes(jpeg())
        journal.add("left.jpg")
        val id = document()

        runBlocking { scanner().addCapture(id, CapturedPhoto(jpeg(), 0)) }

        assertThat(File(images, "left.jpg")).doesNotExist()
    }

    // ── Sous-étape 11: a page worked again from its photo (crop, rotation, colour mode) ───────

    /** A page of the camera, processed: its photo, its processed file and a text read from it. */
    private fun processedPage(rotation: Int = 90): NotePage {
        File(images, "photo.jpg").writeBytes(jpeg())
        File(images, "page.jpg").writeBytes(byteArrayOf(1, 2, 3))
        return NotePage(
            newPageId(),
            original = NoteFile("photo.jpg", "", "image/jpeg"),
            processed = "page.jpg",
            settings =
                PageSettings(quad = QUAD, rotation = rotation, autoColorMode = PageColorMode.COLOR),
            text = PageTextRef("text.json", "page.jpg"),
        )
    }

    private fun turn(settings: PageSettings) =
        settings.copy(rotation = Rotation.fromDegrees(settings.rotation).turned(true).degrees)

    @Test
    fun aPageTurnedIsMadeAgainFromItsPhotoItsFormerFileDeletedItsTextToReadAgain() {
        val page = processedPage()
        val id = document(listOf(page))
        val scanner = scanner()

        val result = runBlocking { scanner.rework(id, page.id, ::turn) }

        assertThat(result).isEqualTo(ReworkResult.DONE)
        val done = pagesOf(id).single()
        assertThat(done.settings).isEqualTo(page.settings!!.copy(rotation = 180))
        assertThat(done.processed).isNotEqualTo("page.jpg")
        // Made from the photo, never from the page shown
        assertThat(File(images, done.processed!!).readBytes())
            .isEqualTo(File(images, "photo.jpg").readBytes() + 180.toByte())
        assertThat(File(images, "page.jpg")).doesNotExist()
        assertThat(done.original).isEqualTo(page.original)
        // The text stays (the search still finds the page), to read again (OCR, 12)
        assertThat(done.text).isEqualTo(page.text)
        assertThat(done.needsText).isTrue()
        assertThat(scanner.processing.value).isEmpty()
        assertThat(journal.names()).isEmpty()
    }

    @Test
    fun twoTurnsAskedOneAfterTheOtherMakeAHalfTurn() {
        val page = processedPage(rotation = 0)
        val id = document(listOf(page))
        val scanner = scanner()
        reworkGate = CompletableDeferred()

        val results = runBlocking {
            val first = async(Dispatchers.IO) { scanner.rework(id, page.id, ::turn) }
            val second = async(Dispatchers.IO) { scanner.rework(id, page.id, ::turn) }
            // Said "processing" while it is worked again (M10)
            withTimeout(10_000) { scanner.processing.first { page.id in it } }
            reworkGate!!.complete(Unit)
            listOf(first.await(), second.await())
        }

        assertThat(results).containsOnly(ReworkResult.DONE)
        // The second one made from the page the first one wrote
        assertThat(reworked.map { it.rotation }).containsExactly(90, 180)
        assertThat(pagesOf(id).single().settings!!.rotation).isEqualTo(180)
        // Only the file of the page shown is left, with its photo
        assertThat(images.listFiles()!!.map { it.name })
            .containsExactlyInAnyOrder("photo.jpg", pagesOf(id).single().processed)
    }

    @Test
    fun aPhotoJustTakenIsProcessedFirstThenChanged() {
        val id = document()
        gate = CompletableDeferred()
        val scanner = scanner()
        val page = runBlocking { scanner.addCapture(id, CapturedPhoto(jpeg(), 90)) }!!

        val result = runBlocking {
            val asked =
                async(Dispatchers.IO) {
                    scanner.rework(id, page.id) { it.copy(colorMode = PageColorMode.GRAYSCALE) }
                }
            Thread.sleep(200)
            assertThat(reworked).isEmpty()
            gate!!.complete(Unit)
            asked.await()
        }

        assertThat(result).isEqualTo(ReworkResult.DONE)
        val done = pagesOf(id).single()
        // The frame the processing found is kept, the colour mode is the one asked
        assertThat(done.settings!!.quad).isEqualTo(QUAD)
        assertThat(done.settings!!.colorMode).isEqualTo(PageColorMode.GRAYSCALE)
        assertThat(reworked.single().quad).isEqualTo(QUAD)
    }

    @Test
    fun aPageChangedMeanwhileByAnotherDeviceIsWorkedAgainFromItsNewState() {
        val page = processedPage(rotation = 0)
        val id = document(listOf(page))
        val scanner = scanner()
        // While it is worked again, the computer turns it (received by the synchronisation)
        duringRework = {
            File(images, "computer.jpg").writeBytes(byteArrayOf(9))
            DocumentPages(app, database)
                .replaceProcessed(id, page.id, "computer.jpg", page.settings!!.copy(rotation = 180))
        }

        val result = runBlocking { scanner.rework(id, page.id, ::turn) }

        assertThat(result).isEqualTo(ReworkResult.DONE)
        assertThat(reworked.map { it.rotation }).containsExactly(90, 270)
        val done = pagesOf(id).single()
        assertThat(done.settings!!.rotation).isEqualTo(270)
        // The file made from the former state was never kept
        assertThat(images.listFiles()!!.map { it.name })
            .containsExactlyInAnyOrder("photo.jpg", done.processed)
    }

    @Test
    fun thePageAsItIsIsNotMadeAgain() {
        val page = processedPage()
        val id = document(listOf(page))

        val result = runBlocking { scanner().rework(id, page.id) { it } }

        assertThat(result).isEqualTo(ReworkResult.UNCHANGED)
        assertThat(reworked).isEmpty()
        assertThat(pagesOf(id).single()).isEqualTo(page)
    }

    @Test
    fun aPageGoneAPdfOrAPhotoNotHereIsNotWorked() {
        val page = processedPage()
        val pdf =
            NotePage(
                newPageId(),
                kind = NotePageKind.PDF,
                original = NoteFile("a.pdf", "a.pdf", "application/pdf"),
                pageCount = 3,
            )
        val absent =
            NotePage(
                newPageId(),
                original = NoteFile("not-received.jpg", "", "image/jpeg"),
                processed = "page.jpg",
                settings = PageSettings(rotation = 0),
            )
        val id = document(listOf(page, pdf, absent))
        val scanner = scanner()

        runBlocking {
            assertThat(scanner.rework(id, newPageId(), ::turn)).isEqualTo(ReworkResult.GONE)
            assertThat(scanner.rework(4242, page.id, ::turn)).isEqualTo(ReworkResult.GONE)
            assertThat(scanner.rework(id, pdf.id, ::turn)).isEqualTo(ReworkResult.GONE)
            assertThat(scanner.rework(id, absent.id, ::turn)).isEqualTo(ReworkResult.NO_ORIGINAL)
        }

        assertThat(reworked).isEmpty()
        assertThat(pagesOf(id)).containsExactly(page, pdf, absent)
    }

    @Test
    fun anImageKeptAsItIsGetsItsSettingsWhenTurned() {
        File(images, "imported.png").writeBytes(jpeg())
        val kept = NotePage(newPageId(), original = NoteFile("imported.png", "", "image/png"))
        val id = document(listOf(kept))

        val result = runBlocking { scanner().rework(id, kept.id, ::turn) }

        assertThat(result).isEqualTo(ReworkResult.DONE)
        val done = pagesOf(id).single()
        assertThat(done.settings).isEqualTo(PageSettings(rotation = 90))
        assertThat(done.processed).isNotNull()
        assertThat(done.awaitsProcessing).isFalse()
    }

    @Test
    fun aReworkThatFailsLeavesThePageAsItWas() {
        val page = processedPage()
        val id = document(listOf(page))
        reworkFailing = true

        val result = runBlocking { scanner().rework(id, page.id, ::turn) }

        assertThat(result).isEqualTo(ReworkResult.FAILED)
        assertThat(pagesOf(id).single()).isEqualTo(page)
        assertThat(images.listFiles()!!.map { it.name })
            .containsExactlyInAnyOrder("photo.jpg", "page.jpg")
        assertThat(journal.names()).isEmpty()
    }

    @Test
    fun detectFindsThePageOnThePhoto() {
        val page = processedPage()
        val absent = page.copy(original = NoteFile("not-received.jpg", "", "image/jpeg"))
        val scanner = scanner()

        assertThat(runBlocking { scanner.detect(page) }).isEqualTo(QUAD)
        assertThat(runBlocking { scanner.detect(absent) }).isNull()
    }

    /**
     * A1 of the final review: "Detect" of the crop is asked from the main thread (the editor); the
     * photo is decoded, reduced and segmented (OpenCV, LiteRT) elsewhere, the screen never frozen
     * (0.3 s and more measured on the Pixel 7).
     */
    @Test
    fun detectLooksForThePageOffTheMainThread() {
        val page = processedPage()
        val scanner = scanner()
        assertThat(Looper.myLooper()).isEqualTo(Looper.getMainLooper())

        assertThat(runBlocking { scanner.detect(page) }).isEqualTo(QUAD)

        assertThat(detectedOn).isNotEqualTo(Looper.getMainLooper())
    }
}
