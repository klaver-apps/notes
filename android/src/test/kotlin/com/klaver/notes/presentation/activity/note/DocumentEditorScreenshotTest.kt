package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.view.children
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.view.note.action.AddPagesBottomSheet
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Images of the editor of a document (sous-étape 09, design M5 B, M5 D, M5 E, M9, M10), in light
 * and in dark: a document without pages, a document with pages (an imported PDF and a page whose
 * text is to read again among them), a hidden document, a page opened, the sheet "Add pages".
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
class DocumentEditorScreenshotTest {

    companion object {
        private const val FOLDER = "DocumentEditorScreenshotTest"

        /** A page of an invoice, a line of garbage among its lines. */
        private const val INVOICE =
            "Facture n° 2026-118\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\nMontant TTC : 128,40 €"

        private const val INVOICE_READABLE = "Facture n° 2026-118\nMontant TTC : 128,40 €"

        /** A page of handwriting, as Tesseract read it on the Pixel 7. */
        private const val HANDWRITING =
            "| | | | j\nat Lidox jee | Ces (c) ~ — =\n+ | | = La De | | | | + + + + +"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val images
        get() = appContext.getCurrentImagesDirectory()!!

    private val files
        get() = appContext.getCurrentFilesDirectory()!!

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        koinOnThisApplication()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
    }

    @After
    fun tearDown() {
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    private val white = android.graphics.Color.rgb(250, 249, 245)
    private val ink = android.graphics.Color.rgb(70, 70, 78)

    /** A page of paper: a title at its top, then lines of text. */
    private fun paper(name: String, lines: Int = 16): String {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(white)
            val paint = Paint().apply { color = ink }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until lines) {
                val top = 100f + line * 28f
                drawRect(36f, top, if (line % 4 == 3) 220f else 384f, top + 9f, paint)
            }
        }
        File(images, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return name
    }

