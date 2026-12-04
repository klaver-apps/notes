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
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Images of a document that holds an imported PDF (sous-étape 13, design M9): its pages drawn from
 * the PDF in the band of the editor, then the PDF opened (its pages one under the other), in light
 * and in dark. `PdfRenderer` has no natives on the JVM: the pages are drawn by a fake, as a page of
 * text.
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
class DocumentImportScreenshotTest {

    companion object {
        private const val FOLDER = "DocumentImportScreenshotTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val INK = 0xFF282830.toInt()
        private const val BLUE = 0xFF204A87.toInt()

        /** A page of a PDF: a header, a title, lines of text, its number at the bottom. */
        fun pdfPage(index: Int, maxSide: Int): Bitmap {
            val height = maxSide
            val width = maxSide * 210 / 297
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val unit = width / 420f
            Canvas(bitmap).apply {
                drawColor(WHITE)
                val paint = Paint().apply { color = BLUE }
                drawRect(0f, 0f, width.toFloat(), 46 * unit, paint)
                paint.color = INK
                drawRect(36 * unit, 80 * unit, 300 * unit, 104 * unit, paint)
                val lines = if (index == 0) 14 else 18
                for (line in 0 until lines) {
                    val top = (136 + line * 26) * unit
                    val end = if (line % 5 == 4) 230 else 384
                    drawRect(36 * unit, top, end * unit, top + 8 * unit, paint)
                }
                drawRect(196 * unit, 560 * unit, 224 * unit, 568 * unit, paint)
            }
            return bitmap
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
        loadKoinModules(
            module {
                single<PdfPageRenderer> {
                    PdfPageRenderer { _, index, maxSide -> pdfPage(index, maxSide) }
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
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    /** A page of paper scanned after the PDF. */
    private fun scanned(): NotePage {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(android.graphics.Color.rgb(250, 249, 245))
            val paint = Paint().apply { color = android.graphics.Color.rgb(70, 70, 78) }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until 10) {
                val top = 100f + line * 28f
                drawRect(36f, top, if (line % 4 == 3) 220f else 384f, top + 9f, paint)
            }
        }
        File(images, "form.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return NotePage(
            id = "form".padEnd(32, '0'),
            original = NoteFile("form-original.jpg", "", "image/jpeg"),
            processed = "form.png",
        )
    }

    /** The insurance of the design (M9): its PDF of 12 pages, then a page scanned. */
    private fun insurance(): Long = runBlocking {
        File(files, "contract.pdf").writeText("%PDF-1.7 drawn by the fake")
        val contract =
            NotePage(
                id = "contract".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat-assurance.pdf", "application/pdf"),
                pageCount = 12,
            )
        val documents = DocumentPages(appContext, database)
        val id =
            documents.create(
                createBaseNote(
                        type = Type.DOCUMENT,
                        title = "Contrat d’assurance",
                        body = "Reçu par courrier le 2 novembre.",
                        labels = listOf("Maison"),
                    )
                    .copy(pages = listOf(contract, scanned()))
            )
        documents.writeText(
            id,
            contract.id,
            contract.fingerprint,
            PageTextFile(
                engine = "pdf",
                pages =
                    List(12) {
                        if (it == 11) PageTextContent("", PageTextOrigin.NONE)
                        else
                            PageTextContent(
                                "Conditions générales, page ${it + 1}",
                                PageTextOrigin.PDF,
                            )
                    },
            ),
            partial = true,
        )
        id
    }

    private fun idle() {
        repeat(6) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(80)
        }
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
    }

    private fun open(block: (ActivityScenario<EditDocumentActivity>) -> Unit) {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, insurance())
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (true) {
                var read = false
                scenario.onActivity { activity ->
                    val names = activity.noteModel.shownPages.value.mapNotNull { it.text?.file }
                    read = names.isNotEmpty() && activity.pageTexts.value.keys.containsAll(names)
                }
                if (read || System.nanoTime() > deadline) break
                idle()
            }
            idle()
            block(scenario)
        }
    }

    private fun editor(name: String) = open { scenario ->
        scenario.onActivity { assertTrue(it.noteModel.shownPages.value.size == 2) }
        onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
    }

    @Test fun editorLight() = editor("00_pdf_editor_light")

    @Test @Config(qualifiers = "+night") fun editorDark() = editor("01_pdf_editor_dark")

    private fun pdfOpened(name: String) = open { scenario ->
        scenario.onActivity { it.openPage(it.noteModel.shownPages.value.first().id) }
        idle()
        idle()
        onView(isRoot()).captureRoboImage("$FOLDER/$name.png")
    }

    @Test fun pdfOpenedLight() = pdfOpened("02_pdf_opened_light")

    @Test @Config(qualifiers = "+night") fun pdfOpenedDark() = pdfOpened("03_pdf_opened_dark")
}
