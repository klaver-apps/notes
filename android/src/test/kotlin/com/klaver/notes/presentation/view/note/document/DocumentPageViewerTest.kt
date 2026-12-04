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
     * A23 (asked by the user): a page opened shows the page and its text, and "Edit" in the place
     * of its tools (left, right, crop, colour, delete), which are in the review. "Edit" gives the
     * page shown, also an imported PDF.
     */
    @Test
    fun aPageOpenedHasEditInThePlaceOfItsTools() {
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                original = NoteFile("doc.pdf", "contrat.pdf", "application/pdf"),
                kind = NotePageKind.PDF,
                pageCount = 2,
            )
        val edited = mutableListOf<String>()
        var startOn by mutableStateOf(page.id)
        val activity = compose {
            key(startOn) {
                DocumentPageViewer(
                    listOf(page, pdf),
                    mapOf("text-1.json" to read("Texte de la page")),
                    startOn,
                    { null },
                    actions,
                    onEdit = { edited += it.id },
                )
            }
        }
        settle()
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
            assertEquals("the text of the page", 1, nodes.written("Texte de la page").size)
        }
        clickOn(activity, context.getString(CommonsR.string.edit))
        assertEquals(listOf(page.id), edited)

        startOn = pdf.id
        settle()
        clickOn(activity, context.getString(CommonsR.string.edit))
        assertEquals(listOf(page.id, pdf.id), edited)
    }

    /** Touches the node that can be touched and shows [text]. */
    private fun clickOn(activity: ComponentActivity, text: String) {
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
