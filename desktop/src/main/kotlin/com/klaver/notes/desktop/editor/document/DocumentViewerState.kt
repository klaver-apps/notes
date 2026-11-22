package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_export_missing_files
import com.klaver.notes.desktop.resources.document_exported
import com.klaver.notes.desktop.resources.document_images_saved
import com.klaver.notes.desktop.resources.export_failed
import com.klaver.notes.desktop.resources.export_no_pages
import com.klaver.notes.desktop.resources.export_unreadable_page
import com.klaver.notes.desktop.scan.DocumentExportResult
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PdfEntry
import com.klaver.notes.shared.model.pdfPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** How the tab of a document shows it (design P2): to read, or to work on its pages. */
enum class ViewerMode {
    /** The pages as in a reader of PDF, the note beside them: the mode a document opens in. */
    READ,

    /** The strip of the pages and the page chosen in big (its tools come in 19). */
    EDIT,
}

/**
 * The text the zone under the page shows in the edition mode (P2 É): the document's, or the page's.
 */
enum class DocumentTextTab {
    DOCUMENT,
    RECOGNIZED,
}

/**
 * A page of a document as the viewer shows it: one image page, or one page of an imported PDF (a
 * PDF of 12 pages gives 12).
 *
 * @property number its number in the document, from 1
 * @property entryId the entry of [Note.pages] it belongs to
 * @property file the image shown (the processed page, else the original) or the PDF
 * @property pdfIndex the page of the PDF, from 0 (0 for an image)
 * @property rotation degrees clockwise to turn [file] by: the rotation of the shot of a photo that
 *   waits for its processing (as the app shows it and the PDF puts it), else 0
 * @property pdfName the name of the imported PDF, `null` for an image
 */
data class ViewerPage(
    val number: Int,
    val entryId: String,
    val kind: NotePageKind,
    val file: String,
    val pdfIndex: Int,
    val rotation: Int,
    val pdfName: String?,
) {
    /** The key of the page in the lists of the viewer: its entry and its place in it. */
    val key: String
        get() = "$entryId:$pdfIndex"
}

/**
 * The pages of a document as the viewer shows them, in its order: those of its PDF (`pdfPlan`, the
 * same as the export), each page of an imported PDF apart.
 */
fun List<NotePage>.viewerPages(): List<ViewerPage> {
    val names = associate { it.id to it.original?.originalName }
    var number = 0
    return pdfPlan().entries.flatMap { entry ->
        when (entry) {
            is PdfEntry.Image ->
                listOf(
                    ViewerPage(
                        ++number,
                        entry.pageId,
                        NotePageKind.IMAGE,
                        entry.file,
                        0,
                        entry.rotation,
                        null,
                    )
                )
            is PdfEntry.ImportedPdf ->
                List(entry.pageCount.coerceAtLeast(1)) { index ->
                    ViewerPage(
                        ++number,
                        entry.pageId,
                        NotePageKind.PDF,
                        entry.file,
                        index,
                        0,
                        names[entry.pageId]?.ifBlank { null },
                    )
                }
        }
    }
}

/**
 * A run of the strip of the edition mode (P7): the pages of an imported PDF, or the pages scanned
 * that follow each other. Its header only shows when the document holds a PDF.
 */
data class PageGroup(val kind: NotePageKind, val pdfName: String?, val pages: List<ViewerPage>)

/** [pages] in runs of one kind, the pages of a PDF apart from the others. */
fun List<ViewerPage>.groups(): List<PageGroup> {
    val groups = ArrayList<PageGroup>()
    for (page in this) {
        val last = groups.lastOrNull()
        val sameRun =
            last != null &&
                last.kind == page.kind &&
                (page.kind == NotePageKind.IMAGE || last.pages.last().entryId == page.entryId)
        if (sameRun) groups[groups.lastIndex] = last.copy(pages = last.pages + page)
        else groups += PageGroup(page.kind, page.pdfName, listOf(page))
    }
    return groups
}

/** The export asked from the dialog "Export as PDF" (P5 B): its quality and the sizes measured. */
@Stable
class ExportRequest(quality: ScanQuality) {
    var quality by mutableStateOf(quality)

    /** What the PDF weighs in each quality, once measured; `null` while it is not. */
    var sizes by mutableStateOf<Map<ScanQuality, Long>>(emptyMap())
        internal set

    internal var measure: Job? = null
}

