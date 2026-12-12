package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.attachments.FileOpener
import com.klaver.notes.desktop.attachments.FilePicker
import com.klaver.notes.desktop.editor.mostVisibleItem
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.crop_no_page_found
import com.klaver.notes.desktop.resources.desktop_export_missing_files
import com.klaver.notes.desktop.resources.desktop_page_original_missing
import com.klaver.notes.desktop.resources.document_exported
import com.klaver.notes.desktop.resources.document_images_saved
import com.klaver.notes.desktop.resources.export_failed
import com.klaver.notes.desktop.resources.export_no_pages
import com.klaver.notes.desktop.resources.export_unreadable_page
import com.klaver.notes.desktop.resources.page_rework_failed
import com.klaver.notes.desktop.resources.page_still_processing
import com.klaver.notes.desktop.resources.something_went_wrong
import com.klaver.notes.desktop.scan.DocumentExportResult
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.scan.ReworkResult
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.documentcrop.Rotation
import com.klaver.notes.documentcrop.awaitsProcessing
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PdfEntry
import com.klaver.notes.shared.model.pdfPlan
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** How the tab of a document shows it (design P2): to read, or to work on its pages. */
enum class ViewerMode {
    /** The pages as in a reader of PDF, the note beside them: the mode a document opens in. */
    READ,

