package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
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
import androidx.compose.ui.semantics.getOrNull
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
            assertEquals("the text of the page", 1, nodes.written("Texte de la page").size)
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

        // The third page of the document: the second of the PDF
        go(3)
        settle()
        val range = context.getString(R.string.pdf_pages_range, "contrat.pdf", 2, 4)
        touchText(activity, range)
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

            touchText(activity, context.getString(R.string.pdf_pages_range, "contrat.pdf", 1, 12))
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
            touchText(activity, context.getString(R.string.pdf_pages_range, "contrat.pdf", 1, 12))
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
