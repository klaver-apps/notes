package com.klaver.notes.data.document.scan

import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.newPageId
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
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

    private val processor = CaptureProcessor { original, settings ->
        gate?.await()
        if (failing) throw IOException("Not an image")
        processed += settings
        ProcessedCapture(
            original.reversedArray(),
            "jpg",
            settings.copy(quad = QUAD, autoColorMode = PageColorMode.GRAYSCALE),
        )
    }

    private fun scanner() = DocumentScanner(app, databaseFlow, processor, journal)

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
}