    /** The strip of the pages and the page chosen in big, with the tools of the page. */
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
 * The state of the tab of a document (sous-étapes 18 and 19 of `archive/document-scanning`, design
 * P2, P3, P5, P6, P7) apart from its note, which is the one of the editor
 * ([com.klaver.notes.desktop.editor .NoteEditorState]: title, text, labels, saves, merge): the mode
 * (a document always opens to read), the zoom of the pages, the page chosen, the folds and tabs of
 * the texts, the export being made, the tools of the pages (rotation, colour, "Rework the page" and
 * its crop, order, deletion: sous-étape 19). It lives in the tab, out of the composition, as its
 * editor: a tab shown again is as it was left.
 *
 * Its functions are called on the thread of the interface; the exports and the pages worked again
 * run in [scope] (the one of the tab), off it ([DocumentExports], [DocumentReworks]). The pages are
 * written to the database at once (as an import writes them): the tab follows them through its
 * note.
 *
 * @param note the note of the tab now (it follows what the database receives: pages added, worked
 *   on the phone)
 * @param exports the PDF and the files of the documents; `null`: none (tests of other screens), the
 *   exports do nothing
 * @param settings where the default quality is read ([DocumentSettings])
 * @param message tells the window what an export did (a snackbar)
 * @param exported tells the window an export done, with what it wrote (a file, or the folder of
 *   several), which its message offers to open (B1 of 21f)
 */
@Stable
class DocumentViewerState(
    private val note: () -> Note,
    private val scope: CoroutineScope,
    val exports: DocumentExports? = null,
    private val settings: SettingsStore = SettingsStore.inMemory(),
    private val message: (FeedbackKind, String) -> Unit = { _, _ -> },
    private val exported: (String, File) -> Unit = { text, _ -> message(FeedbackKind.TEXT, text) },
    /** The identity of the note of the tab (`null` while it is not in the database). */
    private val noteId: () -> String? = { null },
    /**
     * The pages worked again (sous-étape 19): rotation, colour, crop, order, deletion; `null`: none
     * (tests of other screens), the tools do nothing.
     */
    val reworks: DocumentReworks? = null,
    /**
     * The writes the app waits for before it closes its data: the pages worked again are written
     * there, so that they end even when the window goes meanwhile; `null`: in the scope (tests).
     */
    private val writes: PendingWrites? = null,
) {
    /** Where the pages of the reading mode are scrolled, kept while another tab is shown. */
    val readerScroll = LazyListState()

    /** Where the panel of the note (reading mode) is scrolled. */
    val panelScroll = ScrollState(0)

    /** The pages shown, following the note. */
    val pages: List<ViewerPage> by derivedStateOf { note().pages.viewerPages() }

    var mode by mutableStateOf(ViewerMode.READ)
        private set

    /**
     * The zoom of the pages in percent (100: an A4 page in points), `null`: fit, as [fullWidth]
     * says.
     */
    var zoom by mutableStateOf<Int?>(null)
        private set

    /**
     * Without a [zoom], whether the pages take the whole width of the reader (the whole page in the
     * scene of the edition mode): the button of the zoom. `false`, the default: as wide, but never
     * wider than an A4 page at 100 % (P15 of 21c, asked by the user: on a wide screen the fit to
     * the width made the pages much too big).
     */
    var fullWidth by mutableStateOf(false)
        private set

    /**
     * The width of a page without a [zoom], [fit] being the whole width of the reader (or the whole
     * page in the scene).
     */
    fun unzoomedWidth(fit: Dp): Dp =
        if (fullWidth) fit else minOf(fit, DocumentPageImages.A4_WIDTH_POINTS.dp)

    private var selectedIndex by mutableIntStateOf(0)

    /** The page chosen, by its key: it stays chosen when the pages move (order, sync). */
    private var selectedKey by mutableStateOf<String?>(null)

    /**
     * The page chosen in the edition mode (its index in [pages]): the page chosen wherever it went,
     * else (removed) the one at its place, within the pages there are.
     */
    val selected: Int
        get() {
            val key = selectedKey
            if (key != null) {
                val index = pages.indexOfFirst { it.key == key }
                if (index >= 0) return index
            }
            return selectedIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        }

    val selectedPage: ViewerPage?
        get() = pages.getOrNull(selected)

    /** Whether "Recognized text of the pages" is unfolded under the text (reading mode). */
    var recognizedOpen by mutableStateOf(false)
        private set

    /**
     * Whether the recognized text shows every line, not only the readable ones ("Show all"), in the
     * panel of the note and in the text of a page of the edition mode.
     */
    var showAllLines by mutableStateOf(false)
        private set

    /** The text under the page in the edition mode. */
    var textTab by mutableStateOf(DocumentTextTab.DOCUMENT)
        private set

    /** Whether the zone of text of the edition mode is unfolded (its chevron, 21d MP10). */
    var textOpen by mutableStateOf(true)
        private set

    /** Folds or unfolds the zone of text of the edition mode. */
    fun toggleText() {
        textOpen = !textOpen
    }

    /**
     * The width of the panel of the note (reading mode) chosen by dragging its edge, in dp; 0: the
     * width of the design. Kept in the settings ([DocumentSettings.PanelWidth]): the same for every
     * tab, and when the app is opened again (P15 of 21c).
     */
    val panelWidth: Flow<Int>
        get() = settings.flow(DocumentSettings.PanelWidth)

    /** The width of [panelWidth] now. */
    val currentPanelWidth: Int
        get() = settings[DocumentSettings.PanelWidth]

    /** Keeps the width [width] (dp) of the panel, at the end of a drag of its edge. */
    fun keepPanelWidth(width: Int) {
        settings.set(DocumentSettings.PanelWidth, width.coerceAtLeast(1))
    }

    /** The panel at the width of the design again (a double click on its edge). */
    fun resetPanelWidth() {
        settings.edit { remove(DocumentSettings.PanelWidth) }
    }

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
        fullWidth = false
    }

    /** "Done": back to the reading mode. */
    fun finishEditing() {
        mode = ViewerMode.READ
        zoom = null
        fullWidth = false
    }

    fun select(index: Int) {
        if (pages.isEmpty()) return
        selectedIndex = index.coerceIn(0, pages.lastIndex)
        selectedKey = pages[selectedIndex].key
    }

    /** The page after the one chosen ([step] 1) or before it (-1), within the pages. */
    fun selectNext(step: Int) = select(selected + step)

    /**
     * The number of the page "Page X of N" says (from 1): the page most in view when reading, the
     * page chosen in the edition mode.
     */
    val shownPage: Int
        get() =
            if (shownMode == ViewerMode.EDIT) selected + 1
            else readerScroll.layoutInfo.mostVisibleItem() + 1

    /** Whether the field of "Page X of N" is open (a click on it, or Ctrl+G; P13 of 21c). */
    var pageJumpOpen by mutableStateOf(false)
        private set

    fun openPageJump() {
        if (pages.isNotEmpty()) pageJumpOpen = true
    }

    fun closePageJump() {
        pageJumpOpen = false
    }

