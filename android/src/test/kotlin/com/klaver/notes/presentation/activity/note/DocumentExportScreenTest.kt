package com.klaver.notes.presentation.activity.note

import android.app.Application
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.export.AndroidPageJpegs
import com.klaver.notes.data.document.export.DocumentExportFormat
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.pdf.DocumentPdfs
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.di.scanModule
import com.klaver.notes.presentation.view.note.document.ExportAction
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextRef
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
import com.klaver.notes.utils.shareNote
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The screen "Export" of a document (sous-étape 15, design M6 B2), in its editor: the quality of
 * the settings first (D31, M8 A), "Share" and "Open with another app" (the intents given to the
 * other apps, the copies of the cache deleted when it closes), "Save" (the selector of the system,
 * then the file chosen written), opened from "Share" of a list; and its images, in light and in
 * dark.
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
class DocumentExportScreenTest {

    companion object {
        private const val FOLDER = "DocumentExportScreenTest"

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

    private val fixtures = File("../scan-core/src/pdfboxTest/assets/documentpdf")

    /** The sizes the screen shows (those of the design), `null`: measured. */
    private var sizes: Map<ScanQuality, Long>? = null

    private val measured = ArrayList<Pair<DocumentExportFormat, ScanQuality>>()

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
        forgetFileProviderPaths()
        NotesBeingEdited.clear()
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        HiddenNotes.lock()
        PDFBoxResourceLoader.init(appContext)
        // No OpenCV under Robolectric: the high quality takes the pages as they are, without it
        val noOpenCv = PdfImages { throw IllegalStateException("No OpenCV here") }
        val renderer = PdfPageRenderer { _, _, _ -> null }
        val exports =
            object :
                DocumentExports(
                    appContext,
                    DocumentPdfs(appContext, noOpenCv),
                    AndroidPageJpegs(appContext, renderer, noOpenCv),
                ) {
                override suspend fun size(
                    pages: List<NotePage>,
                    title: String,
                    format: DocumentExportFormat,
                    quality: ScanQuality,
                ): Long {
                    measured += format to quality
                    return sizes?.get(quality) ?: super.size(pages, title, format, quality)
                }
            }
        loadKoinModules(module { single<DocumentExports> { exports } })
    }

