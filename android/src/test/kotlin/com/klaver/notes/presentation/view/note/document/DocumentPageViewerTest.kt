package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A page opened in the editor (design M5 D) as the user found it on the Pixel 7 (21b, A18, A20):
 * its colour mode changed, its text read again: the text disappeared a moment (the whole screen
 * moved) and the wheel of the reading was on the page, not in the panel of the text; its tools were
 * of the accent where the design has them white.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentPageViewerTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        // The wheels stand still (they would turn for ever)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    @After
    fun tearDown() {
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }

    private var accent = Color.Unspecified
    private var ink = Color.Unspecified

    private val page =
        NotePage(
            id = "page".padEnd(32, '0'),
            original = NoteFile("page.jpg", "IMG.jpg", "image/jpeg"),
            processed = "page-auto.jpg",
            text = PageTextRef("text-1.json"),
        )

    private fun read(text: String) =
        PageTextFile(
            engine = "test",
            languages = "fra",
            timestamp = 1_795_000_000_000,
            pages = listOf(PageTextContent(text = text)),
        )

    private val actions =
        object : PageViewerActions {
            override fun close() {}

            override fun share(page: NotePage) {}

            override fun rotate(page: NotePage, clockwise: Boolean) {}

            override fun crop(page: NotePage) {}

            override fun setColorMode(page: NotePage, mode: PageColorMode?) {}

            override fun delete(page: NotePage) {}

            override fun copy(text: String) {}
        }

    private fun compose(content: @Composable () -> Unit): ComponentActivity {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            AppTheme(systemBars = false, dark = true) {
                accent = ArdoiseTheme.colors.accent
                ink = ArdoiseTheme.colors.ink
                content()
            }
        }
        ShadowLooper.idleMainLooper()
        return activity
    }

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) } else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    private fun nodes(activity: ComponentActivity): List<SemanticsNode> =
        descendants(activity.window.decorView)
            .filterIsInstance<ViewRootForTest>()
            .first()
            .semanticsOwner
            .unmergedRootSemanticsNode
            .all()

    private fun List<SemanticsNode>.tagged(tag: String) = filter {
        it.config.getOrNull(SemanticsProperties.TestTag) == tag
    }

    private fun List<SemanticsNode>.written(text: String) = filter { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    /** Lets a second pass, on the clock of the looper and on the real one (delays of Compose). */
    private fun settle() {
        Snapshot.sendApplyNotifications()
        val end = System.nanoTime() + 1_000_000_000
        do {
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            Thread.sleep(16)
        } while (System.nanoTime() < end)
    }

    /**
     * A18: the page worked again then its text read again, as the editor gives them: the page names
     * its new text before the file of that text is read. The text shown stays (nothing moves), with
     * the wheel in its panel; then the new text comes.
     */
    @Test
    fun theTextOfAPageReadAgainStaysInItsPlaceWithTheWheelInItsPanel() {
        var pages by mutableStateOf(listOf(page))
        var texts by mutableStateOf(mapOf("text-1.json" to read("Ancien texte")))
        var work by mutableStateOf(emptyMap<String, PageWork>())
        val activity = compose {
            DocumentPageViewer(pages, texts, page.id, { null }, actions, work)
        }
        val title = context.getString(R.string.recognized_text)
        // Folded at first (A30): unfolded to see the text
        touchText(activity, title)
        val before = nodes(activity).written(title).single().boundsInRoot

        // The colour changed: the page is processed again
        work = mapOf(page.id to PageWork.PROCESSING)
        settle()
        // Then its text is read again, the wheel in the panel of the text, not on the page
        val reworked = page.copy(processed = "page-gray.jpg")
        pages = listOf(reworked)
        work = mapOf(page.id to PageWork.READING)
        settle()
        nodes(activity).let { nodes ->
            assertEquals("the old text shown", 1, nodes.written("Ancien texte").size)
            assertEquals("a wheel in the panel", 1, nodes.tagged(PAGE_TEXT_WORKING_TAG).size)
            assertEquals("no wheel on the page", 0, nodes.tagged(PAGE_WORKING_TAG).size)
        }

        // Read: the page names its new text, whose file is not read yet
        pages = listOf(reworked.copy(text = PageTextRef("text-2.json")))
        work = emptyMap()
        settle()
        nodes(activity).let { nodes ->
            assertEquals(
                "the panel stays, the old text in it",
                1,
                nodes.written("Ancien texte").size,
            )
            assertEquals(
                "the panel didn't move",
                before,
                nodes.written(title).single().boundsInRoot,
            )
            assertEquals(
                "still the wheel in the panel",
                1,
                nodes.tagged(PAGE_TEXT_WORKING_TAG).size,
            )
        }

        // The file read: the new text, the wheel gone
        texts = mapOf("text-2.json" to read("Nouveau texte"))
        settle()
        nodes(activity).let { nodes ->
            assertEquals("the new text shown", 1, nodes.written("Nouveau texte").size)
            assertEquals("the old text gone", 0, nodes.written("Ancien texte").size)
            assertEquals("no more wheel", 0, nodes.tagged(PAGE_TEXT_WORKING_TAG).size)
        }
    }

    /** A page read for the first time has no panel yet: its wheel stays on the page. */
    @Test
    fun aPageReadForTheFirstTimeHasItsWheelOnThePage() {
        val activity = compose {
            DocumentPageViewer(
                listOf(page.copy(text = null)),
                emptyMap(),
                page.id,
                { null },
                actions,
                mapOf(page.id to PageWork.READING),
            )
        }
        settle()
        assertEquals(1, nodes(activity).tagged(PAGE_WORKING_TAG).size)
    }

    /**
     * A23 then A25 (asked by the user): a page opened shows the page and its text, without its
     * tools (left, right, crop, colour, delete), which are in the review; "Edit" is an icon of the
     * top bar, left of "share" (A25: it was a button under the page, with its label). "Edit" gives
     * the page shown, also an imported PDF (no "share" there: "Edit" is the last icon of the bar).
     */
    @Test
    fun aPageOpenedHasEditInItsTopBarLeftOfShare() {
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 2,
            )
        // An image of the page there: "share" is shown for it
        val image = java.io.File.createTempFile("page", ".jpg").apply { deleteOnExit() }
        val edited = mutableListOf<String>()
        var startOn by mutableStateOf(page.id)
        val activity = compose {
            key(startOn) {
                DocumentPageViewer(
                    listOf(page, pdf),
                    mapOf("text-1.json" to read("Texte de la page")),
                    startOn,
                    { if (it.id == page.id) image else null },
                    actions,
                    onEdit = { edited += it.id },
                )
            }
        }
        settle()
        val edit = context.getString(CommonsR.string.edit)
        val share = context.getString(CommonsR.string.share)
        val back = context.getString(CommonsR.string.back)
        val tools =
            listOf(
                R.string.rotate_left,
                R.string.rotate_right,
                R.string.crop_page,
                R.string.page_color,
                CommonsR.string.delete,
            )
        nodes(activity).let { nodes ->
            for (tool in tools) {
                assertEquals(
                    "no \"${context.getString(tool)}\" on the page opened",
                    0,
                    nodes.written(context.getString(tool)).size,
                )
            }
            assertEquals("no label \"$edit\" under the page", 0, nodes.written(edit).size)
            // Its text folded at first (A30)
            assertEquals(
                "the panel of the text",
                1,
                nodes.written(context.getString(R.string.recognized_text)).size,
            )
            assertEquals("the text folded", 0, nodes.written("Texte de la page").size)
            val editIcon = nodes.said(edit)
            val shareIcon = nodes.said(share)
            val backIcon = nodes.said(back)
            assertEquals(
                "\"$edit\" in the top bar, on the line of \"$share\"",
                shareIcon.boundsInRoot.center.y,
                editIcon.boundsInRoot.center.y,
                1f,
            )
            // Just left of it: the next button of the bar (48 dp a button)
            assertEquals(
                "\"$edit\" just left of \"$share\"",
                48f * context.resources.displayMetrics.density,
                shareIcon.boundsInRoot.center.x - editIcon.boundsInRoot.center.x,
                1f,
            )
            assertEquals(backIcon.boundsInRoot.center.y, editIcon.boundsInRoot.center.y, 1f)
        }
        clickOnIcon(activity, edit)
        assertEquals(listOf(page.id), edited)

        startOn = pdf.id
        settle()
        nodes(activity).let { nodes ->
            assertEquals("no \"$share\" for a PDF", 0, nodes.allSaid(share).size)
            assertEquals(
                nodes.said(back).boundsInRoot.center.y,
                nodes.said(edit).boundsInRoot.center.y,
                1f,
            )
        }
        clickOnIcon(activity, edit)
        assertEquals(listOf(page.id, pdf.id), edited)
    }

    /**
     * A27 (asked by the user: "enter the number of a page to go there, as the basic PDF viewers"):
     * touching the title of a page opened ("Page 1 of 5") asks for a number (the dialog of the
     * editor, given the page shown and the number of pages); the number given goes to that page of
     * the document, inside an imported PDF too, which scrolls to it.
     */
    @Test
    fun theTitleOfAPageOpenedGoesToAPageByItsNumber() {
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 3,
            )
        val last = page.copy(id = "last".padEnd(32, '0'), text = null)
        val asked = mutableListOf<Pair<Int, Int>>()
        var go: (Int) -> Unit = {}
        val jumping =
            object : PageViewerActions by actions {
                override fun goToPage(shown: Int, count: Int, onGo: (Int) -> Unit) {
                    asked += shown to count
                    go = onGo
                }
            }
        val activity = compose {
            DocumentPageViewer(listOf(page, pdf, last), emptyMap(), page.id, { null }, jumping)
        }
        settle()
        touchText(activity, context.getString(R.string.page_of, 1, 5))
        assertEquals(listOf(1 to 5), asked)

        // The third page of the document: the second of the PDF, said under its name (A30)
        go(3)
        settle()
        touchText(activity, context.getString(R.string.page_of, 3, 5))
        assertEquals("the page of the PDF shown", 3 to 5, asked.last())

        go(5)
        settle()
        touchText(activity, context.getString(R.string.page_of, 5, 5))
        assertEquals(5 to 5, asked.last())
    }

    /**
     * A29 of 21b, in a page opened of a document (an imported PDF of 12 pages): its page 12 drawn,
     * the column back at its top, then "Go to page" 12: page 12 shows at once, never asked again of
     * the system (slow on the Pixel 7, where the page stayed grey a moment).
     */
    @Test
    fun aPageOfAPdfDrawnBeforeShowsAtOnceWhenGoneToByItsNumber() {
        val file = File.createTempFile("doc", ".pdf").apply { writeText("%PDF-1.4") }
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 12,
            )
        val renderer = RedPdfPages()
        var go: (Int) -> Unit = {}
        val jumping =
            object : PageViewerActions by actions {
                override fun goToPage(shown: Int, count: Int, onGo: (Int) -> Unit) {
                    go = onGo
                }
            }
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(pdf),
                    emptyMap(),
                    pdf.id,
                    documentPageImages({ null }, { file }, renderer),
                    jumping,
                )
            }
            settle()
            fun scrollTo(index: Int) {
                nodes(activity)
                    .first {
                        it.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
                            it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
                    }
                    .config[SemanticsActions.ScrollToIndex]
                    .action!!
                    .invoke(index)
                settle()
            }
            scrollTo(11)
            assertEquals("page 12 drawn", 1, renderer.asked[11])
            scrollTo(0)

            touchText(activity, context.getString(R.string.page_of, 1, 12))
            go(12)
            settle()

            assertEquals("page 12 asked again of the system", 1, renderer.asked[11])
            val page12 =
                nodes(activity).first { node ->
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        ?.contains(context.getString(R.string.pdf_page, "contrat.pdf", 12)) == true
                }
            assertTrue(
                "page 12 shown at once",
                RedPdfPages.isRed(activity.window.decorView, page12),
            )
        } finally {
            renderer.release()
            file.delete()
        }
    }

    /** How many pixels of [activity] are red (one in a hundred looked at). */
    private fun redPixels(activity: ComponentActivity): Int {
        val view = activity.window.decorView
        val shown =
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(android.graphics.Canvas(it))
            }
        var red = 0
        for (y in 0 until shown.height step 10) {
            for (x in 0 until shown.width step 10) {
                val pixel = shown.getPixel(x, y)
                if (
                    android.graphics.Color.red(pixel) > 200 &&
                        android.graphics.Color.green(pixel) < 60 &&
                        android.graphics.Color.blue(pixel) < 60
                ) {
                    red++
                }
            }
        }
        return red
    }

    /**
     * A4 of 21f (the user, after C1 of 21e): a page changed by the synchronisation while the
     * document is open stayed grey with the icon of a PDF until the document was opened again. The
     * page comes before its file (the files of the pages follow the notes): drawn once its file is
     * there, an imported PDF as an image.
     */
    @Test
    fun aPageOfAPdfWhoseFileComesAfterItIsDrawnOnceTheFileIsThere() {
        val folder = kotlin.io.path.createTempDirectory("pages").toFile()
        val file = File(folder, "doc.pdf")
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 1,
            )
        val renderer = RedPdfPages()
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(pdf),
                    emptyMap(),
                    pdf.id,
                    documentPageImages({ null }, { file }, renderer),
                    actions,
                )
            }
            settle()
            assertEquals("drawn without its file", 0, redPixels(activity))

            // Its file received from the other device
            file.writeText("%PDF-1.4")
            settle()
            assertTrue("still grey once its file is there", redPixels(activity) > 1000)
        } finally {
            renderer.release()
            folder.deleteRecursively()
        }
    }

    /** A4 of 21f: the same for a page that is an image. */
    @Test
    fun aPageWhoseImageComesAfterItIsDrawnOnceTheImageIsThere() {
        val folder = kotlin.io.path.createTempDirectory("pages").toFile()
        val file = File(folder, "page-auto.jpg")
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(page),
                    emptyMap(),
                    page.id,
                    documentPageImages({ file }, { null }, RedPdfPages()),
                    actions,
                )
            }
            settle()
            assertEquals("drawn without its image", 0, redPixels(activity))

            // Its image received from the other device
            file.outputStream().use {
                Bitmap.createBitmap(210, 297, Bitmap.Config.ARGB_8888)
                    .apply { eraseColor(android.graphics.Color.RED) }
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            settle()
            assertTrue("still grey once its image is there", redPixels(activity) > 1000)
        } finally {
            folder.deleteRecursively()
        }
    }

    /**
     * A29 of 21b, on the Pixel 7, where only a page or two are kept as drawn (13 MB each): page 12
     * kept compressed only, "Go to page" 12 makes it ready before scrolling there, then it shows in
     * its first frame, not grey a moment.
     */
    @Test
    fun aPageKeptCompressedIsMadeReadyBeforeGoingToIt() {
        val file = File.createTempFile("doc", ".pdf").apply { writeText("%PDF-1.4") }
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 12,
            )
        val renderer = RedPdfPages()
        // Room for one page as drawn (100 × 141 × 4 bytes), the others compressed
        val cache = PdfPageCache(bitmapBytes = 60_000, compressedBytes = 4_000_000)
        val images = ShownPdfPages(documentPageImages({ null }, { file }, renderer, cache))
        var go: (Int) -> Unit = {}
        val jumping =
            object : PageViewerActions by actions {
                override fun goToPage(shown: Int, count: Int, onGo: (Int) -> Unit) {
                    go = onGo
                }
            }
        try {
            val activity = compose {
                DocumentPageViewer(listOf(pdf), emptyMap(), pdf.id, images, jumping)
            }
            settle()
            fun scrollTo(index: Int) {
                nodes(activity)
                    .first {
                        it.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
                            it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
                    }
                    .config[SemanticsActions.ScrollToIndex]
                    .action!!
                    .invoke(index)
                settle()
            }
            scrollTo(11)
            scrollTo(0)
            touchText(activity, context.getString(R.string.page_of, 1, 12))
            images.shown.clear()
            go(12)
            settle()

            assertEquals(
                "page 12 there as drawn when it comes on screen",
                11 to true,
                images.shown.first { it.first == 11 },
            )
            assertEquals("page 12 asked again of the system", 1, renderer.asked[11])
        } finally {
            renderer.release()
            file.delete()
        }
    }

    /**
     * A29 of 21b, its cause: the keyboard of "Go to page" going away moved the bottom of a page
     * opened at each frame of its animation, and each page of its PDF in view was drawn again for
     * each height, grey meanwhile. A page opened has nothing to type: a keyboard changes nothing.
     */
    @Test
    fun theKeyboardOfADialogOverAPageOpenedDrawsNoPageAgain() {
        val file = File.createTempFile("doc", ".pdf").apply { writeText("%PDF-1.4") }
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 3,
            )
        val renderer = RedPdfPages()
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(pdf),
                    emptyMap(),
                    pdf.id,
                    documentPageImages({ null }, { file }, renderer, PdfPageCache(1, 1)),
                    actions,
                )
            }
            settle()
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
                settle()
            }
            assertEquals("page 1 drawn again", 1, renderer.asked[0])
        } finally {
            renderer.release()
            file.delete()
        }
    }

    /** Touches the node that can be touched and shows [text] (in itself or in its children). */
    private fun touchText(activity: ComponentActivity, text: String) {
        fun SemanticsNode.shows(): Boolean =
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                children.any { it.shows() }
        val node =
            nodes(activity).lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.shows()
            } ?: throw AssertionError("nothing to touch shows \"$text\"")
        node.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    private fun List<SemanticsNode>.allSaid(description: String) = filter { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    private fun List<SemanticsNode>.said(description: String) =
        allSaid(description).singleOrNull()
            ?: throw AssertionError("one \"$description\": ${allSaid(description).size}")

    /** Touches the node that can be touched and is (or holds) the icon said [description]. */
    private fun clickOnIcon(activity: ComponentActivity, description: String) {
        fun SemanticsNode.says(): Boolean =
            config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) ==
                true || children.any { it.says() }
        val node =
            nodes(activity).lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.says()
            } ?: throw AssertionError("nothing to touch says \"$description\"")
        node.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    /** A long text read from a page: more lines than its panel shows. */
    private val longText = (1..40).joinToString("\n") { "Ligne $it" }

    /**
     * A30 of 21b (asked by the user: "by default the OCR panel should be folded, whatever the
     * device"): the panel of the text of a page opened shows its title only; touched, it unfolds
     * (the text, its languages and date); touched again, it folds. It stays as it was left when
     * another page is shown.
     */
    @Test
    fun theTextOfAPageOpenedIsFoldedAtFirst() {
        val second = page.copy(id = "second".padEnd(32, '0'), text = PageTextRef("text-2.json"))
        val activity = compose {
            DocumentPageViewer(
                listOf(page, second),
                mapOf("text-1.json" to read("Texte de la page"), "text-2.json" to read("Autre")),
                page.id,
                { null },
                actions,
            )
        }
        settle()
        val title = context.getString(R.string.recognized_text)
        nodes(activity).let { nodes ->
            assertEquals("the title of the panel", 1, nodes.written(title).size)
            assertEquals("its text folded", 0, nodes.written("Texte de la page").size)
        }
        touchText(activity, title)
        assertEquals("its text unfolded", 1, nodes(activity).written("Texte de la page").size)
        touchText(activity, title)
        assertEquals("folded again", 0, nodes(activity).written("Texte de la page").size)
    }

    /**
     * A32 of 21b (asked by the user: "put the copy button in the folded panel, it is too
     * conspicuous"): folded, the panel of the text of a page shows no "Copy"; unfolded, "Copy" is
     * in the panel, under its title (not beside it), and copies the text of the page.
     */
    @Test
    fun copyIsInTheTextOfAPageUnfoldedOnly() {
        val copied = mutableListOf<String>()
        val activity = compose {
            DocumentPageViewer(
                listOf(page),
                mapOf("text-1.json" to read("Texte de la page")),
                page.id,
                { null },
                object : PageViewerActions by actions {
                    override fun copy(text: String) {
                        copied += text
                    }
                },
            )
        }
        settle()
        val title = context.getString(R.string.recognized_text)
        val copy = context.getString(CommonsR.string.copy)
        assertEquals("no Copy while folded", 0, nodes(activity).written(copy).size)
        touchText(activity, title)
        // Laid out (the clock of Robolectric draws no frame by itself)
        descendants(activity.window.decorView)
            .filterIsInstance<ViewRootForTest>()
            .first()
            .measureAndLayoutForTest()
        nodes(activity).let { nodes ->
            val shown = nodes.written(copy)
            assertEquals("Copy unfolded", 1, shown.size)
            val header = nodes.written(title).single().boundsInWindow
            // Its place in the panel (unclipped: the panel may still be growing)
            val button = shown.single().positionInWindow
            assertTrue("Copy under the title: $header, $button", button.y >= header.bottom)
        }
        touchText(activity, copy)
        assertEquals(listOf("Texte de la page"), copied)
        touchText(activity, title)
        assertEquals("no Copy folded again", 0, nodes(activity).written(copy).size)
    }

    /** What Tesseract read on a page: [text], sure of the words [sure] of it, in their order. */
    private fun tesseract(text: String, sure: String = text) =
        PageTextFile(
            engine = "tesseract",
            languages = "fra",
            timestamp = 1_795_000_000_000,
            pages =
                listOf(
                    PageTextContent(
                        text = text,
                        words =
                            sure
                                .split(' ', '\n')
                                .filter { it.isNotEmpty() }
                                .map { PageWord(it, 0, 0, 1, 1) },
                    )
                ),
        )

    /** A page of an invoice, a line of garbage among its lines (Tesseract sure of it all). */
    private val invoice =
        "Facture n° 2026-118\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\nMontant TTC : 128,40 €"

    private val invoiceReadable = "Facture n° 2026-118\nMontant TTC : 128,40 €"

    /**
     * The text of a page opened shows its readable lines only, "1 unreadable line hidden" and "Show
     * all" under them; "Show all" shows every line as read, "Hide unreadable lines" hides them
     * again. "Copy" copies what is shown.
     */
    @Test
    fun theTextOfAPageShowsItsReadableLinesAndTheOthersOnDemand() {
        val copied = mutableListOf<String>()
        val activity = compose {
            DocumentPageViewer(
                listOf(page),
                mapOf("text-1.json" to tesseract(invoice)),
                page.id,
                { null },
                object : PageViewerActions by actions {
                    override fun copy(text: String) {
                        copied += text
                    }
                },
            )
        }
        settle()
        touchText(activity, context.getString(R.string.recognized_text))
        val hidden = context.resources.getQuantityString(R.plurals.unreadable_lines_hidden, 1, 1)
        val showAll = context.getString(R.string.show_all_lines)
        val hide = context.getString(R.string.hide_unreadable_lines)
        val copy = context.getString(CommonsR.string.copy)
        nodes(activity).let { nodes ->
            assertEquals("the readable lines", 1, nodes.written(invoiceReadable).size)
            assertEquals("not the garbage", 0, nodes.written(invoice).size)
            assertEquals("how many are hidden", 1, nodes.written(hidden).size)
        }
        touchText(activity, copy)
        touchText(activity, showAll)
        nodes(activity).let { nodes ->
            assertEquals("every line", 1, nodes.written(invoice).size)
            assertEquals("the way back", 1, nodes.written(hide).size)
            assertEquals("no count when all is shown", 0, nodes.written(hidden).size)
        }
        touchText(activity, copy)
        touchText(activity, hide)
        assertEquals("hidden again", 1, nodes(activity).written(invoiceReadable).size)
        assertEquals(listOf(invoiceReadable, invoice), copied)
    }

    /**
     * A page of garbage only (handwriting): "No readable line" and "Show all", not an empty panel;
     * nothing to copy until all is shown.
     */
    @Test
    fun aPageWithoutAReadableLineSaysSo() {
        val garbage = "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\n| | | | j"
        val activity = compose {
            DocumentPageViewer(
                listOf(page),
                mapOf("text-1.json" to tesseract(garbage, sure = "EDF | | | |")),
                page.id,
                { null },
                actions,
            )
        }
        settle()
        touchText(activity, context.getString(R.string.recognized_text))
        nodes(activity).let { nodes ->
            assertEquals(1, nodes.written(context.getString(R.string.no_readable_line)).size)
            assertEquals(0, nodes.written(garbage).size)
            assertEquals(0, nodes.written(context.getString(CommonsR.string.copy)).size)
        }
        touchText(activity, context.getString(R.string.show_all_lines))
        assertEquals(1, nodes(activity).written(garbage).size)
    }

    /**
     * A30 of 21b (asked by the user: "the scroll only works when the finger is on the text"): the
     * text of a page, unfolded, scrolls from anywhere in its panel: its title, and beside its short
     * lines.
     */
    @Test
    fun theWholePanelOfTheTextOfAPageScrollsIt() {
        val activity = compose {
            DocumentPageViewer(
                listOf(page),
                mapOf("text-1.json" to read(longText)),
                page.id,
                { null },
                actions,
            )
        }
        settle()
        val title = context.getString(R.string.recognized_text)
        // Unfolded (A30: folded at first; it was open before)
        if (nodes(activity).written(longText).isEmpty()) touchText(activity, title)
        fun scrolled() = textScroll(activity, longText).config[VerticalScrollAxisRange].value()
        val header = nodes(activity).written(title).single().boundsInWindow
        // On the title of the panel, upwards
        drag(activity, header.center.x, header.center.y, header.center.y - 300f)
        val afterTitle = scrolled()
        assertTrue("scrolled from its title: $afterTitle", afterTitle > 50f)

        // Beside the short lines of the text, near the end of the screen
        val width = activity.window.decorView.width.toFloat()
        val text = textScroll(activity, longText).boundsInWindow
        drag(activity, width - 40f, text.bottom - 20f, text.bottom - 220f)
        val beside = scrolled()
        assertTrue("scrolled beside the text: $afterTitle → $beside", beside > afterTitle + 50f)
    }

    /**
     * A30 of 21b, seen on the Pixel 7: the text of an imported PDF unfolded (then folded) changed
     * the height of its pages' column at each frame of the panel's animation, and its page in view
     * was drawn again for each one, grey meanwhile (as the keyboard of A29). Its pages are drawn
     * once.
     */
    @Test
    fun theTextOfAPdfUnfoldedDrawsNoPageAgain() {
        val file = File.createTempFile("doc", ".pdf").apply { writeText("%PDF-1.4") }
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 3,
                text = PageTextRef("pdf-text.json"),
            )
        val renderer = RedPdfPages()
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(pdf),
                    mapOf("pdf-text.json" to read(longText)),
                    pdf.id,
                    documentPageImages({ null }, { file }, renderer, PdfPageCache(1, 1)),
                    actions,
                )
            }
            settle()
            assertEquals("page 1 drawn", 1, renderer.asked[0])
            val title = context.getString(R.string.recognized_text)
            touchText(activity, title)
            // Laid out unfolded (Robolectric: at an input)
            val header = nodes(activity).written(title).single().boundsInWindow
            drag(activity, header.center.x, header.center.y, header.center.y - 100f)
            assertEquals("unfolded", 1, nodes(activity).written(longText).size)
            touchText(activity, title)
            val folded = nodes(activity).written(title).single().boundsInWindow
            drag(activity, folded.center.x, folded.center.y, folded.center.y - 100f)
            assertEquals("folded", 0, nodes(activity).written(longText).size)
            assertEquals("page 1 drawn again", 1, renderer.asked[0])
        } finally {
            renderer.release()
            file.delete()
        }
    }

    /** What scrolls the text [text] of a page in its panel. */
    private fun textScroll(activity: ComponentActivity, text: String): SemanticsNode {
        fun SemanticsNode.holds(): Boolean =
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                children.any { it.holds() }
        return nodes(activity).last { node ->
            node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                node.holds()
        }
    }

    /**
     * A30 of 21b (asked by the user: "a discreet scrollbar on the side of the viewer, as it is not
     * intuitive now, and the same for the OCR panel"): a thin thumb at the end of the pages of an
     * imported PDF opened, there before any scroll (it says there is more), and of the text of a
     * page unfolded.
     */
    @Test
    fun thePagesOfAPdfAndTheTextOfAPageHaveAScrollbar() {
        val file = File.createTempFile("doc", ".pdf").apply { writeText("%PDF-1.4") }
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 12,
            )
        val renderer = RedPdfPages()
        try {
            val activity = compose {
                DocumentPageViewer(
                    listOf(pdf),
                    emptyMap(),
                    pdf.id,
                    documentPageImages({ null }, { file }, renderer),
                    actions,
                )
            }
            settle()
            val pages =
                nodes(activity)
                    .first {
                        it.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
                            it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
                    }
                    .boundsInWindow
            val thumb = activity.window.decorView.scrollbarThumbPixels(pages)
            assertTrue("a thumb beside the pages of the PDF ($pages): $thumb", thumb > 0)
        } finally {
            renderer.release()
            file.delete()
        }

        val activity = compose {
            DocumentPageViewer(
                listOf(page),
                mapOf("text-1.json" to read(longText)),
                page.id,
                { null },
                actions,
            )
        }
        settle()
        val title = context.getString(R.string.recognized_text)
        touchText(activity, title)
        // Scrolled a little from its title: Robolectric lays out the panel unfolded (its size
        // animated) only at an input
        val header = nodes(activity).written(title).single().boundsInWindow
        drag(activity, header.center.x, header.center.y, header.center.y - 100f)
        val text = textScroll(activity, longText).boundsInWindow
        val thumb = activity.window.decorView.scrollbarThumbPixels(text)
        assertTrue("a thumb beside the text of the page ($text): $thumb", thumb > 0)
    }

    /**
     * A30 of 21b (asked by the user: "with a long name of PDF one sees only 'pa…' instead of 'Page
     * X of Y'"): on a PDF opened, its name is cut, never the page shown, said under it ("Page 1 of
     * 2").
     */
    @Test
    fun aLongNameOfAPdfNeverCutsThePageShown() {
        val name = "Rapport-annuel-de-la-copropriete-des-Tilleuls-2026-version-finale-signee.pdf"
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", name, "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 2,
            )
        val activity = compose {
            DocumentPageViewer(listOf(pdf), emptyMap(), pdf.id, { null }, actions)
        }
        settle()
        fun SemanticsNode.cut(): Boolean {
            val layouts = mutableListOf<TextLayoutResult>()
            config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            // Ellipsized, or wider than the place it was given
            return layouts.single().let {
                it.isLineEllipsized(0) ||
                    it.getLineEnd(0, visibleEnd = true) < it.layoutInput.text.length ||
                    it.multiParagraph.intrinsics.maxIntrinsicWidth > it.size.width + 1
            }
        }
        nodes(activity).let { nodes ->
            val shown = nodes.written(context.getString(R.string.page_of, 1, 2))
            assertEquals("\"Page 1 of 2\" in the title", 1, shown.size)
            assertTrue("\"Page 1 of 2\" whole", !shown.single().cut())
            assertTrue("the name cut", nodes.written(name).single().cut())
        }
    }

    /** A finger put at ([x], [fromY]) in the window, moved to [toY], then lifted. */
    private fun drag(activity: ComponentActivity, x: Float, fromY: Float, toY: Float) {
        val view = activity.window.decorView
        val down = SystemClock.uptimeMillis()
        var time = down
        fun send(action: Int, y: Float) {
            val event = MotionEvent.obtain(down, time, action, x, y, 0)
            view.dispatchTouchEvent(event)
            event.recycle()
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            time += 16
        }
        send(MotionEvent.ACTION_DOWN, fromY)
        for (step in 1..12) send(MotionEvent.ACTION_MOVE, fromY + (toY - fromY) * step / 12)
        // Held a moment before lifted: no fling
        repeat(6) { send(MotionEvent.ACTION_MOVE, toY) }
        send(MotionEvent.ACTION_UP, toY)
        settle()
    }

    /**
     * A20 (design M4 A, M5 D, M3 B): the tools of a page (left, right, crop, colour, delete) are
     * white, their icons in `ink`, never of the accent.
     */
    @Test
    fun theToolsOfAPageAreWhite() {
        val activity = compose { PageTools(page, actions) }
        val view = activity.window.decorView
        val shown =
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        fun count(color: Color): Int {
            val argb = color.toArgb()
            var count = 0
            for (y in 0 until shown.height) for (x in 0 until shown.width) {
                val pixel = shown.getPixel(x, y)
                val distance =
                    abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(argb)) +
                        abs(
                            android.graphics.Color.green(pixel) - android.graphics.Color.green(argb)
                        ) +
                        abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(argb))
                if (distance < 24) count++
            }
            return count
        }
        assertEquals("pixels of the accent in the tools", 0, count(accent))
        assertTrue("the icons drawn white", count(ink) > 0)
    }
}
