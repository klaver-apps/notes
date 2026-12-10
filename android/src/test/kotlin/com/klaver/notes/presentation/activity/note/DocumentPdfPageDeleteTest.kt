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
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.imports.PdfBoxReader
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.pdfImportText
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * P9 of 21c of `archive/document-scanning` (the user): "Delete" on a page of an imported PDF, in
 * the review of the pages, deleted the whole PDF ("Delete the whole PDF?"). That page only goes
 * now, the page of the PDF the review shows: the PDF is written again without it (a new file, by
 * pdfbox-android, the same as the computer), its text loses the text of that page; its only page
 * takes the PDF with it, the pages scanned stay.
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
class DocumentPdfPageDeleteTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** The contract of the fixtures of the PDF: two pages, a text on each. */
        private val CONTRACT = File("../scan-core/src/pdfboxTest/assets/documentpdf/contract.pdf")
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(appContext)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val files: File
        get() = appContext.getCurrentFilesDirectory()

    private val journal
        get() = File(appContext.noBackupFilesDir, "scan-journal-pdf-delete.txt")

    @Before
    fun setUp() {
        unstickComposeUiDispatchers()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        koinOnThisApplication()
        PDFBoxResourceLoader.init(appContext)
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        journal.delete()
        val scanner =
            DocumentScanner(
                appContext,
                databaseFlow,
                { original, settings, _ -> ProcessedCapture(original, "jpg", settings) },
                ScanJournal(journal),
                pdfReader = PdfBoxReader(appContext),
            )
        loadKoinModules(
            module {
                single { scanner }
                // A page of a PDF drawn white (PdfRenderer is native)
                single<PdfPageRenderer> {
                    PdfPageRenderer { _, _, maxSide ->
                        Bitmap.createBitmap(maxSide * 210 / 297, maxSide, Bitmap.Config.ARGB_8888)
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
        journal.delete()
    }

    /** The contract of two pages as an imported PDF, with its text (as an import writes it). */
    private fun contract(): NotePage {
        CONTRACT.copyTo(File(files, "contract.pdf"), overwrite = true)
        val texts = PdfBoxReader(appContext).pageTexts(CONTRACT)
        val text = pdfImportText(texts, texts.size, 1L).file.copy(source = "contract.pdf")
        File(files, "contract.json").writeText(text.encode())
        return NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
            pageCount = 2,
            text = PageTextRef("contract.json", "contract.pdf"),
        )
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

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup)
                (0 until view.childCount).asSequence().flatMap { descendants(view.getChildAt(it)) }
            else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    /** The nodes of the Compose views on screen, laid out as they are now. */
    private val EditDocumentActivity.nodesShown: List<SemanticsNode>
        get() =
            descendants(window.decorView)
                .filter { it.isShown }
                .filterIsInstance<ViewRootForTest>()
                .onEach { it.view.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
                .flatMap { it.semanticsOwner.unmergedRootSemanticsNode.all() }
                .toList()

    private val EditDocumentActivity.textsShown: List<String>
        get() = nodesShown.flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }

    private fun SemanticsNode.says(text: String): Boolean =
        config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
            config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true

    private fun EditDocumentActivity.touch(text: String) {
        fun SemanticsNode.shows(): Boolean = says(text) || children.any { it.shows() }
        val node =
            nodesShown.lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null && node.shows()
            } ?: throw AssertionError("nothing to touch says \"$text\" among $textsShown")
        node.config[SemanticsActions.OnClick].action!!.invoke()
    }

    /** "Delete" of the review, then the question answered "Delete": its message. */
    private fun deleteInTheReview(scenario: ActivityScenario<EditDocumentActivity>): String {
        scenario.onActivity { it.touch(context.getString(CommonsR.string.delete)) }
        idle()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val message = dialog.findViewById<TextView>(android.R.id.message)!!.text.toString()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        return message
    }

    @Test
    fun deleteOnAPageOfAPdfTakesOutThatPageOnly() {
        val pdf = contract()
        File(files, "photo.jpg").writeBytes(ByteArray(8))
        val scanned =
            NotePage(
                id = "page".padEnd(32, '0'),
                original = NoteFile("photo.jpg", "IMG_1.jpg", "image/jpeg"),
            )
        val id = runBlocking {
            DocumentPages(appContext, database)
                .create(
                    createBaseNote(type = Type.DOCUMENT, title = "Contrat")
                        .copy(pages = listOf(pdf, scanned))
                )
        }
        val texts = PdfBoxReader(appContext).pageTexts(CONTRACT)
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            until(scenario) { it.noteModel.shownPages.value.size == 2 }
            // The review on the PDF, scrolled down to its second page: "2 / 3"
            scenario.onActivity { it.editPage(pdf.id) }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_position, 1, 3))
                // The pages of the PDF one under the other (the band of the pages is a row)
                val column =
                    activity.nodesShown.last {
                        it.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
                            it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
                    }
                column.config[SemanticsActions.ScrollToIndex].action!!.invoke(1)
            }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.textsShown)
                    .contains(context.getString(R.string.page_position, 2, 3))
            }

            // "Delete": the question of a page, then that page only
            assertThat(deleteInTheReview(scenario))
                .isEqualTo(context.getString(R.string.delete_page_question))
            until(scenario) { stored(id).first().pageCount == 1 }
            val entry = stored(id).first()
            assertThat(entry.id).isEqualTo(pdf.id)
            val file = entry.original!!
            assertThat(file.localName).isNotEqualTo("contract.pdf")
            assertThat(file.originalName).isEqualTo("contrat.pdf")
            PDDocument.load(File(files, file.localName)).use {
                assertThat(it.numberOfPages).isEqualTo(1)
            }
            assertThat(PdfBoxReader(appContext).pageTexts(File(files, file.localName)))
                .containsExactly(texts[0])
            // Its text: that of its first page, read from the new PDF; searched
            assertThat(entry.text!!.source).isEqualTo(file.localName)
            assertThat(PageTexts.read(appContext, entry.text!!.file)!!.pages.map { it.text })
                .containsExactly(texts[0])
            assertThat(runBlocking { PageTexts.of(appContext, listOf(entry)) })
                .containsExactly(texts[0])
            // The PDF and the text of before are gone
            assertThat(File(files, "contract.pdf")).doesNotExist()
            assertThat(File(files, "contract.json")).doesNotExist()
            assertThat(stored(id).map { it.kind })
                .containsExactly(NotePageKind.PDF, NotePageKind.IMAGE)

            // Its only page: the PDF goes, the page scanned stays
            idle()
            assertThat(deleteInTheReview(scenario))
                .isEqualTo(context.getString(R.string.delete_page_question))
            until(scenario) { stored(id).size == 1 }
            assertThat(stored(id)).containsExactly(scanned)
            assertThat(File(files, file.localName)).doesNotExist()
        }
    }
}
