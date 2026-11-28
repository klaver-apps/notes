package com.klaver.notes.presentation.view.note.document

import com.klaver.notes.data.document.export.DocumentExportFormat
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.pdfPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a button of the screen of the export does (design M6 B2). */
enum class ExportAction {
    SHARE,
    SAVE,
    OPEN,
}

/**
 * What the screen of the export of a document shows (design M6 B2).
 *
 * @property title the title of the document (the title of the PDF)
 * @property pageCount the pages of the export: the pages of an imported PDF count each
 * @property hasText whether a page has a text (read by the OCR, or of a PDF), put in the PDF
 * @property fileName the name of the export typed, without its extension
 * @property defaultName the name of the export when none is typed: the title, or the name of a
 *   document without title (A6 of sous-étape 21b: the same everywhere)
 * @property sizes the bytes of the export in each quality, by format, as they are known
 * @property missingFiles files of pages not on the phone yet (not received by the synchronisation):
 *   nothing can be exported, said so
 * @property busy the action being done, `null` while none is
 * @property qualityMenuOpen whether the menu of the quality is open
 */
data class DocumentExportState(
    val title: String,
    val pageCount: Int,
    val hasText: Boolean,
    val fileName: String,
    val format: DocumentExportFormat,
    val quality: DocumentExportQuality,
    val defaultName: String = DocumentExports.fileName(title),
    val sizes: Map<DocumentExportFormat, Map<DocumentExportQuality, Long>> = emptyMap(),
    val missingFiles: Boolean = false,
    val busy: ExportAction? = null,
    val qualityMenuOpen: Boolean = false,
) {
    /**
     * The name of the files of the export, without extension: the one typed, else [defaultName].
     */
    val name: String
        get() = DocumentExports.fileName(fileName, fallback = defaultName)

    /** The bytes of the export as chosen, `null` while not known. */
    val size: Long?
        get() = sizes[format]?.get(quality)

    fun size(quality: DocumentExportQuality): Long? = sizes[format]?.get(quality)

    /** Whether the text of the pages is in the export: in a PDF, not in images. */
    val textIncluded: Boolean
        get() = hasText && format == DocumentExportFormat.PDF

    /**
     * Whether "Open with another app" is offered: a PDF, or a single image (another app opens one
     * file).
     */
    val canOpen: Boolean
        get() = format == DocumentExportFormat.PDF || pageCount == 1
}

/**
 * The state and the work of the screen of the export of a document (sous-étape 15, design M6 B2):
 * the name, the format and the quality chosen (the quality of the settings first, D31), the size of
 * the export in each quality, measured in the background by writing it without keeping it (the
 * quality chosen first, then the others; stopped while an action runs and when the screen closes).
 *
 * @param scope where the sizes are measured: the one of the editor
 */
class DocumentExportModel(private val exports: DocumentExports, private val scope: CoroutineScope) {

    /** The state of the screen, `null` while it is closed. */
    val state: StateFlow<DocumentExportState?>
        field = MutableStateFlow<DocumentExportState?>(null)

    private var pages: List<NotePage> = emptyList()
    private var measure: Job? = null

    /**
     * Opens the screen on the document of [pages] and [title], in [quality]; [untitledName] is the
     * name of the files of a document without title.
     */
    fun open(
        pages: List<NotePage>,
        title: String,
        quality: DocumentExportQuality,
        untitledName: String,
    ) {
        this.pages = pages
        state.value =
            DocumentExportState(
                title = title,
                pageCount = pages.pdfPlan().pageCount,
                hasText = pages.hasText(),
                fileName = DocumentExports.fileName(title, fallback = ""),
                format = DocumentExportFormat.PDF,
                quality = quality,
                defaultName = DocumentExports.fileName(title, fallback = untitledName),
            )
        measureSizes()
    }

    /**
     * The pages changed while the screen is open (a text read in the background, a page received):
     * the export takes them, the sizes are measured again.
     */
    fun updatePages(pages: List<NotePage>) {
        if (state.value == null || pages == this.pages) return
        this.pages = pages
        state.update {
            it?.copy(
                pageCount = pages.pdfPlan().pageCount,
                hasText = pages.hasText(),
                sizes = emptyMap(),
                missingFiles = false,
            )
        }
        measureSizes()
    }

    fun close() {
        measure?.cancel()
        measure = null
        state.value = null
        pages = emptyList()
    }

    fun setFileName(name: String) = state.update { it?.copy(fileName = name) }

    fun setFormat(format: DocumentExportFormat) {
        state.update { it?.copy(format = format) }
        measureSizes()
    }

    fun setQuality(quality: DocumentExportQuality) {
        state.update { it?.copy(quality = quality, qualityMenuOpen = false) }
        measureSizes()
    }

    fun showQualityMenu(open: Boolean) = state.update { it?.copy(qualityMenuOpen = open) }

    /**
     * Runs [block] for the button [action] with the pages and the choices of the screen, the sizes
     * not measured meanwhile; one action at a time (`null` while another one runs, or once the
     * screen is closed).
     */
    suspend fun <T> run(action: ExportAction, block: suspend (Export) -> T): T? {
        val shown = state.value ?: return null
        if (shown.busy != null || shown.missingFiles) return null
        measure?.cancel()
        state.value = shown.copy(busy = action)
        try {
            return block(
                Export(
                    pages = pages,
                    title = shown.title,
                    name = shown.name,
                    format = shown.format,
                    quality = shown.quality,
                )
            )
        } catch (e: MissingPageFilesException) {
            state.update { it?.copy(missingFiles = true) }
            throw e
        } finally {
            state.update { it?.copy(busy = null) }
            measureSizes()
        }
    }

    /** What an action exports. */
    data class Export(
        val pages: List<NotePage>,
        val title: String,
        val name: String,
        val format: DocumentExportFormat,
        val quality: DocumentExportQuality,
    ) {
        /** The name of the file of a PDF, or of a single image. */
        val fileName: String
            get() = "$name.${format.extension}"
    }

    /** Measures the sizes of the format chosen not known yet: the quality chosen first. */
    private fun measureSizes() {
        measure?.cancel()
        val shown = state.value ?: return
        if (shown.busy != null || shown.missingFiles) return
        val known = shown.sizes[shown.format].orEmpty()
        val order =
            (listOf(shown.quality) + DocumentExportQuality.entries).distinct().filter {
                it !in known
            }
        if (order.isEmpty()) return
        val pages = pages
        val format = shown.format
        measure = scope.launch {
            for (quality in order) {
                val size =
                    try {
                        exports.size(pages, shown.title, format, quality.scanQuality)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: MissingPageFilesException) {
                        state.update { it?.copy(missingFiles = true) }
                        return@launch
                    } catch (_: Exception) {
                        // A page that can't be read, OpenCV that can't be loaded: said by the
                        // export itself, if it is asked for; the size stays unknown
                        return@launch
                    }
                state.update { current ->
                    if (current == null || this@DocumentExportModel.pages !== pages) current
                    else {
                        val sizes = current.sizes[format].orEmpty() + (quality to size)
                        current.copy(sizes = current.sizes + (format to sizes))
                    }
                }
            }
        }
    }

    private fun List<NotePage>.hasText() = any { it.text?.file?.isNotEmpty() == true }
}