/**
 * The state of the tab of a document (sous-étape 18 of `feat/document-scanning`, design P2, P5, P6,
 * P7) apart from its note, which is the one of the editor ([com.klaver.notes.desktop.editor
 * .NoteEditorState]: title, text, labels, saves, merge): the mode (a document always opens to
 * read), the zoom of the pages, the page chosen, the folds and tabs of the texts, the export being
 * made. It lives in the tab, out of the composition, as its editor: a tab shown again is as it was
 * left.
 *
 * Its functions are called on the thread of the interface; the exports run in [scope] (the one of
 * the tab), off it ([DocumentExports]).
 *
 * @param note the note of the tab now (it follows what the database receives: pages added, worked
 *   on the phone)
 * @param exports the PDF and the files of the documents; `null`: none (tests of other screens), the
 *   exports do nothing
 * @param settings where the default quality is read ([DocumentSettings])
 * @param message tells the window what an export did (a snackbar)
 */
@Stable
class DocumentViewerState(
    private val note: () -> Note,
    private val scope: CoroutineScope,
    val exports: DocumentExports? = null,
    private val settings: SettingsStore = SettingsStore.inMemory(),
    private val message: (FeedbackKind, String) -> Unit = { _, _ -> },
) {
    /** Where the pages of the reading mode are scrolled, kept while another tab is shown. */
    val readerScroll = LazyListState()

    /** Where the panel of the note (reading mode) is scrolled. */
    val panelScroll = ScrollState(0)

    /** The pages shown, following the note. */
    val pages: List<ViewerPage> by derivedStateOf { note().pages.viewerPages() }

    var mode by mutableStateOf(ViewerMode.READ)
        private set

    /** The zoom of the pages in percent (100: the size of the page in points), `null`: fit. */
    var zoom by mutableStateOf<Int?>(null)
        private set

    private var selectedIndex by mutableIntStateOf(0)

    /** The page chosen in the edition mode (its index in [pages]), within the pages there are. */
    val selected: Int
        get() = selectedIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

    val selectedPage: ViewerPage?
        get() = pages.getOrNull(selected)

    /** Whether "Recognized text of the pages" is unfolded under the text (reading mode). */
    var recognizedOpen by mutableStateOf(false)
        private set

    /** The text under the page in the edition mode. */
    var textTab by mutableStateOf(DocumentTextTab.DOCUMENT)
        private set

    /** The dialog "Export as PDF" open, `null` when it is not. */
    var exportRequest by mutableStateOf<ExportRequest?>(null)
        private set

    /** An export or an opening is being made: its buttons wait. */
    var busy by mutableStateOf(false)
        private set

    /** Whether the pages can be worked on: a document without pages has no edition mode (P7). */
    val canEdit: Boolean
        get() = pages.isNotEmpty()

    /** The mode shown: reading while there is no page, whatever was chosen. */
    val shownMode: ViewerMode
        get() = if (canEdit) mode else ViewerMode.READ

    /** "Edit pages": the edition mode, on the page chosen; the zoom fits the page again. */
    fun startEditing() {
        if (!canEdit) return
        mode = ViewerMode.EDIT
        zoom = null
    }

    /** "Done": back to the reading mode. */
    fun finishEditing() {
        mode = ViewerMode.READ
        zoom = null
    }

    fun select(index: Int) {
        if (pages.isEmpty()) return
        selectedIndex = index.coerceIn(0, pages.lastIndex)
    }

    /** The page after the one chosen ([step] 1) or before it (-1), within the pages. */
    fun selectNext(step: Int) = select(selected + step)

    fun showText(tab: DocumentTextTab) {
        textTab = tab
    }

    fun toggleRecognized() {
        recognizedOpen = !recognizedOpen
    }

    /**
     * "+": the next step of zoom after [shown], the percent shown now (the fit's, when it fits).
     */
    fun zoomIn(shown: Int) {
        zoom = ZOOM_STEPS.firstOrNull { it > shown } ?: ZOOM_STEPS.last()
    }

    /** "−": the step of zoom before [shown]. */
    fun zoomOut(shown: Int) {
        zoom = ZOOM_STEPS.lastOrNull { it < shown } ?: ZOOM_STEPS.first()
    }

    /** A click on the value of the zoom: the pages fit the width again (P2). */
    fun fitWidth() {
        zoom = null
    }

    // --- Exports (P5) ---

    private val defaultQuality: ScanQuality
        get() = settings[DocumentSettings.ExportQuality]

    /**
     * "Open with the default app" (the icon of the bar, the menu, Ctrl+Shift+O, the dialog): the
     * PDF in the default quality (or the one of the dialog) made in the private folder of the
     * session, then given to the application of the desktop.
     */
    fun openWithDefaultApp(opener: FileOpener, quality: ScanQuality = defaultQuality): Job? {
        val exports = exports ?: return null
        if (busy) return null
        val note = note()
        busy = true
        return scope.launch {
            try {
                when (val result = exports.openWithDefaultApp(note, quality, opener)) {
                    is DocumentExportResult.Done -> Unit
                    DocumentExportResult.NoApp -> message(FeedbackKind.NO_APP_FOUND, "")
                    else -> tell(result)
                }
            } finally {
                busy = false
            }
        }
    }

    /**
     * "Export as PDF…" (the menu, Ctrl+E): the dialog of the quality when the settings ask for it
     * (P5 B, C), else the file dialog at once, in the default quality.
     */
    fun requestExport(picker: FilePicker, title: String): Job? {
        if (exports == null || busy) return null
        if (settings[DocumentSettings.AskQuality]) {
            openExportDialog()
            return null
        }
        return exportPdf(picker, title, defaultQuality)
    }

    /** The dialog "Export as PDF", on the default quality; the sizes are measured meanwhile. */
    fun openExportDialog() {
        val request = ExportRequest(defaultQuality)
        exportRequest = request
        measure(request)
    }

    /** The quality chosen in the dialog. */
    fun chooseQuality(quality: ScanQuality) {
        exportRequest?.quality = quality
    }

    fun dismissExport() {
        exportRequest?.measure?.cancel()
        exportRequest = null
    }

    /** "Export…" of the dialog: closes it, then asks where. */
    fun confirmExport(picker: FilePicker, title: String): Job? {
        val request = exportRequest ?: return null
        dismissExport()
        return exportPdf(picker, title, request.quality)
    }

    /** "Open with the default app" of the dialog, in the quality chosen there. */
    fun openFromDialog(opener: FileOpener): Job? {
        val request = exportRequest ?: return null
        dismissExport()
        return openWithDefaultApp(opener, request.quality)
    }

    /** Asks the file (the dialog of the system), then writes the PDF there. */
    private fun exportPdf(picker: FilePicker, title: String, quality: ScanQuality): Job? {
        val exports = exports ?: return null
        return scope.launch {
            val note = note()
            val target = picker.saveFile(title, DocumentExports.pdfFileName(note.title))
            if (target == null || busy) return@launch
            busy = true
            try {
                val result = exports.exportPdf(note, quality, target)
                if (result is DocumentExportResult.Done) {
                    message(FeedbackKind.TEXT, getString(Res.string.document_exported, target.name))
                } else tell(result)
            } finally {
                busy = false
            }
        }
    }

    /** "Save the pages as JPEG…": asks a folder, then writes a JPEG a page, default quality. */
    fun exportJpegs(picker: FilePicker, title: String): Job? {
        val exports = exports ?: return null
        if (busy) return null
        return scope.launch {
            val folder = picker.chooseFolder(title) ?: return@launch
            if (busy) return@launch
            busy = true
            try {
                when (val result = exports.exportJpegs(note(), defaultQuality, folder)) {
                    is DocumentExportResult.Done ->
                        message(
                            FeedbackKind.TEXT,
                            getPluralString(
                                Res.plurals.document_images_saved,
                                result.files.size,
                                result.files.size,
                            ),
                        )
                    else -> tell(result)
                }
            } finally {
                busy = false
            }
        }
    }

    /** "Save the image…" of a page of the strip: its image as it is, where the user chooses. */
    fun savePageImage(picker: FilePicker, title: String, page: ViewerPage): Job? {
        val exports = exports ?: return null
        if (page.kind != NotePageKind.IMAGE) return null
        return scope.launch {
            val extension = page.file.substringAfterLast('.', "jpg").take(MAX_EXTENSION)
            val number = page.number.toString().padStart(2, '0')
            val suggested = "${DocumentExports.fileName(note().title)} - $number.$extension"
            val target = picker.saveFile(title, suggested) ?: return@launch
            when (val result = exports.savePageImage(page.file, target)) {
                is DocumentExportResult.Done -> message(FeedbackKind.FILE_SAVED, target.name)
                else -> tell(result)
            }
        }
    }

    /** Measures the PDF in the quality of [request] first, then in the two others. */
    private fun measure(request: ExportRequest) {
        val exports = exports ?: return
        val note = note()
        request.measure = scope.launch {
            val order =
                listOf(request.quality) + ScanQuality.entries.filter { it != request.quality }
            for (quality in order) {
                val size = exports.pdfSize(note, quality) ?: return@launch
                request.sizes = request.sizes + (quality to size)
            }
        }
    }

    private suspend fun tell(result: DocumentExportResult) {
        val text =
            when (result) {
                DocumentExportResult.MissingFiles ->
                    getString(Res.string.desktop_export_missing_files)
                DocumentExportResult.Unreadable -> getString(Res.string.export_unreadable_page)
                DocumentExportResult.NoPages -> getString(Res.string.export_no_pages)
                DocumentExportResult.Failed,
                DocumentExportResult.NoApp -> getString(Res.string.export_failed)
                is DocumentExportResult.Done -> return
            }
        message(FeedbackKind.TEXT, text)
    }

    companion object {
        /** The steps of "−" and "+", in percent. */
        val ZOOM_STEPS = listOf(25, 33, 50, 67, 75, 90, 100, 110, 125, 150, 175, 200, 300, 400)

        private const val MAX_EXTENSION = 8
    }
}
