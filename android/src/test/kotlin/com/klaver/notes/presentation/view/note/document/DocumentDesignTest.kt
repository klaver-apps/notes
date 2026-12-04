package com.klaver.notes.presentation.view.note.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.commons.compose.theme.ardoise.ArdoiseColors
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.unstickComposeUiDispatchers
import java.io.File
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
 * The review of the pages (design M4 A), a page opened (M5 D) and the band of the editor (M5 B)
 * against the values of the design, as 21d found them apart (`21d-ecarts-android.md`, MA8, MA10 to
 * MA14): the stage of the page, the counter "2 / 3", the tile "+", the page chosen in the band, the
 * sheets of paper and the glyphs of the rotations.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentDesignTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** The colour of the paper of the pages of this test. */
        private const val PAPER = 0xFFFAF9F5.toInt()
    }

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val folder: File
        get() = File(context.cacheDir, "design-images").apply { mkdirs() }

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

    /** The colours of the theme (light), read in the composition. */
    private lateinit var colors: ArdoiseColors

    /** A page of paper: a title at its top, then lines of text. */
    private fun paper(name: String): File {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(PAPER)
            val paint = Paint().apply { color = android.graphics.Color.rgb(70, 70, 78) }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until 12) {
                val top = 100f + line * 28f
                drawRect(36f, top, 384f, top + 9f, paint)
            }
        }
        return File(folder, name).also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun page(id: String) =
        NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id.jpg", "", "image/jpeg"),
            processed = paper("$id.png").name,
            settings = PageSettings(),
        )

    private val pages by lazy { listOf(page("one"), page("two"), page("three")) }

    private val images = PageImages { page -> page.processed?.let { File(folder, it) } }

    private val actions =
        object : PageViewerActions {
            override fun close() = Unit

            override fun share(page: NotePage) = Unit

            override fun rotate(page: NotePage, clockwise: Boolean) = Unit

            override fun crop(page: NotePage) = Unit

            override fun setColorMode(page: NotePage, mode: PageColorMode?) = Unit

            override fun delete(page: NotePage) = Unit

            override fun copy(text: String) = Unit
        }

    private fun compose(dark: Boolean = false, content: @Composable () -> Unit): ComponentActivity {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            // The images of the pages are read at once (no other thread to wait for)
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(systemBars = false, dark = dark) {
                    colors = ArdoiseTheme.colors
                    content()
                }
            }
        }
        ShadowLooper.idleMainLooper()
        return activity
    }

    private fun review(): ComponentActivity = compose {
        ScanReview(
            title = "Bail de l’appartement",
            pages = pages,
            startPageId = pages[1].id,
            work = emptyMap(),
            images = images,
            actions = actions,
            onMove = { _, _ -> },
            onAdd = {},
            onScanAgain = {},
            onDone = {},
        )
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

    private fun List<SemanticsNode>.written(text: String) = first { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    private fun List<SemanticsNode>.said(description: String) = first { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
    }

    private fun drawn(activity: ComponentActivity): Bitmap {
        val view = activity.window.decorView
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
            view.draw(Canvas(it))
        }
    }

    private fun ComponentActivity.dp(value: Float) = value * resources.displayMetrics.density

    private fun distance(pixel: Int, color: Int): Int =
        abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) +
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) +
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color))

    private fun Bitmap.at(x: Float, y: Float): Int = getPixel(x.toInt(), y.toInt())

    private fun hex(pixel: Int) = "#%06x".format(pixel and 0xffffff)

    /**
     * MA10 (design M4 A, `.stage{background:var(--well)}`): the page of the review stands on the
     * background of the screen, not on a band of `surface`.
     */
    @Test
    fun theStageOfTheReviewIsTheBackgroundOfTheScreen() {
        val activity = review()
        val nodes = nodes(activity)
        val title = nodes.written("Bail de l’appartement").boundsInRoot
        val tools = nodes.written(context.getString(R.string.rotate_left)).boundsInRoot
        val shown = drawn(activity)
        val pixel = shown.at(activity.dp(4f), (title.bottom + tools.top) / 2)
        assertTrue(
            "the stage is ${hex(pixel)}, the background ${hex(colors.bg.toArgb())}",
            distance(pixel, colors.bg.toArgb()) < 6,
        )
    }

    /** MA10 (design M5 D, `.vstage`): the same for a page opened in the editor. */
    @Test
    fun theStageOfAPageOpenedIsTheBackgroundOfTheScreen() {
        val activity = compose {
            DocumentPageViewer(pages, emptyMap(), pages[1].id, images, actions)
        }
        val nodes = nodes(activity)
        val title = nodes.written(context.getString(R.string.page_of, 2, 3)).boundsInRoot
        // "Edit" in the place of the tools (A23 of 21b)
        val tools = nodes.written(context.getString(CommonsR.string.edit)).boundsInRoot
        val shown = drawn(activity)
        val pixel = shown.at(activity.dp(4f), (title.bottom + tools.top) / 2)
        assertTrue(
            "the stage is ${hex(pixel)}, the background ${hex(colors.bg.toArgb())}",
            distance(pixel, colors.bg.toArgb()) < 6,
        )
    }

    /**
     * MA11 (design M4 A, `.cntp`): "2 / 3" is white on a dark pill, laid on the top of the page,
     * not grey text on the background above it.
     */
    @Test
    fun theCounterOfTheReviewIsADarkPillOnThePage() {
        val activity = review()
        val counter = nodes(activity).written(context.getString(R.string.page_position, 2, 3))
        val bounds = counter.boundsInRoot
        val shown = drawn(activity)
        var dark = 0
        var white = 0
        var all = 0
        for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
            for (x in bounds.left.toInt() until bounds.right.toInt()) {
                val pixel = shown.getPixel(x, y)
                val red = android.graphics.Color.red(pixel)
                if (red < 110) dark++
                if (red > 235) white++
                all++
            }
        }
        assertTrue("dark pixels under \"2 / 3\": $dark of $all", dark > all / 2)
        assertTrue("\"2 / 3\" written white", white > 0)
        // On the top of the page: the paper is right under the pill
        val under = shown.at(bounds.center.x, bounds.bottom + activity.dp(12f))
        assertTrue(
            "the page under the pill: ${hex(under)}",
            distance(under, PAPER) < 12,
        )
    }

    /**
     * MA12 (design M4 A, `.addt`): the tile "+" of the band is outlined with dashes, on nothing
     * (the background shows through it).
     */
    @Test
    fun theTileToAddPagesIsDashed() {
        val activity = review()
        val tile = nodes(activity).said(context.getString(R.string.add_pages)).boundsInRoot
        val shown = drawn(activity)
        val inside = shown.at(tile.left + tile.width / 4, tile.top + tile.height / 4)
        assertTrue(
            "inside the tile ${hex(inside)}, the background ${hex(colors.bg.toArgb())}",
            distance(inside, colors.bg.toArgb()) < 6,
        )
        // The top edge, in its middle: dashes, so the background between them
        val y = tile.top + activity.dp(0.75f)
        var stroke = 0
        var gaps = 0
        for (x in
            (tile.left + tile.width * 0.2f).toInt() until
                (tile.right - tile.width * 0.2f).toInt()) {
            val pixel = shown.getPixel(x, y.toInt())
            if (distance(pixel, colors.bg.toArgb()) < 12) gaps++ else stroke++
        }
        assertTrue("the edge drawn: $stroke", stroke > 0)
        assertTrue("gaps between the dashes: $gaps", gaps > 0)
    }

    /**
     * MA13 (design M4 A, `.thstrip .t.sel .pg{outline:2.5px solid accent;outline-offset:2px}` and
     * `border-top:1px solid line`): the page chosen in the band is outlined a little away from it,
     * and a line runs above the band.
     */
    @Test
    fun theChosenPageOfTheBandIsOutlinedAwayFromItUnderALine() {
        val activity = review()
        val nodes = nodes(activity)
        val sheet = nodes.said(context.getString(R.string.page_number, 2)).boundsInRoot
        val shown = drawn(activity)
        val gap = shown.at(sheet.center.x, sheet.top - activity.dp(1f))
        assertTrue(
            "between the page and its outline ${hex(gap)}, the background expected",
            distance(gap, colors.bg.toArgb()) < 12,
        )
        val outline = shown.at(sheet.center.x, sheet.top - activity.dp(3f))
        assertTrue(
            "the outline ${hex(outline)}, the accent ${hex(colors.accent.toArgb())}",
            distance(outline, colors.accent.toArgb()) < 24,
        )
        // The line above the band: across the screen, between the tools and the pages
        val tools = nodes.written(context.getString(R.string.rotate_left)).boundsInRoot
        val line = colors.line.toArgb()
        val rows =
            (tools.bottom.toInt() until sheet.top.toInt()).filter { y ->
                distance(shown.getPixel(activity.dp(8f).toInt(), y), line) < 6 &&
                    distance(shown.getPixel(shown.width - activity.dp(8f).toInt(), y), line) < 6
            }
        assertTrue("no line of ${hex(line)} above the band", rows.isNotEmpty())
    }

    /**
     * MA14 (design M5 B, `.pg` and `.carousel>.pg{width:210px}` in a phone of 306): the pages of
     * the band of the editor are sheets of paper, square at the corners (1 px), about 69 % of the
     * width of the screen.
     */
    @Test
    fun thePagesOfTheEditorAreSheetsOfPaper() {
        val activity = compose {
            DocumentPagesHeader(
                pages = pages,
                work = emptyMap(),
                images = images,
                ink = documentInk(null),
                onOpen = {},
                onMove = { _, _ -> },
                onAddPages = {},
                onScan = {},
                onImport = {},
            )
        }
        val sheet = nodes(activity).said(context.getString(R.string.page_number, 1)).boundsInRoot
        val shown = drawn(activity)
        val corner = shown.at(sheet.left + activity.dp(1.5f), sheet.top + activity.dp(1.5f))
        assertTrue("the corner of the page ${hex(corner)}", distance(corner, PAPER) < 12)
        val width = shown.width.toFloat()
        val expected = minOf(width * 210 / 306, activity.dp(280f))
        assertEquals("the width of a page", expected, sheet.width, activity.dp(4f))
    }

    /**
     * MA8 (design M3 B, M4 A, M5 D: `rotate_90_degrees_ccw`, `rotate_90_degrees_cw`): the tools
     * "Left" and "Right" show a page turned a quarter, not an arrow in a circle.
     */
    @Test
    fun theRotationsAreTheGlyphsOfTheDesign() {
        fun target(alias: Int): String {
            val value = TypedValue()
            context.resources.getValue(alias, value, false)
            return context.resources.getResourceEntryName(
                if (value.type == TypedValue.TYPE_REFERENCE) value.data else alias
            )
        }
        assertEquals("ardoise_ic_rotate_90_degrees_ccw", target(R.drawable.rotate_left))
        assertEquals("ardoise_ic_rotate_90_degrees_cw", target(R.drawable.rotate_right))
    }

    /**
     * MA32 of 21d (design `.ptag`, `.pdfb`: `#b3261e`, white words, in both themes): the badge
     * "PDF" of a page stays red with white words in the dark theme, the danger of the light theme
     * (the page is always light), not the salmon of the dark one; as on the PC (MP5).
     */
    @Test
    @Config(qualifiers = "+night")
    fun theBadgePdfIsRedWithWhiteWordsInTheDarkTheme() {
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = com.klaver.notes.shared.model.NotePageKind.PDF,
                original = NoteFile("a.pdf", "a.pdf", "application/pdf"),
                pageCount = 2,
            )
        val activity =
            compose(dark = true) {
                DocumentPagesHeader(
                    pages = listOf(pdf),
                    work = emptyMap(),
                    images = images,
                    ink = documentInk(null),
                    onOpen = {},
                    onMove = { _, _ -> },
                    onAddPages = {},
                    onScan = {},
                    onImport = {},
                )
            }
        val badge =
            nodes(activity)
                .filter { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text == context.getString(R.string.document_pdf_badge)
                    } == true
                }
                .maxBy { it.boundsInRoot.top }
                .boundsInRoot
        val shown = drawn(activity)
        val light = lightDanger()
        var red = 0
        var salmon = 0
        var white = 0
        for (y in badge.top.toInt() until badge.bottom.toInt()) {
            for (x in badge.left.toInt() until badge.right.toInt()) {
                val pixel = shown.getPixel(x, y)
                if (distance(pixel, light.first) < 12) red++
                if (distance(pixel, colors.danger.toArgb()) < 12) salmon++
                if (distance(pixel, light.second) < 24) white++
            }
        }
        assertEquals("pixels of the danger of the dark theme in the badge", 0, salmon)
        assertTrue("the badge of ${hex(light.first)}", red > 0)
        assertTrue("words of ${hex(light.second)} in the badge", white > 0)
    }

    /** The danger of the light theme of Ardoise and its ink, read from the light resources. */
    private fun lightDanger(): Pair<Int, Int> {
        val configuration =
            android.content.res.Configuration(context.resources.configuration).apply {
                uiMode =
                    (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
        val light = context.createConfigurationContext(configuration)
        return light.getColor(com.klaver.commons.R.color.ardoise_danger) to
            light.getColor(com.klaver.commons.R.color.ardoise_on_danger)
    }
}
