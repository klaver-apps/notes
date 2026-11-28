package com.klaver.notes.data.document.ocr

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.document.scan.CaptureProcessor
import com.klaver.notes.data.document.scan.CapturedPhoto
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ProcessedCapture
import com.klaver.notes.data.document.scan.ScanJournal
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AttachmentHashes
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.newPageId
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The reading of the text of the pages on the phone (sous-étape 12, D11, D25, D36): which pages are
 * read, when, and what is written: only on the page as it was read (same image, same text), never
 * into a note an editor holds, stopped when its page goes or by "Cancel", in the background by a
 * job. Tesseract is a fake here: its natives don't load on the JVM (`PageTextInstrumentedTest`
 * reads for real on the phone).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class PageTextReaderTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private val WORD = PageWord("Bail", 10, 20, 60, 34, 16, 36)
    }

    private val app: ContextWrapper
        get() = context

    private val databaseFlow
        get() = NotesDatabase.getDatabase(app)

    private val database: NotesDatabase
        get() = databaseFlow.value!!

    private val documents
        get() = DocumentPages(app, database)

    private val images: File
        get() = app.getCurrentImagesDirectory()

    private val files: File
        get() = app.getCurrentFilesDirectory()

    /** What the fake Tesseract read, in order. */
    private val read: MutableList<OcrImage> = Collections.synchronizedList(ArrayList())

    /** When it is not `null`, each reading waits for one of these before it answers. */
    private var permits: Channel<Unit>? = null
    private val started = Channel<OcrImage>(Channel.UNLIMITED)
    private val cancelled = AtomicInteger()
    private var failing = false
    private var released = 0
    private var duringReading: (suspend () -> Unit)? = null

    private val recognizer =
        object : TextRecognizer {
            override suspend fun recognize(
                image: OcrImage,
                languages: List<String>,
            ): PageTextContent {
                started.send(image)
                try {
                    permits?.receive()
                    duringReading?.let {
                        duringReading = null
                        it()
                    }
                } catch (e: CancellationException) {
                    cancelled.incrementAndGet()
                    throw e
                }
                if (failing) throw IOException("Not an image")
                read += image
                return PageTextContent(
                    text = "Texte lu sur ${name(image)}",
                    origin = PageTextOrigin.OCR,
                    width = 100,
                    height = 140,
                    words = listOf(WORD),
                )
            }

            override fun release() {
                released++
            }
        }

    private var languages = listOf("fra", "eng")
    private val busy = MutableStateFlow<Set<String>>(emptySet())
    private val scheduled = AtomicInteger()
    private val scopes = ArrayList<CoroutineScope>()

    private fun reader(): PageTextReader {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        return PageTextReader(
            app,
            databaseFlow,
            recognizer,
            languages = { languages },
            busy = busy,
            scope = scope,
            now = { 1_795_000_000_000 },
            scheduleBackground = { scheduled.incrementAndGet() },
            settleMillis = 0,
        )
    }

    @Before
    fun setUp() {
        NotesBeingEdited.clear()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        NotesBeingEdited.clear()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    private fun name(image: OcrImage) =
        when (image) {
            is OcrImage.Picture -> image.file.name
            is OcrImage.PdfPage -> "${image.file.name}#${image.index}"
        }

    /** A small image among the images of the app. */
    private fun image(name: String = "${newPageId()}.jpg"): String {
        val bitmap = Bitmap.createBitmap(10, 14, Bitmap.Config.ARGB_8888)
        File(images, name)
            .writeBytes(
                ByteArrayOutputStream()
                    .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    .toByteArray()
            )
        return name
    }

    /** A page processed after the camera, its text not read yet. */
    private fun processedPage() =
        NotePage(
            id = newPageId(),
            original = NoteFile(image(), "IMG.jpg", "image/jpeg"),
            processed = image(),
            settings = PageSettings(rotation = 90),
        )

    private fun document(vararg pages: NotePage, folder: Folder = Folder.NOTES): Long =
        runBlocking {
            documents.create(
                createBaseNote(type = Type.DOCUMENT, title = "Bail", folder = folder)
                    .copy(pages = pages.toList(), modifiedTimestamp = 1_700_000_000_000)
            )
        }

    private fun pagesOf(id: Long): List<NotePage> = runBlocking { documents.pages(id).orEmpty() }

    private fun textOf(page: NotePage): PageTextFile? =
        page.text?.file?.let { PageTexts.read(app, it) }

    private fun PageTextReader.lookAndWait() = runBlocking {
        look()
        withTimeout(10_000) { awaitIdle() }
    }

    private fun nextStarted(): OcrImage = runBlocking { withTimeout(10_000) { started.receive() } }

    private fun until(condition: () -> Boolean) = runBlocking {
        withTimeout(10_000) { while (!condition()) delay(20) }
    }

    private fun textFilesLeft(): List<String> =
        files.listFiles().orEmpty().map { it.name }.filter { it.endsWith(".json") }

    @Test
    fun aProcessedPageIsReadAndItsTextWrittenWithThePlaceOfEachWord() {
        val page = processedPage()
        val id = document(page)

        reader().lookAndWait()

        val stored = pagesOf(id).single()
        assertThat(read.map(::name)).containsExactly(page.processed)
        assertThat(stored.needsText).isFalse()
        assertThat(stored.text!!.source).isEqualTo(page.processed)
        assertThat(stored.text!!.partial).isFalse()
        val text = textOf(stored)!!
        assertThat(text.source).isEqualTo(page.processed)
        assertThat(text.engine).isEqualTo("tesseract")
        assertThat(text.languages).isEqualTo("fra+eng")
        assertThat(text.pages.single().text).isEqualTo("Texte lu sur ${page.processed}")
        assertThat(text.pages.single().words).containsExactly(WORD)
        assertThat(text.pages.single().width).isEqualTo(100)
        // Found by the search, and reading is not a change of the user: the date stays
        runBlocking {
            assertThat(database.getBaseNoteDao().getPageTexts(listOf(stored.text!!.file)))
                .isNotEmpty()
            assertThat(database.getBaseNoteDao().get(id)!!.modifiedTimestamp)
                .isEqualTo(1_700_000_000_000)
        }
        assertThat(released).isEqualTo(1)
    }

    @Test
    fun aPageWorkedAgainWhileItIsReadKeepsNoTextOfItsFormerImage() {
        val page = processedPage()
        val id = document(page)
        val cropped = image()
        // The computer (or the crop) changes the page while Tesseract reads it (D25)
        duringReading = { documents.replaceProcessed(id, page.id, cropped, PageSettings()) }
        val reader = reader()

        reader.lookAndWait()

        // Thrown away: the page is to read again, and no file of a text is left behind
        val stored = pagesOf(id).single()
        assertThat(stored.processed).isEqualTo(cropped)
        assertThat(stored.text).isNull()
        assertThat(stored.needsText).isTrue()
        assertThat(textFilesLeft()).isEmpty()

        // Looked at again (the change of the database does it once started): the new image
        reader.lookAndWait()
        val again = pagesOf(id).single()
        assertThat(read.map(::name)).containsExactly(page.processed, cropped)
        assertThat(again.text!!.source).isEqualTo(cropped)
        assertThat(textOf(again)!!.pages.single().text).isEqualTo("Texte lu sur $cropped")
    }

    @Test
    fun aPageRemovedWhileItIsReadStopsItsReading() {
        val page = processedPage()
        val other = processedPage()
        val id = document(page, other)
        permits = Channel(Channel.UNLIMITED)
        val reader = reader()
        runBlocking { reader.look() }
        assertThat(name(nextStarted())).isEqualTo(page.processed)

        runBlocking { documents.remove(id, listOf(page.id)) }
        runBlocking { reader.look() }

        until { cancelled.get() == 1 }
        // The next page is read, nothing of the page removed is written
        assertThat(name(nextStarted())).isEqualTo(other.processed)
        permits!!.trySend(Unit)
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
        val stored = pagesOf(id).single()
        assertThat(stored.id).isEqualTo(other.id)
        assertThat(stored.needsText).isFalse()
        assertThat(read.map(::name)).containsExactly(other.processed)
        assertThat(textFilesLeft()).containsExactly(stored.text!!.file)
    }

    @Test
    fun aDocumentDeletedWhileItIsReadStopsItsReading() {
        val id = document(processedPage())
        permits = Channel(Channel.UNLIMITED)
        val reader = reader()
        runBlocking { reader.look() }
        nextStarted()

        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().delete(id) }
        runBlocking { reader.look() }

        until { cancelled.get() == 1 }
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
        assertThat(read).isEmpty()
        assertThat(textFilesLeft()).isEmpty()
    }

    @Test
    fun cancelStopsTheReadingOfTheDocumentAndItsPagesWaitUntilTheAppStartsAgain() {
        val pages = arrayOf(processedPage(), processedPage(), processedPage())
        val id = document(*pages)
        val elsewhere = document(processedPage())
        permits = Channel(Channel.UNLIMITED)
        val reader = reader()
        runBlocking { reader.look() }
        nextStarted()
        assertThat(reader.progress.value[id]).isEqualTo(TextReading(0, 3))

        reader.cancel(id)

        until { cancelled.get() == 1 }
        assertThat(reader.progress.value).doesNotContainKey(id)
        // The other document is still read
        permits!!.trySend(Unit)
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
        assertThat(pagesOf(elsewhere).single().needsText).isFalse()
        assertThat(pagesOf(id).all { it.text == null }).isTrue()

        // Looked at again: nothing of the document cancelled is read
        reader.lookAndWait()
        assertThat(pagesOf(id).all { it.text == null }).isTrue()

        // A page of it worked again: its new image is read
        val cropped = image()
        runBlocking { documents.replaceProcessed(id, pages[1].id, cropped, PageSettings()) }
        permits = null
        reader.lookAndWait()
        assertThat(pagesOf(id).map { it.text?.source }).containsExactly(null, cropped, null)
    }

    @Test
    fun aNoteAnEditorHoldsIsWrittenOnceItIsGivenBack() {
        val page = processedPage()
        val id = document(page)
        // An editor with changes not saved yet, not the editor of the document of this reader
        NotesBeingEdited.begin(id)
        val reader = reader()
        reader.start()
        reader.lookAndWait()

        assertThat(read).hasSize(1)
        assertThat(pagesOf(id).single().text).isNull()
        assertThat(textFilesLeft()).isEmpty()

        NotesBeingEdited.end(id)

        until { pagesOf(id).single().text != null }
        assertThat(pagesOf(id).single().text!!.source).isEqualTo(page.processed)
        // Read once: the text kept is the one written
        assertThat(read).hasSize(1)
    }

    @Test
    fun theEditorOfTheDocumentHasTheTextWrittenOnItsBehalf() {
        val page = processedPage()
        val id = document(page)
        NotesBeingEdited.begin(id)
        val reader = reader()
        reader.attach(id)

        reader.lookAndWait()

        // The editor shows it and merges it into its save, as the pages it adds itself
        assertThat(pagesOf(id).single().text!!.source).isEqualTo(page.processed)
    }

    @Test
    fun theDocumentOfTheEditorIsReadFirst() {
        val first = document(processedPage())
        val second = document(processedPage(), processedPage())
        val reader = reader()
        reader.attach(second)

        reader.lookAndWait()

        val order = pagesOf(second).map { it.processed } + pagesOf(first).map { it.processed }
        assertThat(read.map(::name)).containsExactlyElementsOf(order)
    }

    @Test
    fun aPhotoThatWaitsForItsProcessingOrAPageTheScanWorksOnIsReadOnceItIsDone() {
        val waiting =
            NotePage(
                id = newPageId(),
                original = NoteFile(image(), "IMG.jpg", "image/jpeg"),
                settings = PageSettings(rotation = 90),
            )
        val worked = processedPage()
        val id = document(waiting, worked)
        busy.value = setOf(worked.id)
        val reader = reader()
        reader.start()

        reader.lookAndWait()
        assertThat(read).isEmpty()

        // Done with the page: it is read, the photo that waits still isn't (never its original)
        busy.value = emptySet()
        until { pagesOf(id)[1].text != null }
        assertThat(read.map(::name)).containsExactly(worked.processed)
        assertThat(pagesOf(id)[0].text).isNull()
    }

    @Test
    fun aPageIsReadAfterTheScanProcessedIt() {
        val id = document()
        val gate = CompletableDeferred<Unit>()
        val processor = CaptureProcessor { original, settings, _ ->
            gate.await()
            ProcessedCapture(original.reversedArray(), "jpg", settings)
        }
        val scanner =
            DocumentScanner(
                app,
                databaseFlow,
                processor,
                ScanJournal(File(app.noBackupFilesDir, "scan-journal-ocr.txt")),
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val reader =
            PageTextReader(
                app,
                databaseFlow,
                recognizer,
                languages = { languages },
                busy = scanner.processing,
                scope = scope,
                settleMillis = 0,
            )
        reader.start()
        val photo =
            ByteArrayOutputStream()
                .also {
                    Bitmap.createBitmap(12, 9, Bitmap.Config.ARGB_8888)
                        .compress(Bitmap.CompressFormat.JPEG, 90, it)
                }
                .toByteArray()

        runBlocking { scanner.addCapture(id, CapturedPhoto(photo, 0)) }
        runBlocking { reader.look() }
        assertThat(read).isEmpty()
        gate.complete(Unit)

        until { pagesOf(id).single().text != null }
        val page = pagesOf(id).single()
        assertThat(page.text!!.source).isEqualTo(page.processed)
        assertThat(read.map(::name)).containsExactly(page.processed)
    }

    @Test
    fun aPageWhoseImageIsNotOnThePhoneYetIsReadOnceItComes() {
        // Received from the computer: the note first, its files after it
        val page =
            NotePage(
                id = newPageId(),
                original = NoteFile("photo.jpg", "IMG.jpg", "image/jpeg"),
                processed = "${newPageId()}.jpg",
            )
        val id = document(page)
        val reader = reader()
        reader.start()
        reader.lookAndWait()
        assertThat(read).isEmpty()

        image(page.processed!!)
        runBlocking { AttachmentHashes.of(app, SUBFOLDER_IMAGES, page.processed!!) }

        until { pagesOf(id).single().text != null }
        assertThat(read.map(::name)).containsExactly(page.processed)
    }

    @Test
    fun aDocumentInTheBinIsNotRead() {
        document(processedPage(), folder = Folder.DELETED)

        reader().lookAndWait()

        assertThat(read).isEmpty()
    }

    @Test
    fun theTextTakenFromAnImportedPdfIsKeptAndOnlyItsPagesWithoutTextAreRead() {
        File(files, "contract.pdf").writeText("%PDF-1.7 test")
        val pdf =
            NotePage(
                id = newPageId(),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 3,
            )
        val id = document(pdf)
        // Its text taken from the PDF at the import: its second page has none (scanned elsewhere)
        val taken =
            PageTextFile(
                engine = "pdf",
                pages =
                    listOf(
                        PageTextContent("Conditions générales", PageTextOrigin.PDF),
                        PageTextContent("", PageTextOrigin.NONE),
                        PageTextContent("Signature", PageTextOrigin.PDF),
                    ),
            )
        runBlocking {
            assertThat(documents.writeText(id, pdf.id, pdf.fingerprint, taken, partial = true))
                .isEqualTo(PageTextWrite.WRITTEN)
        }
        assertThat(pagesOf(id).single().needsText).isTrue()

        reader().lookAndWait()

        assertThat(read.map(::name)).containsExactly("contract.pdf#1")
        val stored = pagesOf(id).single()
        assertThat(stored.needsText).isFalse()
        assertThat(stored.text!!.partial).isFalse()
        val text = textOf(stored)!!
        assertThat(text.pages.map { it.text })
            .containsExactly("Conditions générales", "Texte lu sur contract.pdf#1", "Signature")
        assertThat(text.pages.map { it.origin })
            .containsExactly(PageTextOrigin.PDF, PageTextOrigin.OCR, PageTextOrigin.PDF)
        // The PDF itself never changes (D4, D36)
        assertThat(stored.original).isEqualTo(pdf.original)
        assertThat(File(files, "contract.pdf").readText()).isEqualTo("%PDF-1.7 test")
    }

    @Test
    fun aTextWrittenMeanwhileIsNeverWrittenOver() {
        val page = processedPage()
        val id = document(page)
        // Received from another phone while this one reads the page
        duringReading = {
            documents.writeText(
                id,
                page.id,
                page.fingerprint,
                PageTextFile(engine = "other", pages = listOf(PageTextContent("Lu ailleurs"))),
            )
        }

        reader().lookAndWait()

        val stored = pagesOf(id).single()
        assertThat(textOf(stored)!!.pages.single().text).isEqualTo("Lu ailleurs")
        assertThat(textFilesLeft()).containsExactly(stored.text!!.file)
    }

    @Test
    fun aPageThatCanNotBeReadIsNotTriedAgainBeforeTheAppStartsAgain() {
        val id = document(processedPage())
        failing = true
        val reader = reader()

        reader.lookAndWait()
        reader.lookAndWait()

        assertThat(started.tryReceive().isSuccess).isTrue()
        assertThat(started.tryReceive().isSuccess).isFalse()
        assertThat(pagesOf(id).single().text).isNull()
    }

    @Test
    fun nothingIsReadWithoutALanguage() {
        val id = document(processedPage())
        languages = emptyList()

        reader().lookAndWait()

        assertThat(started.tryReceive().isSuccess).isFalse()
        assertThat(pagesOf(id).single().text).isNull()
    }

    @Test
    fun theProgressCountsThePagesOfTheDocument() {
        File(files, "contract.pdf").writeText("%PDF-1.7 test")
        val pdf =
            NotePage(
                id = newPageId(),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 2,
            )
        val page = processedPage()
        val id = document(page, pdf)
        permits = Channel(Channel.UNLIMITED)
        val reader = reader()
        runBlocking { reader.look() }

        nextStarted()
        assertThat(reader.readingPage.value).isEqualTo(page.id)
        assertThat(reader.progress.value).containsEntry(id, TextReading(0, 3))
        permits!!.trySend(Unit)
        nextStarted()
        until { reader.readingPage.value == pdf.id }
        assertThat(reader.progress.value).containsEntry(id, TextReading(1, 3))
        permits!!.trySend(Unit)
        nextStarted()
        until { reader.progress.value[id] == TextReading(2, 3) }
        permits!!.trySend(Unit)
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }

        assertThat(reader.progress.value).isEmpty()
        assertThat(reader.readingPage.value).isNull()
        assertThat(pagesOf(id).none { it.needsText }).isTrue()
    }

    @Test
    fun whenTheAppIsNotOnScreenAJobEndsTheReading() {
        document(processedPage())
        val reader = reader()

        // Not on screen (a page received by the periodic synchronisation)
        reader.lookAndWait()
        assertThat(scheduled.get()).isEqualTo(1)

        // On screen: read there
        reader.onForeground()
        document(processedPage())
        reader.lookAndWait()
        assertThat(scheduled.get()).isEqualTo(1)

        // Left while pages are being read
        document(processedPage())
        permits = Channel(Channel.UNLIMITED)
        runBlocking { reader.look() }
        nextStarted()
        reader.onBackground()
        assertThat(scheduled.get()).isEqualTo(2)
        permits!!.trySend(Unit)
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
    }

    @Test
    fun theJobReadsEverythingLeft() {
        val id = document(processedPage(), processedPage())
        val reader = reader()
        val worker =
            TestListenableWorkerBuilder<PageTextWorker>(app)
                .setWorkerFactory(
                    object : WorkerFactory() {
                        override fun createWorker(
                            appContext: Context,
                            workerClassName: String,
                            workerParameters: WorkerParameters,
                        ): ListenableWorker = PageTextWorker(appContext, workerParameters, reader)
                    }
                )
                .build()

        val result = runBlocking { worker.doWork() }

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(pagesOf(id).none { it.needsText }).isTrue()
    }

    @Test
    fun theJobIsTriedAgainWhenItsTimeIsUp() {
        document(processedPage())
        permits = Channel(Channel.UNLIMITED)
        val reader = reader()

        val done = runBlocking { reader.readAll(timeoutMillis = 200) }

        assertThat(done).isFalse()
        permits!!.trySend(Unit)
        runBlocking { withTimeout(10_000) { reader.awaitIdle() } }
        assertThat(runBlocking { reader.readAll(timeoutMillis = 200) }).isTrue()
    }
}
