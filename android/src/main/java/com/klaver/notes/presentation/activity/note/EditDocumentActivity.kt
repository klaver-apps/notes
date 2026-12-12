package com.klaver.notes.presentation.activity.note

import android.content.ActivityNotFoundException
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.isVisible
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.R
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.export.DocumentExportFormat
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.document.export.documentShareIntent
import com.klaver.notes.data.document.export.documentViewIntent
import com.klaver.notes.data.document.export.sharedUris
import com.klaver.notes.data.document.imports.ImportFile
import com.klaver.notes.data.document.imports.ImportKind
import com.klaver.notes.data.document.imports.ImportSource
import com.klaver.notes.data.document.imports.MIME_PDF
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.imports.SharedFiles
import com.klaver.notes.data.document.imports.importKindOf
import com.klaver.notes.data.document.imports.sharedFiles
import com.klaver.notes.data.document.ocr.PageTextReader
import com.klaver.notes.data.document.ocr.TextReading
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.ReworkResult
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.SharedNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.documentcrop.Rotation
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.documentcrop.toQuad
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.documentpdf.UnreadablePageException
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.hideKeyboard
import com.klaver.notes.presentation.isLightColor
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setLightStatusAndNavBar
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.main.DocumentSource
import com.klaver.notes.presentation.view.note.action.AddPagesBottomSheet
import com.klaver.notes.presentation.view.note.document.DocumentExportModel
import com.klaver.notes.presentation.view.note.document.DocumentExportScreen
import com.klaver.notes.presentation.view.note.document.DocumentPageViewer
import com.klaver.notes.presentation.view.note.document.DocumentPagesHeader
import com.klaver.notes.presentation.view.note.document.ExportAction
import com.klaver.notes.presentation.view.note.document.PageTextSearch
import com.klaver.notes.presentation.view.note.document.PageViewerActions
import com.klaver.notes.presentation.view.note.document.PageWork
import com.klaver.notes.presentation.view.note.document.PdfPageCache
import com.klaver.notes.presentation.view.note.document.RecognizedTextSection
import com.klaver.notes.presentation.view.note.document.ScanReview
import com.klaver.notes.presentation.view.note.document.crop.PageCrop
import com.klaver.notes.presentation.view.note.document.crop.PageCropScreen
import com.klaver.notes.presentation.view.note.document.decodePage
import com.klaver.notes.presentation.view.note.document.documentInk
import com.klaver.notes.presentation.view.note.document.documentPageImages
import com.klaver.notes.presentation.view.note.document.firstPageNumbers
import com.klaver.notes.presentation.view.note.document.occurrencesOf
import com.klaver.notes.presentation.view.note.document.queryInHiddenLines
import com.klaver.notes.presentation.view.note.document.recognizedTexts
import com.klaver.notes.presentation.view.note.document.scan.CameraLog
import com.klaver.notes.presentation.view.note.document.scan.CameraModel
import com.klaver.notes.presentation.view.note.document.scan.DocumentCamera
import com.klaver.notes.presentation.view.note.document.scan.ScanCamera
import com.klaver.notes.presentation.view.note.document.showGoToPageDialog
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.documentTitleOf
import com.klaver.notes.utils.attachmentFileOrNull
import com.klaver.notes.utils.copyToClipBoard
import com.klaver.notes.utils.getFileName
import com.klaver.notes.utils.getMimeType
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.log
import com.klaver.notes.utils.wrapWithChooser
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * The editor of a document (sous-étape 09 of `archive/document-scanning`, design M5 B "Pages
 * first", M5 D, M5 E, M9, M10). The editor of a note, whose title, formatted text, labels, color,
 * reminders, archive, bin and hiding it keeps whole (in Views: the spans, the formatting and the
 * rules of the synchronisation are those of the notes), with the pages around them in Compose
 * (D18): the band of the pages at the top, the text read from them folded at the bottom, a page
 * opened in large over the editor.
 *
 * The pages are written in the database by [DocumentPages] at once, as the attachments of a note
 * ([showStoredChange] then shows them): a page is in the document as soon as it is added (Q1), and
 * the save of the text merges with them, never writes over them (`NoteModel.write`). What changes
 * them in the background (pages received, text read by the OCR, "text to read again") is shown as
 * any version written in the database.
 *
 * The pages come in by [addPages], where the scan (sous-étapes 10, 11) and the imports (13: images
 * of the gallery processed as photos then reviewed, PDFs kept as they are, files shared to the app,
 * [import]) are branched. The camera (10, design M2) is shown over the editor, in its window: each
 * photo is a page of the document at once ([DocumentScanner]), processed in the background
 * ("processing…", [pageWork]). "Finish" opens the review of the pages (11, design M4 A,
 * [finishScan]); the tools of a page (rotation, crop with its loupe, colour mode: 11, design M3 B)
 * are there, and "Edit" of a page opened in the editor opens that review on it (A23 of 21b,
 * [editPage]): the page is made again from its photo ([DocumentScanner.rework]). The text of the
 * pages is read in the background (12, [PageTextReader]), its pages first and on its behalf while
 * it is open: "reading the text" under the page, "Text: 1 page of 3", "Cancel" and a bar under the
 * band (design M10 B).
 */
class EditDocumentActivity : EditNoteActivity(Type.DOCUMENT), PageViewerActions {

    /**
     * What the phone does on each page now (design M10 B), by the identity of the page: processed
     * (10, `DocumentScanner.processing`), its text read (12, `PageTextReader.readingPage`).
     */
    val pageWork: StateFlow<Map<String, PageWork>>
        field = MutableStateFlow<Map<String, PageWork>>(emptyMap())

    /**
     * The words of the search that opened the document (a result of the search of the app): the
     * text read from the pages is unfolded when they are there, once read (the search of the bar
     * looks in it too, A2 of 21b).
     */
    private var searchedWords: String? = null

    /** The files of the texts of the pages, read, by their names (they never change). */
    internal val pageTexts: StateFlow<Map<String, PageTextFile>>
        field = MutableStateFlow<Map<String, PageTextFile>>(emptyMap())

    /** The page opened in large (design M5 D), `null` while none is. */
    internal val openedPage: StateFlow<String?>
        field = MutableStateFlow<String?>(null)

    /**
     * Counts the times the page opened is shown again on a page of the review: the viewer starts
     * again on [openedPage] even when it is the page it was opened on (it may have turned since).
     */
    private val openedPageShown = MutableStateFlow(0)

    /**
     * The page whose "Edit" opened the review (A23 of 21b), `null` when the review was not opened
     * so: closing the review then goes back to the page opened.
     */
    private var editedPage: String? = null

    /** The page the review shows in large. */
    private var reviewPage: String? = null

    internal val recognizedTextUnfolded = MutableStateFlow(false)

    /**
     * Whether the text read from the pages shows every line, not only the readable ones ("Show
     * all", or a word searched in a line hidden).
     */
    internal val recognizedTextShowsAll = MutableStateFlow(false)

    /** The search of the bar in the text read from the pages, `null` without search (A2 of 21b). */
    internal val pageTextSearch: StateFlow<PageTextSearch?>
        field = MutableStateFlow<PageTextSearch?>(null)

    /** The results of the search in the text of the document, before those of the pages. */
    private var bodyResults = 0

    private lateinit var recognizedTextView: View

    /**
     * The search of the bar looks in the text of the document, then in the text read from its pages
     * (A2 of sous-étape 21b, Q3), unfolded when the words are there.
     */
    override suspend fun highlightSearchResults(search: String): Int {
        bodyResults = super.highlightSearchResults(search)
        if (search.isEmpty()) {
            recognizedTextScroll = null
            pageTextSearch.value = null
            return bodyResults
        }
        val read = noteModel.shownPages.value.recognizedTexts(pageTexts.value)
        val (inPages, inHiddenLines) =
            withContext(Dispatchers.Default) {
                read.occurrencesOf(search).sumOf { it.size } to read.queryInHiddenLines(search)
            }
        if (inPages > 0) recognizedTextUnfolded.value = true
        // The results count the whole text: a line hidden that holds one is shown
        if (inHiddenLines) recognizedTextShowsAll.value = true
        pageTextSearch.value = PageTextSearch(search)
        return bodyResults + inPages
    }

    override fun selectSearchResult(resultPos: Int) {
        recognizedTextScroll = null
        val inPages = resultPos - bodyResults
        if (resultPos < 0 || inPages < 0) {
            super.selectSearchResult(resultPos)
            pageTextSearch.update { it?.copy(selected = null) }
            return
        }
        super.selectSearchResult(-1)
        // Folded again by hand meanwhile: unfolded to show it
        recognizedTextUnfolded.value = true
        pageTextSearch.update { it?.copy(selected = inPages) }
    }

    /**
     * Where the editor scrolls to show the result selected in the text read from the pages, kept
     * while the section unfolds (its size grows, the editor can't scroll that far yet), and while
     * the editor can't scroll that far: a result at the end of the pages, shown at the bottom of
     * the screen, is scrolled to again when the keyboard of the search opens and shrinks it (A11 of
     * 21b). Forgotten when the user touches the screen.
     */
    private var recognizedTextScroll: Int? = null

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) recognizedTextScroll = null
        return super.dispatchTouchEvent(event)
    }

    /**
     * Scrolls the editor to [top], a line of the text read from the pages (in its view), a third of
     * the screen below the top.
     */
    private fun scrollToRecognizedText(top: Int) {
        var y = top
        var view: View = recognizedTextView
        while (true) {
            y += view.top
            val parent = view.parent as? View ?: break
            if (parent === binding.ScrollView) break
            view = parent
        }
        recognizedTextScroll = (y - binding.ScrollView.height / 3).coerceAtLeast(0)
        applyRecognizedTextScroll()
    }

    private fun applyRecognizedTextScroll() {
        val target = recognizedTextScroll ?: return
        binding.ScrollView.scrollTo(0, target)
        if (binding.ScrollView.scrollY >= target) recognizedTextScroll = null
    }

    /** The ink of the note on its color, `null` for a note without color (Ardoise). */
    private val noteInk = MutableStateFlow<Color?>(null)

    /** Where the first pages of a new document come from (MainActivity.startNewDocument). */
    private var newDocumentSource: DocumentSource? = null

    private lateinit var pageViewer: ComposeView

    /** The camera (sous-étape 10), over the editor while [CameraModel.isOpen]. */
    private lateinit var cameraView: ComposeView

    internal val cameraModel: CameraModel by viewModel()
    private val scanner: DocumentScanner by inject()
    private val textReader: PageTextReader by inject()

    /** The document whose pages [textReader] reads on behalf of this editor, 0 for none. */
    private var attachedId = 0L

    /** How far the reading of the text of the pages of this document is (design M10 B). */
    internal val textReading: StateFlow<TextReading?>
        field = MutableStateFlow<TextReading?>(null)
    private val scanCamera: ScanCamera by inject()

    /** The title the camera shows, read when it opens. */
    private val cameraTitle = MutableStateFlow("")

    /**
     * The page the review of the scan (design M4 A) starts on, `null` while it is closed; and the
     * title it shows.
     */
    internal val reviewStart: StateFlow<String?>
        field = MutableStateFlow<String?>(null)

    private val reviewTitle = MutableStateFlow("")

    /** The crop of a page (design M3 B), `null` while none is open. */
    internal val pageCrop: StateFlow<PageCrop?>
        field = MutableStateFlow<PageCrop?>(null)

    private lateinit var reviewView: ComposeView
    private lateinit var cropView: ComposeView

    private val reviewBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = closeReview()
        }

    private val cropBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = closeCrop()
        }

    private val cameraBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = closeCamera()
        }

    private val pageViewerBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = close()
        }

    private val pdfRenderer: PdfPageRenderer by inject()

    private val exports: DocumentExports by inject()

    /** The screen "Export" (sous-étape 15, design M6 B2), over the editor while open. */
    internal val exportModel by lazy { DocumentExportModel(exports, lifecycleScope) }

    private lateinit var exportView: ComposeView

    private val exportBack =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = closeExport()
        }

    /** Opened from "Share" of a document selected in a list: the screen "Export" at once. */
    private var exportOnStart = false

    /** "Save" of a PDF, or of a single image: a new file chosen in the selector of the system. */
    private val saveFile =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.data?.takeIf { result.resultCode == RESULT_OK }?.let(::saveTo)
        }

    /** "Save" of the images of several pages: a folder chosen in the selector of the system. */
    private val saveFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let(::saveJpegsTo)
        }

    /** The pages of the PDFs drawn, kept while the editor is on screen (A29 of 21b). */
    private val pdfPages = PdfPageCache()

    private val images by lazy { documentPageImages(::imageOf, ::pdfOf, pdfRenderer, pdfPages) }

    /** The files shared to the app that a new document starts with (`SEND`, `SEND_MULTIPLE`). */
    private var pendingShare: SharedFiles? = null

    /** The images of the gallery (sous-étape 13), by the picker of the system: no permission. */
    private val pickImages =
        registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            import(
                uris.map { uri ->
                    val type =
                        mimeTypeOf(uri)?.takeIf { importKindOf(it) == ImportKind.IMAGE }
                            ?: uri.lastPathSegment?.getMimeType()?.takeIf {
                                importKindOf(it) == ImportKind.IMAGE
                            }
                            ?: MIME_IMAGE
                    ImportSource(uri, ImportKind.IMAGE, type)
                }
            )
        }

    /** PDF files (sous-étape 13), by the selector of documents of the system. */
    private val pickPdfs =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            import(uris.map { ImportSource(it, ImportKind.PDF, MIME_PDF) })
        }

    override val topActions: List<EditAction>
        get() = DOCUMENT_TOP_ACTIONS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        newDocumentSource =
            if (savedInstanceState != null || intent.hasExtra(EXTRA_SELECTED_BASE_NOTE)) null
            else
                intent.getStringExtra(EXTRA_DOCUMENT_SOURCE)?.let { name ->
                    DocumentSource.entries.firstOrNull { it.name == name }
                }
        searchedWords =
            intent.getStringExtra(EXTRA_INITIAL_SEARCH_QUERY)?.takeIf { it.isNotBlank() }
        exportOnStart =
            savedInstanceState == null && intent.getBooleanExtra(EXTRA_OPEN_EXPORT, false)
        addDocumentParts()
        binding.EnterBody.setHint(R.string.document_text_hint)
        if (exportOnStart) {
            exportOnStart = false
            // Once the pages of the document are read
            lifecycleScope.launch {
                withTimeoutOrNull(OPEN_EXPORT_WAIT_MILLIS) {
                    noteModel.shownPages.first { it.isNotEmpty() }
                }
                openExport()
            }
        }
        lifecycleScope.launch { noteModel.shownPages.collect { readTexts(it) } }
        lifecycleScope.launch {
            noteModel.shownPages.collect { pages ->
                // The export takes the pages as they are now; nothing left to export: closed
                if (pages.isEmpty()) closeExport() else exportModel.updatePages(pages)
            }
        }
        lifecycleScope.launch {
            noteModel.shownPages.collect { pages ->
                // The last page deleted (here, or on another device): nothing left to show
                if (pages.isEmpty() && openedPage.value != null) close()
                if (pages.isEmpty() && reviewStart.value != null) closeReview()
                // The page cropped gone
                pageCrop.value?.let { crop ->
                    if (pages.none { it.id == crop.page.id }) closeCrop()
                }
                // A photo taken while the app was stopped before its page was processed
                if (noteModel.id != 0L) scanner.resume(noteModel.id, pages)
                // The text of its pages is read on behalf of the editor, its pages first
                attachReading(noteModel.id)
            }
        }
        lifecycleScope.launch {
            combine(scanner.processing, textReader.readingPage, noteModel.shownPages) {
                    processing,
                    reading,
                    pages ->
                    val ids = pages.mapTo(HashSet()) { it.id }
                    val work = HashMap<String, PageWork>()
                    reading?.takeIf { it in ids }?.let { work[it] = PageWork.READING }
                    processing.filter { it in ids }.forEach { work[it] = PageWork.PROCESSING }
                    work
                }
                .collect { pageWork.value = it }
        }
        lifecycleScope.launch {
            combine(textReader.progress, noteModel.shownPages.map { noteModel.id }) { progress, id
                    ->
                    progress[id]
                }
                .collect { textReading.value = it }
        }
        lifecycleScope.launch { cameraModel.isOpen.collect(::showCamera) }
    }

    private fun attachReading(noteId: Long) {
        if (noteId == attachedId) return
        if (attachedId != 0L) textReader.detach(attachedId)
        attachedId = noteId
        textReader.attach(noteId)
    }

    override fun onStart() {
        super.onStart()
        CameraLog.d { "activity: onStart (camera open ${cameraModel.isOpen.value})" }
    }

    override fun onResume() {
        super.onResume()
        CameraLog.d { "activity: onResume (camera open ${cameraModel.isOpen.value})" }
    }

    override fun onPause() {
        CameraLog.d { "activity: onPause (camera open ${cameraModel.isOpen.value})" }
        super.onPause()
    }

    override fun onStop() {
        CameraLog.d {
            "activity: onStop (camera open ${cameraModel.isOpen.value}, " +
                "changing configuration $isChangingConfigurations)"
        }
        super.onStop()
    }

    override fun onDestroy() {
        CameraLog.d {
            "activity: onDestroy (camera open ${cameraModel.isOpen.value}, " +
                "finishing $isFinishing, changing configuration $isChangingConfigurations)"
        }
        if (attachedId != 0L) textReader.detach(attachedId)
        attachedId = 0L
        // The copies shared or opened, once the editor is left (kept while it is only recreated:
        // the other app may not have read them yet)
        if (isFinishing) exports.deleteShared()
        pdfPages.clear()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Left (another app, the screen off) or the memory short: the pages of the PDFs are
        // forgotten, those of a hidden note too
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) pdfPages.clear()
    }

    /** "Cancel" of the reading of the text (design M10 B): its pages are not read for now. */
    fun cancelReading() {
        if (noteModel.id != 0L) textReader.cancel(noteModel.id)
    }

    override fun initEditor() {
        super.initEditor()
        // Registered after those of the editor of the notes, in the order they are shown one over
        // the other: the camera (over everything) closes first, then the crop, the review, the
        // page opened
        onBackPressedDispatcher.addCallback(this, pageViewerBack)
        onBackPressedDispatcher.addCallback(this, reviewBack)
        onBackPressedDispatcher.addCallback(this, exportBack)
        onBackPressedDispatcher.addCallback(this, cropBack)
        onBackPressedDispatcher.addCallback(this, cameraBack)
    }

    /** A new document starts with its pages, not with the keyboard. */
    override fun configureUI() {
        binding.EnterTitle.setOnNextAction { binding.EnterBody.requestFocus() }
        newDocumentSource?.let { source ->
            newDocumentSource = null
            addPages(source)
        }
        pendingShare?.let { shared ->
            pendingShare = null
            // Only when a file was left out: a text shared alone has none (A16 of 21b)
            if (shared.refused > 0) {
                showToast(
                    resources.getQuantityString(
                        R.plurals.files_not_for_document,
                        shared.refused,
                        shared.refused,
                    )
                )
            }
            import(shared.sources)
        }
    }

    /**
     * Shared to the app (`SEND`, `SEND_MULTIPLE` of images and PDFs): its text and its subject are
     * those of the document, its files become its pages ([import], once the document is created),
     * never attachments. A title that ends with the extension of an image or a PDF loses it, as on
     * the computer (A14 of 21b): the app Files gives the file as the data of the intent too, whose
     * name is the title.
     */
    override fun handleSharedNote(baseNote: SharedNote) {
        super.handleSharedNote(
            baseNote.copy(
                title = documentTitleOf(baseNote.title),
                images = emptyList(),
                files = emptyList(),
            )
        )
        pendingShare = intent.sharedFiles(::mimeTypeOf)
    }

    private fun mimeTypeOf(uri: Uri): String? = contentResolver.getType(uri)

    /**
     * Closed: the pages as the database has them first, so that a page just added is never taken
     * for an empty document (closed empty, a document is deleted).
     */
    override suspend fun checkSave() {
        showStoredChange()
        super.checkSave()
    }

    override fun setColor() {
        super.setColor()
        noteInk.value =
            if (noteModel.color == BaseNote.COLOR_DEFAULT) null
            else Color(getContrastFontColor(colorInt))
    }

    public override fun openAddBottomSheet() {
        if (supportFragmentManager.findFragmentByTag(AddPagesBottomSheet.TAG) != null) return
        AddPagesBottomSheet().show(supportFragmentManager, AddPagesBottomSheet.TAG)
    }

    /**
     * Adds pages to the document from [source] (design M5 E, M9): the entry point of the scan (10,
     * 11), of the images of the gallery and of the PDFs (13), which write the pages with
     * [DocumentPages.add] for the note
     * [NoteModel.id][com.klaver.notes.presentation.viewmodel.edit.NoteModel.id] and show them with
     * [showStoredChange] (see [changePages]). Not there yet: said so.
     */
    fun addPages(source: DocumentSource) {
        try {
            when (source) {
                DocumentSource.SCAN -> openCamera()
                DocumentSource.GALLERY ->
                    pickImages.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                DocumentSource.PDF -> pickPdfs.launch(arrayOf(MIME_PDF))
            }
        } catch (_: ActivityNotFoundException) {
            showToast(R.string.no_app_to_pick_files)
        }
    }

    /**
     * Imports [sources] into the document, in their order (sous-étape 13): each image becomes a
     * page processed as a photo of the camera, then the review of the pages opens on the first one
     * (design M4 A: crop, rotation, colour, as after a scan); each PDF is one block kept as it is,
     * with the text taken out of it (D4, D36). Goes on when the editor is left; what could not be
     * read is said.
     */
    internal fun import(sources: List<ImportSource>) {
        if (sources.isEmpty()) return
        val noteId = noteModel.id
        if (noteId == 0L) return
        lifecycleScope.launch {
            val files =
                withContext(Dispatchers.IO) {
                    sources.map { source ->
                        ImportFile(
                            source.kind,
                            source.mimeType,
                            runCatching { getFileName(source.uri) }.getOrNull(),
                        ) {
                            contentResolver.openInputStream(source.uri)
                        }
                    }
                }
            val result = scanner.import(noteId, files)
            showStoredChange()
            if (result.failed > 0) {
                showToast(
                    resources.getQuantityString(
                        R.plurals.files_not_imported,
                        result.failed,
                        result.failed,
                    )
                )
            }
            val images = result.pages.filter { it.kind == NotePageKind.IMAGE }.map { it.id }
            // The pages of the images reviewed as those of a scan (M4 A)
            if (images.isNotEmpty() && !isFinishing) finishScan(images)
        }
    }

    /**
     * Opens the camera over the editor (design M2), for a new series of pages; the access to the
     * camera is asked then, at the first scan.
     */
    fun openCamera() {
        CameraLog.d { "activity: openCamera, lifecycle ${lifecycle.currentState}" }
        hideKeyboardUnder()
        cameraTitle.value = binding.EnterTitle.text?.toString().orEmpty()
        cameraModel.open()
    }

    /**
     * Hides the keyboard of the title or the text before a screen opens over them (the page opened,
     * the camera, the review, the crop): it stayed over them (A3 of sous-étape 21b).
     */
    private fun hideKeyboardUnder() {
        hideKeyboard(currentFocus ?: window.decorView)
        // Opened from a sheet ("Add pages" › "Scan", A31 of 21b), the keyboard was the sheet's:
        // when it went, the system gave it back to the text still focused, over the camera
        currentFocus?.clearFocus()
    }

    /** Closes the camera: the pages taken are already in the document (Q1). */
    fun closeCamera() {
        CameraLog.d { "activity: closeCamera, lifecycle ${lifecycle.currentState}" }
        cameraModel.close()
    }

    /**
     * "Finish" of the camera, with the pages taken since it opened, in order ([pageIds], each with
     * the frame found on its photo in its settings): the camera closes and the review of the pages
     * opens on the first one (design M4 A). Without a page, the camera only closes.
     */
    fun finishScan(pageIds: List<String>) {
        closeCamera()
        pageIds.firstOrNull()?.let(::openReview)
    }

    /** Opens the review of the pages (design M4 A) on the page [pageId]. */
    fun openReview(pageId: String) {
        hideKeyboardUnder()
        reviewTitle.value =
            binding.EnterTitle.text?.toString()?.takeIf { it.isNotBlank() }
                ?: getString(R.string.new_document)
        reviewStart.value = pageId
        reviewView.isVisible = true
        reviewBack.isEnabled = true
        updateBars()
    }

    /**
     * "Edit" of the page opened (A23 of 21b): the review of the pages (design M4 A), its tools and
     * its band, on that page. Closed, it goes back to the page opened.
     */
    fun editPage(pageId: String) {
        editedPage = pageId
        openReview(pageId)
    }

    /**
     * "Done" of the review: the pages are in the document already (Q1), it shows them. Opened by
     * "Edit" of a page opened, it goes back to that page opened, on the page the review showed
     * last; to the editor when the page edited was deleted.
     */
    fun closeReview() {
        reviewStart.value = null
        reviewView.isVisible = false
        reviewBack.isEnabled = false
        val edited = editedPage
        editedPage = null
        if (edited != null && openedPage.value != null) {
            val pages = noteModel.shownPages.value
            if (pages.none { it.id == edited }) close()
            else {
                openedPage.value = reviewPage?.takeIf { id -> pages.any { it.id == id } } ?: edited
                openedPageShown.value++
            }
        }
        reviewPage = null
        updateBars()
    }

    private fun showCamera(open: Boolean) {
        CameraLog.d { "activity: showCamera($open), lifecycle ${lifecycle.currentState}" }
        if (!::cameraView.isInitialized) return
        cameraView.isVisible = open
        CameraLog.d { "activity: cameraView visible = $open done" }
        cameraBack.isEnabled = open
        updateBars()
    }

    /**
     * The bars of the system on what is shown on top: always dark on the camera and the crop, on
     * the background of the app on the review and a page opened, on the color of the note else.
     */
    private fun updateBars() {
        window.setLightStatusAndNavBar(
            when {
                cameraModel.isOpen.value || pageCrop.value != null -> false
                reviewStart.value != null ||
                    openedPage.value != null ||
                    exportModel.state.value != null -> !isNightMode()
                else -> colorInt.isLightColor()
            }
        )
    }

    /**
     * Changes the pages in the database ([DocumentPages], one transaction that reads then writes),
     * then shows them: merged with what the editor shows, its text not saved yet included.
     */
    internal fun changePages(change: suspend DocumentPages.(noteId: Long) -> Boolean) {
        val pages = noteModel.documentPages ?: return
        lifecycleScope.launch { if (pages.change(noteModel.id)) showStoredChange() }
    }

    /** Moves the page [pageId] to [index] (design R2: touch and hold, then drag). */
    fun movePage(pageId: String, index: Int) = changePages { move(it, pageId, index) }

    /** Opens the page [pageId] in large (design M5 D). */
    fun openPage(pageId: String) {
        hideKeyboardUnder()
        openedPage.value = pageId
        pageViewer.isVisible = true
        pageViewerBack.isEnabled = true
        // The page is on the background of the app, not on the color of the note
        updateBars()
    }

    override fun close() {
        openedPage.value = null
        pageViewer.isVisible = false
        pageViewerBack.isEnabled = false
        updateBars()
    }

    override fun share(page: NotePage) {
        val file = imageOf(page)?.takeIf { it.exists() } ?: return
        val intent =
            Intent(Intent.ACTION_SEND)
                .setType(page.original?.mimeType?.takeIf { it.startsWith("image/") } ?: "image/*")
                .putExtra(Intent.EXTRA_STREAM, getUriForFile(file))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(intent.wrapWithChooser(this))
    }

    /**
     * Opens the screen "Export" of the document (design M6 B2): its pages as the editor shows them,
     * the title being typed, the quality of the export by default (D31, design M8 A). Without page,
     * nothing to export: said so.
     */
    fun openExport() {
        val pages = noteModel.shownPages.value
        if (pages.isEmpty()) {
            showToast(R.string.export_no_pages)
            return
        }
        exportModel.open(
            pages,
            binding.EnterTitle.text?.toString().orEmpty().trim(),
            preferences.documentExportQuality.value,
            getString(R.string.document_file_name),
        )
        exportView.isVisible = true
        exportBack.isEnabled = true
        updateBars()
    }

    /** Back, or the arrow of the screen "Export": the copies shared or opened are deleted. */
    fun closeExport() {
        if (exportModel.state.value == null) return
        exportModel.close()
        exports.deleteShared()
        exportView.isVisible = false
        exportBack.isEnabled = false
        updateBars()
    }

    /** A button of the screen "Export" (design M6 B2). */
    internal fun exportAction(action: ExportAction) {
        val state = exportModel.state.value ?: return
        when (action) {
            ExportAction.SHARE,
            ExportAction.OPEN ->
                runExport(action) { export ->
                    val files =
                        exports.sharedFiles(
                            export.pages,
                            export.name,
                            export.title,
                            export.format,
                            export.quality.scanQuality,
                        )
                    val uris = sharedUris(files)
                    startActivity(
                        if (action == ExportAction.SHARE)
                            documentShareIntent(uris, export.format, export.title)
                        else documentViewIntent(uris.first(), export.format)
                    )
                }
            ExportAction.SAVE -> {
                val name = state.name
                try {
                    if (state.format == DocumentExportFormat.JPEG && state.pageCount > 1) {
                        saveFolder.launch(null)
                    } else {
                        val intent =
                            Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType(state.format.mimeType)
                                .putExtra(Intent.EXTRA_TITLE, "$name.${state.format.extension}")
                        saveFile.launch(intent)
                    }
                } catch (_: ActivityNotFoundException) {
                    showToast(R.string.no_app_to_pick_files)
                }
            }
        }
    }

    /** "Save" of a PDF or of a single image: written to the file [uri] chosen. */
    internal fun saveTo(uri: Uri) =
        runExport(ExportAction.SAVE, cleanUp = { deleteDocument(uri) }) { export ->
            withContext(Dispatchers.IO) {
                (contentResolver.openOutputStream(uri) ?: throw IOException("Can not open $uri"))
                    .use { output ->
                        when (export.format) {
                            DocumentExportFormat.PDF ->
                                exports.writePdf(
                                    export.pages,
                                    export.title,
                                    export.quality.scanQuality,
                                    output,
                                )
                            DocumentExportFormat.JPEG ->
                                exports.writeJpegs(export.pages, export.quality.scanQuality) {
                                    _,
                                    jpeg ->
                                    output.write(jpeg)
                                }
                        }
                    }
            }
            val name = DocumentFile.fromSingleUri(this, uri)?.name ?: export.fileName
            showToast(getString(R.string.document_exported, name))
        }

    /** "Save" of the images of several pages: one file a page in the folder [uri] chosen. */
    internal fun saveJpegsTo(uri: Uri) =
        runExport(ExportAction.SAVE) { export ->
            val folder =
                DocumentFile.fromTreeUri(this, uri) ?: throw IOException("Not a folder: $uri")
            val saved =
                exports.saveJpegs(export.pages, export.name, export.quality.scanQuality, folder)
            showToast(resources.getQuantityString(R.plurals.document_images_saved, saved, saved))
        }

    /**
     * Runs the export [block] for [action], what fails said by a short message; [cleanUp] after a
     * failure (the file chosen, left empty).
     */
    private fun runExport(
        action: ExportAction,
        cleanUp: suspend () -> Unit = {},
        block: suspend (DocumentExportModel.Export) -> Unit,
    ) {
        lifecycleScope.launch {
            val message =
                try {
                    exportModel.run(action, block)
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ActivityNotFoundException) {
                    R.string.no_app_to_open_export
                } catch (e: MissingPageFilesException) {
                    R.string.export_missing_files
                } catch (e: UnreadablePageException) {
                    log(TAG, "A page of the export can't be read", e)
                    R.string.export_unreadable_page
                } catch (e: IllegalArgumentException) {
                    R.string.export_no_pages
                } catch (e: Exception) {
                    // Storage full, the provider of the file chosen that refuses
                    log(TAG, "The export of the document failed", e)
                    R.string.export_failed
                }
            if (message != null) {
                cleanUp()
                showToast(message)
            }
        }
    }

    /**
     * Deletes the document [uri] created by the selector of the system for an export that failed.
     */
    private suspend fun deleteDocument(uri: Uri) =
        withContext(Dispatchers.IO) {
            try {
                DocumentFile.fromSingleUri(this@EditDocumentActivity, uri)?.delete()
            } catch (e: Exception) {
                log(TAG, "The file left by the export can't be deleted", e)
            }
        }

    /** Turns the page by a quarter of a turn: made again from its photo. */
    override fun rotate(page: NotePage, clockwise: Boolean) =
        reworkPage(page.id) {
            it.copy(rotation = Rotation.fromDegrees(it.rotation).turned(clockwise).degrees)
        }

    /** Works the page again in the colour mode [mode] (`null`: automatic), from its photo. */
    override fun setColorMode(page: NotePage, mode: PageColorMode?) =
        reworkPage(page.id) { it.copy(colorMode = mode) }

    /**
     * Opens the crop of the page (design M3 B) on its photo, read off the main thread. A photo just
     * taken is processed first (its frame is found then), and a photo not on the phone yet can't be
     * cropped: said so.
     */
    override fun crop(page: NotePage) {
        if (page.kind != NotePageKind.IMAGE || page.original == null) return
        if (page.awaitsProcessing || page.id in scanner.processing.value) {
            showToast(R.string.page_still_processing)
            return
        }
        val file = originalOf(page)?.takeIf { it.exists() }
        if (file == null) {
            showToast(R.string.page_original_missing)
            return
        }
        val pages = noteModel.shownPages.value
        val number =
            pages.firstPageNumbers().getOrElse(pages.indexOfFirst { it.id == page.id }) { 1 }
        val crop = PageCrop(page, number)
        hideKeyboardUnder()
        pageCrop.value = crop
        cropView.isVisible = true
        cropBack.isEnabled = true
        updateBars()
        lifecycleScope.launch {
            val photo =
                withContext(Dispatchers.IO) { decodePage(file, CROP_PHOTO_SIDE)?.asAndroidBitmap() }
            if (photo == null) {
                showToast(R.string.page_rework_failed)
                if (pageCrop.value === crop) closeCrop()
            } else crop.photo = photo
        }
    }

    /** "Cancel" of the crop, or Back: nothing changes. */
    fun closeCrop() {
        pageCrop.value = null
        cropView.isVisible = false
        cropBack.isEnabled = false
        updateBars()
    }

    /** "Apply" of the crop: the page is made again with its frame and its rotation, if changed. */
    fun applyCrop() {
        val crop = pageCrop.value ?: return
        val change = crop.change()
        closeCrop()
        if (change != null) reworkPage(crop.page.id) { change.applyTo(it) }
    }

    /** "Detect" of the crop: the frame of the page found on its photo, else said so. */
    fun detectPage() {
        val crop = pageCrop.value ?: return
        if (crop.detecting) return
        crop.detecting = true
        lifecycleScope.launch {
            val quad = scanner.detect(crop.page)
            crop.detecting = false
            if (quad == null) showToast(R.string.crop_no_page_found)
            else crop.setQuad(quad.toQuad())
        }
    }

    /**
     * Makes the page [pageId] again from its photo, with the settings [change] gives (in the
     * background of the app: it goes on when the editor is left), then shows it.
     */
    private fun reworkPage(pageId: String, change: (PageSettings) -> PageSettings) {
        if (noteModel.id == 0L) return
        val noteId = noteModel.id
        lifecycleScope.launch {
            when (scanner.rework(noteId, pageId, change)) {
                ReworkResult.DONE -> showStoredChange()
                ReworkResult.NO_ORIGINAL -> showToast(R.string.page_original_missing)
                ReworkResult.FAILED -> showToast(R.string.page_rework_failed)
                ReworkResult.UNCHANGED,
                ReworkResult.GONE -> Unit
            }
        }
    }

    override fun delete(page: NotePage) = confirmDelete(page, 0)

    override fun goToPage(shown: Int, count: Int, onGo: (Int) -> Unit) {
        showGoToPageDialog(shown, count, onGo)
    }

    override fun deletePdfPage(page: NotePage, pdfIndex: Int) = confirmDelete(page, pdfIndex)

    /**
     * Deletes the page once confirmed: its files are deleted with it, unless another page names
     * them. On an imported PDF, its page [pdfIndex] only (P9 of 21c: it deleted the whole PDF),
     * after the same question as a page scanned: the PDF is written again without it; its only page
     * takes the PDF with it.
     */
    private fun confirmDelete(page: NotePage, pdfIndex: Int) {
        alertDialogBuilder()
            .setMessage(R.string.delete_page_question)
            .setPositiveButton(CommonsR.string.delete) { _, _ ->
                if (page.kind == NotePageKind.PDF) deletePdfPage(page.id, pdfIndex)
                else deletePage(page.id)
            }
            .setCancelButton()
            .show()
    }

    /** Deletes the page [pageId] without asking. */
    internal fun deletePage(pageId: String) = changePages { remove(it, listOf(pageId)) }

    /** Deletes the page [index] (from 0) of the imported PDF [pageId] without asking. */
    private fun deletePdfPage(pageId: String, index: Int) {
        if (noteModel.id == 0L) return
        val noteId = noteModel.id
        lifecycleScope.launch {
            when (scanner.removePdfPage(noteId, pageId, index)) {
                ReworkResult.DONE -> showStoredChange()
                ReworkResult.NO_ORIGINAL -> showToast(R.string.cant_load_file)
                ReworkResult.FAILED -> showToast(R.string.something_went_wrong)
                ReworkResult.UNCHANGED,
                ReworkResult.GONE -> Unit
            }
        }
    }

    override fun copy(text: String) {
        copyToClipBoard(text)
        showToast(R.string.text_copied)
    }

    /** The file of the photo of [page], `null` when it isn't an image page. */
    private fun originalOf(page: NotePage): File? {
        if (page.kind != NotePageKind.IMAGE) return null
        val name = page.original?.localName ?: return null
        return noteModel.imageRoot?.attachmentFileOrNull(name)
    }

    /** The file of the imported PDF [page], `null` when it isn't one. */
    private fun pdfOf(page: NotePage): File? {
        if (page.kind != NotePageKind.PDF) return null
        val name = page.original?.localName ?: return null
        return noteModel.filesRoot?.attachmentFileOrNull(name)
    }

    private fun imageOf(page: NotePage): File? {
        if (page.kind != NotePageKind.IMAGE) return null
        val name = page.processed ?: page.original?.localName ?: return null
        return noteModel.imageRoot?.attachmentFileOrNull(name)
    }

    private fun isNightMode() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /**
     * Reads the files of the texts the pages name and that are not read yet, off the main thread.
     */
    private suspend fun readTexts(pages: List<NotePage>) {
        val names = pages.mapNotNullTo(HashSet()) { it.text?.file?.takeIf(String::isNotEmpty) }
        val known = pageTexts.value
        val missing = names - known.keys
        val read =
            if (missing.isEmpty()) emptyMap()
            else
                withContext(Dispatchers.IO) {
                        missing.mapNotNull { name ->
                            noteModel.readPageText(name)?.let { name to it }
                        }
                    }
                    .toMap()
        pageTexts.value = known.filterKeys { it in names } + read
        if (read.isNotEmpty() && isInSearchMode()) updateSearchResults(search.query)
        searchedWords?.let { words ->
            val read = pages.recognizedTexts(pageTexts.value)
            if (read.any { it.text.contains(words, true) }) {
                recognizedTextUnfolded.value = true
                // In a line hidden: every line shown, the words with them
                if (read.none { it.readable.contains(words, true) }) {
                    recognizedTextShowsAll.value = true
                }
                searchedWords = null
            }
        }
    }

    /**
     * The parts in Compose: the band of the pages above the title, the text read from the pages
     * under the text, the page opened over the editor (in the window of the editor, which a hidden
     * note keeps out of the captures).
     */
    private fun addDocumentParts() {
        binding.NoteHeader.addView(
            composeView { PagesHeader() },
            0,
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        recognizedTextView =
            composeView { RecognizedText() }
                .apply {
                    // Unfolded by the search: scrolled to its result as it grows
                    addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                        if (bottom - top != oldBottom - oldTop) applyRecognizedTextScroll()
                    }
                }
        // The keyboard opens or closes: the screen shrinks or grows
        binding.ScrollView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom
            ->
            if (bottom - top != oldBottom - oldTop) applyRecognizedTextScroll()
        }
        binding.ContentLayout.addView(
            recognizedTextView,
            binding.ContentLayout.indexOfChild(binding.EnterBody) + 1,
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        pageViewer =
            composeView { OpenedPage() }
                .apply {
                    isVisible = false
                    // Over the bars of the editor
                    elevation = 24.dp.toFloat()
                }
        binding.root.addView(pageViewer, CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        reviewView =
            composeView { Review() }
                .apply {
                    isVisible = false
                    // Over the page opened
                    elevation = 26.dp.toFloat()
                }
        binding.root.addView(reviewView, CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        exportView =
            composeView { Export() }
                .apply {
                    isVisible = false
                    // Over the review and the page opened
                    elevation = 28.dp.toFloat()
                }
        binding.root.addView(exportView, CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cropView =
            ComposeView(this).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                // Always dark, whatever the theme (design M3)
                setContent { AppTheme(systemBars = false, dark = true) { Crop() } }
                isVisible = false
                // Over the review and the page opened
                elevation = 30.dp.toFloat()
            }
        binding.root.addView(cropView, CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cameraView =
            ComposeView(this).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                // Always dark, whatever the theme (design M2)
                setContent { AppTheme(systemBars = false, dark = true) { Camera() } }
                isVisible = false
                // Over everything else
                elevation = 32.dp.toFloat()
            }
        binding.root.addView(cameraView, CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    @Composable
    private fun Camera() {
        val open by cameraModel.isOpen.collectAsState()
        if (!open) return
        val pages by noteModel.shownPages.collectAsState()
        val processing by scanner.processing.collectAsState()
        val title by cameraTitle.collectAsState()
        // Every touch stays on the camera, none goes to the editor under it
        Box(
            Modifier.pointerInput(Unit) {
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
            }
        ) {
            DocumentCamera(
                model = cameraModel,
                camera = scanCamera,
                noteId = { noteModel.id },
                title = title.ifBlank { getString(R.string.new_document) },
                pages = pages,
                processing = processing,
                imageOf = ::imageOf,
                onClose = ::closeCamera,
                onFinish = ::finishScan,
                onImport = { addPages(DocumentSource.GALLERY) },
            )
        }
    }

    private fun composeView(content: @Composable () -> Unit) =
        ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            // The bars follow the color of the note (setColor), not the theme of Compose
            setContent { AppTheme(systemBars = false) { content() } }
        }

    @Composable
    private fun PagesHeader() {
        val pages by noteModel.shownPages.collectAsState()
        val work by pageWork.collectAsState()
        val reading by textReading.collectAsState()
        val ink by noteInk.collectAsState()
        DocumentPagesHeader(
            pages = pages,
            work = work,
            reading = reading,
            onCancelReading = ::cancelReading,
            images = images,
            ink = documentInk(ink),
            onOpen = { openPage(it.id) },
            onMove = ::movePage,
            onAddPages = ::openAddBottomSheet,
            onScan = { addPages(DocumentSource.SCAN) },
            onImport = ::openAddBottomSheet,
        )
    }

    @Composable
    private fun RecognizedText() {
        val pages by noteModel.shownPages.collectAsState()
        val texts by pageTexts.collectAsState()
        val unfolded by recognizedTextUnfolded.collectAsState()
        val ink by noteInk.collectAsState()
        val search by pageTextSearch.collectAsState()
        val showAll by recognizedTextShowsAll.collectAsState()
        RecognizedTextSection(
            pages = pages,
            texts = texts,
            expanded = unfolded,
            onToggle = { recognizedTextUnfolded.value = !unfolded },
            ink = documentInk(ink),
            showAll = showAll,
            onShowAll = { recognizedTextShowsAll.value = it },
            search = search,
            highlight = Color(binding.EnterBody.highlightColor),
            onSelectedShown = ::scrollToRecognizedText,
        )
    }

    @Composable
    private fun OpenedPage() {
        val opened by openedPage.collectAsState()
        val pages by noteModel.shownPages.collectAsState()
        val texts by pageTexts.collectAsState()
        val work by pageWork.collectAsState()
        val shown by openedPageShown.collectAsState()
        val id = opened ?: return
        // Every touch stays on the page opened, none goes to the editor under it
        Box(
            Modifier.pointerInput(Unit) {
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
            }
        ) {
            key(id, shown) {
                DocumentPageViewer(
                    pages,
                    texts,
                    id,
                    images,
                    this@EditDocumentActivity,
                    work,
                    onEdit = { editPage(it.id) },
                )
            }
        }
    }

    @Composable
    private fun Review() {
        val start by reviewStart.collectAsState()
        val pages by noteModel.shownPages.collectAsState()
        val work by pageWork.collectAsState()
        val title by reviewTitle.collectAsState()
        val id = start ?: return
        // Every touch stays on the review, none goes to the editor under it
        Box(
            Modifier.pointerInput(Unit) {
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
            }
        ) {
            key(id) {
                ScanReview(
                    title = title,
                    pages = pages,
                    startPageId = id,
                    work = work,
                    images = images,
                    actions = this@EditDocumentActivity,
                    onMove = ::movePage,
                    onAdd = ::openAddBottomSheet,
                    onScanAgain = ::openCamera,
                    onDone = ::closeReview,
                    onPageShown = { reviewPage = it },
                )
            }
        }
    }

    @Composable
    private fun Export() {
        val shown by exportModel.state.collectAsState()
        val state = shown ?: return
        val pages by noteModel.shownPages.collectAsState()
        // Every touch stays on the export, none goes to the editor under it
        Box(
            Modifier.pointerInput(Unit) {
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
            }
        ) {
            DocumentExportScreen(
                state = state,
                firstPage = pages.firstOrNull(),
                images = images,
                onBack = ::closeExport,
                onFileName = exportModel::setFileName,
                onFormat = exportModel::setFormat,
                onQuality = exportModel::setQuality,
                onQualityMenu = exportModel::showQualityMenu,
                onAction = ::exportAction,
            )
        }
    }

    @Composable
    private fun Crop() {
        val shown by pageCrop.collectAsState()
        val crop = shown ?: return
        // Every touch stays on the crop, none goes to what is under it
        Box(
            Modifier.pointerInput(Unit) {
                awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
            }
        ) {
            PageCropScreen(
                crop = crop,
                title = getString(R.string.crop_title, crop.number),
                onDetect = ::detectPage,
                onCancel = ::closeCrop,
                onApply = ::applyCrop,
            )
        }
    }

    companion object {
        private const val TAG = "EditDocumentActivity"

        /** How long "Share" of a list waits for the pages of the document, at most. */
        private const val OPEN_EXPORT_WAIT_MILLIS = 5_000L

        /** Opens the screen "Export" once the document is shown ("Share" of a list). */
        const val EXTRA_OPEN_EXPORT = "com.klaver.notes.EXTRA_OPEN_EXPORT"

        /** The type of an image picked whose type the system doesn't say. */
        private const val MIME_IMAGE = "image/*"

        /** The longer side of the photo the crop shows (and its loupe magnifies). */
        private const val CROP_PHOTO_SIDE = 2048

        /**
         * Back, pin, export (the icon "share": the screen "Export"), more options (design M5 B).
         */
        private val DOCUMENT_TOP_ACTIONS = listOf(EditAction.PIN, EditAction.SHARE)
    }
}
