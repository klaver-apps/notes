package com.klaver.notes.scan

import android.app.ActivityManager
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ImageSegmentationService
import com.klaver.notes.data.document.scan.OpenCvCaptureProcessor
import com.klaver.notes.data.document.scan.OpenCvFrameAnalyzer
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.createBaseNote
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.resolveAttachmentFile
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * The scan of a document on the phone (sous-étape 10 of `archive/document-scanning`), with what the
 * tests on the JVM replace: the segmentation of LiteRT on reference photos, OpenCV Android,
 * CameraX. Pixel 7 only (arm64).
 *
 * The photos of reference are two of FairScan's (`app/src/debug/assets/uncropped/`, reduced to 1050
 * × 1400), the test of FairScan `DocumentDetectionTest` (dropped since) did the same.
 */
@RunWith(AndroidJUnit4::class)
class DocumentScanInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ContextWrapper(instrumentation.targetContext)

    private fun reference(name: String): ByteArray =
        instrumentation.context.assets.open("scan/$name").use { it.readBytes() }

    @Test
    fun theSegmentationFindsThePageOnPhotosOfReference() = runBlocking {
        val segmentation = ImageSegmentationService(app)
        val processor = OpenCvCaptureProcessor(segmentation)
        listOf("fairscan-img01.jpg", "fairscan-img02.jpg").forEach { name ->
            val photo = reference(name)
            val start = SystemClock.uptimeMillis()

            val result = processor.process(photo, PageSettings(rotation = 0), imported = false)

            Log.i(TAG, "$name processed in ${SystemClock.uptimeMillis() - start} ms")
            val quad = result.settings.quad
            assertNotNull("No page found on $name", quad)
            quad!!
            val corners = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
            assertTrue(corners.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 })
            // The page holds most of the photo, around its middle
            val area =
                abs(
                    corners.indices.sumOf { i ->
                        val a = corners[i]
                        val b = corners[(i + 1) % 4]
                        a.x * b.y - b.x * a.y
                    }
                ) / 2
            assertTrue("Area $area of $name", area in 0.25..0.9)
            assertTrue(abs(corners.sumOf { it.x } / 4 - 0.5) < 0.15)
            assertTrue(abs(corners.sumOf { it.y } / 4 - 0.5) < 0.15)
            assertNotNull(result.settings.autoColorMode)
            assertEquals(1050, result.settings.sourceWidth)
            assertEquals(1400, result.settings.sourceHeight)
            val page = decodeJpegOrPng(result.bytes)
            assertTrue(page.width() * page.height() in 300_000..16_000_000)
            // A portrait page stays a portrait page
            assertTrue(page.height() > page.width())
        }
    }

    @Test
    fun theLiveAnalysisFindsThePageOnAFrameTurned() = runBlocking {
        val analyzer = OpenCvFrameAnalyzer(ImageSegmentationService(app))
        val photo = reference("fairscan-img01.jpg")
        val frame =
            BitmapFactory.decodeByteArray(
                photo,
                0,
                photo.size,
                BitmapFactory.Options().apply { inSampleSize = 2 },
            )

        val analysis = analyzer.analyze(frame, rotationDegrees = 90)!!

        Log.i(TAG, "Live analysis: mask ${analysis.size}")
        val quad = analysis.quad
        assertNotNull(quad)
        quad!!
        // Turned by 90°: the page, portrait on the frame, is landscape on the preview
        val width =
            abs(quad.topRight.x - quad.topLeft.x) + abs(quad.bottomRight.x - quad.bottomLeft.x)
        val height =
            abs(quad.bottomLeft.y - quad.topLeft.y) + abs(quad.bottomRight.y - quad.topRight.y)
        assertTrue("$quad", width > height)
    }

    /**
     * The camera over the editor of a document: opened by "Scan", closed when the editor stops and
     * opened again when it comes back, the torch with it; the shutter takes a photo that is a page
     * of the document at once, processed in the background; closed by "Finish".
     *
     * The photo is whatever is in front of the phone: it stays in the app, nobody looks at it, and
     * the test deletes the document and its page at the end, as by `am instrument` (without
     * `clearPackageData`) they would stay in the notes of the phone.
     */
    @Test
    fun theCameraOfADocument() {
        instrumentation.uiAutomation.grantRuntimePermission(
            app.packageName,
            android.Manifest.permission.CAMERA,
        )
        val provider = ProcessCameraProvider.getInstance(app).get()
        assumeTrue(provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
        val cameraInfo = provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA)
        val database = NotesDatabase.getDatabase(app).value!!
        val documents = DocumentPages(app, database)
        val id = runBlocking {
            documents.create(createBaseNote(type = Type.DOCUMENT, title = "Essai caméra"))
        }
        val device = UiDevice.getInstance(instrumentation)
        val intent =
            Intent(app, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)

        try {
            ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
                waitUntil("editor open") { device.hasObject(By.pkg(app.packageName)) }
                scenario.onActivity { it.addPages(DocumentSource.SCAN) }
                waitUntil("camera open") {
                    cameraInfo.cameraState.value?.type == CameraState.Type.OPEN
                }

                if (cameraInfo.hasFlashUnit()) {
                    scenario.onActivity { it.cameraModel.setTorchEnabled(true) }
                    waitUntil("torch on") { cameraInfo.torchState.value == TorchState.ON }
                }
                // Stopped (home), then back: the camera closes and opens again
                device.pressHome()
                waitUntil("editor stopped") { scenario.state == Lifecycle.State.CREATED }
                waitUntil("camera closed") {
                    cameraInfo.cameraState.value?.type == CameraState.Type.CLOSED
                }
                // Back to the editor, as from Recents. Not `scenario.moveToState(RESUMED)`: it only
                // finishes the empty activity that its own `moveToState(CREATED)` puts on top, so
                // after Home it waits in vain
                var taskId = 0
                scenario.onActivity { taskId = it.taskId }
                instrumentation.uiAutomation.adoptShellPermissionIdentity(
                    android.Manifest.permission.REORDER_TASKS
                )
                try {
                    app.getSystemService(ActivityManager::class.java).moveTaskToFront(taskId, 0)
                } finally {
                    instrumentation.uiAutomation.dropShellPermissionIdentity()
                }
                waitUntil("editor resumed") { scenario.state == Lifecycle.State.RESUMED }
                waitUntil("camera open again") {
                    cameraInfo.cameraState.value?.type == CameraState.Type.OPEN
                }
                if (cameraInfo.hasFlashUnit()) {
                    waitUntil("torch on again") { cameraInfo.torchState.value == TorchState.ON }
                    scenario.onActivity { it.cameraModel.setTorchEnabled(false) }
                    waitUntil("torch off") { cameraInfo.torchState.value == TorchState.OFF }
                }

                // The shutter, as the user presses it
                val shutter = app.getString(R.string.take_photo)
                assertTrue(device.wait(Until.hasObject(By.desc(shutter)), 10_000))
                device.findObject(By.desc(shutter)).click()
                waitUntil("page added") { runBlocking { documents.pages(id) }.orEmpty().size == 1 }
                val scanner = GlobalContext.get().get<DocumentScanner>()
                runBlocking { withTimeout(30_000) { scanner.awaitProcessed() } }

                val page = runBlocking { documents.pages(id) }!!.single()
                val original =
                    app.resolveAttachmentFile(SUBFOLDER_IMAGES, page.original!!.localName)!!
                val bytes = original.readBytes()
                // The JPEG of the camera, as it gave it (D31)
                assertEquals(0xFF.toByte(), bytes[0])
                assertEquals(0xD8.toByte(), bytes[1])
                val settings = page.settings!!
                assertTrue(settings.rotation in listOf(0, 90, 180, 270))
                assertTrue(settings.sourceWidth!! >= 1000)
                assertNotNull(settings.autoColorMode)
                val processed = app.resolveAttachmentFile(SUBFOLDER_IMAGES, page.processed!!)!!
                assertTrue(processed.length() > 0)
                val exif =
                    ExifInterface(original.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)
                Log.i(
                    TAG,
                    "Photo ${settings.sourceWidth} × ${settings.sourceHeight}, rotation " +
                        "${settings.rotation}, EXIF orientation $exif, page found: ${settings.quad != null}",
                )
                scenario.onActivity { activity ->
                    assertEquals(listOf(page.id), activity.cameraModel.taken.value)
                    activity.finishScan(activity.cameraModel.taken.value)
                }
                waitUntil("camera closed by Finish") {
                    cameraInfo.cameraState.value?.type == CameraState.Type.CLOSED
                }
            }
        } finally {
            // Left as it was: the document and its pages gone, for good
            runBlocking {
                documents.pages(id)?.let { pages -> documents.remove(id, pages.map { it.id }) }
                database.getBaseNoteDao().delete(id)
            }
        }
    }

    /**
     * A31 of 21b (asked by the user): the keyboard open on the text of a document, "Add pages" ›
     * "Scan" opens the camera without it. The sheet took the keyboard away while it was shown, and
     * the system gave it back to the text when the sheet went, over the camera. Back in the editor,
     * it doesn't come back by itself. A real keyboard: on the phone only.
     */
    @Test
    fun theKeyboardIsClosedWhenTheScanOpens() {
        instrumentation.uiAutomation.grantRuntimePermission(
            app.packageName,
            android.Manifest.permission.CAMERA,
        )
        val database = NotesDatabase.getDatabase(app).value!!
        val documents = DocumentPages(app, database)
        val id = runBlocking {
            documents.create(
                createBaseNote(type = Type.DOCUMENT, title = "Essai clavier", body = "Texte")
            )
        }
        val device = UiDevice.getInstance(instrumentation)
        val intent =
            Intent(app, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        fun EditDocumentActivity.keyboardShown() =
            ViewCompat.getRootWindowInsets(window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        try {
            ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
                val body = By.res(app.packageName, "EnterBody")
                assertTrue("editor open", device.wait(Until.hasObject(body), 10_000))
                // The keyboard of the text, as the user opens it
                device.findObject(body).click()
                waitUntil("keyboard shown") {
                    var shown = false
                    scenario.onActivity { shown = it.keyboardShown() }
                    shown
                }
                scenario.onActivity { it.openAddBottomSheet() }
                // The row says "Scan" over its summary, in one text
                val scan = By.textStartsWith(app.getString(R.string.new_document_scan))
                assertTrue("sheet open", device.wait(Until.hasObject(scan), 10_000))
                device.findObject(scan).click()
                waitUntil("camera open") {
                    var open = false
                    scenario.onActivity {
                        open = it.cameraModel.isOpen.value && it.hasWindowFocus()
                    }
                    open
                }
                // What the system does once the sheet is gone, given the time to do it
                SystemClock.sleep(2_000)
                scenario.onActivity { assertFalse("keyboard over the camera", it.keyboardShown()) }

                scenario.onActivity { it.closeCamera() }
                SystemClock.sleep(1_500)
                scenario.onActivity {
                    assertFalse("keyboard back in the editor", it.keyboardShown())
                }
            }
        } finally {
            runBlocking { database.getBaseNoteDao().delete(id) }
        }
    }

    private fun waitUntil(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (!condition()) {
            assertTrue("Timed out waiting for $description", SystemClock.uptimeMillis() < deadline)
            SystemClock.sleep(50)
        }
    }

    companion object {
        private const val TAG = "DocumentScanTest"
    }
}
