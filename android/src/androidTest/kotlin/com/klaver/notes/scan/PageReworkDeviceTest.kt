package com.klaver.notes.scan

import android.content.ContextWrapper
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ImageSegmentationService
import com.klaver.notes.data.document.scan.OpenCvPageReworker
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.document.scan.ScanNatives
import com.klaver.notes.scancore.rework.PageReworkContract
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.newPageId
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.core.MatOfByte
import org.opencv.imgcodecs.Imgcodecs

/**
 * The same page on the phone as on the computer (sous-étape 19 of `archive/document-scanning`): the
 * pages of [PageReworkContract] made here with OpenCV Android 4.12.0, compared with those the
 * computer made with OpenCV 4.9.0 (`scan-core/src/fixtures/rework/`), within the tolerance of the
 * contract. Each difference is logged (`adb logcat -s PageReworkDevice`). Then the frames the
 * segmentation of the phone finds on the photos of reference, which "Detect" of the computer is
 * compared with (`PageDetectionTest`). Pixel 7 only (arm64).
 */
@RunWith(AndroidJUnit4::class)
class PageReworkDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun asset(path: String): ByteArray =
        instrumentation.context.assets.open(path).use { it.readBytes() }

    @Test
    fun thePagesOfThePhoneAreThoseOfTheComputer() {
        ScanNatives.load()
        val digests = PageReworkContract.parseDigests(String(asset("rework/rework.digest")))
        val failures = ArrayList<String>()
        for (case in PageReworkContract.cases) {
            val page = PageReworkContract.make(case, asset("scan/${case.photo}"))
            val digest = PageReworkContract.Digest.of(case.name, page)
            val expected = digests.getValue(case.name)
            val reference =
                Imgcodecs.imdecode(
                    MatOfByte(*asset("rework/${case.name}.png")),
                    Imgcodecs.IMREAD_COLOR,
                )
            val thumbnail = PageReworkContract.thumbnail(page.bytes)
            val difference = PageReworkContract.difference(reference, thumbnail)
            val identical = digest.sha256 == expected.sha256
            Log.i(
                TAG,
                "${case.name}: ${digest.width}×${digest.height} ${digest.encoding} " +
                    "(PC ${expected.width}×${expected.height} ${expected.encoding}), " +
                    "$difference, identical to the bit: $identical",
            )
            val sameSize =
                abs(digest.width - expected.width) <= PageReworkContract.SIZE_TOLERANCE &&
                    abs(digest.height - expected.height) <= PageReworkContract.SIZE_TOLERANCE
            if (!sameSize || digest.encoding != expected.encoding || !difference.withinTolerance) {
                failures += "${case.name}: $digest against $expected, $difference"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theFramesThePhoneFindsOnThePhotosOfReference() = runBlocking {
        val reworker = OpenCvPageReworker(ImageSegmentationService(instrumentation.targetContext))
        for (photo in listOf("fairscan-img01.jpg", "fairscan-img02.jpg")) {
            val quad = reworker.detect(asset("scan/$photo"))
            Log.i(TAG, "$photo: frame found by the phone: $quad")
        }
    }

    /**
     * A1 of the final review: "Detect" of the crop, asked from the main thread as the editor asks
     * it ([DocumentScanner.detect]), never freezes the screen. The longest the main thread stays
     * without running is logged (`adb logcat -s PageReworkDevice`): 0.3 s and more when the photo
     * was decoded and segmented there.
     */
    @Test
    fun detectNeverFreezesTheMainThread() = runBlocking {
        val app = instrumentation.targetContext.applicationContext as ContextWrapper
        val journal = File(app.cacheDir, "detect-test-journal.txt")
        val scanner =
            DocumentScanner(
                app,
                MutableStateFlow(null),
                { _, _, _ -> error("Nothing is processed here") },
                ScanJournal(journal),
                reworker = OpenCvPageReworker(ImageSegmentationService(app)),
            )
        // A photo of the attachments of the app for the time of the test, never named by a note
        val name = "${newPageId()}.jpg"
        val photo = File(app.getCurrentImagesDirectory(), name)
        try {
            photo.writeBytes(asset("scan/fairscan-img02.jpg"))
            val page =
                NotePage(id = newPageId(), original = NoteFile(name, "IMG.jpg", "image/jpeg"))
            // A beat on the main thread every 5 ms: the longest time between two beats (or
            // between the last one and the answer) is the longest the main thread was blocked
            var longest = 0L
            var last = 0L
            val start = SystemClock.uptimeMillis()
            val quad =
                withContext(Dispatchers.Main) {
                    last = SystemClock.uptimeMillis()
                    val beat = launch {
                        while (isActive) {
                            delay(5)
                            val now = SystemClock.uptimeMillis()
                            longest = maxOf(longest, now - last)
                            last = now
                        }
                    }
                    scanner.detect(page).also {
                        longest = maxOf(longest, SystemClock.uptimeMillis() - last)
                        beat.cancel()
                    }
                }
            val took = SystemClock.uptimeMillis() - start
            Log.i(TAG, "Detect: $took ms, main thread blocked at most $longest ms, frame $quad")
            assertNotNull(quad)
            assertTrue("main thread blocked $longest ms", longest < 150)
        } finally {
            photo.delete()
            journal.delete()
        }
    }

    companion object {
        private const val TAG = "PageReworkDevice"
    }
}
