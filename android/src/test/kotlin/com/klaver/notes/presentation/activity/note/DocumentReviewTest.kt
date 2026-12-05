package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.FrameAnalysis
import com.klaver.notes.data.document.scan.FrameAnalyzer
import com.klaver.notes.data.document.scan.PageReworker
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.documentcrop.toPageQuad
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.presentation.view.note.document.scan.ScanCamera
import com.klaver.notes.presentation.view.note.document.scan.ScanCameraControl
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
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
import kotlin.math.abs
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * The review of the pages at the end of a scan (sous-étape 11, design M4 A) and the tools that work
 * a page again from its photo (rotation, colour mode, crop with "Detect" and "Whole image", design
 * M3 B), the same in the review and on a page opened in the editor (Q3). The camera, LiteRT and
 * OpenCV are fakes here: a page "made again" is its photo followed by its rotation.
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
class DocumentReviewTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** The frame "Detect" finds. */
        private val FOUND =
            PageQuad(
                PagePoint(0.1, 0.1),
                PagePoint(0.9, 0.12),
                PagePoint(0.88, 0.9),
                PagePoint(0.12, 0.88),
            )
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
        get() = File(appContext.noBackupFilesDir, "scan-journal-review.txt")

    private lateinit var scanner: DocumentScanner

    /** The settings each page was made again with. */
    private val reworked: MutableList<PageSettings> =
        java.util.Collections.synchronizedList(ArrayList())

    private val camera =
        object : ScanCamera {
            override fun newControl() =
                object : ScanCameraControl {
                    override fun takePicture(onTaken: (CapturedPhoto?) -> Unit) =
                        onTaken(CapturedPhoto(jpeg(), 90))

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
                { original, settings, _ -> ProcessedCapture(original, "jpg", settings) },
                ScanJournal(journal),
                reworker =
                    object : PageReworker {
                        override suspend fun rework(
                            original: ByteArray,
                            settings: PageSettings,
                        ): ProcessedCapture {
                            reworked += settings
                            return ProcessedCapture(
                                original + settings.rotation.toByte(),
                                "jpg",
                                settings,
                            )
                        }

                        override suspend fun detect(original: ByteArray) = FOUND
                    },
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

    private fun stored(id: Long): List<NotePage> = runBlocking {
        DocumentPages(appContext, database).pages(id).orEmpty()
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

    private fun EditDocumentActivity.page(index: Int) = noteModel.shownPages.value[index]

    /**
     * The same corners as [other], in whatever order, to a millionth (a frame turned with its photo
     * and back is ordered again, with the errors of the arithmetic).
     */
    private fun PageQuad.isCloseTo(other: PageQuad): Boolean {
        fun PageQuad.corners() = listOf(topLeft, topRight, bottomRight, bottomLeft)
        return corners().all { a ->
            other.corners().any { b -> abs(a.x - b.x) < 1e-6 && abs(a.y - b.y) < 1e-6 }
        }
    }

    /**
     * A3 of 21b: the keyboard of the text stayed open over the page opened and over the camera: it
     * closes when they open.
     */
    @Test
    fun theKeyboardClosesWhenAPageOrTheCameraOpens() {
        val id = document()
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            fun EditDocumentActivity.typing() {
                val body = binding.EnterBody
                body.requestFocus()
                getSystemService(InputMethodManager::class.java).showSoftInput(body, 0)
                assertThat(keyboardShown()).isTrue()
            }
            scenario.onActivity { activity ->
                activity.typing()
                activity.openPage("page".padEnd(32, '0'))
                assertThat(activity.keyboardShown()).describedAs("over the page").isFalse()
                activity.close()
                activity.typing()
                activity.openCamera()
                assertThat(activity.keyboardShown()).describedAs("over the camera").isFalse()
                activity.closeCamera()
            }
            idle()
        }
    }

    private fun EditDocumentActivity.keyboardShown() =
        shadowOf(getSystemService(InputMethodManager::class.java)).isSoftInputVisible

    /**
     * A scan from its first photo to "Done", then a page opened in the editor. One editor for the
     * whole story: each editor opened under Robolectric stays in memory until the end of the JVM.
     */
    @Test
    fun aScanEndsOnItsReviewWhoseToolsWorkThePagesAgainFromTheirPhotos() {
        val id = document()
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            // Two photos, then "Finish": the review opens on the first one (M4 A)
            scenario.onActivity { it.addPages(DocumentSource.SCAN) }
            idle()
            repeat(2) { taken ->
                scenario.onActivity { activity ->
                    assertThat(activity.cameraModel.onCapturePressed(null)).isTrue()
                    activity.cameraModel.onPhotoTaken(
                        activity.noteModel.id,
                        CapturedPhoto(jpeg(), 90),
                    )
                }
                until(scenario) { it.cameraModel.taken.value.size == taken + 1 }
            }
            runBlocking { scanner.awaitProcessed() }
            until(scenario) { activity ->
                activity.noteModel.shownPages.value.let { pages ->
                    pages.size == 2 && pages.all { it.processed != null }
                }
            }
            scenario.onActivity { it.finishScan(it.cameraModel.taken.value) }
            idle()
            lateinit var first: String
            scenario.onActivity { activity ->
                first = activity.page(0).id
                assertThat(activity.cameraModel.isOpen.value).isFalse()
                assertThat(activity.reviewStart.value).isEqualTo(first)
            }

            // Right: made again from the photo, turned a quarter more
            scenario.onActivity { it.rotate(it.page(0), clockwise = true) }
            until(scenario) { stored(id)[0].settings!!.rotation == 180 }
            until(scenario) { it.page(0).settings!!.rotation == 180 }
            // Colour: gray
            scenario.onActivity { it.setColorMode(it.page(0), PageColorMode.GRAYSCALE) }
            until(scenario) { stored(id)[0].settings!!.colorMode == PageColorMode.GRAYSCALE }
            assertThat(stored(id)[0].settings!!.rotation).isEqualTo(180)

            // Crop: over the review, on its photo; Back closes it first, nothing changed
            scenario.onActivity { it.crop(it.page(0)) }
            until(scenario) { it.pageCrop.value?.photo != null }
            val before = reworked.size
            scenario.onActivity { activity ->
                activity.pageCrop.value!!.rotate(clockwise = false)
                activity.onBackPressedDispatcher.onBackPressed()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.pageCrop.value).isNull()
                assertThat(activity.reviewStart.value).isEqualTo(first)
            }
            assertThat(reworked).hasSize(before)
            // "Detect": the frame found on the photo, then "Apply"
            scenario.onActivity { it.crop(it.page(0)) }
            until(scenario) { it.pageCrop.value?.photo != null }
            scenario.onActivity { it.detectPage() }
            until(scenario) { it.pageCrop.value?.detecting == false }
            scenario.onActivity { activity ->
                val quad = activity.pageCrop.value!!.quad!!
                assertThat(quad.topRight.x)
                    .isCloseTo(0.9, org.assertj.core.data.Offset.offset(1e-9))
                activity.applyCrop()
                assertThat(activity.pageCrop.value).isNull()
            }
            until(scenario) { stored(id)[0].settings!!.quad?.isCloseTo(FOUND) == true }
            assertThat(stored(id)[0].settings!!.colorMode).isEqualTo(PageColorMode.GRAYSCALE)
            assertThat(stored(id)[0].settings!!.rotation).isEqualTo(180)
            // "Whole image", then "Apply"
            scenario.onActivity { it.crop(it.page(0)) }
            until(scenario) { it.pageCrop.value?.photo != null }
            scenario.onActivity { activity ->
                activity.pageCrop.value!!.wholeImage()
                activity.applyCrop()
            }
            until(scenario) {
                stored(id)[0].settings!!.quad?.isCloseTo(WHOLE_IMAGE.toPageQuad()) == true
            }

            // "Scan again": the camera over the review, Back closes the camera only
            scenario.onActivity { it.openCamera() }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraModel.isOpen.value).isTrue()
                activity.onBackPressedDispatcher.onBackPressed()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraModel.isOpen.value).isFalse()
                assertThat(activity.reviewStart.value).isEqualTo(first)
                // "Done": the document, its pages as they are
                activity.closeReview()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isNull()
                assertThat(activity.isFinishing).isFalse()
                // A page opened in the editor has the same tools (Q3)
                activity.openPage(activity.page(1).id)
                activity.rotate(activity.page(1), clockwise = false)
            }
            until(scenario) { stored(id)[1].settings!!.rotation == 0 }
            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
                assertThat(activity.openedPage.value).isNull()
            }
        }
        // Each page keeps its photo; only the files of the pages shown are left
        val pages = stored(id)
        assertThat(pages.map { it.original }).doesNotContainNull()
        val named = pages.flatMap { listOfNotNull(it.original!!.localName, it.processed) }
        assertThat(images.listFiles()!!.map { it.name }).containsExactlyInAnyOrderElementsOf(named)
    }

    /** A page scanned: its photo and the page made from it, among the images. */
    private fun scanned(number: Int): NotePage {
        File(images, "original$number.jpg").writeBytes(jpeg())
        File(images, "processed$number.jpg").writeBytes(jpeg())
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
        )
    }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup)
                (0 until view.childCount).asSequence().flatMap { descendants(view.getChildAt(it)) }
            else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    /**
     * The nodes of the Compose views of the editor on screen (not hidden), laid out as they are now
     * (Robolectric draws nothing: what changed in a view would be laid out at its next drawing).
     */
    private val EditDocumentActivity.nodesShown: List<SemanticsNode>
        get() =
            descendants(window.decorView)
                .filter { it.isShown }
                .filterIsInstance<ViewRootForTest>()
                // Drawn: a Compose view lays out what changed in it when it draws
                .onEach { it.view.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
                .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
                .toList()

    /** The pages of the page opened, one after the other (a pager). */
    private val EditDocumentActivity.viewerPager: SemanticsNode?
        get() = nodesShown.lastOrNull { it.config.getOrNull(SemanticsActions.PageRight) != null }

    private fun SemanticsNode.says(text: String): Boolean =
        config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
            config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true

    private val EditDocumentActivity.textsShown: List<String>
        get() = nodesShown.flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

    private val EditDocumentActivity.descriptionsShown: List<String>
        get() = nodesShown.flatMap { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }

    /** Touches what can be touched on screen and says [text] (in itself or in its children). */
    private fun EditDocumentActivity.touch(text: String) {
        fun SemanticsNode.shows(): Boolean = says(text) || children.any { it.shows() }
        val node =
            nodesShown.lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.shows()
            } ?: throw AssertionError("nothing to touch says \"$text\" among $textsShown")
        node.config[SemanticsActions.OnClick].action!!.invoke()
    }

    /**
     * A23 of 21b (asked by the user): a page opened has "Edit" in the place of its tools (in its
     * top bar since A25); "Edit" opens the review of the pages on it, whose tools work the page;
     * leaving the review goes back to the page opened, on the page the review showed last; to the
     * editor when the page edited was deleted.
     */
    @Test
    fun editOfAPageOpenedOpensTheReviewOnItThenComesBack() {
        val pages = listOf(scanned(1), scanned(2), scanned(3))
        val id = runBlocking {
            DocumentPages(appContext, database)
                .create(
                    createBaseNote(type = Type.DOCUMENT, title = "Bail de l’appartement")
                        .copy(pages = pages)
                )
        }
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        val edit = context.getString(CommonsR.string.edit)
        val left = context.getString(R.string.rotate_left)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            until(scenario) { it.noteModel.shownPages.value.size == 3 }
            // The page opened: the page and "Edit" in its top bar (A25), no tool
            scenario.onActivity { it.openPage(pages[1].id) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_of, 2, 3))
                    .doesNotContain(left, edit)
                assertThat(activity.descriptionsShown).contains(edit)
                activity.touch(edit)
            }
            idle()
            // "Edit": the review, on that page, with its tools
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isEqualTo(pages[1].id)
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_position, 2, 3), left)
                activity.touch(context.getString(R.string.rotate_right))
            }
            until(scenario) { stored(id)[1].settings?.rotation == 90 }
            // "Done": back to the page opened, the same page
            scenario.onActivity { it.touch(context.getString(R.string.scan_done)) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isNull()
                assertThat(activity.openedPage.value).isEqualTo(pages[1].id)
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_of, 2, 3))
                    .doesNotContain(left)
                assertThat(activity.descriptionsShown).contains(edit)
            }

            // Another page chosen in the band of the review: the page opened follows
            scenario.onActivity { it.touch(edit) }
            idle()
            scenario.onActivity { it.touch(context.getString(R.string.page_number, 1)) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_position, 1, 3))
                activity.onBackPressedDispatcher.onBackPressed()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isNull()
                assertThat(activity.openedPage.value).isEqualTo(pages[0].id)
                assertThat(activity.textsShown).contains(context.getString(R.string.page_of, 1, 3))
            }
            // Swiped to the next page, then "Edit"; back from the review on the page it was opened
            // on: it shows that page again
            scenario.onActivity { activity ->
                activity.viewerPager!!.config[SemanticsActions.PageRight].action!!.invoke()
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.textsShown).contains(context.getString(R.string.page_of, 2, 3))
                activity.touch(edit)
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isEqualTo(pages[1].id)
                activity.touch(context.getString(R.string.page_number, 1))
            }
            idle()
            scenario.onActivity { it.touch(context.getString(R.string.scan_done)) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.openedPage.value).isEqualTo(pages[0].id)
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_of, 1, 3))
                    .doesNotContain(context.getString(R.string.page_of, 2, 3))
            }

            // The page edited deleted in the review: "Done" goes back to the editor
            scenario.onActivity { it.touch(edit) }
            idle()
            scenario.onActivity { it.touch(context.getString(CommonsR.string.delete)) }
            idle()
            (ShadowDialog.getLatestDialog() as AlertDialog)
                .getButton(DialogInterface.BUTTON_POSITIVE)
                .performClick()
            until(scenario) { it.noteModel.shownPages.value.size == 2 }
            scenario.onActivity { it.touch(context.getString(R.string.scan_done)) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.reviewStart.value).isNull()
                assertThat(activity.openedPage.value).isNull()
            }
        }
        assertThat(stored(id).map { it.id }).containsExactly(pages[1].id, pages[2].id)
    }

    @Test
    fun finishWithoutAPhotoOnlyClosesTheCamera() {
        val id = document()
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { it.addPages(DocumentSource.SCAN) }
            idle()
            scenario.onActivity { it.finishScan(emptyList()) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.cameraModel.isOpen.value).isFalse()
                assertThat(activity.reviewStart.value).isNull()
            }
        }
    }
}
