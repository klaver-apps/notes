package com.klaver.notes.presentation.activity.main

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.TransitionDrawable
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bumptech.glide.Glide
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Color
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.toColorString
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.activity.note.DocumentImportScreenshotTest
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.activity.note.EditDocumentActivity
import com.klaver.notes.presentation.activity.note.EditNoteActivity
import com.klaver.notes.presentation.view.main.DocumentCardTexts
import com.klaver.notes.presentation.view.main.NewDocumentBottomSheet
import com.klaver.notes.presentation.view.misc.highlightableview.HighlightSpan
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
 * The tab Documents of the overview (sous-étape 08, design M1 and M11): its segment and its
 * preference, the cards of the documents (top of the first page, number of pages, "PDF", text read
 * from the pages), the search by the text of a page, the hidden documents only in their screen, and
 * the sheet "New document".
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
class DocumentsTabTest {

    companion object {
        private const val FOLDER = "DocumentsTabTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /**
     * The application the screens read their files with: Koin keeps the one of the first test of
     * the JVM (NotesApplication starts it once), and each test has a folder of its own.
     */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val images
        get() = appContext.getCurrentImagesDirectory()

    private val files
        get() = appContext.getCurrentFilesDirectory()

    /**
     * Glide is a singleton: from one test to the next it would post the pages it loaded to the main
     * thread of the test before.
     */
    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        Glide.tearDown()
        // The first page of an imported PDF on its card (sous-étape 13): PdfRenderer has no
        // natives on the JVM, a fake draws the page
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
        Glide.tearDown()
        loadKoinModules(scanModule)
        runBlocking(Dispatchers.IO) {
            database.clearAllTables()
            preferences.overviewTab.save(Type.NOTE.name)
            preferences.hiddenOverviewTab.save(Type.NOTE.name)
            preferences.notesView.save(NotesView.LIST)
        }
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        DocumentCardTexts.clear()
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
    }

    // ---------------------------------------------------------------------------------------
    // Data
    // ---------------------------------------------------------------------------------------

