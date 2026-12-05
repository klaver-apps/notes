package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.TextInputLayout
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.view.note.document.AttachedPdf
import com.klaver.notes.presentation.view.note.document.PageImages
import com.klaver.notes.presentation.view.note.document.PdfAttachmentViewer
import com.klaver.notes.presentation.view.note.document.PdfPageCache
import com.klaver.notes.presentation.view.note.document.RedPdfPages
import com.klaver.notes.presentation.view.note.document.ShownPdfPages
import com.klaver.notes.presentation.view.note.document.attachedPdfImages
import com.klaver.notes.presentation.view.note.document.scrollbarThumbPixels
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * A26 of 21b (asked by the user): a PDF attached to a note opened in another app ("Open with").
 * Touching it opens the viewer of Notes: its pages drawn as those of a PDF imported into a
 * document, its name and "Page 1 of N" in the top bar, with "Share" and "Open with another app".
 * The other files attached open in another app, as before. `PdfRenderer` has no natives on the JVM:
 * the pages are drawn by the fake of [DocumentImportScreenshotTest].
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class PdfAttachmentViewerTest {

    companion object {
        private const val FOLDER = "PdfAttachmentViewerTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val files
        get() = appContext.getCurrentFilesDirectory()!!

    private val pdf = FileAttachment("contract.pdf", "contrat-assurance.pdf", "application/pdf")
    private val text = FileAttachment("notes.txt", "notes.txt", "text/plain")

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        koinOnThisApplication()
        forgetFileProviderPaths()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        loadKoinModules(
            module {
                single<PdfPageRenderer> {
                    PdfPageRenderer { _, index, maxSide ->
                        DocumentImportScreenshotTest.pdfPage(index, maxSide)
                    }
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
        files.listFiles()?.forEach { it.delete() }
    }

    /**
     * The FileProvider keeps the folders of its first application for the whole JVM: those of the
     * test before, whose files it would refuse to give (as `DocumentExportScreenTest`).
     */
    private fun forgetFileProviderPaths() {
        val cache =
            FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }

    /** A PDF of [pages] blank pages (its pages are drawn by the fake), as attached to a note. */
    private fun writePdf(pages: Int = 3): File {
        PDFBoxResourceLoader.init(appContext)
        val file = File(files, pdf.localName)
        PDDocument().use { document ->
            repeat(pages) { document.addPage(PDPage()) }
            document.save(file)
        }
        return file
    }

    private fun idle() {
        repeat(6) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(80)
        }
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
    }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) } else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    private fun nodes(activity: Activity): List<SemanticsNode> =
        descendants(activity.window.decorView)
            .filterIsInstance<ViewRootForTest>()
            .onEach { it.view.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
            .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
            .toList()

    private fun texts(activity: Activity) =
        nodes(activity).flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

    private fun descriptions(activity: Activity) =
        nodes(activity).flatMap { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }

    /** Touches what can be touched and says [description] (in itself or in its children). */
    private fun touch(activity: Activity, description: String) {
        fun SemanticsNode.says(): Boolean =
            config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) ==
                true || children.any { it.says() }
        val node =
            nodes(activity).lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.says()
            } ?: throw AssertionError("nothing to touch says \"$description\"")
        node.config[SemanticsActions.OnClick].action!!.invoke()
        idle()
    }

    /** The intent [chooser] (`createChooser`) is made of. */
    private fun chosen(chooser: Intent?): Intent {
        assertEquals(Intent.ACTION_CHOOSER, chooser?.action)
        return IntentCompat.getParcelableExtra(chooser!!, Intent.EXTRA_INTENT, Intent::class.java)!!
    }

    private fun viewer(file: File, block: (ActivityScenario<ViewPdfActivity>) -> Unit) {
        val intent = ViewPdfActivity.intent(context, file, pdf, hidden = false)
        ActivityScenario.launch<ViewPdfActivity>(intent).use { scenario ->
            idle()
            idle()
            block(scenario)
        }
    }

    @Test
    fun aPdfAttachedToANoteOpensInTheViewerOfNotes() {
        val file = writePdf()
        File(files, text.localName).writeText("Un fichier texte")
        val id = runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.NOTE,
                        title = "Assurance",
                        files = listOf(pdf, text),
                    )
                )
        }
        val intent =
            Intent(context, EditNoteActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditNoteActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                val chips =
                    activity.findViewById<RecyclerView>(R.id.FilesPreview).children.map {
                        it as Chip
                    }
                chips.single { it.text == pdf.originalName }.performClick()
                val started = shadowOf(activity).nextStartedActivity
                assertEquals(
                    "the PDF opens in the viewer of Notes, not in another app",
                    ViewPdfActivity::class.java.name,
                    started?.component?.className,
                )
                assertEquals(
                    file.absolutePath,
                    started.getStringExtra(ViewPdfActivity.EXTRA_FILE),
                )

                // Another file: another app, as before
                chips.single { it.text == text.originalName }.performClick()
                val other = chosen(shadowOf(activity).nextStartedActivity)
                assertEquals(Intent.ACTION_VIEW, other.action)
                assertEquals("text/plain", other.type)
            }
        }
    }

    @Test
    fun theViewerShowsThePagesOfThePdfAndWhereItStands() {
        val file = writePdf(pages = 3)
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                assertTrue(
                    texts(activity).toString(),
                    texts(activity)
                        .containsAll(
                            listOf(pdf.originalName, context.getString(R.string.page_of, 1, 3))
                        ),
                )
                assertTrue(
                    descriptions(activity)
                        .contains(context.getString(R.string.pdf_page, pdf.originalName, 1))
                )
                // To its last page
                nodes(activity)
                    .first { it.config.getOrNull(SemanticsActions.ScrollToIndex) != null }
                    .config[SemanticsActions.ScrollToIndex]
                    .action!!
                    .invoke(2)
            }
            idle()
            scenario.onActivity { activity ->
                assertTrue(
                    texts(activity).toString(),
                    texts(activity).contains(context.getString(R.string.page_of, 3, 3)),
                )
                assertTrue(
                    descriptions(activity)
                        .contains(context.getString(R.string.pdf_page, pdf.originalName, 3))
                )
            }
        }
    }

    /**
     * A30 of 21b (asked by the user: "a discreet scrollbar on the side of the viewer, as it is not
     * intuitive now"): a thin thumb at the end of the pages, there before any scroll.
     */
    @Test
    fun theViewerHasAScrollbar() {
        val file = writePdf(pages = 12)
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                val pages =
                    nodes(activity)
                        .first { it.config.getOrNull(SemanticsActions.ScrollToIndex) != null }
                        .boundsInWindow
                assertTrue(
                    "a thumb beside the pages",
                    activity.window.decorView.scrollbarThumbPixels(pages) > 0,
                )
            }
        }
    }

    @Test
    fun theViewerSharesThePdfOrOpensItInAnotherApp() {
        val file = writePdf()
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                touch(activity, context.getString(R.string.export_open_with))
                val view = chosen(shadowOf(activity).nextStartedActivity)
                assertEquals(Intent.ACTION_VIEW, view.action)
                assertEquals("application/pdf", view.type)
                assertTrue(view.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

                touch(activity, context.getString(CommonsR.string.share))
                val send = chosen(shadowOf(activity).nextStartedActivity)
                assertEquals(Intent.ACTION_SEND, send.action)
                assertEquals("application/pdf", send.type)
                assertEquals(
                    view.data,
                    IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java),
                )
            }
        }
    }

    /**
     * A27 (asked by the user: "enter the number of a page to go there, as the basic PDF viewers"):
     * touching "Page 1 of 5" opens "Go to page" on the page shown; a number beyond the pages is
     * refused with its reason, the dialog stays; a number of a page goes there.
     */
    @Test
    fun aPageNumberTypedGoesToThatPage() {
        val file = writePdf(pages = 5)
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                touchText(activity, context.getString(R.string.page_of, 1, 5))
                val dialog = ShadowDialog.getLatestDialog() as AlertDialog
                assertTrue(dialog.isShowing)
                val input = dialog.findViewById<EditText>(R.id.InputText)!!
                assertEquals("1", input.text.toString())
                val layout = dialog.findViewById<TextInputLayout>(R.id.InputTextLayout)!!

                input.setText("9")
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                idle()
                assertTrue("a number beyond the pages: the dialog stays", dialog.isShowing)
                assertEquals(
                    context.getString(R.string.page_number_range, 5),
                    layout.error?.toString(),
                )

                input.setText("4")
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                idle()
                assertTrue(!dialog.isShowing)
            }
            idle()
            scenario.onActivity { activity ->
                assertTrue(
                    texts(activity).toString(),
                    texts(activity).contains(context.getString(R.string.page_of, 4, 5)),
                )
            }
        }
    }

    /**
     * A29 of 21b (the user, on the Pixel 7: "the page stays grey a moment with the PDF logo though
     * it was shown before"): page 12 drawn, the viewer back at its top, then "Go to page" 12: page
     * 12 shows at once, never asked again of the system (slow there).
     */
    @Test
    fun aPageDrawnBeforeShowsAtOnceWhenGoneToByItsNumber() {
        val file = writePdf(pages = 12)
        val renderer = RedPdfPages()
        var go: (Int) -> Unit = {}
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        try {
            activity.setContent {
                AppTheme {
                    PdfAttachmentViewer(
                        NoteFile(pdf.localName, pdf.originalName, pdf.mimeType),
                        AttachedPdf.Pages(12),
                        attachedPdfImages(file, renderer),
                        onBack = {},
                        onShare = {},
                        onOpenWith = {},
                        onGoToPage = { _, _, onGo -> go = onGo },
                    )
                }
            }
            idle()
            fun scrollTo(index: Int) {
                nodes(activity)
                    .first { it.config.getOrNull(SemanticsActions.ScrollToIndex) != null }
                    .config[SemanticsActions.ScrollToIndex]
                    .action!!
                    .invoke(index)
                idle()
            }
            scrollTo(11)
            assertEquals("page 12 drawn", 1, renderer.asked[11])
            scrollTo(0)
            assertTrue(texts(activity).contains(context.getString(R.string.page_of, 1, 12)))

            touchText(activity, context.getString(R.string.page_of, 1, 12))
            go(12)
            idle()

            assertTrue(
                texts(activity).toString(),
                texts(activity).contains(context.getString(R.string.page_of, 12, 12)),
            )
            assertEquals("page 12 asked again of the system", 1, renderer.asked[11])
            val page12 =
                nodes(activity).first { node ->
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        ?.contains(context.getString(R.string.pdf_page, pdf.originalName, 12)) ==
                        true
                }
            assertTrue(
                "page 12 shown at once",
                RedPdfPages.isRed(activity.window.decorView, page12),
            )
        } finally {
            renderer.release()
        }
    }

    /**
     * A29 of 21b, as on the Pixel 7 where only a page or two are kept as drawn: page 12 kept
     * compressed only, "Go to page" 12 makes it ready before scrolling there; it shows in its first
     * frame.
     */
    @Test
    fun aPageKeptCompressedIsMadeReadyBeforeGoingToIt() {
        val file = writePdf(pages = 12)
        val renderer = RedPdfPages()
        val cache = PdfPageCache(bitmapBytes = 60_000, compressedBytes = 4_000_000)
        val images = ShownPdfPages(attachedPdfImages(file, renderer, cache))
        var go: (Int) -> Unit = {}
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        try {
            activity.setContent {
                AppTheme {
                    PdfAttachmentViewer(
                        NoteFile(pdf.localName, pdf.originalName, pdf.mimeType),
                        AttachedPdf.Pages(12),
                        images,
                        onBack = {},
                        onShare = {},
                        onOpenWith = {},
                        onGoToPage = { _, _, onGo -> go = onGo },
                    )
                }
            }
            idle()
            for (index in listOf(11, 0)) {
                nodes(activity)
                    .first { it.config.getOrNull(SemanticsActions.ScrollToIndex) != null }
                    .config[SemanticsActions.ScrollToIndex]
                    .action!!
                    .invoke(index)
                idle()
            }
            touchText(activity, context.getString(R.string.page_of, 1, 12))
            images.shown.clear()
            go(12)
            idle()

            assertEquals(
                "page 12 there as drawn when it comes on screen",
                11 to true,
                images.shown.first { it.first == 11 },
            )
            assertEquals("page 12 asked again of the system", 1, renderer.asked[11])
        } finally {
            renderer.release()
        }
    }

    /**
     * A29 of 21b, its cause on the Pixel 7: the keyboard of "Go to page" going away moved the
     * bottom of the viewer (its padding held the keyboard) at each frame of its animation, and each
     * page in view was drawn again for each height (about 20 pages drawn when the dialog closed),
     * grey meanwhile, the page shown before too. The viewer has nothing to type: the keyboard of a
     * dialog over it changes nothing.
     */
    @Test
    fun theKeyboardOfADialogOverTheViewerDrawsNoPageAgain() {
        val file = writePdf(pages = 3)
        val renderer = RedPdfPages()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        try {
            activity.setContent {
                AppTheme {
                    PdfAttachmentViewer(
                        NoteFile(pdf.localName, pdf.originalName, pdf.mimeType),
                        AttachedPdf.Pages(3),
                        attachedPdfImages(file, renderer, PdfPageCache(1, 1)),
                        onBack = {},
                        onShare = {},
                        onOpenWith = {},
                    )
                }
            }
            idle()
            assertEquals("page 1 drawn", 1, renderer.asked[0])
            val root =
                descendants(activity.window.decorView).filterIsInstance<ViewRootForTest>().first()
            for (keyboard in listOf(900, 600, 300, 0)) {
                ViewCompat.dispatchApplyWindowInsets(
                    root.view,
                    WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
                        .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0)
                        .build(),
                )
                idle()
            }
            assertEquals("page 1 drawn again", 1, renderer.asked[0])
        } finally {
            renderer.release()
        }
    }

    /** Touches what can be touched and shows [text] (in itself or in its children). */
    private fun touchText(activity: Activity, text: String) {
        fun SemanticsNode.shows(): Boolean =
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                children.any { it.shows() }
        val node =
            nodes(activity).lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.shows()
            } ?: throw AssertionError("nothing to touch shows \"$text\"")
        node.config[SemanticsActions.OnClick].action!!.invoke()
        idle()
    }

    /** A PDF Notes can't read (damaged): said so, "Open with another app" still there. */
    @Test
    fun aPdfNotesCantReadIsSaidSo() {
        val file = File(files, pdf.localName).apply { writeText("%PDF-1.7 broken") }
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                assertTrue(
                    texts(activity).toString(),
                    texts(activity).contains(context.getString(R.string.cant_load_file)),
                )
                touch(activity, context.getString(R.string.export_open_with))
                assertEquals(
                    Intent.ACTION_VIEW,
                    chosen(shadowOf(activity).nextStartedActivity).action,
                )
            }
        }
    }

    /**
     * The viewer as it shows a PDF of three pages. Composed alone: in the activity under
     * Robolectric, the pages are never drawn (their effects don't run after the number of pages is
     * read; drawn on the Pixel 7).
     */
    private fun image(name: String) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            AppTheme {
                PdfAttachmentViewer(
                    NoteFile(pdf.localName, pdf.originalName, pdf.mimeType),
                    AttachedPdf.Pages(3),
                    object : PageImages {
                        override fun image(page: NotePage): File? = null

                        override fun pdfPage(page: NotePage, index: Int, maxSide: Int) =
                            DocumentImportScreenshotTest.pdfPage(index, maxSide).asImageBitmap()
                    },
                    onBack = {},
                    onShare = {},
                    onOpenWith = {},
                )
            }
        }
        repeat(3) { idle() }
        onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
    }

    /**
     * "Go to page" over the viewer of a PDF of 12 pages (A27); [refused]: 40 typed then "Go", the
     * reason under the field.
     */
    private fun goToPageImage(name: String, refused: Boolean) {
        val file = writePdf(pages = 12)
        viewer(file) { scenario ->
            scenario.onActivity { activity ->
                touchText(activity, context.getString(R.string.page_of, 1, 12))
                if (refused) {
                    val dialog = ShadowDialog.getLatestDialog() as AlertDialog
                    dialog.findViewById<EditText>(R.id.InputText)!!.setText("40")
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                }
            }
            idle()
            captureScreenRoboImage("$FOLDER/$name.png")
        }
    }

    @Test fun goToPageLight() = goToPageImage("02_go_to_page_light", refused = false)

    @Test
    @Config(qualifiers = "+night")
    fun goToPageRefusedDark() = goToPageImage("03_go_to_page_refused_dark", refused = true)

    @Test fun viewerLight() = image("00_viewer_light")

    @Test @Config(qualifiers = "+night") fun viewerDark() = image("01_viewer_dark")
}
