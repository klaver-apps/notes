package com.klaver.notes.scan

import android.content.ContextWrapper
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ImageSegmentationService
import com.klaver.notes.data.document.scan.OpenCvCaptureProcessor
import com.klaver.notes.data.document.scan.OpenCvPageReworker
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.view.note.document.crop.PageCrop
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.resolveAttachmentFile
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.opencv.core.Mat

/**
 * A page worked again from its photo on the phone (sous-étape 11 of `archive/document-scanning`):
 * rotation, colour mode, crop and "Detect", with what the tests on the JVM replace (OpenCV Android,
 * the segmentation of LiteRT), on the photos of reference of FairScan; then the review and the crop
 * of the editor, driven by their functions (no camera: a photo of reference is added as the camera
 * adds one). Pixel 7 only (arm64), unlocked.
 */
@RunWith(AndroidJUnit4::class)
class DocumentReworkInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ContextWrapper(instrumentation.targetContext)

    private fun reference(name: String): ByteArray =
        instrumentation.context.assets.open("scan/$name").use { it.readBytes() }

    private fun decode(bytes: ByteArray): Mat = decodeJpegOrPng(bytes)

    /** The same corners, in whatever order, to [tolerance] of the photo. */
    private fun PageQuad.isCloseTo(other: PageQuad, tolerance: Double): Boolean {
        fun PageQuad.corners() = listOf(topLeft, topRight, bottomRight, bottomLeft)
        return corners().all { a ->
            other.corners().any { b -> abs(a.x - b.x) < tolerance && abs(a.y - b.y) < tolerance }
        }
    }

    @Test
    fun aPageIsMadeAgainFromItsPhoto() = runBlocking {
        val segmentation = ImageSegmentationService(app)
        val processor = OpenCvCaptureProcessor(segmentation)
        val reworker = OpenCvPageReworker(segmentation)
        val photo = reference("fairscan-img01.jpg")
        val captured = processor.process(photo, PageSettings(rotation = 0), imported = false)
        val made = decode(captured.bytes)

        // The settings of the camera: the same page
        var start = SystemClock.uptimeMillis()
        val again = decode(reworker.rework(photo, captured.settings).bytes)
        Log.i(TAG, "Page made again in ${SystemClock.uptimeMillis() - start} ms")
        assertEquals(made.width(), again.width())
        assertEquals(made.height(), again.height())

        // A quarter of a turn
        val turned = decode(reworker.rework(photo, captured.settings.copy(rotation = 90)).bytes)
        assertEquals(made.width(), turned.height())
        assertEquals(made.height(), turned.width())

        // Black and white: a PNG
        val blackAndWhite =
            reworker.rework(
                photo,
                captured.settings.copy(colorMode = PageColorMode.BLACK_AND_WHITE),
            )
        assertEquals("png", blackAndWhite.extension)
        assertEquals(PageColorMode.BLACK_AND_WHITE, blackAndWhite.settings.colorMode)

        // "Detect": the frame the camera found
        start = SystemClock.uptimeMillis()
        val found = reworker.detect(photo)
        Log.i(TAG, "Page found in ${SystemClock.uptimeMillis() - start} ms")
        assertNotNull(found)
        assertTrue("$found", found!!.isCloseTo(captured.settings.quad!!, 0.02))
    }

    /**
     * The review of a scan and the crop of a page, in the editor, with the scanner of the app: the
     * page turned, cropped to the whole photo, its frame found again by "Detect", in black and
     * white; each time a new file made from the photo, the photo kept.
     */
    @Test
    fun theReviewAndTheCropOfAPageScanned() {
        val scanner = GlobalContext.get().get<DocumentScanner>()
        val database = NotesDatabase.getDatabase(app).value!!
        val documents = DocumentPages(app, database)
        val id = runBlocking {
            documents.create(createBaseNote(type = Type.DOCUMENT, title = "Essai revue"))
        }
        try {
            val taken =
                runBlocking {
                    scanner.addCapture(id, CapturedPhoto(reference("fairscan-img02.jpg"), 0))
                }!!
            runBlocking { withTimeout(30_000) { scanner.awaitProcessed() } }
            fun page(): NotePage = runBlocking { documents.pages(id) }!!.single()
            fun size(page: NotePage): Pair<Int, Int> {
                val file = app.resolveAttachmentFile(SUBFOLDER_IMAGES, page.processed!!)!!
                val image = decode(file.readBytes())
                return image.width() to image.height()
            }
            /**
             * The page as the editor shows it once the scanner is done with it, as a touch would
             * find it. The scanner writes the page before it lets it go (`reworkInOrder`), and the
             * editor refuses to crop a page still processed (a toast): waiting for the page stored
             * only, the crop was refused and never opened (22b, L4).
             */
            fun shownOnceWorked(scenario: ActivityScenario<EditDocumentActivity>): NotePage {
                var shown: NotePage? = null
                waitUntil("page worked and shown") {
                    scenario.onActivity { shown = it.noteModel.shownPages.value.single() }
                    shown!!.id !in scanner.processing.value && shown == page()
                }
                return shown!!
            }
            val first = page()
            val detected = first.settings!!.quad!!
            val (width, height) = size(first)
            val intent =
                Intent(app, EditDocumentActivity::class.java)
                    .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)

            ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
                waitUntil("editor on screen (is the phone unlocked?)") {
                    scenario.state == Lifecycle.State.RESUMED
                }
                scenario.onActivity { activity ->
                    activity.finishScan(listOf(taken.id))
                    assertEquals(taken.id, activity.reviewStart.value)
                }

                // Right
                scenario.onActivity { it.rotate(it.noteModel.shownPages.value.single(), true) }
                waitUntil("page turned") { page().settings!!.rotation == 90 }
                assertEquals(height to width, size(page()))

                // Crop: the whole photo
                val turned = shownOnceWorked(scenario)
                scenario.onActivity { it.crop(turned) }
                waitUntil("photo of the crop") { pageCrop(scenario)?.photo != null }
                scenario.onActivity { activity ->
                    activity.pageCrop.value!!.wholeImage()
                    activity.applyCrop()
                }
                waitUntil("whole photo") { page().settings!!.quad != detected }
                val whole = page()
                assertTrue(whole.settings!!.quad!!.isCloseTo(WHOLE, 1e-6))
                // The whole photo (1050 × 1400) turned: wider than the page alone
                assertTrue(size(whole).first > height)

                // Crop: "Detect" finds the page again
                val wholeShown = shownOnceWorked(scenario)
                scenario.onActivity { it.crop(wholeShown) }
                waitUntil("photo of the crop") { pageCrop(scenario)?.photo != null }
                scenario.onActivity { it.detectPage() }
                waitUntil("page found") { pageCrop(scenario)?.detecting == false }
                scenario.onActivity { it.applyCrop() }
                waitUntil("frame found again") {
                    page().settings!!.quad!!.isCloseTo(detected, 0.02)
                }

                // Black and white
                scenario.onActivity {
                    it.setColorMode(
                        it.noteModel.shownPages.value.single(),
                        PageColorMode.BLACK_AND_WHITE,
                    )
                }
                waitUntil("black and white") { page().processed!!.endsWith(".png") }

                scenario.onActivity { activity ->
                    activity.closeReview()
                    assertEquals(null, activity.reviewStart.value)
                }
            }
            val last = page()
            // The photo stays the one taken, the files made before are gone
            assertEquals(taken.original, last.original)
            assertTrue(
                app.resolveAttachmentFile(SUBFOLDER_IMAGES, first.processed!!)?.exists() != true
            )
        } finally {
            // Left as it was: the document and its pages gone, for good (A6 of the final review)
            runBlocking {
                documents.pages(id)?.let { pages -> documents.remove(id, pages.map { it.id }) }
                database.getBaseNoteDao().delete(id)
            }
        }
    }

    private fun pageCrop(scenario: ActivityScenario<EditDocumentActivity>): PageCrop? {
        var crop: PageCrop? = null
        scenario.onActivity { crop = it.pageCrop.value }
        return crop
    }

    private fun waitUntil(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 30_000
        while (!condition()) {
            assertTrue("Timed out waiting for $description", SystemClock.uptimeMillis() < deadline)
            SystemClock.sleep(50)
        }
    }

    companion object {
        private const val TAG = "DocumentReworkTest"

        private val WHOLE =
            PageQuad(
                PagePoint(0.0, 0.0),
                PagePoint(1.0, 0.0),
                PagePoint(1.0, 1.0),
                PagePoint(0.0, 1.0),
            )
    }
}