    /** A page of paper: a title at its top, then lines of text, drawn into the images. */
    private fun paper(name: String, paper: Int, ink: Int, lines: Int = 14): String {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(paper)
            val paint = Paint().apply { color = ink }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until lines) {
                val top = 100f + line * 32f
                drawRect(36f, top, if (line % 4 == 3) 220f else 384f, top + 10f, paint)
            }
        }
        File(images, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return name
    }

    private fun imagePage(id: String, processed: String) =
        NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id-original.png", "IMG_$id.jpg", "image/png"),
            processed = processed,
        )

    private fun pdfPage(id: String, pages: Int): NotePage {
        File(files, "$id.pdf").writeText("%PDF-1.7 test")
        return NotePage(
            id = id.padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("$id.pdf", "contrat-assurance.pdf", "application/pdf"),
            pageCount = pages,
        )
    }

    private fun note(
        title: String,
        body: String = "",
        labels: List<String> = emptyList(),
        color: String = BaseNote.COLOR_DEFAULT,
        hidden: Boolean = false,
        pinned: Boolean = false,
    ) =
        createBaseNote(
                type = Type.DOCUMENT,
                title = title,
                body = body,
                labels = labels,
                color = color,
                pinned = pinned,
            )
            .copy(hidden = hidden)

    /** A document of [pages], the text of each page in [texts] read by the "OCR". */
    private fun document(
        note: BaseNote,
        pages: List<NotePage>,
        texts: Map<NotePage, List<String>> = emptyMap(),
    ): Long = runBlocking {
        val documents = DocumentPages(appContext, database)
        val id = documents.create(note.copy(pages = pages))
        texts.forEach { (page, text) ->
            documents.writeText(
                id,
                page.id,
                page.fingerprint,
                PageTextFile(engine = "test", pages = text.map { PageTextContent(text = it) }),
            )
        }
        id
    }

    private val white = android.graphics.Color.rgb(250, 249, 245)
    private val ink = android.graphics.Color.rgb(70, 70, 78)

    /** The documents of the design (M1), a note, a list and a hidden document. */
    private fun sample() {
        val lease = imagePage("lease", paper("lease.png", white, ink))
        document(
            note(
                "Bail de l’appartement",
                body = "Signé le 3 octobre. Dépôt de garantie : 1 200 €.",
                labels = listOf("Maison"),
                pinned = true,
            ),
            listOf(lease),
        )
        val invoice1 =
            imagePage(
                "invoice1",
                paper("invoice1.png", android.graphics.Color.rgb(255, 253, 240), ink, lines = 9),
            )
        val invoice2 = imagePage("invoice2", paper("invoice2.png", white, ink))
        document(
            note("Facture EDF · mars", labels = listOf("Factures")),
            listOf(invoice1, invoice2),
            mapOf(
                invoice1 to
                    listOf("EDF Électricité · Facture n° 2026-03-1187 · à payer avant le 30 mars")
            ),
        )
        val contract = pdfPage("contract", 12)
        document(
            note("Contrat d’assurance", labels = listOf("Maison")),
            listOf(contract),
            mapOf(
                contract to
                    listOf(
                        "Conditions générales. Article 1 : objet du contrat. Le présent contrat garantit…"
                    ) + List(11) { "" }
            ),
        )
        val health = (1..3).map { imagePage("health$it", paper("health$it.png", white, ink)) }
        document(
            note(
                "Carnet de santé de Moka",
                body = "Vaccin typhus-coryza fait le 12 mars, rappel dans un an.",
                color = Color.SAGE.toColorString(),
            ),
            health,
        )
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    listOf(
                        createBaseNote(title = "Courses", body = "Pain, lait"),
                        createBaseNote(
                            type = Type.LIST,
                            title = "Valise",
                            items = listOf(createListItem("Passeport")),
                        ),
                    )
                )
        }
        val statement = imagePage("statement", paper("statement.png", white, ink))
        document(
            note("Relevé bancaire", hidden = true),
            listOf(statement),
            mapOf(statement to listOf("Relevé de compte n° 0042 · solde créditeur")),
        )
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private fun descendants(view: View): List<View> =
        listOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) }.toList()
            else emptyList()

    /**
     * The texts shown on the screen: the pages of the overview not displayed are left out, the
     * cards of the displayed list are taken whole (a card at the bottom of the screen too).
     */
    private fun MainActivity.shownTexts(): List<String> =
        shownDescendants(window.decorView).filterIsInstance<TextView>().map { it.text.toString() }

    private fun shownDescendants(view: View): List<View> {
        if (!view.isShown) return emptyList()
        if (view is RecyclerView && !view.globalVisibleRect()) return emptyList()
        return listOf(view) +
            if (view is ViewGroup) view.children.flatMap { shownDescendants(it) }.toList()
            else emptyList()
    }

    private fun View.globalVisibleRect() = getGlobalVisibleRect(android.graphics.Rect())

    /** The pages of the cards and the text read from them come from other threads. */
    private fun settle(scenario: ActivityScenario<MainActivity>, done: (MainActivity) -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            ShadowLooper.idleMainLooper()
            var ok = false
            scenario.onActivity { ok = done(it) }
            if (ok) break
            if (System.nanoTime() > deadline) {
                var state = ""
                scenario.onActivity { activity ->
                    val pages =
                        descendants(activity.window.decorView)
                            .filterIsInstance<ImageView>()
                            .filter { it.id == R.id.ImageView && it.isShown }
                    state = "pages ${pages.map { it.drawable }}, texts ${activity.shownTexts()}"
                }
                throw AssertionError("not settled: $state")
            }
            Thread.sleep(20)
        }
        // The cross-fade of the pages starts when they are first drawn
        scenario.onActivity { activity ->
            val root = activity.window.decorView
            root.draw(Canvas(Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)))
        }
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    /**
     * Whether the cards of the displayed page show [count] images of pages: a bitmap given by
     * Glide, or its cross-fade to one. Not any drawable: the empty screen of a tab (fragment_notes)
     * has an icon of the same id, shown with its vector, that let a capture of the hidden notes be
     * taken before Glide gave the page (slower in the whole suite).
     */
    private fun MainActivity.pagesShown(count: Int) =
        descendants(window.decorView).filterIsInstance<ImageView>().count {
            it.id == R.id.ImageView && it.isShown && it.drawable.isPage()
        } >= count

    private fun Drawable?.isPage(): Boolean =
        when (this) {
            is BitmapDrawable -> true
            is TransitionDrawable -> numberOfLayers > 1 && getDrawable(1) is BitmapDrawable
            else -> false
        }

    private fun MainActivity.segment(id: Int) = findViewById<MaterialButton>(id)

    // ---------------------------------------------------------------------------------------
    // Tests
    // ---------------------------------------------------------------------------------------

    private fun documentsTab(name: String) {
        sample()
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(NotesView.GRID)
            // The value of before the documents is still read
            preferences.overviewTab.save(Type.LIST.name)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertTrue(activity.segment(R.id.OverviewTabLists).isChecked)
                activity.segment(R.id.OverviewTabDocuments).performClick()
            }
            settle(scenario) { it.pagesShown(4) && "EDF" in it.shownTexts().joinToString() }
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                assertTrue(activity.segment(R.id.OverviewTabDocuments).isChecked)
                val texts = activity.shownTexts()
                assertTrue(texts.toString(), "Documents  4" in texts)
                assertTrue("Facture EDF · mars" in texts)
                // The text read from the page of a document without text of its own
                assertTrue(texts.any { it.startsWith("EDF Électricité") })
                // Pages, the pages of the PDF count each
                assertTrue(texts.containsAll(listOf("1", "2", "12", "3", "PDF")))
                assertFalse("Courses" in texts)
                assertFalse("Valise" in texts)
                assertFalse("Relevé bancaire" in texts)
                // The button of the tab
                assertEquals(
                    context.getString(R.string.new_document),
                    activity.findViewById<TextView>(R.id.TakeNote).text.toString(),
                )
            }
        }
        assertEquals(Type.DOCUMENT.name, preferences.overviewTab.value)
    }

    @Test fun documentsTabLight() = documentsTab("00_documents_light")

    @Test @Config(qualifiers = "+night") fun documentsTabDark() = documentsTab("01_documents_dark")

    @Test
    fun `the tab saved is opened again, an unknown value opens the notes`() {
        runBlocking(Dispatchers.IO) { preferences.overviewTab.save(Type.DOCUMENT.name) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertTrue(activity.segment(R.id.OverviewTabDocuments).isChecked)
                activity.segment(R.id.OverviewTabNotes).performClick()
            }
            ShadowLooper.idleMainLooper()
        }
        assertEquals(Type.NOTE.name, preferences.overviewTab.value)
        runBlocking(Dispatchers.IO) { preferences.overviewTab.save("SCAN") }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertTrue(activity.segment(R.id.OverviewTabNotes).isChecked)
                val group = activity.findViewById<MaterialButtonToggleGroup>(R.id.OverviewTabs)
                assertEquals(3, group.childCount)
            }
        }
    }

    /**
     * Design M11 1: the hidden notes have their tab Documents, the hidden document is only there.
     * Its own tab is kept apart from the one of the overview.
     */
    private fun hiddenDocuments(name: String) {
        sample()
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(NotesView.GRID)
            preferences.overviewTab.save(Type.DOCUMENT.name)
            preferences.hiddenOverviewTab.save(Type.DOCUMENT.name)
        }
        // Never in the overview, not even in its tab Documents
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle(scenario) { it.pagesShown(3) }
            scenario.onActivity { assertFalse("Relevé bancaire" in it.shownTexts()) }
        }
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Hidden)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            settle(scenario) {
                it.pagesShown(1) &&
                    "Relevé bancaire" in it.shownTexts() &&
                    it.shownTexts().any { text -> text.startsWith("Relevé de compte") }
            }
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                val texts = activity.shownTexts()
                assertTrue(texts.toString(), "Documents  1" in texts)
                assertFalse("Facture EDF · mars" in texts)
            }
        }
        assertEquals(Type.DOCUMENT.name, preferences.hiddenOverviewTab.value)
    }

    @Test fun hiddenDocumentsLight() = hiddenDocuments("02_hidden_light")

    @Test
    @Config(qualifiers = "+night")
    fun hiddenDocumentsDark() = hiddenDocuments("03_hidden_dark")

    /** The search finds a document by the text read from its pages, and shows where. */
    private fun search(name: String) {
        sample()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.EnterSearchKeyword).performClick()
            }
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("1187")
            }
            settle(scenario) { activity ->
                activity.pagesShown(1) &&
                    activity.shownTexts().any { "1187" in it && it.startsWith("EDF") }
            }
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                val texts = activity.shownTexts()
                assertTrue("Facture EDF · mars" in texts)
                assertFalse("Bail de l’appartement" in texts)
            }
            // The text of the page of a hidden document never brings it out of the hidden notes
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("0042")
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (System.nanoTime() < deadline) {
                ShadowLooper.idleMainLooper()
                Thread.sleep(20)
            }
            scenario.onActivity { activity ->
                assertFalse("Relevé bancaire" in activity.shownTexts())
            }
        }
    }

    @Test fun searchLight() = search("04_search_light")

    @Test @Config(qualifiers = "+night") fun searchDark() = search("05_search_dark")

    /** The words highlighted on the cards shown. */
    private fun MainActivity.highlightedWords(): List<String> =
        shownDescendants(window.decorView).filterIsInstance<TextView>().flatMap { view ->
            val text = view.text as? android.text.Spanned ?: return@flatMap emptyList()
            text.getSpans(0, text.length, HighlightSpan::class.java).map {
                text.subSequence(text.getSpanStart(it), text.getSpanEnd(it)).toString()
            }
        }

    /**
     * 21b, A12: the search opens on all the notes, the card of a document without title nor text
     * showing the start of its first page; the word typed then is only on its pages. The card, kept
     * by the list, shows the page that holds it, word highlighted.
     */
    @Test
    fun `the card of a document without title nor text found by a word of a page shows it highlighted`() {
        val first = imagePage("first", paper("first.png", white, ink))
        val last = imagePage("last", paper("last.png", white, ink))
        document(
            note(""),
            listOf(first, last),
            mapOf(
                first to listOf("Facture d’électricité · relevé de mars · Pamplemousse"),
                last to listOf("Quittance de loyer · Montant 640 euros"),
            ),
        )
        runBlocking(Dispatchers.IO) {
            database.getBaseNoteDao().insert(createBaseNote(title = "Courses", body = "Pain"))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.EnterSearchKeyword).performClick()
            }
            settle(scenario) { activity ->
                activity.shownTexts().any { it.startsWith("Facture d’électricité") }
            }
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("Montant")
            }
            settle(scenario) { activity -> "Montant" in activity.highlightedWords() }
            scenario.onActivity { activity ->
                assertTrue(activity.shownTexts().any { "Montant 640 euros" in it })
                activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("Pamplemousse")
            }
            settle(scenario) { activity -> "Pamplemousse" in activity.highlightedWords() }
        }
    }

    // ---------------------------------------------------------------------------------------
    // The garbage the OCR writes for a photo or handwriting
    // ---------------------------------------------------------------------------------------

    /** What Tesseract read: [text], sure of the words [sure] of it, in their order. */
    private fun tesseract(text: String, sure: String = text) =
        PageTextContent(
            text = text,
            words =
                sure.split(' ', '\n').filter { it.isNotEmpty() }.map { PageWord(it, 0, 0, 1, 1) },
        )

    /**
     * Lines Tesseract really wrote for handwriting on the Pixel 7, with the words it was sure of.
     */
    private val handwriting =
        tesseract(
            "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\n| | | | j\nat Lidox jee | Ces (c) ~ — =\n" +
                "+ | | = La De | | | | + + + + +",
            "EDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa | | | | at Lidox Ces (c) + | | = | | | | + + + + +",
        )

    /** 28 November 2025: a year before the tests, its date is written with its year. */
    private val lastYear = 1_764_324_000_000L

    /** A document of [pages] created at [created], the text read from each page in [texts]. */
    private fun read(
        title: String,
        pages: List<NotePage>,
        texts: Map<NotePage, List<PageTextContent>>,
        created: Long = lastYear,
    ): Long = runBlocking {
        val documents = DocumentPages(appContext, database)
        val id =
            documents.create(
                createBaseNote(
                        type = Type.DOCUMENT,
                        title = title,
                        timestamp = created,
                        modifiedTimestamp = created,
                    )
                    .copy(pages = pages)
            )
        texts.forEach { (page, contents) ->
            documents.writeText(
                id,
                page.id,
                page.fingerprint,
                PageTextFile(engine = "tesseract", pages = contents),
            )
        }
        id
    }

    private fun pdf(id: String, name: String): NotePage {
        File(files, "$id.pdf").writeText("%PDF-1.7 test")
        return NotePage(
            id = id.padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("$id.pdf", name, "application/pdf"),
        )
    }

    /** "Nov 28, 2025" as the cards write a date, [thisYear]: "Dec 3". */
    private fun shortDate(timestamp: Long, thisYear: Boolean = false) =
        DateUtils.formatDateTime(
            context,
            timestamp,
            DateUtils.FORMAT_SHOW_DATE or
                DateUtils.FORMAT_ABBREV_MONTH or
                if (thisYear) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR,
        )

    /**
     * Documents whose pages hold garbage only (handwriting, a photo): the card of one with a title
     * shows its title, page and number of pages, nothing more; without title, the name of its PDF,
     * else when it was scanned or imported, dimmed. A page with readable lines shows them only.
     */
    private fun garbage(name: String) {
        val notes = imagePage("notes", paper("notes.png", white, ink))
        read("Cours de physique", listOf(notes), mapOf(notes to listOf(handwriting)))
        val scan = imagePage("scan", paper("scan.png", white, ink))
        read("", listOf(scan), mapOf(scan to listOf(handwriting)), created = lastYear + 1000)
        val named = pdf("named", "releve-compteur.pdf")
        read("", listOf(named), mapOf(named to listOf(handwriting)), created = lastYear + 2000)
        val unnamed = pdf("unnamed", "")
        read("", listOf(unnamed), mapOf(unnamed to listOf(handwriting)), created = lastYear + 3000)
        val invoice = imagePage("invoice", paper("invoice.png", white, ink, lines = 9))
        read(
            "",
            listOf(invoice),
            mapOf(
                invoice to
                    listOf(
                        tesseract(
                            "Facture n° 2026-118\nEDF ‘—~ ﬁ|| ;Ê_ ee ee a — ——_ Sa\n" +
                                "Montant TTC : 128,40 €"
                        )
                    )
            ),
            created = lastYear + 4000,
        )
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(NotesView.GRID)
            preferences.overviewTab.save(Type.DOCUMENT.name)
        }
        val scanned = context.getString(R.string.document_scanned_on, shortDate(lastYear + 1000))
        val imported = context.getString(R.string.document_imported_on, shortDate(lastYear + 3000))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle(scenario) { activity ->
                activity.pagesShown(3) && imported in activity.shownTexts()
            }
            onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                val texts = activity.shownTexts()
                assertTrue(texts.toString(), "Cours de physique" in texts)
                assertTrue(texts.toString(), scanned in texts)
                assertTrue(texts.toString(), "releve-compteur.pdf" in texts)
                assertTrue(texts.toString(), imported in texts)
                assertTrue(texts.toString(), "2025" in scanned)
                assertTrue(
                    texts.toString(),
                    "Facture n° 2026-118\nMontant TTC : 128,40 €" in texts,
                )
                // Never a line of garbage
                assertFalse(texts.toString(), texts.any { "ﬁ||" in it || "| | |" in it })
            }
        }
    }

    @Test fun garbageLight() = garbage("08_garbage_light")

    @Test @Config(qualifiers = "+night") fun garbageDark() = garbage("09_garbage_dark")

    /**
     * A document of this year without title nor readable text: the date it was scanned, without its
     * year; the cards whose text is known already say it at once (no text file to read).
     */
    @Test
    fun `a document of this year says the day it was scanned, without the year`() {
        val created = System.currentTimeMillis()
        val scan = imagePage("scan", paper("scan.png", white, ink))
        read("", listOf(scan), mapOf(scan to listOf(handwriting)), created = created)
        val unread = imagePage("unread", paper("unread.png", white, ink))
        read("", listOf(unread), emptyMap(), created = created)
        runBlocking(Dispatchers.IO) { preferences.overviewTab.save(Type.DOCUMENT.name) }
        val scanned =
            context.getString(R.string.document_scanned_on, shortDate(created, thisYear = true))
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
        assertFalse(scanned, year in scanned)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            settle(scenario) { activity -> activity.shownTexts().count { it == scanned } == 2 }
        }
    }

    /**
     * The search is not filtered: a word of a line of garbage finds its document, whose card shows
     * that line around the word.
     */
    @Test
    fun `a word of a line of garbage is found and shown by the search`() {
        val scan = imagePage("scan", paper("scan.png", white, ink))
        read("Cours de physique", listOf(scan), mapOf(scan to listOf(handwriting)))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.EnterSearchKeyword).performClick()
            }
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("Lidox")
            }
            settle(scenario) { activity -> "Lidox" in activity.highlightedWords() }
        }
    }

    /** Design M1, Q2: "New document" opens its sheet; a row opens a new document. */
    private fun newDocumentSheet(name: String) {
        runBlocking(Dispatchers.IO) { preferences.overviewTab.save(Type.DOCUMENT.name) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.TakeNote).performClick()
            }
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
            captureScreenRoboImage("$FOLDER/$name.png")
            scenario.onActivity { activity ->
                val sheet =
                    activity.supportFragmentManager.findFragmentByTag(NewDocumentBottomSheet.TAG)
                        as NewDocumentBottomSheet
                val rows =
                    descendants(sheet.requireView()).filterIsInstance<TextView>().filter {
                        it.isClickable
                    }
                assertEquals(3, rows.size)
                assertTrue(rows[0].text.startsWith(context.getString(R.string.new_document_scan)))
                rows[1].performClick()
                val started = shadowOf(activity).nextStartedActivity
                assertEquals(EditDocumentActivity::class.java.name, started.component?.className)
                assertEquals("GALLERY", started.getStringExtra(EditActivity.EXTRA_DOCUMENT_SOURCE))
            }
        }
    }

    @Test fun newDocumentSheetLight() = newDocumentSheet("06_new_document_light")

    @Test
    @Config(qualifiers = "+night")
    fun newDocumentSheetDark() = newDocumentSheet("07_new_document_dark")

    @Test
    fun `a new document opened from the sheet is saved as a document, an empty one is not kept`() {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_DOCUMENT_SOURCE, "GALLERY")
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity {
                it.findViewById<EditText>(R.id.EnterBody).text.insert(0, "Quittance")
                it.finish()
            }
            idle()
        }
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }
        assertEquals(listOf("Quittance" to Type.DOCUMENT), saved.map { it.body to it.type })
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { it.finish() }
            idle()
        }
        assertEquals(0, runBlocking(Dispatchers.IO) { database.getBaseNoteDao().getAll() }.size)
    }

    /**
     * A document opened in the editor of the notes (an intent of before its own editor, sous-étape
     * 09), then the editor recreated (rotation, theme): it is still saved as a document, with its
     * pages.
     */
    @Test
    fun `a document stays a document when its editor is recreated`() {
        val page = imagePage("lease", paper("lease.png", white, ink))
        val id = document(note("Bail"), listOf(page))
        val intent =
            Intent(context, EditNoteActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditNoteActivity>(intent).use { scenario ->
            idle()
            scenario.recreate()
            idle()
            scenario.onActivity {
                it.findViewById<EditText>(R.id.EnterBody).text.insert(0, "Signé")
                it.finish()
            }
            idle()
        }
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }!!
        assertEquals("Signé", saved.body)
        assertEquals(Type.DOCUMENT, saved.type)
        assertEquals(listOf(page.id), saved.pages.map { it.id })
    }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    /**
     * MA32 of 21d (design M1, `.pdfb`: red, white words, in both themes): the badge "PDF" of a card
     * keeps the danger of the light theme in the dark one (the page under it is always light), as
     * on the PC (MP5); it was salmon with dark words.
     */
    @Test
    @Config(qualifiers = "+night")
    fun `the badge PDF of a card is red with white words in the dark theme`() {
        sample()
        runBlocking(Dispatchers.IO) { preferences.notesView.save(NotesView.GRID) }
        val configuration =
            android.content.res.Configuration(context.resources.configuration).apply {
                uiMode =
                    (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
        val light = context.createConfigurationContext(configuration)
        val danger = light.getColor(com.klaver.commons.R.color.ardoise_danger)
        val onDanger = light.getColor(com.klaver.commons.R.color.ardoise_on_danger)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.segment(R.id.OverviewTabDocuments).performClick()
            }
            settle(scenario) { it.pagesShown(4) && "EDF" in it.shownTexts().joinToString() }
            scenario.onActivity { activity ->
                val badge =
                    descendants(activity.window.decorView).filterIsInstance<TextView>().first {
                        it.id == R.id.PdfBadge && it.isShown
                    }
                val drawn =
                    android.graphics.Bitmap.createBitmap(
                            badge.width,
                            badge.height,
                            android.graphics.Bitmap.Config.ARGB_8888,
                        )
                        .also { badge.draw(android.graphics.Canvas(it)) }
                val pixel =
                    drawn.getPixel(
                        (2 * activity.resources.displayMetrics.density).toInt(),
                        badge.height / 2,
                    )
                assertEquals(
                    "the badge #%06x".format(pixel and 0xffffff),
                    danger and 0xffffff,
                    pixel and 0xffffff,
                )
                assertEquals(onDanger, badge.currentTextColor)
            }
        }
    }

    /**
     * A3 of 21e (Q8, MA23, design M1 `.cnt`: black at 64 %): the badge of the number of pages of a
     * card is dark in the light theme too, as on the PC (MP4), readable on a white page. It was the
     * light scrim of the badges of the images (32 %).
     */
    @Test
    fun `the badge of the number of pages of a card is dark in the light theme`() {
        sample()
        runBlocking(Dispatchers.IO) { preferences.notesView.save(NotesView.GRID) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.segment(R.id.OverviewTabDocuments).performClick()
            }
            settle(scenario) { it.pagesShown(4) && "EDF" in it.shownTexts().joinToString() }
            scenario.onActivity { activity ->
                val badge =
                    descendants(activity.window.decorView).filterIsInstance<TextView>().first {
                        it.id == R.id.PagesCount && it.isShown
                    }
                // Drawn alone, on nothing: what it lays over the page
                val drawn =
                    Bitmap.createBitmap(badge.width, badge.height, Bitmap.Config.ARGB_8888).also {
                        badge.draw(Canvas(it))
                    }
                val pixel =
                    drawn.getPixel(
                        (2 * activity.resources.displayMetrics.density).toInt(),
                        badge.height / 2,
                    )
                assertEquals(
                    "the badge #%08x".format(pixel),
                    0x000000,
                    pixel and 0xffffff,
                )
                assertTrue(
                    "the badge is light: #%08x".format(pixel),
                    android.graphics.Color.alpha(pixel) >= (255 * 0.6f).toInt(),
                )
            }
        }
    }
}