    private fun scanned(id: String) =
        NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id-original.png", "IMG_$id.jpg", "image/png"),
            processed = paper("$id.png"),
        )

    private fun pdf(pages: Int): NotePage {
        File(files, "contract.pdf").writeText("%PDF-1.7 test")
        return NotePage(
            id = "contract".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat-assurance.pdf", "application/pdf"),
            pageCount = pages,
        )
    }

    private fun ocr(text: String) =
        PageTextFile(
            engine = "test",
            languages = "fra",
            timestamp = 1_795_000_000_000,
            pages = listOf(PageTextContent(text = text)),
        )

    /** The document of the design (M5 B): a lease of two pages, then the PDF of the insurance. */
    private fun lease(hidden: Boolean = false): Long = runBlocking {
        val documents = DocumentPages(appContext, database)
        val first = scanned("lease1")
        val second = scanned("lease2")
        val contract = pdf(12)
        val id =
            documents.create(
                createBaseNote(
                        type = Type.DOCUMENT,
                        title = "Bail de l’appartement",
                        body =
                            "Signé le 3 octobre. Dépôt de garantie : 1 200 €, à récupérer à la sortie.",
                        labels = listOf("Maison"),
                    )
                    .copy(hidden = hidden, pages = listOf(first, second, contract))
            )
        documents.writeText(
            id,
            first.id,
            first.fingerprint,
            ocr(
                "Article 3 · Durée du bail. Le présent bail est consenti pour une durée de trois ans."
            ),
        )
        documents.writeText(id, second.id, second.fingerprint, ocr("Article 4 · Loyer."))
        documents.writeText(
            id,
            contract.id,
            contract.fingerprint,
            PageTextFile(
                engine = "pdf",
                pages =
                    List(12) {
                        PageTextContent("Conditions générales, page ${it + 1}", PageTextOrigin.PDF)
                    },
            ),
        )
        // The second page worked again on the computer: its text is to read again (D25, M10)
        val reworked = paper("lease2-cropped.png", lines = 12)
        documents.replaceProcessed(id, second.id, reworked, null)
        id
    }

    private fun idle() {
        repeat(6) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(80)
        }
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
    }

    private fun open(id: Long?, block: (ActivityScenario<EditDocumentActivity>) -> Unit) {
        val intent = Intent(context, EditDocumentActivity::class.java)
        if (id != null) intent.putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            // The texts of the pages are read on another thread: the image waits for them
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (true) {
                var read = false
                scenario.onActivity { activity ->
                    val names = activity.noteModel.shownPages.value.mapNotNull { it.text?.file }
                    read = activity.pageTexts.value.keys.containsAll(names)
                }
                if (read || System.nanoTime() > deadline) break
                idle()
            }
            idle()
            block(scenario)
        }
    }

    private fun empty(name: String) =
        open(null) { onView(isRoot()).captureRoboImage("$FOLDER/$name.png") }

    @Test fun emptyLight() = empty("00_empty_light")

    @Test @Config(qualifiers = "+night") fun emptyDark() = empty("01_empty_dark")

    private fun withPages(name: String) =
        open(lease()) { onView(isRoot()).captureRoboImage("$FOLDER/$name.png") }

    @Test fun pagesLight() = withPages("02_pages_light")

    @Test @Config(qualifiers = "+night") fun pagesDark() = withPages("03_pages_dark")

    private fun hidden(name: String) =
        open(lease(hidden = true)) { scenario ->
            scenario.onActivity { assertEquals(true, it.noteModel.hidden) }
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
        }

    @Test fun hiddenLight() = hidden("04_hidden_light")

    @Test @Config(qualifiers = "+night") fun hiddenDark() = hidden("05_hidden_dark")

    private fun pageOpen(name: String) =
        open(lease()) { scenario ->
            scenario.onActivity { it.openPage(it.noteModel.shownPages.value.first().id) }
            idle()
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
        }

    @Test fun pageOpenLight() = pageOpen("06_page_open_light")

    @Test @Config(qualifiers = "+night") fun pageOpenDark() = pageOpen("07_page_open_dark")

    /**
     * A30 of 21b: the imported PDF opened (its name, the page shown under it, a scrollbar beside
     * its pages), its text unfolded (folded at first), with its scrollbar.
     */
    private fun pageTextUnfolded(name: String) =
        open(lease()) { scenario ->
            scenario.onActivity { it.openPage(it.noteModel.shownPages.value.last().id) }
            idle()
            idle()
            scenario.onActivity { touchText(it, it.getString(R.string.text_of_pdf)) }
            idle()
            scenario.onActivity { activity ->
                descendantsOf(activity.window.decorView)
                    .filterIsInstance<ViewRootForTest>()
                    .forEach { it.measureAndLayoutForTest() }
            }
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
        }

    @Test fun pageTextUnfoldedLight() = pageTextUnfolded("13_page_text_unfolded_light")

    @Test
    @Config(qualifiers = "+night")
    fun pageTextUnfoldedDark() = pageTextUnfolded("14_page_text_unfolded_dark")

    /**
     * A document of an invoice (a line of garbage among its lines) and of a page of handwriting
     * (garbage only), as Tesseract read them: the words it was sure of with each text.
     */
    private fun invoiceAndNotes(): Long = runBlocking {
        val documents = DocumentPages(appContext, database)
        val invoice = scanned("invoice")
        val notes = scanned("notes")
        val id =
            documents.create(
                createBaseNote(type = Type.DOCUMENT, title = "Facture EDF")
                    .copy(pages = listOf(invoice, notes))
            )
        fun read(text: String, sure: String) =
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
        documents.writeText(
            id,
            invoice.id,
            invoice.fingerprint,
            read(INVOICE, sure = INVOICE),
        )
        documents.writeText(id, notes.id, notes.fingerprint, read(HANDWRITING, sure = "| | | |"))
        id
    }

    /**
     * The text read from the pages, unfolded: the readable lines of the invoice, the page of
     * handwriting left out, "4 unreadable lines hidden" and "Show all" under them; "Show all" shows
     * every line, under the number of every page.
     */
    private fun recognizedTextHiddenLines(name: String) =
        open(invoiceAndNotes()) { scenario ->
            scenario.onActivity { it.recognizedTextUnfolded.value = true }
            idle()
            scenario.onActivity { activity ->
                // At the end, where the text read from the pages is
                activity.findViewById<ViewGroup>(R.id.ScrollView).apply {
                    scrollTo(0, getChildAt(0).height)
                }
            }
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                assertEquals(1, activity.written(INVOICE_READABLE))
                assertEquals(0, activity.written(INVOICE))
                assertEquals(0, activity.written(activity.getString(R.string.page_number, 2)))
                val hidden =
                    activity.resources.getQuantityString(R.plurals.unreadable_lines_hidden, 4, 4)
                assertEquals(1, activity.written(hidden))
                touchText(activity, activity.getString(R.string.show_all_lines))
            }
            idle()
            scenario.onActivity { activity ->
                assertEquals(1, activity.written(INVOICE))
                assertEquals(1, activity.written(HANDWRITING))
                assertEquals(1, activity.written(activity.getString(R.string.page_number, 2)))
                assertEquals(
                    1,
                    activity.written(activity.getString(R.string.hide_unreadable_lines)),
                )
            }
        }

    @Test
    fun recognizedTextHiddenLinesLight() =
        recognizedTextHiddenLines("15_recognized_text_hidden_lines_light")

    @Test
    @Config(qualifiers = "+night")
    fun recognizedTextHiddenLinesDark() =
        recognizedTextHiddenLines("16_recognized_text_hidden_lines_dark")

    /** The page of the invoice opened, its text unfolded: its readable lines, "Show all". */
    private fun pageTextHiddenLines(name: String) =
        open(invoiceAndNotes()) { scenario ->
            scenario.onActivity { it.openPage(it.noteModel.shownPages.value.first().id) }
            idle()
            idle()
            scenario.onActivity { touchText(it, it.getString(R.string.recognized_text)) }
            idle()
            scenario.onActivity { activity ->
                descendantsOf(activity.window.decorView)
                    .filterIsInstance<ViewRootForTest>()
                    .forEach { it.measureAndLayoutForTest() }
            }
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                assertEquals(1, activity.written(INVOICE_READABLE))
                assertEquals(0, activity.written(INVOICE))
            }
        }

    @Test fun pageTextHiddenLinesLight() = pageTextHiddenLines("17_page_text_hidden_lines_light")

    @Test
    @Config(qualifiers = "+night")
    fun pageTextHiddenLinesDark() = pageTextHiddenLines("18_page_text_hidden_lines_dark")

    /** How many nodes of Compose show [text]. */
    private fun Activity.written(text: String): Int {
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        return descendantsOf(window.decorView)
            .filterIsInstance<ViewRootForTest>()
            .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
            .count { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
            }
    }

    private fun descendantsOf(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendantsOf(it) } else emptySequence()

    /** Touches the node of Compose that can be touched and shows [text] (in it or its children). */
    private fun touchText(activity: Activity, text: String) {
        fun descendants(view: View): Sequence<View> =
            sequenceOf(view) +
                if (view is ViewGroup) view.children.flatMap { descendants(it) }
                else emptySequence()
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        fun SemanticsNode.shows(): Boolean =
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                children.any { it.shows() }
        val node =
            descendants(activity.window.decorView)
                .filterIsInstance<ViewRootForTest>()
                .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
                .lastOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null && it.shows() }
                ?: throw AssertionError("nothing to touch shows \"$text\"")
        node.config[SemanticsActions.OnClick].action!!.invoke()
    }

    /**
     * A10 of 21b (Q2 answered): a page in landscape is shown whole in the band of the editor, with
     * margins, as in the review; it was cut in the middle of the page (its edges never seen).
     */
    @Test
    fun aPageInLandscapeIsWholeInTheBand() {
        val bitmap = Bitmap.createBitmap(594, 420, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(white)
            drawRect(0f, 0f, 40f, 420f, Paint().apply { color = android.graphics.Color.RED })
            drawRect(554f, 0f, 594f, 420f, Paint().apply { color = android.graphics.Color.BLUE })
        }
        File(images, "landscape.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val page =
            NotePage(
                id = "landscape".padEnd(32, '0'),
                original = NoteFile("landscape-original.png", "facture.png", "image/png"),
                processed = "landscape.png",
            )
        val id = runBlocking {
            DocumentPages(appContext, database)
                .create(
                    createBaseNote(type = Type.DOCUMENT, title = "Facture")
                        .copy(pages = listOf(page))
                )
        }
        open(id) { scenario ->
            scenario.onActivity { activity ->
                val shown = activity.window.decorView.drawn()
                fun seen(red: Boolean) =
                    (0 until shown.height step 2).any { y ->
                        (0 until shown.width step 2).any { x ->
                            val pixel = shown.getPixel(x, y)
                            val r = android.graphics.Color.red(pixel)
                            val b = android.graphics.Color.blue(pixel)
                            val g = android.graphics.Color.green(pixel)
                            if (red) r > 200 && g < 60 && b < 60 else b > 200 && r < 60 && g < 60
                        }
                    }
                assertEquals("left edge of the page shown", true, seen(red = true))
                assertEquals("right edge of the page shown", true, seen(red = false))
            }
            onView(isRoot()).captureRoboImage("$FOLDER/12_landscape_page_light.png")
        }
    }

    /**
     * A2 of 21b: the search of the bar in the text read from the pages, unfolded, its first result
     * selected (the second one lighter).
     */
    private fun searchInPages(name: String) =
        open(lease()) { scenario ->
            scenario.onActivity { activity ->
                activity.startSearch()
                activity
                    .findViewById<android.widget.EditText>(com.klaver.notes.R.id.EnterSearchKeyword)
                    .setText("bail")
            }
            idle()
            scenario.onActivity { it.hideKeyboardForCapture() }
            idle()
            idle()
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
        }

    private fun EditDocumentActivity.hideKeyboardForCapture() {
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            .hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    @Test fun searchInPagesLight() = searchInPages("10_search_in_pages_light")

    @Test
    @Config(qualifiers = "+night")
    fun searchInPagesDark() = searchInPages("11_search_in_pages_dark")

    /**
     * A1 of 21b: a page opened and zoomed (a double touch) covered the title and the arrow of the
     * bar above it: it stays in its place, under the bar.
     */
    @Test
    @Config(qualifiers = "+night")
    fun aZoomedPageStaysUnderTheBar() =
        open(lease()) { scenario ->
            scenario.onActivity { it.openPage(it.noteModel.shownPages.value.first().id) }
            idle()
            idle()
            var before: Bitmap? = null
            scenario.onActivity { before = it.window.decorView.drawn() }
            scenario.onActivity { activity ->
                val decor = activity.window.decorView
                val density = activity.resources.displayMetrics.density
                // In the page: under the bar and the margin of the page
                doubleTap(decor, decor.width / 2f, 64 * density + 200 * density)
            }
            idle()
            idle()
            scenario.onActivity { activity ->
                val after = activity.window.decorView.drawn()
                val density = activity.resources.displayMetrics.density
                // The bar: the window insets, then the 64 dp of the bar, less a margin
                val barBottom = (56 * density).toInt()
                val changed =
                    (0 until barBottom).sumOf { y ->
                        (0 until after.width).count { x ->
                            after.getPixel(x, y) != before!!.getPixel(x, y)
                        }
                    }
                assertEquals("pixels of the bar changed by the zoom", 0, changed)
                // The page was zoomed: the place of the page changed
                val page =
                    (barBottom + 40 * density).toInt() until (barBottom + 400 * density).toInt()
                assert(
                    page.any { y ->
                        after.getPixel(after.width / 4, y) != before!!.getPixel(after.width / 4, y)
                    }
                ) {
                    "the page was not zoomed"
                }
            }
        }

    private fun android.view.View.drawn(): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /**
     * Two touches at ([x], [y]), as a finger: 100 ms apart (more than the least of a double tap).
     */
    private fun doubleTap(view: android.view.View, x: Float, y: Float) {
        val start = android.os.SystemClock.uptimeMillis()
        for (tap in 0..1) {
            val down = start + tap * 150L
            listOf(
                    android.view.MotionEvent.ACTION_DOWN to down,
                    android.view.MotionEvent.ACTION_UP to down + 50,
                )
                .forEach { (action, time) ->
                    val event = android.view.MotionEvent.obtain(down, time, action, x, y, 0)
                    view.dispatchTouchEvent(event)
                    event.recycle()
                }
        }
    }

    private fun addPagesSheet(name: String) =
        open(lease()) { scenario ->
            scenario.onActivity { it.openAddBottomSheet() }
            idle()
            scenario.onActivity {
                assert(it.supportFragmentManager.findFragmentByTag(AddPagesBottomSheet.TAG) != null)
            }
            captureScreenRoboImage("$FOLDER/$name.png")
        }

    @Test fun addPagesLight() = addPagesSheet("08_add_pages_light")

    @Test @Config(qualifiers = "+night") fun addPagesDark() = addPagesSheet("09_add_pages_dark")
}