    /**
     * Goes to the page [number] (from 1, within the pages): the pages scroll to it when reading, it
     * is chosen in the edition mode (P13 of 21c, asked by the user).
     */
    fun goToPage(number: Int) {
        if (pages.isEmpty()) return
        val index = (number - 1).coerceIn(0, pages.lastIndex)
        if (shownMode == ViewerMode.EDIT) select(index)
        else scope.launch { readerScroll.scrollToItem(index) }
    }

    fun showText(tab: DocumentTextTab) {
        textTab = tab
        textOpen = true
    }

    fun toggleRecognized() {
        recognizedOpen = !recognizedOpen
    }

    /** "Show all" ([all]), or "Hide unreadable lines". */
    fun showAllLines(all: Boolean) {
        showAllLines = all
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

    /**
     * A click on the value of the zoom (P2): the pages take the whole width of the reader, wider
     * than an A4 page if there is room (P15 of 21c).
     */
    fun fitWidth() {
        zoom = null
        fullWidth = true
    }

    // --- Tools of the pages (sous-étape 19, P2 É, P3) ---

    /** The pages being made again (spinners), from [reworks]. */
    val working: StateFlow<Set<String>> = reworks?.working ?: MutableStateFlow(emptySet())

    /** "Rework the page" open (P3 A), in place of the strip and the page; `null` when not. */
    var rework by mutableStateOf<PageReworkState?>(null)
        private set

    /** The page whose deletion waits for its confirmation, `null` when none does. */
    var deleteRequest by mutableStateOf<ViewerPage?>(null)
        private set

    /** The entry of [page] in the note (an imported PDF is one entry for all its pages). */
    fun entryOf(page: ViewerPage): NotePage? = note().pages.firstOrNull { it.id == page.entryId }

    /**
     * Whether [page] can be turned, cropped and coloured: an image page, not a page of an imported
     * PDF (D4, P7), nor in the bin.
     */
    fun canRework(page: ViewerPage?): Boolean =
        page != null &&
            page.kind == NotePageKind.IMAGE &&
            reworks != null &&
            note().folder != NoteFolder.DELETED

    /** Whether the pages can be moved and deleted (not in the bin). */
    val canChangePages: Boolean
        get() = reworks != null && note().folder != NoteFolder.DELETED

    /** The colour mode of [page] (`null`: automatic). */
    fun colorModeOf(page: ViewerPage): PageColorMode? = entryOf(page)?.settings?.colorMode

    /** "Rotate left", "Rotate right" (Ctrl+Shift+← / →): made again from the photo. */
    fun rotate(page: ViewerPage, clockwise: Boolean): Job? {
        if (!canRework(page)) return null
        return launchRework(page.entryId) {
            it.copy(rotation = Rotation.fromDegrees(it.rotation).turned(clockwise).degrees)
        }
    }

    /** The colour mode [mode] (`null`: automatic), made again from the photo. */
    fun setColorMode(page: ViewerPage, mode: PageColorMode?): Job? {
        if (!canRework(page)) return null
        return launchRework(page.entryId) { it.copy(colorMode = mode) }
    }

    /** "Rework the page…" (Enter): the photo with its frame, in the tab (P3 A). */
    fun startRework(page: ViewerPage) {
        val reworks = reworks ?: return
        if (!canRework(page) || rework != null) return
        val entry = entryOf(page) ?: return
        if (entry.awaitsProcessing) {
            tellLater(Res.string.page_still_processing)
            return
        }
        rework =
            PageReworkState(entry, page.number, reworks, scope) {
                tellLater(Res.string.crop_no_page_found)
            }
    }

    /** "Cancel" (or ×, Escape) of the rework: nothing changes. */
    fun cancelRework() {
        rework?.close()
        rework = null
    }

    /**
     * "Apply": the page made again with the frame, the rotation and the colour shown, if changed.
     */
    fun applyRework(): Job? {
        val open = rework ?: return null
        val change = open.frame.change()
        val mode = open.colorMode
        val colorChanged = mode != open.frame.settings.colorMode
        cancelRework()
        if (change == null && !colorChanged) return null
        return launchRework(open.frame.page.id) { from ->
            val framed = change?.applyTo(from) ?: from
            if (colorChanged) framed.copy(colorMode = mode) else framed
        }
    }

    /** "Delete the page" (Delete key): asks first. */
    fun requestDelete(page: ViewerPage) {
        if (canChangePages) deleteRequest = page
    }

    fun dismissDelete() {
        deleteRequest = null
    }

    /**
     * The deletion confirmed: the page and its files go. A page of an imported PDF goes alone (P9
     * of 21c): the PDF is written again without it; its only page takes the PDF with it.
     */
    fun confirmDelete(): Job? {
        val page = deleteRequest ?: return null
        deleteRequest = null
        val reworks = reworks ?: return null
        val id = noteId() ?: return null
        if (page.kind != NotePageKind.PDF) {
            return scope.launch { written { reworks.remove(id, page.entryId) } }
        }
        return scope.launch {
            when (written { reworks.removePdfPage(id, page.entryId, page.pdfIndex) }) {
                ReworkResult.NO_ORIGINAL -> tell(Res.string.desktop_export_missing_files)
                ReworkResult.FAILED -> tell(Res.string.something_went_wrong)
                ReworkResult.DONE,
                ReworkResult.UNCHANGED,
                ReworkResult.GONE,
                ReworkResult.PROCESSING -> Unit
            }
        }
    }

    /** "Move to first". */
    fun moveToFirst(page: ViewerPage): Job? = moveEntry(page, 0)

    /**
     * The page [page] dropped before the page [before] of the strip (`null`: after the last one):
     * its entry moves there (an imported PDF moves whole, and nothing goes between its pages, Q5).
     */
    fun drop(page: ViewerPage, before: ViewerPage?): Job? {
        val entries = note().pages.map { it.id }.filter { it != page.entryId }
        val index =
            when {
                before == null -> entries.size
                before.entryId == page.entryId -> return null
                // Within a PDF: after it
                before.pdfIndex > 0 -> entries.indexOf(before.entryId) + 1
                else -> entries.indexOf(before.entryId)
            }
        if (index < 0) return null
        return moveEntry(page, index)
    }

    /** Alt+↑ / Alt+↓: the page (its entry) one place before or after. */
    fun moveBy(page: ViewerPage, step: Int): Job? {
        val entries = note().pages.map { it.id }
        val at = entries.indexOf(page.entryId)
        if (at < 0) return null
        return moveEntry(page, (at + step).coerceIn(0, entries.lastIndex))
    }

    private fun moveEntry(page: ViewerPage, index: Int): Job? {
        val reworks = reworks ?: return null
        if (!canChangePages) return null
        val id = noteId() ?: return null
        val at = note().pages.indexOfFirst { it.id == page.entryId }
        if (at < 0 || at == index) return null
        selectedKey = page.key
        return scope.launch { written { reworks.move(id, page.entryId, index) } }
    }

    private fun launchRework(pageId: String, change: (PageSettings) -> PageSettings): Job? {
        val reworks = reworks ?: return null
        val id = noteId() ?: return null
        return scope.launch {
            when (written { reworks.rework(id, pageId, change) }) {
                ReworkResult.NO_ORIGINAL -> tell(Res.string.desktop_page_original_missing)
                ReworkResult.PROCESSING -> tell(Res.string.page_still_processing)
                ReworkResult.FAILED -> tell(Res.string.page_rework_failed)
                ReworkResult.DONE,
                ReworkResult.UNCHANGED,
                ReworkResult.GONE -> Unit
            }
        }
    }

    private suspend fun tell(text: StringResource) = message(FeedbackKind.TEXT, getString(text))

    /** [block] among the [writes], when there are some. */
    private suspend fun <T> written(block: suspend () -> T): T =
        if (writes != null) writes.await(block) else block()

    private fun tellLater(text: StringResource) {
        scope.launch { tell(text) }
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
     * "Export as PDF…" (the menu, Ctrl+Shift+E): the dialog of the quality when the settings ask
     * for it (P5 B, C), else the file dialog at once, in the default quality.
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
                    exported(getString(Res.string.document_exported, target.name), target)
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
                        exported(
                            getPluralString(
                                Res.plurals.document_images_saved,
                                result.files.size,
                                result.files.size,
                            ),
                            folder,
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
