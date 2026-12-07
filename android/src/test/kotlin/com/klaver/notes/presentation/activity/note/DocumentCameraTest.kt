package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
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
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.presentation.view.note.document.PageWork
import com.klaver.notes.presentation.view.note.document.scan.CaptureState
import com.klaver.notes.presentation.view.note.document.scan.ScanCamera
import com.klaver.notes.presentation.view.note.document.scan.ScanCameraControl
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ImageSize
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The camera of the editor of a document (sous-étape 10, design M2): "Scan" opens it over the
 * editor and asks for the camera then (never before), a photo is a page of the document at once,
 * "processing…" while it is processed, "Finish" and Back close it, the pages staying. The camera of
 * the phone, LiteRT and OpenCV are fakes here (the real ones: `DocumentScanInstrumentedTest`).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentCameraTest {

    companion object {
        private const val FOLDER = "DocumentCameraTest"

        /** The test tag of the page processed shown big over the preview. */
        private const val PROCESSED_PAGE = "processed-page"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(appContext)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val images: File
        get() = appContext.getCurrentImagesDirectory()

    private val journal
        get() = File(appContext.noBackupFilesDir, "scan-journal-camera.txt")

    /** What the processing waits for before it answers. */
    private var gate = CompletableDeferred<Unit>().apply { complete(Unit) }

    private lateinit var scanner: DocumentScanner

    /** The camera of the tests: a plain preview, a photo of 8 × 6 pixels. */
    private val camera =
        object : ScanCamera {
            var photos = 0

            override fun newControl() =
                object : ScanCameraControl {
                    override fun takePicture(onTaken: (CapturedPhoto?) -> Unit) {
                        photos++
                        onTaken(CapturedPhoto(jpeg(), 90))
                    }

                    override fun setTorch(on: Boolean) = Unit

                    override fun focus(offset: Offset) = Unit

                    override fun frozenPreview(): Bitmap? = null

                    override fun shutdown() = Unit
                }

            @Composable
            override fun Preview(
                control: ScanCameraControl,
                onFrame: suspend (frame: Bitmap, rotationDegrees: Int) -> Unit,
                onError: (Throwable) -> Unit,
                modifier: Modifier,
            ) {
                Box(modifier.background(Color(0xFF6B4E39)))
            }
        }

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The wheels of the pages being processed stand still: they would turn for ever under
        // Robolectric, whose looper never gets idle then
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        koinOnThisApplication()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        journal.delete()
        scanner =
            DocumentScanner(
                appContext,
                databaseFlow,
                { original, settings, _ ->
                    gate.await()
                    ProcessedCapture(original, "jpg", settings)
                },
                ScanJournal(journal),
            )
        loadKoinModules(
            module {
                single { scanner }
                single<ScanCamera> { camera }
                single<FrameAnalyzer> {
                    FrameAnalyzer { _, _ -> FrameAnalysis(null, ImageSize(1, 1)) }
                }
            }
        )
    }

    @After
    fun tearDown() {
        // The definitions of the app again, for the tests that follow
        loadKoinModules(scanModule)
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        images.listFiles()?.forEach { it.delete() }
        journal.delete()
    }

    private fun jpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream()
            .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            .toByteArray()
    }

    private fun document(): Long = runBlocking {
        DocumentPages(appContext, database)
            .create(createBaseNote(type = Type.DOCUMENT, title = "Bail de l’appartement"))
    }

    private fun idle() {
        repeat(4) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(40)
        }
    }

    private fun until(
        scenario: ActivityScenario<EditDocumentActivity>,
        condition: (EditDocumentActivity) -> Boolean,
    ) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            var met = false
            scenario.onActivity { met = condition(it) }
            if (met) return
            check(System.nanoTime() < deadline) { "Timed out" }
            idle()
        }
    }

    private fun open(id: Long, block: (ActivityScenario<EditDocumentActivity>) -> Unit) {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            block(scenario)
        }
    }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup)
                (0 until view.childCount).asSequence().flatMap { descendants(view.getChildAt(it)) }
            else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    /** The texts the Compose views on screen (not hidden) of the editor show. */
    private val EditDocumentActivity.textsShown: List<String>
        get() =
            descendants(window.decorView)
                .filter { it.isShown }
                .filterIsInstance<ViewRootForTest>()
                .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
                .flatMap { node ->
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                }
                .toList()

    /** The test tags of the Compose views on screen of the editor. */
    private val EditDocumentActivity.tagsShown: List<String>
        get() =
            descendants(window.decorView)
                .filter { it.isShown }
                .filterIsInstance<ViewRootForTest>()
                .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
                .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.TestTag) }
                .toList()

    private val EditDocumentActivity.cameraShown: Boolean
        get() = cameraModel.isOpen.value

    /** Takes a photo as the shutter does. */
    private fun EditDocumentActivity.shoot() {
        assertThat(cameraModel.onCapturePressed(null)).isTrue()
        cameraModel.onPhotoTaken(noteModel.id, CapturedPhoto(jpeg(), 90))
    }

    /**
     * A scan from the editor, from the opening of the camera to "Finish". One editor for the whole
     * story: each editor opened under Robolectric stays in memory until the end of the JVM (about 9
     * MB, measured on the editor of 09 as well), and the suite runs in one JVM.
     *
     * The camera (and the request of its access, made by the camera when it opens:
     * `rememberCameraPermissionState`) is there only once "Scan" is chosen. Robolectric answers
     * "granted" to any check of the access (`grantedPermissions = "all"` of the build): the request
     * itself and the refusal are covered by `CameraPermissionTest` and the images of
     * `CameraScreenScreenshotTest`.
     */
    @Test
    fun aScanFromTheEditor() {
        gate = CompletableDeferred()
        val id = document()
        open(id) { scenario ->
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isFalse()
                assertThat(shadowOf(activity).lastRequestedPermission).isNull()
                activity.addPages(DocumentSource.SCAN)
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isTrue()
                assertThat(camera.photos).isEqualTo(0)
                // Back closes the camera, not the editor
                activity.onBackPressedDispatcher.onBackPressed()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isFalse()
                assertThat(activity.isFinishing).isFalse()
                activity.addPages(DocumentSource.SCAN)
            }
            idle()

            // A photo is a page of the document at once, processed in the background
            scenario.onActivity { it.shoot() }
            until(scenario) { it.noteModel.shownPages.value.size == 1 }
            scenario.onActivity { activity ->
                val page = activity.noteModel.shownPages.value.single()
                assertThat(page.processed).isNull()
                assertThat(activity.cameraModel.taken.value).containsExactly(page.id)
                assertThat(activity.cameraModel.captureState.value).isEqualTo(CaptureState.Idle)
            }
            // "processing…" under the page while it is processed (design M10)
            until(scenario) { it.pageWork.value.values.toList() == listOf(PageWork.PROCESSING) }
            gate.complete(Unit)
            until(scenario) { it.noteModel.shownPages.value.single().processed != null }
            until(scenario) { it.pageWork.value.isEmpty() }

            // A second photo, then "Finish": the camera closes, the pages stay
            scenario.onActivity { it.shoot() }
            until(scenario) { it.cameraModel.taken.value.size == 2 }
            scenario.onActivity { it.finishScan(it.cameraModel.taken.value) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isFalse()
                assertThat(activity.noteModel.shownPages.value).hasSize(2)
            }
        }
        runBlocking { scanner.awaitProcessed() }
        val stored = runBlocking { DocumentPages(appContext, database).pages(id) }!!
        assertThat(stored).hasSize(2)
        assertThat(stored.all { it.processed != null }).isTrue()
        assertThat(stored.first().settings!!.rotation).isEqualTo(90)
    }

    @Test
    fun aNewDocumentFromScanOpensOnTheCamera() {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_DOCUMENT_SOURCE, DocumentSource.SCAN.name)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isTrue()
                activity.shoot()
            }
            until(scenario) { it.noteModel.shownPages.value.size == 1 }
            scenario.onActivity { activity ->
                assertThat(activity.noteModel.id).isNotEqualTo(0L)
                activity.finishScan(activity.cameraModel.taken.value)
            }
        }
        runBlocking { scanner.awaitProcessed() }
    }

    /** The camera over the editor, a page being processed (the camera is always dark). */
    @Test
    fun cameraOverTheEditor() {
        gate = CompletableDeferred()
        open(document()) { scenario ->
            scenario.onActivity { it.addPages(DocumentSource.SCAN) }
            idle()
            scenario.onActivity { it.shoot() }
            until(scenario) { it.noteModel.shownPages.value.size == 1 }
            // A21 of 21b: the image is taken once the camera is on screen over the editor with the
            // page taken ("Finish · 1"), never before (an image of the editor alone was recorded)
            until(scenario) { it.getString(R.string.scan_finish_count, 1) in it.textsShown }
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            onView(isRoot()).captureRoboImage("$FOLDER/00_camera.png")
            gate.complete(Unit)
        }
        runBlocking { scanner.awaitProcessed() }
    }

    /**
     * A4 of 21e (10.2, the user: "a short big thumbnail"): once a photo is processed, the page
     * (cropped, straightened) is shown big over the preview about a second, then goes into the
     * band. The shutter takes the next photo meanwhile.
     */
    @Test
    fun aPageProcessedIsShownBigAMomentWhileTheShutterStaysReady() {
        gate = CompletableDeferred()
        open(document()) { scenario ->
            scenario.onActivity { it.addPages(DocumentSource.SCAN) }
            idle()
            scenario.onActivity { it.shoot() }
            until(scenario) { it.noteModel.shownPages.value.size == 1 }
            // Not while it is processed
            scenario.onActivity { assertThat(it.tagsShown).doesNotContain(PROCESSED_PAGE) }
            gate.complete(Unit)
            until(scenario) { PROCESSED_PAGE in it.tagsShown }
            // The next photo at once, while the page is shown
            scenario.onActivity { activity ->
                assertThat(activity.cameraModel.captureState.value).isEqualTo(CaptureState.Idle)
                activity.shoot()
            }
            until(scenario) { it.cameraModel.taken.value.size == 2 }
            // Then it goes (into the band), the camera stays
            until(scenario) { PROCESSED_PAGE !in it.tagsShown }
            scenario.onActivity { activity ->
                assertThat(activity.cameraShown).isTrue()
                activity.finishScan(activity.cameraModel.taken.value)
            }
            idle()
        }
        runBlocking { scanner.awaitProcessed() }
    }
}