    @After
    fun tearDown() {
        loadKoinModules(scanModule)
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.BALANCED)
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        DocumentExports.sharedFolder(appContext).deleteRecursively()
    }

    /**
     * The FileProvider keeps the folders of its first application for the whole JVM: those of the
     * test before (another cache under Robolectric), whose files it would refuse to give.
     */
    private fun forgetFileProviderPaths() {
        val cache =
            FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }

    /** A page of the scan: the page of the tests of the PDF, with its text read. */
    private fun scanned(id: String): NotePage {
        File(fixtures, "page-color.jpg").copyTo(File(images, "$id.jpg"), true)
        File(fixtures, "text-color.json").copyTo(File(files, "$id.json"), true)
        return NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id-photo.jpg"),
            processed = "$id.jpg",
            text = PageTextRef("$id.json", "$id.jpg"),
        )
    }

    /** A page of paper drawn, for the images: a title at its top, then lines of text. */
    private fun paper(id: String): NotePage {
        val bitmap = Bitmap.createBitmap(420, 594, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(android.graphics.Color.rgb(250, 249, 245))
            val paint = Paint().apply { color = android.graphics.Color.rgb(70, 70, 78) }
            drawRect(36f, 40f, 260f, 64f, paint)
            for (line in 0 until 16) {
                val top = 100f + line * 28f
                drawRect(36f, top, if (line % 4 == 3) 220f else 384f, top + 9f, paint)
            }
        }
        File(images, "$id.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        File(fixtures, "text-color.json").copyTo(File(files, "$id.json"), true)
        return NotePage(
            id = id.padEnd(32, '0'),
            original = NoteFile("$id-photo.jpg"),
            processed = "$id.png",
            text = PageTextRef("$id.json", "$id.png"),
        )
    }

    private fun document(title: String, pages: List<NotePage>): Long = runBlocking {
        DocumentPages(appContext, database)
            .create(createBaseNote(type = Type.DOCUMENT, title = title).copy(pages = pages))
    }

    private fun idle() {
        repeat(6) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(40)
        }
    }

    private fun open(
        id: Long,
        exportOnStart: Boolean = false,
        block: (ActivityScenario<EditDocumentActivity>) -> Unit,
    ) {
        val intent =
            Intent(context, EditDocumentActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
                .putExtra(EditDocumentActivity.EXTRA_OPEN_EXPORT, exportOnStart)
        ActivityScenario.launch<EditDocumentActivity>(intent).use { scenario ->
            idle()
            block(scenario)
        }
    }

    private fun EditDocumentActivity.state() = exportModel.state.value!!

    /** Waits for the activity started by the export (the chooser of the system). */
    private fun ActivityScenario<EditDocumentActivity>.startedActivity(): Intent {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (System.nanoTime() < deadline) {
            var started: Intent? = null
            onActivity { started = shadowOf(it).nextStartedActivity }
            started?.let {
                return it
            }
            idle()
        }
        throw AssertionError("No activity started")
    }

    @Suppress("DEPRECATION")
    private fun Intent.target(): Intent = getParcelableExtra(Intent.EXTRA_INTENT)!!

    @Suppress("DEPRECATION")
    private fun Intent.stream(): Uri = getParcelableExtra(Intent.EXTRA_STREAM)!!

    /** The file of the cache the FileProvider serves under [uri]. */
    private fun sharedFile(uri: Uri): File = File(appContext.cacheDir, uri.path!!.removePrefix("/"))

    @Test
    fun theQualityIsTheOneOfTheSettingsFirst() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.LOW)
        open(document("Bail", listOf(scanned("a"), scanned("b")))) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            scenario.onActivity { activity ->
                val state = activity.state()
                assertThat(state.quality).isEqualTo(DocumentExportQuality.LOW)
                assertThat(state.format).isEqualTo(DocumentExportFormat.PDF)
                assertThat(state.fileName).isEqualTo("Bail")
                assertThat(state.pageCount).isEqualTo(2)
                assertThat(state.textIncluded).isTrue()
            }
            // The size of the quality chosen measured first
            assertThat(measured.first()).isEqualTo(DocumentExportFormat.PDF to ScanQuality.LOW)
            // Chosen again at the export: the setting stays
            scenario.onActivity { activity ->
                activity.exportModel.showQualityMenu(true)
                assertThat(activity.state().qualityMenuOpen).isTrue()
                activity.exportModel.setQuality(DocumentExportQuality.HIGH)
                assertThat(activity.state().quality).isEqualTo(DocumentExportQuality.HIGH)
                assertThat(activity.state().qualityMenuOpen).isFalse()
            }
            assertThat(NotesPreferences.getInstance(appContext).documentExportQuality.value)
                .isEqualTo(DocumentExportQuality.LOW)
        }
    }

    @Test
    fun shareGivesThePdfToAnotherAppThenItsCopyIsDeleted() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        open(document("Bail", listOf(scanned("a"), scanned("b")))) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            scenario.onActivity { it.exportAction(ExportAction.SHARE) }
            val chooser = scenario.startedActivity()
            assertThat(chooser.action).isEqualTo(Intent.ACTION_CHOOSER)
            val send = chooser.target()
            assertThat(send.action).isEqualTo(Intent.ACTION_SEND)
            assertThat(send.type).isEqualTo("application/pdf")
            assertThat(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotZero()
            val uri = send.stream()
            assertThat(uri.authority).isEqualTo("${appContext.packageName}.provider")
            assertThat(uri.lastPathSegment).isEqualTo("Bail.pdf")
            val file = sharedFile(uri)
            PDDocument.load(file).use { assertThat(it.numberOfPages).isEqualTo(2) }

            // Kept while the screen is open (the other app may read it later), then deleted
            scenario.onActivity { activity ->
                assertThat(file).exists()
                activity.closeExport()
                assertThat(activity.exportModel.state.value).isNull()
            }
            assertThat(file).doesNotExist()
        }
    }

    @Test
    fun theImagesOfThePagesAreSharedOneFileEach() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        open(document("Bail", listOf(scanned("a"), scanned("b")))) { scenario ->
            scenario.onActivity {
                it.openExport()
                it.exportModel.setFormat(DocumentExportFormat.JPEG)
            }
            idle()
            scenario.onActivity { activity ->
                // Another app opens one file: not offered for several images
                assertThat(activity.state().canOpen).isFalse()
                assertThat(activity.state().textIncluded).isFalse()
                activity.exportAction(ExportAction.SHARE)
            }
            val send = scenario.startedActivity().target()
            assertThat(send.action).isEqualTo(Intent.ACTION_SEND_MULTIPLE)
            assertThat(send.type).isEqualTo("image/jpeg")
            @Suppress("DEPRECATION")
            val uris = send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)!!
            assertThat(uris.map { it.lastPathSegment })
                .containsExactly("Bail - 01.jpg", "Bail - 02.jpg")
            assertThat(sharedFile(uris[0]).readBytes())
                .isEqualTo(File(fixtures, "page-color.jpg").readBytes())
        }
    }

    @Test
    fun openWithGivesThePdfToReadOnly() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        open(document("Bail", listOf(scanned("a")))) { scenario ->
            scenario.onActivity {
                it.openExport()
                it.exportModel.setFileName("Bail signé")
            }
            idle()
            scenario.onActivity { it.exportAction(ExportAction.OPEN) }
            val chooser = scenario.startedActivity()
            assertThat(chooser.action).isEqualTo(Intent.ACTION_CHOOSER)
            val view = chooser.target()
            assertThat(view.action).isEqualTo(Intent.ACTION_VIEW)
            assertThat(view.type).isEqualTo("application/pdf")
            assertThat(view.data!!.lastPathSegment).isEqualTo("Bail signé.pdf")
            assertThat(view.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotZero()
            assertThat(view.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION).isZero()
            // One image: opened too
            scenario.onActivity { activity ->
                activity.exportModel.setFormat(DocumentExportFormat.JPEG)
                assertThat(activity.state().canOpen).isTrue()
            }
        }
    }

    @Test
    fun saveAsksTheSystemForAFileThenWritesThePdfThere() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        open(document("Bail", listOf(scanned("a"), scanned("b")))) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            scenario.onActivity { it.exportAction(ExportAction.SAVE) }
            val create = scenario.startedActivity()
            assertThat(create.action).isEqualTo(Intent.ACTION_CREATE_DOCUMENT)
            assertThat(create.type).isEqualTo("application/pdf")
            assertThat(create.getStringExtra(Intent.EXTRA_TITLE)).isEqualTo("Bail.pdf")

            // The file the selector gives
            val chosen = File(appContext.cacheDir, "chosen.pdf").apply { writeText("") }
            scenario.onActivity { it.saveTo(Uri.fromFile(chosen)) }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
            while (chosen.length() == 0L && System.nanoTime() < deadline) idle()
            idle()
            PDDocument.load(chosen).use {
                assertThat(it.numberOfPages).isEqualTo(2)
                // No properties (P8 of 21c): not even the title
                assertThat(it.documentInformation.title).isNull()
            }
            chosen.delete()

            // Several images: a folder
            scenario.onActivity { it.exportModel.setFormat(DocumentExportFormat.JPEG) }
            scenario.onActivity { it.exportAction(ExportAction.SAVE) }
            assertThat(scenario.startedActivity().action)
                .isEqualTo(Intent.ACTION_OPEN_DOCUMENT_TREE)
        }
    }

    /**
     * A6 of 21b: a document without title was "Document" in the field and to share, "" to save (the
     * selector proposed ".pdf") and "Note" in the exports of the list: one name everywhere.
     */
    @Test
    fun aDocumentWithoutTitleHasOneNameEverywhere() {
        NotesPreferences.getInstance(appContext)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        open(document("", listOf(scanned("a"), scanned("b")))) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            scenario.onActivity { it.exportAction(ExportAction.SAVE) }
            val create = scenario.startedActivity()
            assertThat(create.getStringExtra(Intent.EXTRA_TITLE)).isEqualTo("Document.pdf")

            scenario.onActivity { it.exportAction(ExportAction.SHARE) }
            assertThat(scenario.startedActivity().target().stream().lastPathSegment)
                .isEqualTo("Document.pdf")
        }
    }

    @Test
    fun pagesNotOnThePhoneYetAreSaidAndNothingIsExported() {
        val gone = NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("gone.jpg"))
        open(document("Bail", listOf(scanned("a"), gone))) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            scenario.onActivity { activity ->
                assertThat(activity.state().missingFiles).isTrue()
                activity.exportAction(ExportAction.SHARE)
            }
            idle()
            scenario.onActivity { assertThat(shadowOf(it).nextStartedActivity).isNull() }
            assertThat(DocumentExports.sharedFolder(appContext).listFiles().orEmpty()).isEmpty()
        }
    }

    @Test
    fun shareOfADocumentOfAListOpensItsExport() {
        val id = document("Bail", listOf(scanned("a")))
        val note = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        appContext.shareNote(note)
        val started = shadowOf(appContext as Application).nextStartedActivity
        assertThat(started.component!!.className).isEqualTo(EditDocumentActivity::class.java.name)
        assertThat(started.getBooleanExtra(EditDocumentActivity.EXTRA_OPEN_EXPORT, false)).isTrue()

        open(id, exportOnStart = true) { scenario ->
            scenario.onActivity { assertThat(it.exportModel.state.value).isNotNull() }
        }
    }

    private fun capture(name: String) {
        sizes =
            mapOf(
                ScanQuality.LOW to 610_000L,
                ScanQuality.BALANCED to 2_400_000L,
                ScanQuality.HIGH to 7_900_000L,
            )
        val pages = listOf(paper("lease1"), paper("lease2"), paper("lease3"), paper("lease4"))
        open(document("Bail de l’appartement", pages)) { scenario ->
            scenario.onActivity { it.openExport() }
            idle()
            captureScreenRoboImage("$FOLDER/$name.png")
        }
    }

    @Test fun closedLight() = capture("00_export_light")

    @Test @Config(qualifiers = "+night") fun closedDark() = capture("01_export_dark")

    // No image with the menu of the quality open: under Robolectric, a popup of Compose (the
    // DropdownMenu of Ardoise) asks for frames without end, the capture never comes back. Its
    // choices and sizes are tested by the state (theQualityIsTheOneOfTheSettingsFirst)
}
