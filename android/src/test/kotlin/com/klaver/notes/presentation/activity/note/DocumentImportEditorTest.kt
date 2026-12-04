package com.klaver.notes.presentation.activity.note

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.imports.PdfBoxReader
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.FakeFilesAppProvider
import com.klaver.notes.test.context
import com.klaver.notes.test.filesAppShare
import com.klaver.notes.test.koinOnThisApplication
import com.klaver.notes.test.unstickComposeUiDispatchers
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * The imports of the editor of a document (sous-étape 13, design M1, M5 E): "Images of the gallery"
 * opens the picker of the system (no permission), the images picked are pages reviewed as after a
 * scan (M4 A); "PDF file" opens the selector of documents, the PDF is one block with its text;
 * images and PDFs shared to the app (`SEND`, `SEND_MULTIPLE`) make a new document. The selectors of
 * the system are fakes: their answers are given to the editor as the system gives them.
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
class DocumentImportEditorTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** The application the editor reads its files with (Koin keeps the first one of the JVM). */
    private val appContext: ContextWrapper
        get() = GlobalContext.getOrNull()?.getOrNull<Application>() ?: context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(appContext)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val journal
        get() = File(appContext.noBackupFilesDir, "scan-journal-import-editor.txt")

    private val work: File
        get() = File(appContext.cacheDir, "import-editor").apply { mkdirs() }

    private lateinit var scanner: DocumentScanner

    @Before
    fun setUp() {
        // The dispatcher of Compose left waiting by a test before (see ComposeUiDispatcherTest)
        unstickComposeUiDispatchers()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
        koinOnThisApplication()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        ShadowToast.reset()
        journal.delete()
        PDFBoxResourceLoader.init(appContext)
        scanner =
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
                // PdfRenderer has no natives on the JVM
                single<PdfPageRenderer> { PdfPageRenderer { _, _, _ -> null } }
            }
        )
    }

    @After
    fun tearDown() {
        loadKoinModules(scanModule)
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(
                appContext.getCurrentImagesDirectory(),
                appContext.getCurrentFilesDirectory(),
                work,
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        journal.delete()
    }

    private fun jpeg(name: String): Uri {
        val bitmap = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        val file = File(work, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun pdf(name: String, vararg texts: String): Uri {
        val file = File(work, name)
        PDDocument().use { document ->
            texts.forEach { text ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 14f)
                    stream.newLineAtOffset(72f, 700f)
                    stream.showText(text)
                    stream.endText()
                }
            }
            document.save(file)
        }
        return Uri.fromFile(file)
    }

    private fun document(): Long = runBlocking {
        DocumentPages(appContext, database)
            .create(createBaseNote(type = Type.DOCUMENT, title = "Bail de l’appartement"))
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

    /** The intent the editor started for a result (a selector of the system), answered [answer]. */
    private fun EditDocumentActivity.answer(check: (Intent) -> Unit, answer: Intent) {
        val started = shadowOf(this).nextStartedActivityForResult
        assertThat(started).isNotNull
        check(started.intent)
        shadowOf(this).receiveResult(started.intent, Activity.RESULT_OK, answer)
    }

    private fun picked(vararg uris: Uri) =
        Intent().apply {
            clipData =
                ClipData.newRawUri(null, uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
        }

    /**
     * "Images of the gallery" then "PDF file" in an open document; one editor for the whole story
     * (each one opened under Robolectric stays in memory until the end of the JVM).
     */
    @Test
    fun theImagesPickedAreReviewedAsAScanAndThePdfPickedIsOneBlock() {
        val id = document()
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            // The picker of the system, images only: no permission of the storage
            scenario.onActivity { it.addPages(DocumentSource.GALLERY) }
            idle()
            scenario.onActivity { activity ->
                activity.answer(
                    { assertThat(it.action).isEqualTo(MediaStore.ACTION_PICK_IMAGES) },
                    picked(jpeg("IMG_1.jpg"), jpeg("IMG_2.jpg")),
                )
            }
            until(scenario) { it.noteModel.shownPages.value.size == 2 }
            runBlocking { scanner.awaitProcessed() }
            val images = stored(id)
            assertThat(images.map { it.original!!.originalName })
                .containsExactly("IMG_1.jpg", "IMG_2.jpg")
            assertThat(images.all { it.settings != null && it.processed != null }).isTrue()
            // The review of the pages, as after a scan, on the first image (M4 A)
            until(scenario) { it.reviewStart.value == images.first().id }
            scenario.onActivity { it.closeReview() }

            // A PDF, by the selector of documents
            scenario.onActivity { it.addPages(DocumentSource.PDF) }
            idle()
            scenario.onActivity { activity ->
                activity.answer(
                    { started ->
                        assertThat(started.action).isEqualTo(Intent.ACTION_OPEN_DOCUMENT)
                        assertThat(started.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
                            .containsExactly("application/pdf")
                    },
                    picked(pdf("contrat.pdf", "Conditions", "Signature")),
                )
            }
            until(scenario) { it.noteModel.shownPages.value.size == 3 }
            until(scenario) { stored(id).last().text != null }
            val entry = stored(id).last()
            assertThat(entry.kind).isEqualTo(NotePageKind.PDF)
            assertThat(entry.pageCount).isEqualTo(2)
            assertThat(entry.text!!.partial).isFalse()
            // No review for a PDF: it is kept as it is
            scenario.onActivity { assertThat(it.reviewStart.value).isNull() }

            // A file that can't be read is said
            scenario.onActivity { it.addPages(DocumentSource.PDF) }
            idle()
            scenario.onActivity { activity ->
                val broken = File(work, "broken.pdf").apply { writeText("no") }
                activity.answer({}, picked(Uri.fromFile(broken)))
            }
            until(scenario) {
                ShadowToast.getTextOfLatestToast() ==
                    it.resources.getQuantityString(R.plurals.files_not_imported, 1, 1)
            }
            assertThat(stored(id)).hasSize(3)
        }
    }

    @Test
    fun imagesAndPdfsSharedToTheAppMakeANewDocument() {
        val text = File(work, "notes.txt").apply { writeText("not a page") }
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .setAction(Intent.ACTION_SEND_MULTIPLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_SUBJECT, "Assurance")
                .putParcelableArrayListExtra(
                    Intent.EXTRA_STREAM,
                    arrayListOf(
                        jpeg("photo.jpg"),
                        Uri.fromFile(text),
                        pdf("contrat-assurance.pdf", "Conditions générales"),
                    ),
                )
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            until(scenario) { it.noteModel.shownPages.value.size == 2 }
            lateinit var activity: EditDocumentActivity
            scenario.onActivity { activity = it }
            val id = activity.noteModel.id
            assertThat(id).isNotZero()
            val pages = stored(id)
            assertThat(pages.map { it.kind }).containsExactly(NotePageKind.IMAGE, NotePageKind.PDF)
            assertThat(pages.map { it.original!!.originalName })
                .containsExactly("photo.jpg", "contrat-assurance.pdf")
            // The files are pages, never attachments of the note
            scenario.onActivity {
                assertThat(it.noteModel.images.value).isEmpty()
                assertThat(it.noteModel.files.value).isEmpty()
                assertThat(it.noteModel.type).isEqualTo(Type.DOCUMENT)
            }
            assertThat(runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }!!.type)
                .isEqualTo(Type.DOCUMENT)
            // The text file left out, said so
            assertThat(
                    ShadowToast.showedToast(
                        activity.resources.getQuantityString(R.plurals.files_not_for_document, 1, 1)
                    )
                )
                .isTrue()
            runBlocking { scanner.awaitProcessed() }
        }
    }

    /**
     * 21b, A16: a text shared alone (no file) to the target "Notes document" keeps its subject and
     * its text, and says nothing about files left out, since none was.
     */
    @Test
    fun aTextSharedAloneSaysNoFileWasLeftOut() {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .setAction(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Sujet doc")
                .putExtra(Intent.EXTRA_TEXT, "Texte partage doc")
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity {
                assertThat(it.noteModel.title).isEqualTo("Sujet doc")
                assertThat(it.noteModel.body.toString()).isEqualTo("Texte partage doc")
                assertThat(it.noteModel.shownPages.value).isEmpty()
            }
            assertThat(ShadowToast.shownToastCount()).isEqualTo(0)
        }
    }

    /**
     * 21b, A14 (Q4): a file shared with its name as title (the app Files gives it); the document is
     * titled without its extension, so that its PDF is not named "essai13-quittance.jpg.pdf".
     */
    @Test
    fun aFileSharedTitlesTheDocumentWithoutItsExtension() {
        fun share(subject: String, file: Uri): String {
            val intent =
                Intent(context, EditDocumentActivity::class.java)
                    .setAction(Intent.ACTION_SEND)
                    .setType("*/*")
                    .putExtra(Intent.EXTRA_SUBJECT, subject)
                    .putExtra(Intent.EXTRA_STREAM, file)
            lateinit var title: String
            ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
                idle()
                until(scenario) { it.noteModel.shownPages.value.size == 1 }
                scenario.onActivity {
                    title = it.noteModel.title
                    assertThat(
                            it.findViewById<android.widget.EditText>(R.id.EnterTitle)
                                .text
                                .toString()
                        )
                        .isEqualTo(title)
                }
                runBlocking { scanner.awaitProcessed() }
            }
            return title
        }
        assertThat(share("essai13-quittance.jpg", jpeg("essai13-quittance.jpg")))
            .isEqualTo("essai13-quittance")
        assertThat(share("contrat-assurance.pdf", pdf("contrat-assurance.pdf", "Article 1")))
            .isEqualTo("contrat-assurance")
        // A subject that is no name of a file stays as it is
        assertThat(share("Contrat v2.0", jpeg("photo.jpg"))).isEqualTo("Contrat v2.0")
    }

    /**
     * 21b, A15: an image or a PDF shared from the app Files, which gives the file as the data of
     * the intent too (besides `EXTRA_STREAM`). The data is no text to read: the document has its
     * page, and no text (it read the bytes of the file as its text).
     */
    @Test
    fun aFileSharedFromTheAppFilesGivesAPageAndNoText() {
        FakeFilesAppProvider.setUp()
        val folder = FakeFilesAppProvider.folder(appContext)
        val files =
            listOf(
                File(jpeg("essai13-quittance.jpg").path)
                    .copyTo(
                        File(folder, "essai13-quittance.jpg"),
                        overwrite = true,
                    ),
                File(pdf("essai13-texte.pdf", "Zanzibar").path)
                    .copyTo(
                        File(folder, "essai13-texte.pdf"),
                        overwrite = true,
                    ),
            )
        val shown = files.map { file ->
            val intent = filesAppShare(Intent(context, EditDocumentActivity::class.java), file)
            ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
                idle()
                until(scenario) { it.noteModel.shownPages.value.size == 1 }
                lateinit var result: String
                scenario.onActivity {
                    val body = it.findViewById<android.widget.EditText>(R.id.EnterBody)
                    result =
                        "${it.noteModel.title} | text '${it.noteModel.body}' " +
                            "shown '${body.text}' | ${it.noteModel.shownPages.value.size} page"
                }
                runBlocking { scanner.awaitProcessed() }
                result
            }
        }
        folder.deleteRecursively()
        assertThat(shown)
            .containsExactly(
                "essai13-quittance | text '' shown '' | 1 page",
                "essai13-texte | text '' shown '' | 1 page",
            )
    }

    @Test
    fun aNewDocumentFromTheGalleryOpensThePickerAtOnce() {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_DOCUMENT_SOURCE, DocumentSource.GALLERY.name)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            scenario.onActivity { activity ->
                activity.answer(
                    { assertThat(it.action).isEqualTo(MediaStore.ACTION_PICK_IMAGES) },
                    picked(jpeg("IMG_3.jpg")),
                )
            }
            until(scenario) { it.noteModel.shownPages.value.size == 1 }
            runBlocking { scanner.awaitProcessed() }
        }
    }
}
