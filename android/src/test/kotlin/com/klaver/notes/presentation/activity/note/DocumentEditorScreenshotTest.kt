package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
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
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.koinOnThisApplication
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
