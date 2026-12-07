package com.klaver.notes.presentation.view.note.document.scan

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.FrameAnalysis
import com.klaver.notes.data.document.scan.FrameAnalyzer
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.After
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The state of the camera (sous-étape 10, design M2): the frame of the page shown once stable, the
 * photo taken one at a time and kept as a page at once, the pages of this opening counted for
 * "Finish · N", an error said then gone, the torch off with the camera.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class CameraModelTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private val QUAD =
            Quad(Point(10.0, 10.0), Point(90.0, 12.0), Point(88.0, 120.0), Point(12.0, 118.0))
        private val SIZE = ImageSize(96, 128)
    }

    private val database: NotesDatabase
        get() = NotesDatabase.getDatabase(context).value!!

    private val journal = File(context.noBackupFilesDir, "scan-journal-model.txt")

    private var found: Quad? = QUAD
    private val analyzer = FrameAnalyzer { _, rotation ->
        assertThat(rotation).isEqualTo(90)
        FrameAnalysis(found, SIZE)
    }

    private val scanner =
        DocumentScanner(
            context,
            NotesDatabase.getDatabase(context),
            { original, settings, _ -> ProcessedCapture(original, "jpg", settings) },
            ScanJournal(journal),
        )

    private val model = CameraModel(scanner, analyzer)

    private val frame = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        context.getCurrentImagesDirectory().listFiles()?.forEach { it.delete() }
        journal.delete()
    }

    private fun document(): Long = runBlocking {
        DocumentPages(context, database).create(createBaseNote(type = Type.DOCUMENT))
    }

    private fun photo(): CapturedPhoto {
        val bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888)
        val jpeg =
            ByteArrayOutputStream()
                .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                .toByteArray()
        return CapturedPhoto(jpeg, 90)
    }

    private fun until(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out" }
            ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS)
            Thread.sleep(10)
        }
    }

    private fun analyze() = runBlocking { model.liveAnalysis(frame, 90) }

    @Test
    fun theFrameOfThePageIsShownOnceStable() {
        model.open()

        analyze()
        analyze()
        assertThat(model.liveAnalysisState.value.stableQuad).isNull()
        analyze()

        assertThat(model.liveAnalysisState.value).isEqualTo(LiveAnalysisState(SIZE, QUAD))

        found = null
        analyze()
        assertThat(model.liveAnalysisState.value.stableQuad).isNull()
    }

    @Test
    fun nothingIsAnalysedWhileClosedOrWhileAPhotoIsTaken() {
        repeat(3) { analyze() }
        assertThat(model.liveAnalysisState.value).isEqualTo(LiveAnalysisState())

        model.open()
        assertThat(model.onCapturePressed(null)).isTrue()
        repeat(3) { analyze() }
        assertThat(model.liveAnalysisState.value).isEqualTo(LiveAnalysisState())
    }

    @Test
    fun aPhotoIsTakenOneAtATimeAndIsAPageAtOnce() {
        val id = document()
        model.open()

        assertThat(model.onCapturePressed(frame)).isTrue()
        assertThat(model.captureState.value).isEqualTo(CaptureState.Capturing(frame))
        // The shutter pressed again while the photo is taken does nothing
        assertThat(model.onCapturePressed(frame)).isFalse()

        model.onPhotoTaken(id, photo())
        until { model.captureState.value == CaptureState.Idle }

        val pages = runBlocking { DocumentPages(context, database).pages(id) }!!
        assertThat(model.taken.value).containsExactly(pages.single().id)
        assertThat(model.onCapturePressed(null)).isTrue()
        model.onPhotoTaken(id, photo())
        until { model.taken.value.size == 2 }
        runBlocking { scanner.awaitProcessed() }
    }

    @Test
    fun aPhotoThatFailedIsSaidThenTheCameraIsReadyAgain() {
        val id = document()
        model.open()
        model.onCapturePressed(null)

        model.onPhotoTaken(id, null)
        until { model.captureState.value == CaptureState.Error }
        assertThat(model.taken.value).isEmpty()

        model.afterCaptureError()
        assertThat(model.captureState.value).isEqualTo(CaptureState.Idle)
    }

    @Test
    fun eachOpeningCountsItsOwnPagesAndTheTorchGoesOffWithTheCamera() {
        val id = document()
        model.open()
        model.setTorchEnabled(true)
        model.onCapturePressed(null)
        model.onPhotoTaken(id, photo())
        until { model.taken.value.size == 1 }

        model.close()
        assertThat(model.isOpen.value).isFalse()
        assertThat(model.isTorchEnabled.value).isFalse()

        model.open()
        assertThat(model.isOpen.value).isTrue()
        assertThat(model.taken.value).isEmpty()
        runBlocking { scanner.awaitProcessed() }
    }

    /**
     * A4 of 21e (10.2): each page processed since the camera opened is shown big once, the last one
     * when several end together; it goes when shown, or with the camera.
     */
    @Test
    fun eachPageProcessedIsShownOnce() {
        model.open()
        assertThat(model.shownProcessed.value).isNull()

        model.onPagesProcessed(listOf("one"))
        assertThat(model.shownProcessed.value).isEqualTo("one")
        model.afterProcessedShown("one")
        assertThat(model.shownProcessed.value).isNull()
        // Shown once
        model.onPagesProcessed(listOf("one"))
        assertThat(model.shownProcessed.value).isNull()

        // Two ended together: the last one; the end of another one does not hide it
        model.onPagesProcessed(listOf("one", "two", "three"))
        assertThat(model.shownProcessed.value).isEqualTo("three")
        model.afterProcessedShown("two")
        assertThat(model.shownProcessed.value).isEqualTo("three")

        // Gone with the camera; a new opening shows its own pages
        model.close()
        assertThat(model.shownProcessed.value).isNull()
        model.open()
        model.onPagesProcessed(listOf("one"))
        assertThat(model.shownProcessed.value).isEqualTo("one")
    }
}
