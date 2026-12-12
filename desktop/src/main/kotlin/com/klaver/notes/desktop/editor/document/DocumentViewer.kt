package com.klaver.notes.desktop.editor.document

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonSize
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseColors
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseInkButtons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoisePillShape
import com.klaver.notes.desktop.ardoise.ArdoiseProgressIndicator
import com.klaver.notes.desktop.ardoise.ArdoiseSectionCaption
import com.klaver.notes.desktop.ardoise.ArdoiseShapes
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseToolButton
import com.klaver.notes.desktop.ardoise.ArdoiseToolbar
import com.klaver.notes.desktop.ardoise.ArdoiseToolbarSeparator
import com.klaver.notes.desktop.ardoise.ArdoiseTooltip
import com.klaver.notes.desktop.ardoise.ArdoiseVerticalScrollbar
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.LocalArdoiseColors
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.ardoise.ardoiseFocusRing
import com.klaver.notes.desktop.ardoise.ardoisePalette
import com.klaver.notes.desktop.ardoise.rememberArdoiseScrollbarAdapter
import com.klaver.notes.desktop.attachments.LocalFileOpener
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.editor.BodyField
import com.klaver.notes.desktop.editor.ColorRow
import com.klaver.notes.desktop.editor.EditorField
import com.klaver.notes.desktop.editor.EditorTab
import com.klaver.notes.desktop.editor.LabelTags
import com.klaver.notes.desktop.editor.LinkDialog
import com.klaver.notes.desktop.editor.LinkRequest
import com.klaver.notes.desktop.editor.LocalLinkOpener
import com.klaver.notes.desktop.editor.NoteEditorState
import com.klaver.notes.desktop.editor.NotePickerDialog
import com.klaver.notes.desktop.editor.StyleRun
import com.klaver.notes.desktop.editor.TextFormat
import com.klaver.notes.desktop.editor.TitleField
import com.klaver.notes.desktop.editor.ToolbarMenu
import com.klaver.notes.desktop.editor.isNoteUrl
import com.klaver.notes.desktop.editor.modifiedLabel
import com.klaver.notes.desktop.editor.noteLinkTarget
import com.klaver.notes.desktop.editor.noteUrl
import com.klaver.notes.desktop.editor.openButtonColor
import com.klaver.notes.desktop.editor.rememberNow
import com.klaver.notes.desktop.editor.setPlainText
import com.klaver.notes.desktop.editor.shortcut
import com.klaver.notes.desktop.editor.withShortcut
import com.klaver.notes.desktop.integration.SystemFormats
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.LabelsDialog
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.needsLightInk
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.desktop.main.noteInk
import com.klaver.notes.desktop.reminders.NoteRemindersDialog
import com.klaver.notes.desktop.reminders.ReminderChip
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_delete_forever
import com.klaver.notes.desktop.resources.action_reminder
import com.klaver.notes.desktop.resources.archive
import com.klaver.notes.desktop.resources.change_color
import com.klaver.notes.desktop.resources.color_mode
import com.klaver.notes.desktop.resources.copy
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_forever_consequence
import com.klaver.notes.desktop.resources.delete_note_forever
import com.klaver.notes.desktop.resources.delete_page_question
import com.klaver.notes.desktop.resources.desktop_add_pages
import com.klaver.notes.desktop.resources.desktop_and
import com.klaver.notes.desktop.resources.desktop_copy_recognized_text
import com.klaver.notes.desktop.resources.desktop_dates_and_pages
import com.klaver.notes.desktop.resources.desktop_delete_page
import com.klaver.notes.desktop.resources.desktop_document_text
import com.klaver.notes.desktop.resources.desktop_drop_pages_here
import com.klaver.notes.desktop.resources.desktop_edit_pages
import com.klaver.notes.desktop.resources.desktop_export_pdf
import com.klaver.notes.desktop.resources.desktop_fit_width
import com.klaver.notes.desktop.resources.desktop_hide_text
import com.klaver.notes.desktop.resources.desktop_import_documents
import com.klaver.notes.desktop.resources.desktop_import_documents_title
import com.klaver.notes.desktop.resources.desktop_key_delete
import com.klaver.notes.desktop.resources.desktop_key_enter
import com.klaver.notes.desktop.resources.desktop_move_to_first
import com.klaver.notes.desktop.resources.desktop_no_recognized_text
import com.klaver.notes.desktop.resources.desktop_open_with_default_app
import com.klaver.notes.desktop.resources.desktop_page_being_reworked
import com.klaver.notes.desktop.resources.desktop_pages_arrive_by_sync
import com.klaver.notes.desktop.resources.desktop_pdf_pages
import com.klaver.notes.desktop.resources.desktop_recognized_text_of_page
import com.klaver.notes.desktop.resources.desktop_rework_page
import com.klaver.notes.desktop.resources.desktop_save_page_image
import com.klaver.notes.desktop.resources.desktop_save_pages_jpeg
import com.klaver.notes.desktop.resources.desktop_scanned_pages
import com.klaver.notes.desktop.resources.desktop_scanned_pages_count
import com.klaver.notes.desktop.resources.desktop_show_text
import com.klaver.notes.desktop.resources.desktop_zoom_in
import com.klaver.notes.desktop.resources.desktop_zoom_out
import com.klaver.notes.desktop.resources.document_pdf_badge
import com.klaver.notes.desktop.resources.document_text_hint
import com.klaver.notes.desktop.resources.hide_note
import com.klaver.notes.desktop.resources.hide_unreadable_lines
import com.klaver.notes.desktop.resources.move_to_bin
import com.klaver.notes.desktop.resources.no_pages
import com.klaver.notes.desktop.resources.no_readable_line
import com.klaver.notes.desktop.resources.page_number
import com.klaver.notes.desktop.resources.pages_count
import com.klaver.notes.desktop.resources.pin_note
import com.klaver.notes.desktop.resources.recognized_text_of_pages
import com.klaver.notes.desktop.resources.redo
import com.klaver.notes.desktop.resources.restore
import com.klaver.notes.desktop.resources.rotate_left_description
import com.klaver.notes.desktop.resources.rotate_right_description
import com.klaver.notes.desktop.resources.scan_done
import com.klaver.notes.desktop.resources.show_all_lines
import com.klaver.notes.desktop.resources.text_copied
import com.klaver.notes.desktop.resources.unarchive
import com.klaver.notes.desktop.resources.undo
import com.klaver.notes.desktop.resources.unhide_note
import com.klaver.notes.desktop.resources.unpin
import com.klaver.notes.desktop.resources.unreadable_lines_hidden
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.ReadableLines
import com.klaver.notes.shared.model.textFiles
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val DOCUMENT_VIEWER_TAG = "document-viewer"
const val DOCUMENT_READER_TAG = "document-reader"
const val DOCUMENT_PAGE_TAG = "document-page-"
const val DOCUMENT_PANEL_TAG = "document-panel"
const val DOCUMENT_EDIT_TAG = "document-edit"
const val DOCUMENT_DONE_TAG = "document-done"
const val DOCUMENT_OPEN_TAG = "document-open"
const val DOCUMENT_ADD_PAGES_TAG = "document-add-pages"

/**
 * A text button of a bar of the tab written in ink, as the design draws it (`.dbtn.t` of P2 and P3:
 * "Add pages…", "Cancel"), not in the accent of the plain button (A20 of 21b).
 */
@Composable internal fun InkText(content: @Composable () -> Unit) = ArdoiseInkButtons(content)

const val DOCUMENT_ZOOM_IN_TAG = "document-zoom-in"
const val DOCUMENT_ZOOM_OUT_TAG = "document-zoom-out"
const val DOCUMENT_ZOOM_VALUE_TAG = "document-zoom-value"
const val DOCUMENT_STRIP_TAG = "document-strip"
const val DOCUMENT_THUMB_TAG = "document-thumb-"
const val DOCUMENT_DROP_LINE_TAG = "document-drop-line"
const val DOCUMENT_STAGE_TAG = "document-stage"
const val DOCUMENT_RECOGNIZED_TAG = "document-recognized"
const val DOCUMENT_RECOGNIZED_TEXT_TAG = "document-recognized-text"
const val DOCUMENT_TEXT_TAB_TAG = "document-text-tab-"
const val DOCUMENT_EMPTY_TAG = "document-empty"
const val DOCUMENT_ROTATE_LEFT_TAG = "document-rotate-left"
const val DOCUMENT_ROTATE_RIGHT_TAG = "document-rotate-right"
const val DOCUMENT_REWORK_TAG = "document-rework-page"
const val DOCUMENT_COLOR_TAG = "document-color"
const val DOCUMENT_DELETE_PAGE_TAG = "document-delete-page"
const val DOCUMENT_WORKING_TAG = "document-working-"
const val DOCUMENT_THUMB_PAGE_TAG = "document-thumb-page-"
const val DOCUMENT_PDF_TAG_TAG = "document-pdf-tag"
const val DOCUMENT_TEXT_FOLD_TAG = "document-text-fold"
const val DOCUMENT_PANEL_EDGE_TAG = "document-panel-edge"

/**
 * The tab of a document (sous-étape 18 of `archive/document-scanning`, design P2, P5, P6, P7):
 * always opened to read.
 * - **Reading** (P2 L): a bar (undo, redo | pin, reminder, colour | open with the default app, ⋮),
 *   the pages scrolled as in a reader of PDF with the zoom "− 100 % +" at the bottom right (a click
 *   on the value fits the width) and "Edit pages" at the bottom left (an icon that shows its words
 *   when the pointer or the keyboard is on it), then the panel of the note on the right (340 dp,
 *   320 in a narrow pane): dates and pages, title, labels, the text of the document, editable as
 *   the text of a note (Q4), and "Recognized text of the pages", folded, read-only and copiable.
 * - **Editing** (P2 É; the tab takes the icon of a pencil): a bar (undo, redo | the tools of a page
 *   (19) | "Add pages…", "Done", ⋮), the title and the labels, the strip of the pages (104 dp,
 *   grouped "PDF" / "Scanned" when the document holds a PDF; right click: copy the text, save the
 *   image) and the page chosen in big with its zoom, then the text under it in two tabs (the text
 *   of the document, the recognized text of the page).
 *
 * The note itself (title, text, labels, colour, pin, reminders, saves, what the database receives)
 * is the one of the editor of the tab ([NoteEditorState]): the rules of the editor of the notes
 * hold. The pages come from the database (they are written there at once by whatever adds them):
 * the viewer shows the note as the editor follows it.
 */
@Composable
fun DocumentViewer(model: MainModel, tab: EditorTab) {
    val viewer = tab.viewer ?: return
    val state = tab.state
    val scope = rememberCoroutineScope()
    val colors = ArdoiseTheme.colors
    val note = state.note
    val isDefaultColor = note.color == Note.COLOR_DEFAULT
    val background = noteColor(note.color, colors.isDark, colors.surface)
    val noteColors =
        remember(note.color, colors) {
            if (isDefaultColor) colors
            else
                ardoiseColors(
                    needsLightInk(background),
                    colors.isHighContrast,
                    DefaultArdoiseAccent,
                )
        }
    val ink = noteInk(background, note.color, colors)
    val secondaryInk = if (isDefaultColor) colors.inkSecondary else ink.copy(alpha = CONTROLS_ALPHA)
    val placeholder =
        if (isDefaultColor) colors.placeholder else ink.copy(alpha = PLACEHOLDER_ALPHA)
    val line = ink.copy(alpha = LINE_ALPHA)
    val picker = LocalFilePicker.current
    val opener = LocalFileOpener.current
    val clipboard = LocalClipboard.current
    val linkOpener = LocalLinkOpener.current
    val exports = viewer.exports
    // The pages drawn for the tab shown, never kept for a hidden document
    val images =
        remember(tab, exports) {
            exports?.let {
                DocumentPageImages(it.attachments, it.changes, mayKeep = { !state.note.hidden })
            }
        }
    DisposableEffect(images) { onDispose { images?.close() } }
    val editable = note.folder != NoteFolder.DELETED

    val rootFocus = remember { FocusRequester() }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    var bodyFocused by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var inField by remember { mutableStateOf(false) }
    // Where the keys of the pages (Enter, Delete) act: the tab itself, or the strip of the pages
    var rootFocused by remember { mutableStateOf(false) }
    var stripFocused by remember { mutableStateOf(false) }
    var rootHasFocus by remember { mutableStateOf(false) }
    var colorsOpen by remember { mutableStateOf(false) }
    var labelsDialog by remember { mutableStateOf(false) }
    var remindersDialog by remember { mutableStateOf(false) }
    var confirmDeleteForever by remember { mutableStateOf(false) }
    var linkRequest by remember { mutableStateOf<LinkRequest?>(null) }
    var notePick by remember { mutableStateOf<StyleRun?>(null) }
    var pickingNote by remember { mutableStateOf(false) }

    val exportTitle = stringResource(Res.string.desktop_export_pdf).trimEnd('…', '.', ' ')
    val jpegTitle = stringResource(Res.string.desktop_save_pages_jpeg).trimEnd('…', '.', ' ')
    val imageTitle = stringResource(Res.string.desktop_save_page_image).trimEnd('…', '.', ' ')
    val importTitle = stringResource(Res.string.desktop_import_documents_title)
    val copiedText = stringResource(Res.string.text_copied)

    fun focus(field: EditorField?) {
        try {
            when (field) {
                EditorField.TITLE -> titleFocus.requestFocus()
                EditorField.BODY -> bodyFocus.requestFocus()
                EditorField.ITEMS -> Unit
                null -> rootFocus.requestFocus()
            }
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }

    fun leave() = model.editors.close(tab)

    /** "Add pages…" and "Import…" of an empty document: the files of the system, at the end. */
    fun addPages() {
        scope.launch {
            val files = picker.openFiles(importTitle, PickKind.DOCUMENTS)
            val id = state.id
            if (files.isNotEmpty() && id != null) model.addToDocument(id, files)
        }
    }

    fun copy(text: String) {
        scope.launch {
            clipboard.setPlainText(text)
            model.showMessage(FeedbackKind.TEXT, copiedText)
        }
    }

    fun openLink(link: StyleRun) {
        val url = link.url ?: return
        scope.launch {
            if (url.isNoteUrl()) {
                state.save()
                model.openNote(url.noteLinkTarget())
            } else if (!linkOpener.open(url)) {
                model.showMessage(FeedbackKind.CANT_OPEN_LINK)
            }
        }
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val ctrl = event.isCtrlPressed
        val shift = event.isShiftPressed
        val pageKeys =
            viewer.shownMode == ViewerMode.EDIT &&
                viewer.rework == null &&
                !bodyFocused &&
                !titleFocused &&
                editable
        // Enter and Delete only there: a button focused keeps them
        val onPages = pageKeys && (rootFocused || stripFocused)
        // "Rework the page" open: its keys are its own (arrows, Escape, Enter)
        if (viewer.rework != null && !ctrl) return false
        return when {
            event.key == Key.Escape ->
                when {
                    colorsOpen -> {
                        colorsOpen = false
                        true
                    }
                    inField -> {
                        focus(null)
                        true
                    }
                    else -> false
                }
            ctrl && event.key == Key.Z && !shift -> {
                state.undo()?.let(::focus)
                true
            }
            ctrl && (event.key == Key.Y || (shift && event.key == Key.Z)) -> {
                state.redo()?.let(::focus)
                true
            }
            ctrl && event.key == Key.S -> {
                scope.launch { state.save() }
                true
            }
            // Ctrl+Shift+E exports (Ctrl+E is the monospace of the text, as in a note: 18.4 of
            // 21e), Ctrl+Shift+O opens
            ctrl && shift && event.key == Key.E -> {
                viewer.requestExport(picker, exportTitle)
                true
            }
            ctrl && shift && event.key == Key.O -> {
                viewer.openWithDefaultApp(opener)
                true
            }
            // "Page X of N": the field where the number of a page is typed (P13 of 21c)
            ctrl && !shift && event.key == Key.G && viewer.rework == null && viewer.canEdit -> {
                viewer.openPageJump()
                true
            }
            // The tools of the page chosen (P2 É), outside of the texts
            pageKeys && ctrl && shift && event.key == Key.DirectionLeft -> {
                viewer.selectedPage?.let { viewer.rotate(it, clockwise = false) }
                true
            }
            pageKeys && ctrl && shift && event.key == Key.DirectionRight -> {
                viewer.selectedPage?.let { viewer.rotate(it, clockwise = true) }
                true
            }
            onPages && !ctrl && (event.key == Key.Enter || event.key == Key.NumPadEnter) -> {
                viewer.selectedPage?.let(viewer::startRework)
                true
            }
            onPages && !ctrl && event.key == Key.Delete -> {
                viewer.selectedPage?.let(viewer::requestDelete)
                true
            }
            !bodyFocused -> false
            ctrl && shift && event.key == Key.X -> {
                state.toggleFormat(TextFormat.STRIKETHROUGH)
                true
            }
            ctrl && !shift && (event.key == Key.C || event.key == Key.X) -> {
                state.onCopy()
                false
            }
            ctrl && event.key == Key.B -> {
                state.toggleFormat(TextFormat.BOLD)
                true
            }
            ctrl && event.key == Key.I -> {
                state.toggleFormat(TextFormat.ITALIC)
                true
            }
            ctrl && event.key == Key.E -> {
                state.toggleFormat(TextFormat.MONOSPACE)
                true
            }
            ctrl && event.key == Key.M -> {
                state.clearFormatting()
                true
            }
            else -> false
        }
    }

    LaunchedEffect(Unit) {
        // A document opened is read: no cursor, the viewer has the focus for its shortcuts
        withFrameNanos {}
        focus(null)
    }
    // The field of "Page X of N" closed (Enter, Escape) gives the focus back to the tab, for its
    // shortcuts, unless a click put it elsewhere
    LaunchedEffect(viewer.pageJumpOpen) {
        if (!viewer.pageJumpOpen) {
            withFrameNanos {}
            if (!rootHasFocus) focus(null)
        }
    }

    val menu =
        documentMenu(
            note = note,
            onExport = { viewer.requestExport(picker, exportTitle) },
            onJpegs = { viewer.exportJpegs(picker, jpegTitle) },
            onOpen = { viewer.openWithDefaultApp(opener) },
            onMove = { folder ->
                state.moveTo(folder)
                leave()
            },
            onHide = { hidden ->
                scope.launch {
                    if (!hidden || model.lock.checkCanHide()) {
                        state.setHidden(hidden)
                        leave()
                    }
                }
            },
            onDeleteForever = { confirmDeleteForever = true },
            exportsAvailable = exports != null && viewer.pages.isNotEmpty(),
        )
    val fields =
        NoteFields(
            state = state,
            ink = ink,
            secondaryInk = secondaryInk,
            placeholder = placeholder,
            noteColors = noteColors,
            windowColors = colors,
            tonal = !isDefaultColor,
            editable = editable,
            titleFocus = titleFocus,
            bodyFocus = bodyFocus,
            onBodyFocused = { bodyFocused = it },
            onTitleFocused = { titleFocused = it },
            onLabels = { labelsDialog = true },
            onReminders = { remindersDialog = true },
            onOpenLink = ::openLink,
            onEditLink = { link ->
                linkRequest = LinkRequest(link, state.textOf(link), link.url.orEmpty())
            },
            onCopyLink = { link ->
                scope.launch {
                    clipboard.setPlainText(link.url.orEmpty())
                    model.showMessage(FeedbackKind.LINK_COPIED)
                }
            },
            onChangeNote = { link ->
                notePick = link
                pickingNote = true
            },
            clock = model.clock,
        )
    val selectionColors =
        TextSelectionColors(handleColor = noteColors.accent, backgroundColor = noteColors.selection)
    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val narrow = maxWidth < NARROW_PANE
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(background)
                        .onPreviewKeyEvent(::onKey)
                        .focusRequester(rootFocus)
                        .onFocusChanged {
                            inField = it.hasFocus && !it.isFocused
                            rootFocused = it.isFocused
                            rootHasFocus = it.hasFocus
                        }
                        .focusable()
                        .testTag(DOCUMENT_VIEWER_TAG)
            ) {
                val rework = viewer.rework
                if (rework != null && viewer.shownMode == ViewerMode.EDIT) {
                    // "Rework the page" (P3 A): in the tab, in place of the strip and the page
                    PageReworkView(
                        rework = rework,
                        onCancel = {
                            viewer.cancelRework()
                            focus(null)
                        },
                        onApply = {
                            viewer.applyRework()
                            focus(null)
                        },
                        modifier = Modifier.weight(1f).background(colors.bg),
                    )
                    return@Column
                }
                CompositionLocalProvider(LocalArdoiseColors provides noteColors) {
                    val openColor = openButtonColor(background, ink)
                    when (viewer.shownMode) {
                        ViewerMode.READ ->
                            ReadBar(
                                state = state,
                                viewer = viewer,
                                menu = menu,
                                windowColors = colors,
                                openColor = openColor,
                                colorsOpen = colorsOpen,
                                remindersOpen = remindersDialog,
                                editable = editable,
                                onUndo = { state.undo()?.let(::focus) },
                                onRedo = { state.redo()?.let(::focus) },
                                onReminders = { remindersDialog = true },
                                onColors = { colorsOpen = !colorsOpen },
                                onOpen = { viewer.openWithDefaultApp(opener) },
                            )
                        ViewerMode.EDIT ->
                            EditBar(
                                state = state,
                                viewer = viewer,
                                menu = menu,
                                windowColors = colors,
                                openColor = openColor,
                                editable = editable,
                                onUndo = { state.undo()?.let(::focus) },
                                onRedo = { state.redo()?.let(::focus) },
                                onAddPages = ::addPages,
                            )
                    }
                }
                if (colorsOpen && viewer.shownMode == ViewerMode.READ) {
                    ColorRow(
                        current = note.color,
                        background = background,
                        line = line,
                        onColor = state::setColor,
                    )
                }
                when (viewer.shownMode) {
                    ViewerMode.READ ->
                        ReadBody(
                            viewer = viewer,
                            images = images,
                            fields = fields,
                            panelWidth = if (narrow) PANEL_WIDTH_NARROW else PANEL_WIDTH,
                            background = background,
                            line = line,
                            editable = editable,
                            onImport = ::addPages,
                            onCopy = ::copy,
                            modifier = Modifier.weight(1f),
                        )
                    ViewerMode.EDIT ->
                        EditBody(
                            onStripFocused = { stripFocused = it },
                            viewer = viewer,
                            images = images,
                            fields = fields,
                            line = line,
                            onCopy = ::copy,
                            onSaveImage = { page ->
                                viewer.savePageImage(picker, imageTitle, page)
                            },
                            modifier = Modifier.weight(1f),
                        )
                }
            }
        }
    }

    viewer.exportRequest?.let { request ->
        DocumentExportDialog(
            title = note.title,
            request = request,
            onQuality = viewer::chooseQuality,
            onOpen = { viewer.openFromDialog(opener) },
            onExport = { viewer.confirmExport(picker, exportTitle) },
            onDismiss = {
                viewer.dismissExport()
                focus(null)
            },
        )
    }
    linkRequest?.let { request ->
        LinkDialog(
            request = request,
            onSave = { text, url ->
                val link = request.link
                if (link != null) state.editLink(link, text, url) else state.addLink(text, url)
                linkRequest = null
                focus(EditorField.BODY)
            },
            onClear = {
                request.link?.let(state::removeLink)
                linkRequest = null
                focus(EditorField.BODY)
            },
            onDismiss = {
                linkRequest = null
                focus(EditorField.BODY)
            },
        )
    }
    if (pickingNote) {
        NotePickerDialog(
            model = model,
            exclude = state.id,
            onPick = { picked ->
                pickingNote = false
                val link = notePick
                val url = noteUrl(picked.id, picked.note.type)
                val title = picked.note.title.trim()
                if (link != null) {
                    if (title.isEmpty()) linkRequest = LinkRequest(link, state.textOf(link), url)
                    else state.editLink(link, title, url)
                }
                focus(EditorField.BODY)
            },
            onDismiss = {
                pickingNote = false
                focus(EditorField.BODY)
            },
        )
    }
    if (remindersDialog) {
        NoteRemindersDialog(
            reminders = note.reminders,
            now = model.clock,
            onChange = { reminders ->
                state.id?.let { id -> scope.launch { model.setReminders(id, reminders) } }
            },
            onDismiss = {
                remindersDialog = false
                focus(null)
            },
        )
    }
    if (labelsDialog) {
        val allLabels by model.labels.collectAsState()
        LabelsDialog(
            allLabels = allLabels.map { it.value },
            labelsOfNotes = listOf(note.labels),
            onToggle = state::setLabel,
            onCreate = { label ->
                scope.launch { if (model.addLabel(label)) state.setLabel(label, true) }
            },
            onDismiss = {
                labelsDialog = false
                focus(null)
            },
        )
    }
    viewer.deleteRequest?.let {
        // A page of an imported PDF goes alone, as a page scanned (P9 of 21c)
        ArdoiseConfirmationDialog(
            title = stringResource(Res.string.delete_page_question),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                viewer.confirmDelete()
                focus(null)
            },
            onCancel = {
                viewer.dismissDelete()
                focus(null)
            },
            destructive = true,
        )
    }
    if (confirmDeleteForever) {
        ArdoiseConfirmationDialog(
            title = stringResource(Res.string.delete_note_forever),
            message = stringResource(Res.string.delete_forever_consequence),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                confirmDeleteForever = false
                state.deleteForever()
                leave()
            },
            onCancel = {
                confirmDeleteForever = false
                focus(null)
            },
            destructive = true,
        )
    }
}

/** What the title, the labels and the text of the note need, in both modes. */
private class NoteFields(
    val state: NoteEditorState,
    val ink: Color,
    val secondaryInk: Color,
    val placeholder: Color,
    val noteColors: ArdoiseColors,
    val windowColors: ArdoiseColors,
    val tonal: Boolean,
    val editable: Boolean,
    val titleFocus: FocusRequester,
    val bodyFocus: FocusRequester,
    val onBodyFocused: (Boolean) -> Unit,
    val onTitleFocused: (Boolean) -> Unit,
    val onLabels: () -> Unit,
    val onReminders: () -> Unit,
    val onOpenLink: (StyleRun) -> Unit,
    val onEditLink: (StyleRun) -> Unit,
    val onCopyLink: (StyleRun) -> Unit,
    val onChangeNote: (StyleRun) -> Unit,
    val clock: () -> Long,
)

/**
 * "4 pages · modified at 09:12": the line above the title, "modified" in lower case after the
 * bullet, as the mockup writes it (21d, MP9).
 */
@Composable
private fun datesAndPages(fields: NoteFields, pageCount: Int): String {
    val note = fields.state.note
    val now = rememberNow(fields.clock, note.modifiedTimestamp)
    return stringResource(
        Res.string.desktop_dates_and_pages,
        pluralStringResource(Res.plurals.pages_count, pageCount, pageCount),
        modifiedLabel(note.modifiedTimestamp, now).replaceFirstChar { it.lowercase() },
    )
}

/**
 * The line of the edition mode after the labels (P2 É): "4 pages · modified at 09:12", or for a
 * document that holds an imported PDF what it is made of (P7): "13 pages · contrat.pdf (12 pages)
 * and 1 scanned page" (21d, MP15).
 */
@Composable
private fun pagesLine(fields: NoteFields, pages: List<ViewerPage>): String {
    val pdfs = pages.filter { it.kind == NotePageKind.PDF }.groupBy { it.entryId }
    if (pdfs.isEmpty()) return datesAndPages(fields, pages.size)
    val parts =
        pdfs.values.map { run ->
            stringResource(
                Res.string.desktop_pdf_pages,
                run.first().pdfName ?: stringResource(Res.string.document_pdf_badge),
                pluralStringResource(Res.plurals.pages_count, run.size, run.size),
            )
        }
    val scanned = pages.count { it.kind != NotePageKind.PDF }
    val made =
        if (scanned == 0) parts.joinToString(", ")
        else
            stringResource(
                Res.string.desktop_and,
                parts.joinToString(", "),
                pluralStringResource(Res.plurals.desktop_scanned_pages_count, scanned, scanned),
            )
    return stringResource(
        Res.string.desktop_dates_and_pages,
        pluralStringResource(Res.plurals.pages_count, pages.size, pages.size),
        made,
    )
}

/** The line after the labels: [text], small and grey (`.vhead .sub`). */
@Composable
private fun SubLine(text: String, fields: NoteFields) {
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.caption,
        color = fields.secondaryInk,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DocumentTitle(fields: NoteFields, style: androidx.compose.ui.text.TextStyle) {
    Box(Modifier.onFocusChanged { fields.onTitleFocused(it.hasFocus) }) {
        DocumentTitleField(fields, style)
    }
}

@Composable
private fun DocumentTitleField(fields: NoteFields, style: androidx.compose.ui.text.TextStyle) {
    TitleField(
        state = fields.state,
        ink = fields.ink,
        placeholder = fields.placeholder,
        focusRequester = fields.titleFocus,
        onEnter = {
            try {
                fields.bodyFocus.requestFocus()
            } catch (_: IllegalStateException) {
                // Not laid out (the edition mode shows the text in its own tab)
            }
        },
        textStyle = style,
        padding = PaddingValues(),
    )
}

@Composable
private fun DocumentLabels(fields: NoteFields, trailing: (@Composable () -> Unit)? = null) {
    val note = fields.state.note
    CompositionLocalProvider(LocalArdoiseColors provides fields.noteColors) {
        LabelTags(
            labels = note.labels,
            ink = fields.ink,
            tonal = fields.tonal,
            editable = fields.editable,
            onOpen = fields.onLabels,
            onRemove = fields.state::removeLabel,
            menuColors = fields.windowColors,
            reminder =
                if (note.reminders.isNotEmpty()) {
                    {
                        ReminderChip(
                            note.reminders,
                            fields.clock(),
                            fields.ink,
                            onClick = fields.onReminders,
                        )
                    }
                } else null,
            padding = PaddingValues(),
            trailing = trailing,
        )
    }
}

@Composable
private fun DocumentBody(
    fields: NoteFields,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = ArdoiseTheme.textStyles.body,
) {
    BodyField(
        state = fields.state,
        ink = fields.ink,
        placeholder = fields.placeholder,
        linkColor = fields.noteColors.link,
        highlights = null,
        focusRequester = fields.bodyFocus,
        showLinkBubble = true,
        onFocusChanged = fields.onBodyFocused,
        onLayout = {},
        onPlaced = {},
        onOpenLink = fields.onOpenLink,
        onEditLink = fields.onEditLink,
        onCopyLink = fields.onCopyLink,
        onChangeNote = fields.onChangeNote,
        hint = stringResource(Res.string.document_text_hint),
        padding = PaddingValues(),
        modifier = modifier,
        textStyle = textStyle,
    )
}

// --- Bars ---

/** The bar of the reading mode (`rbar` of the mockup). */
@Composable
private fun ReadBar(
    state: NoteEditorState,
    viewer: DocumentViewerState,
    menu: List<List<ArdoiseMenuItem>>,
    windowColors: ArdoiseColors,
    openColor: Color,
    colorsOpen: Boolean,
    remindersOpen: Boolean,
    editable: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReminders: () -> Unit,
    onColors: () -> Unit,
    onOpen: () -> Unit,
) {
    val note = state.note
    ArdoiseToolbar {
        HistoryButtons(state, onUndo, onRedo)
        ArdoiseToolbarSeparator()
        ArdoiseToolButton(
            if (note.pinned) NotesIcons.Unpin else NotesIcons.Pin,
            stringResource(if (note.pinned) Res.string.unpin else Res.string.pin_note),
            { state.setPinned(!note.pinned) },
        )
        if (editable) {
            ArdoiseToolButton(
                ArdoiseIcons.Notifications,
                stringResource(Res.string.action_reminder),
                onReminders,
                open = remindersOpen,
                openColor = openColor,
            )
        }
        ArdoiseToolButton(
            ArdoiseIcons.Palette,
            stringResource(Res.string.change_color),
            onColors,
            open = colorsOpen,
            openColor = openColor,
        )
        Spacer(Modifier.weight(1f))
        if (viewer.exports != null && viewer.pages.isNotEmpty()) {
            ArdoiseToolButton(
                NotesIcons.OpenInNew,
                withShortcut(
                    stringResource(Res.string.desktop_open_with_default_app),
                    shortcut("O", shift = true),
                ),
                onOpen,
                enabled = !viewer.busy,
                modifier = Modifier.testTag(DOCUMENT_OPEN_TAG),
            )
        }
        ToolbarMenu(menu, windowColors, openColor)
    }
}

/**
 * The bar of the edition mode (`ebar` of the mockup): undo, redo, then the tools of the page chosen
 * ([PageTools]), then "Add pages…", "Done" and the menu.
 */
@Composable
private fun EditBar(
    state: NoteEditorState,
    viewer: DocumentViewerState,
    menu: List<List<ArdoiseMenuItem>>,
    windowColors: ArdoiseColors,
    openColor: Color,
    editable: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddPages: () -> Unit,
) {
    ArdoiseToolbar {
        HistoryButtons(state, onUndo, onRedo)
        if (editable) PageTools(viewer, windowColors, openColor)
        // Against the right edge, small buttons (`.dbtn.s` of the mockup): "Add pages…" gives way
        // first (its icon alone), so that "Done" and the menu stay whole in the tab at the default
        // size of the window or in a longer language (21c P1, 21c.1 of 21e)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editable) {
                AddPagesButton(onAddPages, Modifier.weight(1f, fill = false))
            }
            ArdoiseButton(
                text = stringResource(Res.string.scan_done),
                onClick = viewer::finishEditing,
                size = ArdoiseButtonSize.Small,
                icon = ArdoiseIcons.Check,
                modifier = Modifier.testTag(DOCUMENT_DONE_TAG),
            )
            ToolbarMenu(menu, windowColors, openColor)
        }
    }
}

/**
 * "Add pages…" of the bar of the edition mode: the small button with its words when they fit in the
 * room left by "Done" and the menu, else its icon alone, its name in its tooltip (21c.1 of 21e: its
 * words were cut, "Ajou…").
 */
@Composable
private fun AddPagesButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.desktop_add_pages)
    val words: @Composable (Modifier) -> Unit = { buttonModifier ->
        InkText {
            ArdoiseButton(
                text = label,
                onClick = onClick,
                variant = ArdoiseButtonVariant.Plain,
                size = ArdoiseButtonSize.Small,
                icon = ArdoiseIcons.Add,
                modifier = buttonModifier,
            )
        }
    }
    SubcomposeLayout(modifier) { constraints ->
        // The button with its words measured apart, never placed nor seen by the semantics
        val needed =
            subcompose(AddPagesSlot.MEASURE) {
                    Box(Modifier.clearAndSetSemantics {}) { words(Modifier) }
                }
                .maxOf { it.measure(Constraints()).width }
        val shown =
            if (needed <= constraints.maxWidth) {
                    subcompose(AddPagesSlot.WORDS) {
                        words(Modifier.testTag(DOCUMENT_ADD_PAGES_TAG))
                    }
                } else {
                    subcompose(AddPagesSlot.ICON) {
                        ArdoiseToolButton(
                            ArdoiseIcons.Add,
                            label,
                            onClick,
                            modifier = Modifier.testTag(DOCUMENT_ADD_PAGES_TAG),
                        )
                    }
                }
                .map { it.measure(constraints.copy(minWidth = 0)) }
        val width = shown.maxOf { it.width }
        val height = shown.maxOf { it.height }
        layout(width, height) { shown.forEach { it.place(0, (height - it.height) / 2) } }
    }
}

private enum class AddPagesSlot {
    MEASURE,
    WORDS,
    ICON,
}

/**
 * The tools of the page chosen in the bar of the edition mode (P2 É, sous-étape 19): rotate left
 * and right (Ctrl+Shift+← / →), "Rework the page…" (the crop of P3, Enter), the colour mode (a menu
 * Auto, Colour, Gray, B&W) and "Delete the page" (Delete, asked first). Turning, cropping and
 * colouring are greyed on a page of an imported PDF (D4, P7), which can only be deleted (that page
 * alone, P9 of 21c).
 */
@Composable
private fun RowScope.PageTools(
    viewer: DocumentViewerState,
    windowColors: ArdoiseColors,
    openColor: Color,
) {
    val page = viewer.selectedPage
    val image = viewer.canRework(page)
    var colorMenu by remember { mutableStateOf(false) }
    ArdoiseToolbarSeparator()
    ArdoiseToolButton(
        NotesIcons.RotateLeft,
        withShortcut(
            stringResource(Res.string.rotate_left_description),
            shortcut("←", shift = true),
        ),
        { page?.let { viewer.rotate(it, clockwise = false) } },
        enabled = image,
        modifier = Modifier.testTag(DOCUMENT_ROTATE_LEFT_TAG),
    )
    ArdoiseToolButton(
        NotesIcons.RotateRight,
        withShortcut(
            stringResource(Res.string.rotate_right_description),
            shortcut("→", shift = true),
        ),
        { page?.let { viewer.rotate(it, clockwise = true) } },
        enabled = image,
        modifier = Modifier.testTag(DOCUMENT_ROTATE_RIGHT_TAG),
    )
    ArdoiseToolButton(
        NotesIcons.Crop,
        withShortcut(
            stringResource(Res.string.desktop_rework_page),
            stringResource(Res.string.desktop_key_enter),
        ),
        { page?.let(viewer::startRework) },
        enabled = image,
        modifier = Modifier.testTag(DOCUMENT_REWORK_TAG),
    )
    Box {
        ArdoiseToolButton(
            NotesIcons.AutoFix,
            stringResource(Res.string.color_mode),
            { colorMenu = true },
            enabled = image,
            open = colorMenu,
            openColor = openColor,
            modifier = Modifier.testTag(DOCUMENT_COLOR_TAG),
        )
        if (colorMenu && page != null) {
            val current = viewer.colorModeOf(page)
            CompositionLocalProvider(LocalArdoiseColors provides windowColors) {
                ArdoiseDropdownMenu(
                    expanded = true,
                    onDismissRequest = { colorMenu = false },
                    groups =
                        listOf(
                            PageReworkState.COLOR_MODES.map { mode ->
                                ArdoiseMenuItem(
                                    stringResource(colorModeLabel(mode)),
                                    {
                                        colorMenu = false
                                        if (mode != current) viewer.setColorMode(page, mode)
                                    },
                                    checked = mode == current,
                                )
                            }
                        ),
                )
            }
        }
    }
    ArdoiseToolButton(
        NotesIcons.Delete,
        withShortcut(
            stringResource(Res.string.desktop_delete_page),
            stringResource(Res.string.desktop_key_delete),
        ),
        { page?.let(viewer::requestDelete) },
        enabled = page != null && viewer.canChangePages,
        modifier = Modifier.testTag(DOCUMENT_DELETE_PAGE_TAG),
    )
}

@Composable
private fun HistoryButtons(state: NoteEditorState, onUndo: () -> Unit, onRedo: () -> Unit) {
    ArdoiseToolButton(
        ArdoiseIcons.Undo,
        withShortcut(stringResource(Res.string.undo), shortcut("Z")),
        onUndo,
        enabled = state.history.canUndo,
    )
    ArdoiseToolButton(
        ArdoiseIcons.Redo,
        withShortcut(stringResource(Res.string.redo), shortcut("Z", shift = true)),
        onRedo,
        enabled = state.history.canRedo,
    )
}

/**
 * The menu ⋮ of a document (P5): "Export as PDF…" (Ctrl+Shift+E), "Save the pages as JPEG…", "Open
 * with the default app" (Ctrl+Shift+O), then archive, hide, put in the bin. In the bin: restore,
 * delete for good.
 */
@Composable
private fun documentMenu(
    note: Note,
    onExport: () -> Unit,
    onJpegs: () -> Unit,
    onOpen: () -> Unit,
    onMove: (NoteFolder) -> Unit,
    onHide: (Boolean) -> Unit,
    onDeleteForever: () -> Unit,
    exportsAvailable: Boolean,
): List<List<ArdoiseMenuItem>> {
    val exports =
        if (exportsAvailable) {
            listOf(
                ArdoiseMenuItem(
                    withShortcut(
                        stringResource(Res.string.desktop_export_pdf),
                        shortcut("E", shift = true),
                    ),
                    onExport,
                    NotesIcons.PictureAsPdf,
                ),
                ArdoiseMenuItem(
                    stringResource(Res.string.desktop_save_pages_jpeg),
                    onJpegs,
                    NotesIcons.Image,
                ),
                ArdoiseMenuItem(
                    withShortcut(
                        stringResource(Res.string.desktop_open_with_default_app),
                        shortcut("O", shift = true),
                    ),
                    onOpen,
                    NotesIcons.OpenInNew,
                ),
            )
        } else emptyList()
    return when (note.folder) {
        NoteFolder.DELETED ->
            listOf(
                exports,
                listOf(
                    ArdoiseMenuItem(
                        stringResource(Res.string.restore),
                        { onMove(NoteFolder.NOTES) },
                        NotesIcons.Restore,
                    )
                ),
                listOf(
                    ArdoiseMenuItem(
                        stringResource(Res.string.action_delete_forever),
                        onDeleteForever,
                        NotesIcons.Delete,
                        destructive = true,
                    )
                ),
            )
        else ->
            listOf(
                exports,
                listOf(
                    if (note.folder == NoteFolder.ARCHIVED) {
                        ArdoiseMenuItem(
                            stringResource(Res.string.unarchive),
                            { onMove(NoteFolder.NOTES) },
                            NotesIcons.Unarchive,
                        )
                    } else {
                        ArdoiseMenuItem(
                            stringResource(Res.string.archive),
                            { onMove(NoteFolder.ARCHIVED) },
                            NotesIcons.Archive,
                        )
                    },
                    if (note.hidden) {
                        ArdoiseMenuItem(
                            stringResource(Res.string.unhide_note),
                            { onHide(false) },
                            NotesIcons.Visibility,
                        )
                    } else {
                        ArdoiseMenuItem(
                            stringResource(Res.string.hide_note),
                            { onHide(true) },
                            NotesIcons.VisibilityOff,
                        )
                    },
                    ArdoiseMenuItem(
                        stringResource(Res.string.move_to_bin),
                        { onMove(NoteFolder.DELETED) },
                        NotesIcons.Delete,
                        destructive = true,
                    ),
                ),
            )
    }.filter { it.isNotEmpty() }
}

// --- Reading mode ---

@Composable
private fun ReadBody(
    viewer: DocumentViewerState,
    images: DocumentPageImages?,
    fields: NoteFields,
    panelWidth: Dp,
    background: Color,
    line: Color,
    editable: Boolean,
    onImport: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    if (viewer.pages.isEmpty()) {
        EmptyBody(fields, line, editable, onImport, modifier)
        return
    }
    // The width kept (dragged before, any tab), else the one of the design; the one being dragged
    val kept by viewer.panelWidth.collectAsState(viewer.currentPanelWidth)
    var dragged by remember { mutableStateOf<Dp?>(null) }
    var dragging by remember { mutableStateOf(false) }
    // The width dragged stays until the settings give it back (no step back to the old one)
    LaunchedEffect(kept) { if (!dragging) dragged = null }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Between its bounds, the reader keeping its own (P15 of 21c)
        val widest = (maxWidth - READER_MIN_WIDTH).coerceIn(PANEL_MIN_WIDTH, PANEL_MAX_WIDTH)
        val width =
            (dragged ?: kept.takeIf { it > 0 }?.dp ?: panelWidth).coerceIn(PANEL_MIN_WIDTH, widest)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(colors.surfaceHigh)) {
                Reader(viewer, images)
                if (viewer.canEdit) {
                    EditPagesButton(
                        onClick = viewer::startEditing,
                        modifier =
                            Modifier.align(Alignment.BottomStart).padding(ArdoiseDimens.space3),
                    )
                }
            }
            Box(modifier = Modifier.width(ArdoiseDimens.lineWidth).fillMaxHeight().background(line))
            NotePanel(
                viewer = viewer,
                fields = fields,
                width = width,
                background = background,
                line = line,
                onCopy = onCopy,
            )
        }
        // Over the line, a little over the reader and more over the panel (its scroll bar is on
        // its other side)
        PanelEdge(
            width = width,
            onResize = {
                dragging = true
                dragged = it.coerceIn(PANEL_MIN_WIDTH, widest)
            },
            onResizeEnd = {
                dragging = false
                val chosen = dragged?.value?.roundToInt()
                if (chosen == null || chosen == kept) dragged = null
                else viewer.keepPanelWidth(chosen)
            },
            onReset = {
                dragged = null
                viewer.resetPanelWidth()
            },
            modifier =
                Modifier.offset(x = maxWidth - width - ArdoiseDimens.lineWidth - EDGE_OVER_READER),
        )
    }
}

/**
 * A document without pages (P7, `emptyPane` of the mockup): no panel, the title, the labels and "0
 * pages" under the bar, its text only when it has one, then the zone of the drop in the middle of
 * the whole tab (21d, MP11).
 */
@Composable
private fun EmptyBody(
    fields: NoteFields,
    line: Color,
    editable: Boolean,
    onImport: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = ArdoiseDimens.space5, vertical = ArdoiseDimens.space3),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            DocumentTitle(fields, ArdoiseTheme.textStyles.headline)
            DocumentLabels(fields) {
                SubLine(pluralStringResource(Res.plurals.pages_count, 0, 0), fields)
            }
            // Never hide a text the document has (the mockup shows none)
            if (fields.state.note.body.isNotBlank()) DocumentBody(fields)
        }
        Box(Modifier.fillMaxWidth().height(ArdoiseDimens.lineWidth).background(line))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            EmptyPages(editable = editable, onImport = onImport)
        }
    }
}

/**
 * The pages one under the other, as in a reader of PDF: as wide as the reader at first, but never
 * wider than an A4 page at 100 % (P15 of 21c), the whole width after a click on the value of the
 * zoom, or at the zoom chosen (100 %: the size of an A4 page in points), scrolled both ways when
 * wider.
 */
@Composable
internal fun Reader(
    viewer: DocumentViewerState,
    images: DocumentPageImages?,
    pageNumber: Boolean = true,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag(DOCUMENT_READER_TAG)) {
        val fit =
            viewer.unzoomedWidth((maxWidth - READER_PADDING * 2).coerceAtLeast(MIN_PAGE_WIDTH))
        val shown = viewer.zoom ?: percentOf(fit)
        val pageWidth = viewer.zoom?.let { widthAt(it) } ?: fit
        val horizontal = rememberScrollState()
        val contentWidth = max(maxWidth, pageWidth + READER_PADDING * 2)
        LazyColumn(
            state = viewer.readerScroll,
            modifier = Modifier.fillMaxSize().horizontalScroll(horizontal).width(contentWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(READER_PADDING),
            contentPadding =
                PaddingValues(
                    top = READER_PADDING,
                    bottom = READER_BOTTOM_PADDING,
                    start = READER_PADDING,
                    end = READER_PADDING,
                ),
        ) {
            items(viewer.pages, key = { it.key }) { page ->
                PageImage(
                    page,
                    images,
                    pageWidth,
                    Modifier.testTag(DOCUMENT_PAGE_TAG + page.number),
                )
            }
        }
        ArdoiseVerticalScrollbar(
            androidx.compose.foundation.rememberScrollbarAdapter(viewer.readerScroll),
            Modifier.align(Alignment.CenterEnd),
        )
        ZoomControl(
            shown = shown,
            onZoomOut = { viewer.zoomOut(shown) },
            onZoomIn = { viewer.zoomIn(shown) },
            onFit = viewer::fitWidth,
            modifier = Modifier.align(Alignment.BottomEnd).padding(ArdoiseDimens.space3),
            page = if (pageNumber) ({ PagePill(viewer) }) else null,
        )
    }
}

/**
 * A page drawn [width] wide, its height from its own size (A4 until it is drawn), a sheet of paper
 * with square corners (`.pg` of the mockup, 21d MP14). No number is drawn on it (P14 of 21c, asked
 * by the user: "Page X of N" next to the zoom says it).
 */
@Composable
private fun PageImage(
    page: ViewerPage,
    images: DocumentPageImages?,
    width: Dp,
    modifier: Modifier = Modifier,
    height: Dp? = null,
) {
    val colors = ArdoiseTheme.colors
    val px = with(LocalDensity.current) { width.roundToPx() }
    val result = images?.let { rememberPageImage(it, page, px) }
    val loaded = result as? DocumentPageImages.Result.Loaded
    val ratio = loaded?.let { it.height / it.width } ?: DocumentPageImages.A4_RATIO
    val shape = RectangleShape
    Box(
        modifier =
            modifier
                .width(width)
                .height(height ?: (width * ratio))
                .shadow(PAGE_ELEVATION, shape)
                .clip(shape)
                .background(colors.surfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        when (result) {
            is DocumentPageImages.Result.Loaded ->
                Image(
                    bitmap = result.image,
                    contentDescription = stringResource(Res.string.page_number, page.number),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            DocumentPageImages.Result.Missing ->
                Icon(
                    ArdoiseIcons.BrokenImage,
                    contentDescription = stringResource(Res.string.page_number, page.number),
                    tint = colors.inkTertiary,
                    modifier = Modifier.size(ArdoiseDimens.iconEmpty),
                )
            null -> Unit
        }
    }
}

/**
 * "− 100 % +" (`.zoom`): a click on the value gives the pages the whole width (the whole page in
 * the scene of the edition mode), wider than an A4 page if there is room (P15 of 21c). "−" and "+"
 * have no tooltip; those of the value and of "Page X of N" are above them (P17 of 21c, asked by the
 * user: the tooltips kept the buttons from being clicked).
 */
@Composable
private fun ZoomControl(
    shown: Int,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onFit: () -> Unit,
    modifier: Modifier = Modifier,
    page: (@Composable () -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            modifier
                .shadow(FLOAT_ELEVATION, ArdoisePillShape)
                .clip(ArdoisePillShape)
                .background(colors.surfaceRaised)
                .padding(ZOOM_INSET),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (page != null) {
            page()
            Box(
                Modifier.padding(horizontal = ArdoiseDimens.space1)
                    .width(ArdoiseDimens.lineWidth)
                    .height(ZOOM_BUTTON - ArdoiseDimens.space2)
                    .background(colors.line)
            )
        }
        ArdoiseToolButton(
            ArdoiseIcons.Remove,
            stringResource(Res.string.desktop_zoom_out),
            onZoomOut,
            enabled = shown > DocumentViewerState.ZOOM_STEPS.first(),
            modifier = Modifier.size(ZOOM_BUTTON).testTag(DOCUMENT_ZOOM_OUT_TAG),
            tooltip = false,
        )
        val fitLabel = stringResource(Res.string.desktop_fit_width)
        ArdoiseTooltip(fitLabel, above = true) {
            Text(
                text = SystemFormats.percent(shown),
                style = ArdoiseTheme.textStyles.caption,
                color = colors.inkSecondary,
                modifier =
                    Modifier.clip(ArdoisePillShape)
                        .clickable(role = Role.Button, onClick = onFit)
                        .ardoiseFocusRing(colors, ArdoisePillShape)
                        .padding(horizontal = ArdoiseDimens.space2, vertical = ArdoiseDimens.space1)
                        .semantics { contentDescription = fitLabel }
                        .testTag(DOCUMENT_ZOOM_VALUE_TAG),
            )
        }
        ArdoiseToolButton(
            ArdoiseIcons.Add,
            stringResource(Res.string.desktop_zoom_in),
            onZoomIn,
            enabled = shown < DocumentViewerState.ZOOM_STEPS.last(),
            modifier = Modifier.size(ZOOM_BUTTON).testTag(DOCUMENT_ZOOM_IN_TAG),
            tooltip = false,
        )
    }
}

/**
 * "Page X of N" at the left of the zoom (P13 of 21c, asked by the user): the page most in view when
 * reading, the page chosen when editing; a click or Ctrl+G opens its field, where the number of a
 * page is typed to go there.
 */
@Composable
private fun PagePill(viewer: DocumentViewerState) {
    val shown by remember(viewer) { derivedStateOf { viewer.shownPage } }
    PageNumberField(
        shown = shown,
        count = viewer.pages.size,
        editing = viewer.pageJumpOpen,
        onEditing = { if (it) viewer.openPageJump() else viewer.closePageJump() },
        onGo = viewer::goToPage,
        style = ArdoiseTheme.textStyles.caption,
    )
}

/**
 * "Edit pages" (`.edfab`): only the icon of a pencil; under the pointer or the keyboard, it shows
 * its words too.
 */
@Composable
private fun EditPagesButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ArdoiseTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val label = stringResource(Res.string.desktop_edit_pages)
    Row(
        modifier =
            modifier
                .ardoiseFocusRing(colors, ArdoisePillShape)
                .shadow(FLOAT_ELEVATION, ArdoisePillShape)
                .clip(ArdoisePillShape)
                .background(colors.surfaceRaised)
                .hoverable(source)
                .clickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = label }
                .heightIn(min = EDIT_BUTTON_HEIGHT)
                .padding(horizontal = EDIT_BUTTON_INSET)
                .testTag(DOCUMENT_EDIT_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            NotesIcons.Edit,
            contentDescription = null,
            tint = colors.ink,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
        )
        AnimatedVisibility(
            visible = hovered || focused,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut(),
        ) {
            Text(
                text = label,
                style = ArdoiseTheme.textStyles.label,
                color = colors.ink,
                maxLines = 1,
                modifier =
                    Modifier.padding(start = ArdoiseDimens.space2, end = ArdoiseDimens.space1),
            )
        }
    }
}

/**
 * The panel of the note (`.side-panel`, 340 dp): dates and pages, title, labels, the text of the
 * document (editable, Q4), then "Recognized text of the pages", folded.
 */
@Composable
private fun NotePanel(
    viewer: DocumentViewerState,
    fields: NoteFields,
    width: Dp,
    background: Color,
    line: Color,
    onCopy: (String) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.width(width).fillMaxHeight().background(background)) {
        // At least as high as the panel: "Recognized text of the pages" at its foot, whatever the
        // length of the text (`margin-top: auto` of the mockup, 21d MP8)
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(viewer.panelScroll)
                    .heightIn(min = maxHeight)
                    .padding(PANEL_PADDING)
                    .testTag(DOCUMENT_PANEL_TAG),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Text(
                text = datesAndPages(fields, viewer.pages.size),
                style = ArdoiseTheme.textStyles.caption,
                color = fields.secondaryInk,
            )
            DocumentTitle(fields, ArdoiseTheme.textStyles.title)
            DocumentLabels(fields)
            DocumentBody(fields)
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(ArdoiseDimens.lineWidth).background(line))
            RecognizedText(viewer, fields, onCopy)
        }
        CompositionLocalProvider(LocalArdoiseColors provides fields.noteColors) {
            ArdoiseVerticalScrollbar(
                rememberArdoiseScrollbarAdapter(viewer.panelScroll),
                Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/**
 * "Recognized text of the pages", folded at first (P2): unfolded, the text read from each page,
 * read-only and copiable (Q4), under the number of its page.
 */
@Composable
private fun RecognizedText(
    viewer: DocumentViewerState,
    fields: NoteFields,
    onCopy: (String) -> Unit,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(ArdoiseShapes.small)
                .clickable(role = Role.Button, onClick = viewer::toggleRecognized)
                .ardoiseFocusRing(colors, ArdoiseShapes.small)
                .padding(vertical = ArdoiseDimens.space2)
                .semantics { selected = viewer.recognizedOpen }
                .testTag(DOCUMENT_RECOGNIZED_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        Icon(
            NotesIcons.RecognizedText,
            contentDescription = null,
            tint = fields.secondaryInk,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
        )
        Text(
            text = stringResource(Res.string.recognized_text_of_pages),
            style = ArdoiseTheme.textStyles.label,
            color = fields.secondaryInk,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (viewer.recognizedOpen) ArdoiseIcons.KeyboardArrowUp else ArdoiseIcons.ChevronRight,
            contentDescription = null,
            tint = fields.secondaryInk,
            modifier = Modifier.size(ArdoiseDimens.iconSmall),
        )
    }
    if (!viewer.recognizedOpen) return
    val lines = rememberPageLines(viewer, fields.state.note) ?: return
    if (lines.all { it.all.isBlank() }) {
        Text(
            text = stringResource(Res.string.desktop_no_recognized_text),
            style = ArdoiseTheme.textStyles.subtext,
            color = fields.secondaryInk,
        )
        return
    }
    // Their readable lines only, unless all is asked for: the pages with something to show
    val showAll = viewer.showAllLines
    val pages = lines.mapIndexedNotNull { index, page ->
        page.shown(showAll).trim().takeIf { it.isNotEmpty() }?.let { index + 1 to it }
    }
    Column(
        modifier = Modifier.fillMaxWidth().testTag(DOCUMENT_RECOGNIZED_TEXT_TAG),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        if (pages.isNotEmpty()) {
            ArdoiseButton(
                text = stringResource(Res.string.copy),
                onClick = { onCopy(pages.joinToString("\n\n") { it.second }) },
                variant = ArdoiseButtonVariant.Plain,
                icon = ArdoiseIcons.ContentCopy,
                compact = true,
            )
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
                    for ((number, text) in pages) {
                        Text(
                            text = stringResource(Res.string.page_number, number),
                            style = ArdoiseTheme.textStyles.caption,
                            color = fields.secondaryInk,
                        )
                        Text(
                            text = text,
                            style = ArdoiseTheme.textStyles.subtext,
                            color = fields.ink,
                        )
                    }
                }
            }
        }
        HiddenLines(
            hidden = lines.sumOf { it.hidden },
            showAll = showAll,
            nothingReadable = pages.isEmpty(),
            onShowAll = viewer::showAllLines,
            color = fields.secondaryInk,
        )
    }
}

/**
 * Under the recognized text whose lines of garbage are hidden (the lines the OCR of the phone
 * writes for a photo or handwriting): how many are ("3 lignes illisibles masquées", "Aucune ligne
 * lisible" when none is left) and "Tout afficher"; once all is shown, "Masquer les lignes
 * illisibles". Nothing when no line is hidden.
 */
@Composable
private fun HiddenLines(
    hidden: Int,
    showAll: Boolean,
    nothingReadable: Boolean,
    onShowAll: (Boolean) -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (hidden == 0) return
    Row(
        modifier = modifier.testTag(DOCUMENT_HIDDEN_LINES_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        if (!showAll) {
            Text(
                text =
                    if (nothingReadable) stringResource(Res.string.no_readable_line)
                    else pluralStringResource(Res.plurals.unreadable_lines_hidden, hidden, hidden),
                style = ArdoiseTheme.textStyles.caption,
                color = color,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        ShowAllButton(showAll, onShowAll)
    }
}

/** "Tout afficher", or "Masquer les lignes illisibles" once all is shown. */
@Composable
private fun ShowAllButton(showAll: Boolean, onShowAll: (Boolean) -> Unit) {
    ArdoiseButton(
        text =
            stringResource(
                if (showAll) Res.string.hide_unreadable_lines else Res.string.show_all_lines
            ),
        onClick = { onShowAll(!showAll) },
        variant = ArdoiseButtonVariant.Plain,
        compact = true,
    )
}

/** The lines of the recognized text hidden and "Show all" (tests). */
const val DOCUMENT_HIDDEN_LINES_TAG = "document-hidden-lines"

/**
 * The lines of the text read from each page of [note] (all, readable), `null` while they are read
 * (again when the texts change).
 */
@Composable
private fun rememberPageLines(viewer: DocumentViewerState, note: Note): List<ReadableLines>? {
    val exports = viewer.exports
    val files = note.pages.textFiles()
    val pages = note.pages
    val lines by
        produceState<List<ReadableLines>?>(null, exports, files) {
            value = exports?.pageLines(pages) ?: emptyList()
        }
    return lines
}

/**
 * A document without pages (P7): a zone in dashes, "No pages", the files to drop or "Import…", and
 * that the pages scanned with the phone arrive by the synchronisation.
 */
@Composable
private fun EmptyPages(editable: Boolean, onImport: () -> Unit) {
    val colors = ArdoiseTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(ArdoiseDimens.space8).testTag(DOCUMENT_EMPTY_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement =
            Arrangement.spacedBy(ArdoiseDimens.space3, Alignment.CenterVertically),
    ) {
        val dash = with(LocalDensity.current) { DASH.toPx() }
        Column(
            modifier =
                Modifier.drawDashedBorder(colors.lineStrong, dash)
                    .padding(horizontal = ArdoiseDimens.space10, vertical = ArdoiseDimens.space8),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Icon(
                ArdoiseIcons.Upload,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(ArdoiseDimens.iconEmpty),
            )
            Text(
                text = stringResource(Res.string.no_pages),
                style = ArdoiseTheme.textStyles.headline,
                color = colors.ink,
            )
            if (editable) {
                Text(
                    text = stringResource(Res.string.desktop_drop_pages_here),
                    style = ArdoiseTheme.textStyles.subtext,
                    color = colors.inkSecondary,
                )
                ArdoiseButton(
                    text = stringResource(Res.string.desktop_import_documents),
                    onClick = onImport,
                    icon = ArdoiseIcons.Upload,
                    compact = true,
                    modifier = Modifier.testTag(DOCUMENT_ADD_PAGES_TAG),
                )
            }
        }
        Text(
            text = stringResource(Res.string.desktop_pages_arrive_by_sync),
            style = ArdoiseTheme.textStyles.subtext,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = EMPTY_TEXT_WIDTH),
        )
    }
}

private fun Modifier.drawDashedBorder(color: Color, dash: Float): Modifier =
    this.then(
        Modifier.drawBehind {
            drawRoundRect(
                color = color,
                style =
                    Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                    ),
                cornerRadius =
                    androidx.compose.ui.geometry.CornerRadius(ArdoiseDimens.radiusLg.toPx()),
            )
        }
    )

// --- Edition mode ---

@Composable
private fun EditBody(
    onStripFocused: (Boolean) -> Unit,
    viewer: DocumentViewerState,
    images: DocumentPageImages?,
    fields: NoteFields,
    line: Color,
    onCopy: (String) -> Unit,
    onSaveImage: (ViewerPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        // Under the bar: title, labels, "4 pages · Modified at 09:12"
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        horizontal = ArdoiseDimens.space5,
                        vertical = ArdoiseDimens.space3,
                    ),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            DocumentTitle(fields, ArdoiseTheme.textStyles.headline)
            // The line right after the labels, on their line (`.vhead`, 21d MP9)
            DocumentLabels(fields) { SubLine(pagesLine(fields, viewer.pages), fields) }
        }
        Box(Modifier.fillMaxWidth().height(ArdoiseDimens.lineWidth).background(line))
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            PageStrip(viewer, images, fields.state.note, onCopy, onSaveImage, onStripFocused)
            Box(Modifier.width(ArdoiseDimens.lineWidth).fillMaxHeight().background(line))
            Stage(viewer, images, Modifier.weight(1f).background(colors.surfaceHigh))
        }
        Box(Modifier.fillMaxWidth().height(ArdoiseDimens.lineWidth).background(line))
        TextZone(viewer, fields, onCopy)
    }
}

/**
 * The strip of the pages (`.vstrip`, 104 dp): a page chosen by a click (or the arrows), its menu by
 * a right click, its place by dragging it (Alt+↑ / ↓ too; an imported PDF moves whole, Q5). Grouped
 * "PDF" / "Scanned" when the document holds an imported PDF (P7). A page being made again shows a
 * spinner.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PageStrip(
    viewer: DocumentViewerState,
    images: DocumentPageImages?,
    note: Note,
    onCopy: (String) -> Unit,
    onSaveImage: (ViewerPage) -> Unit,
    onFocused: (Boolean) -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val pages = viewer.pages
    val groups = pages.groups()
    val grouped = groups.any { it.kind == NotePageKind.PDF }
    val scroll = rememberScrollState()
    val working by viewer.working.collectAsState()
    var menuOf by remember { mutableStateOf<ViewerPage?>(null) }
    // Dragging a page: which one, how far, and where each page of the strip is (in the strip)
    var dragged by remember { mutableStateOf<ViewerPage?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val bounds = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var stripOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // A page clicked: the keys of the strip (arrows, Enter, Delete) act on it at once
    val stripFocus = remember { FocusRequester() }

    fun choose(index: Int) {
        viewer.select(index)
        try {
            stripFocus.requestFocus()
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }

    /** The page the one dragged would go before (`null`: after the last), from where it is now. */
    fun dropTarget(): ViewerPage? {
        val page = dragged ?: return null
        val box = bounds[page.key] ?: return null
        val center = box.center.y + dragOffset
        return pages.firstOrNull { other ->
            other.entryId != page.entryId && bounds[other.key]?.let { center < it.center.y } == true
        }
    }

    val target = if (dragged != null) dropTarget() else null
    Box(
        modifier =
            Modifier.width(STRIP_WIDTH)
                .fillMaxHeight()
                .background(colors.surface)
                .onGloballyPositioned { stripOrigin = it.positionInWindow() }
                .onFocusChanged { onFocused(it.hasFocus) }
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(vertical = ArdoiseDimens.space3, horizontal = STRIP_PADDING)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val page = viewer.selectedPage
                        when {
                            event.isAltPressed && event.key == Key.DirectionDown -> {
                                page?.let { viewer.moveBy(it, 1) }
                                true
                            }
                            event.isAltPressed && event.key == Key.DirectionUp -> {
                                page?.let { viewer.moveBy(it, -1) }
                                true
                            }
                            event.key == Key.DirectionDown -> {
                                viewer.selectNext(1)
                                true
                            }
                            event.key == Key.DirectionUp -> {
                                viewer.selectNext(-1)
                                true
                            }
                            else -> false
                        }
                    }
                    .focusRequester(stripFocus)
                    .focusable()
                    .testTag(DOCUMENT_STRIP_TAG),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            for (group in groups) {
                if (grouped) StripGroupHeader(group)
                for (page in group.pages) {
                    val index = pages.indexOf(page)
                    val isDragged = dragged?.entryId == page.entryId
                    if (target == page) DropLine()
                    Box(
                        modifier =
                            Modifier.onGloballyPositioned {
                                    bounds[page.key] =
                                        androidx.compose.ui.geometry.Rect(
                                            it.positionInWindow() - stripOrigin,
                                            it.size.toSize(),
                                        )
                                }
                                .zIndex(if (isDragged) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragged) {
                                        translationY = dragOffset
                                        alpha = DRAGGED_ALPHA
                                    }
                                }
                    ) {
                        StripPage(
                            page = page,
                            images = images,
                            selected = index == viewer.selected,
                            pdfTag = group.kind == NotePageKind.PDF,
                            working = page.entryId in working,
                            onClick = { choose(index) },
                            modifier =
                                Modifier.onPointerEvent(PointerEventType.Press) { event ->
                                        if (event.buttons.isSecondaryPressed) {
                                            viewer.select(index)
                                            menuOf = page
                                        }
                                    }
                                    .then(
                                        if (viewer.canChangePages && pages.size > 1)
                                            Modifier.pointerInput(page.key) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        choose(index)
                                                        dragged = page
                                                        dragOffset = 0f
                                                    },
                                                    onDrag = { change, amount ->
                                                        change.consume()
                                                        dragOffset += amount.y
                                                    },
                                                    onDragEnd = {
                                                        val drop = dropTarget()
                                                        val moved = dragged
                                                        dragged = null
                                                        dragOffset = 0f
                                                        if (moved != null) viewer.drop(moved, drop)
                                                    },
                                                    onDragCancel = {
                                                        dragged = null
                                                        dragOffset = 0f
                                                    },
                                                )
                                            }
                                        else Modifier
                                    ),
                        )
                        StripMenu(
                            page = page,
                            expanded = menuOf == page,
                            viewer = viewer,
                            note = note,
                            onDismiss = { menuOf = null },
                            onCopy = onCopy,
                            onSaveImage = onSaveImage,
                        )
                    }
                }
            }
            if (dragged != null && target == null) DropLine()
        }
        ArdoiseVerticalScrollbar(
            rememberArdoiseScrollbarAdapter(scroll),
            Modifier.align(Alignment.CenterEnd),
        )
    }
}

/** Where a page dragged in the strip goes: a line in the accent. */
@Composable
private fun DropLine() {
    Box(
        Modifier.fillMaxWidth()
            .height(DROP_LINE)
            .clip(ArdoisePillShape)
            .background(ArdoiseTheme.colors.accent)
            .testTag(DOCUMENT_DROP_LINE_TAG)
    )
}

/** The header of a run of the strip: "PDF" or "Scanned", a caption in capitals (`.vstrip .grp`). */
@Composable
private fun StripGroupHeader(group: PageGroup) {
    val pdf = group.kind == NotePageKind.PDF
    ArdoiseSectionCaption(
        text =
            if (pdf) stringResource(Res.string.document_pdf_badge)
            else stringResource(Res.string.desktop_scanned_pages),
        icon = if (pdf) NotesIcons.PictureAsPdf else null,
    )
}

/** A page of the strip: its thumbnail, its number, "PDF" on a page of an imported PDF. */
@Composable
private fun StripPage(
    page: ViewerPage,
    images: DocumentPageImages?,
    selected: Boolean,
    pdfTag: Boolean,
    working: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArdoiseTheme.colors
    val paper = ardoisePalette(dark = false)
    Column(
        modifier =
            modifier
                .clip(ArdoiseShapes.small)
                .clickable(role = Role.Button, onClick = onClick)
                .ardoiseFocusRing(colors, ArdoiseShapes.small)
                .semantics { this.selected = selected }
                .padding(STRIP_PAGE_PADDING)
                .testTag(DOCUMENT_THUMB_TAG + page.number),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
    ) {
        Box(
            // Chosen: a line of the accent around the page, away from it (`.vstrip .t.sel`)
            modifier =
                Modifier.drawBehind {
                    if (selected) {
                        val stroke = SELECTED_BORDER.toPx()
                        val away = SELECTED_GAP.toPx() + stroke / 2
                        drawRect(
                            colors.accent,
                            topLeft = androidx.compose.ui.geometry.Offset(-away, -away),
                            size =
                                androidx.compose.ui.geometry.Size(
                                    size.width + away * 2,
                                    size.height + away * 2,
                                ),
                            style = Stroke(stroke),
                        )
                    }
                }
        ) {
            PageImage(
                page,
                images,
                THUMB_WIDTH,
                Modifier.testTag(DOCUMENT_THUMB_PAGE_TAG + page.number),
            )
            if (working) WorkingSpinner(page, Modifier.align(Alignment.Center))
            if (pdfTag) {
                // Red with white words in both themes, on the paper (`.ptag`, 21d MP5)
                Text(
                    text = stringResource(Res.string.document_pdf_badge),
                    style = ArdoiseTheme.textStyles.caption,
                    color = paper.onDanger,
                    modifier =
                        Modifier.align(Alignment.TopStart)
                            .padding(ArdoiseDimens.space1)
                            .testTag(DOCUMENT_PDF_TAG_TAG)
                            .clip(ArdoiseShapes.extraSmall)
                            .background(paper.danger)
                            .padding(horizontal = ArdoiseDimens.space1),
                )
            }
        }
        Text(
            text = page.number.toString(),
            style = ArdoiseTheme.textStyles.caption,
            color = if (selected) colors.ink else colors.inkSecondary,
        )
    }
}

/**
 * The menu of a page of the strip (right click, P2 É): rotate left and right, "Rework the page…",
 * "Copy the recognized text"; "Move to first", "Save the image…" (an image page); "Delete the
 * page". A page of an imported PDF can't be turned nor reworked (D4).
 */
@Composable
private fun StripMenu(
    page: ViewerPage,
    expanded: Boolean,
    viewer: DocumentViewerState,
    note: Note,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
    onSaveImage: (ViewerPage) -> Unit,
) {
    if (!expanded) return
    // What the text of the page shows: its readable lines, or all of them
    val lines = rememberPageLines(viewer, note)
    val text = lines?.getOrNull(page.number - 1)?.shown(viewer.showAllLines)?.trim().orEmpty()
    val image = viewer.canRework(page)
    val first = viewer.entryOf(page)?.id == note.pages.firstOrNull()?.id
    fun then(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    ArdoiseDropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        groups =
            listOf(
                listOf(
                    ArdoiseMenuItem(
                        withShortcut(
                            stringResource(Res.string.rotate_left_description),
                            shortcut("←", shift = true),
                        ),
                        then { viewer.rotate(page, clockwise = false) },
                        NotesIcons.RotateLeft,
                        enabled = image,
                    ),
                    ArdoiseMenuItem(
                        withShortcut(
                            stringResource(Res.string.rotate_right_description),
                            shortcut("→", shift = true),
                        ),
                        then { viewer.rotate(page, clockwise = true) },
                        NotesIcons.RotateRight,
                        enabled = image,
                    ),
                    ArdoiseMenuItem(
                        withShortcut(
                            stringResource(Res.string.desktop_rework_page),
                            stringResource(Res.string.desktop_key_enter),
                        ),
                        then { viewer.startRework(page) },
                        NotesIcons.Crop,
                        enabled = image,
                    ),
                    ArdoiseMenuItem(
                        stringResource(Res.string.desktop_copy_recognized_text),
                        then { onCopy(text) },
                        ArdoiseIcons.ContentCopy,
                        enabled = text.isNotEmpty(),
                    ),
                ),
                listOfNotNull(
                    ArdoiseMenuItem(
                        stringResource(Res.string.desktop_move_to_first),
                        then { viewer.moveToFirst(page) },
                        NotesIcons.VerticalAlignTop,
                        enabled = viewer.canChangePages && !first,
                    ),
                    if (page.kind == NotePageKind.IMAGE && viewer.exports != null) {
                        ArdoiseMenuItem(
                            stringResource(Res.string.desktop_save_page_image),
                            then { onSaveImage(page) },
                            ArdoiseIcons.Download,
                        )
                    } else null,
                ),
                listOf(
                    ArdoiseMenuItem(
                        withShortcut(
                            stringResource(Res.string.desktop_delete_page),
                            stringResource(Res.string.desktop_key_delete),
                        ),
                        then { viewer.requestDelete(page) },
                        NotesIcons.Delete,
                        destructive = true,
                        enabled = viewer.canChangePages,
                    )
                ),
            ),
    )
}

/** A spinner over a page being made again. */
@Composable
private fun WorkingSpinner(page: ViewerPage, modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .clip(ArdoisePillShape)
                .background(ArdoiseTheme.colors.surfaceRaised)
                .padding(ArdoiseDimens.space1)
                .testTag(DOCUMENT_WORKING_TAG + page.number)
    ) {
        ArdoiseProgressIndicator(
            stringResource(Res.string.desktop_page_being_reworked, page.number)
        )
    }
}

/**
 * The page chosen, in big (`.vstage`): the whole page in the stage at first (fit), or at the zoom
 * chosen, scrolled both ways when bigger.
 */
@Composable
private fun Stage(
    viewer: DocumentViewerState,
    images: DocumentPageImages?,
    modifier: Modifier = Modifier,
) {
    val page = viewer.selectedPage ?: return
    val working by viewer.working.collectAsState()
    BoxWithConstraints(modifier = modifier.fillMaxHeight().testTag(DOCUMENT_STAGE_TAG)) {
        val px = with(LocalDensity.current) { (maxWidth).roundToPx() }
        val result = images?.let { rememberPageImage(it, page, px) }
        val loaded = result as? DocumentPageImages.Result.Loaded
        val ratio = loaded?.let { it.height / it.width } ?: DocumentPageImages.A4_RATIO
        val roomWidth = (maxWidth - READER_PADDING * 2).coerceAtLeast(MIN_PAGE_WIDTH)
        val roomHeight = (maxHeight - READER_PADDING * 2).coerceAtLeast(MIN_PAGE_WIDTH)
        // The whole page in the scene, no bigger than an A4 page at first (P15 of 21c)
        val fit = viewer.unzoomedWidth(minOf(roomWidth, roomHeight / ratio))
        val shown = viewer.zoom ?: percentOf(fit)
        val width = viewer.zoom?.let { widthAt(it) } ?: fit
        val horizontal = rememberScrollState()
        val vertical = rememberScrollState()
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(vertical)
                    .horizontalScroll(horizontal)
                    .width(max(maxWidth, width + READER_PADDING * 2))
                    .heightIn(min = maxHeight)
                    .padding(READER_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            PageImage(page, images, width, Modifier.testTag(DOCUMENT_PAGE_TAG + page.number))
            if (page.entryId in working) WorkingSpinner(page)
        }
        ZoomControl(
            shown = shown,
            onZoomOut = { viewer.zoomOut(shown) },
            onZoomIn = { viewer.zoomIn(shown) },
            onFit = viewer::fitWidth,
            modifier = Modifier.align(Alignment.BottomEnd).padding(ArdoiseDimens.space3),
            page = { PagePill(viewer) },
        )
    }
}

/**
 * The zone of text under the page (`.txtbar`): "Text of the document" (by default, editable) and
 * "Recognized text · page N" (read-only, copiable), two lines high, folded by its chevron to give
 * the page the room (21d, MP10).
 */
@Composable
private fun TextZone(viewer: DocumentViewerState, fields: NoteFields, onCopy: (String) -> Unit) {
    val colors = ArdoiseTheme.colors
    val page = viewer.selectedPage
    val open = viewer.textOpen
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .then(if (open) Modifier.height(TEXT_ZONE_HEIGHT) else Modifier)
                .padding(
                    start = ArdoiseDimens.space5,
                    end = ArdoiseDimens.space3,
                    top = ArdoiseDimens.space2,
                    bottom = if (open) 0.dp else ArdoiseDimens.space2,
                )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4),
        ) {
            TextTab(
                stringResource(Res.string.desktop_document_text),
                viewer.textTab == DocumentTextTab.DOCUMENT,
                { viewer.showText(DocumentTextTab.DOCUMENT) },
                Modifier.testTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.DOCUMENT.name),
            )
            if (page != null) {
                TextTab(
                    stringResource(Res.string.desktop_recognized_text_of_page, page.number),
                    viewer.textTab == DocumentTextTab.RECOGNIZED,
                    { viewer.showText(DocumentTextTab.RECOGNIZED) },
                    Modifier.weight(1f, fill = false)
                        .testTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.RECOGNIZED.name),
                )
            }
            Spacer(Modifier.weight(1f))
            ArdoiseToolButton(
                if (open) ArdoiseIcons.KeyboardArrowDown else ArdoiseIcons.KeyboardArrowUp,
                stringResource(
                    if (open) Res.string.desktop_hide_text else Res.string.desktop_show_text
                ),
                viewer::toggleText,
                modifier = Modifier.testTag(DOCUMENT_TEXT_FOLD_TAG),
            )
        }
        if (!open) return@Column
        Spacer(Modifier.height(ArdoiseDimens.space1))
        val scroll = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll)) {
                if (viewer.textTab == DocumentTextTab.DOCUMENT || page == null) {
                    DocumentBody(fields, textStyle = ArdoiseTheme.textStyles.subtext)
                } else {
                    val lines = rememberPageLines(viewer, fields.state.note)
                    val read = lines?.getOrNull(page.number - 1)
                    // Its readable lines only, unless all is asked for
                    val text = read?.shown(viewer.showAllLines)?.trim()
                    when {
                        read == null || text == null -> Unit
                        read.all.isBlank() ->
                            Text(
                                text = stringResource(Res.string.desktop_no_recognized_text),
                                style = ArdoiseTheme.textStyles.subtext,
                                color = fields.secondaryInk,
                            )
                        else ->
                            Row(verticalAlignment = Alignment.Top) {
                                if (text.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.no_readable_line),
                                        style = ArdoiseTheme.textStyles.subtext,
                                        color = fields.secondaryInk,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    SelectionContainer(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = text,
                                            style = ArdoiseTheme.textStyles.subtext,
                                            color = colors.ink,
                                            modifier =
                                                Modifier.testTag(DOCUMENT_RECOGNIZED_TEXT_TAG),
                                        )
                                    }
                                }
                                // Lines hidden: "Tout afficher", beside the text (the tabs keep
                                // their room)
                                if (read.hidden > 0) {
                                    Box(Modifier.testTag(DOCUMENT_HIDDEN_LINES_TAG)) {
                                        ShowAllButton(viewer.showAllLines, viewer::showAllLines)
                                    }
                                }
                                if (text.isNotEmpty()) {
                                    ArdoiseToolButton(
                                        ArdoiseIcons.ContentCopy,
                                        stringResource(Res.string.copy),
                                        { onCopy(text) },
                                    )
                                }
                            }
                    }
                }
            }
            ArdoiseVerticalScrollbar(
                rememberArdoiseScrollbarAdapter(scroll),
                Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** A tab of the zone of text: its name, underlined in accent when chosen. */
@Composable
private fun TextTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = ArdoiseTheme.colors
    val underline = if (selected) colors.accent else Color.Transparent
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.label,
        color = if (selected) colors.ink else colors.inkSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                // Straight to its ends, out of the rounded clip of the click (21d, MP10)
                .drawBehind {
                    val thickness = TAB_UNDERLINE.toPx()
                    drawRect(
                        underline,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - thickness),
                        size = androidx.compose.ui.geometry.Size(size.width, thickness),
                    )
                }
                .clip(ArdoiseShapes.small)
                .clickable(role = Role.Tab, onClick = onClick)
                .ardoiseFocusRing(colors, ArdoiseShapes.small)
                .semantics { this.selected = selected }
                .padding(top = ArdoiseDimens.space1, bottom = ArdoiseDimens.space2),
    )
}

/** The zoom (percent) at which a page is [width] wide (100 %: an A4 page in points). */
private fun percentOf(width: Dp): Int =
    (width.value / DocumentPageImages.A4_WIDTH_POINTS * PERCENT).roundToInt()

/** How wide a page is at [percent]. */
private fun widthAt(percent: Int): Dp = (DocumentPageImages.A4_WIDTH_POINTS * percent / PERCENT).dp

private const val PERCENT = 100f
private const val CONTROLS_ALPHA = 0.72f
private const val PLACEHOLDER_ALPHA = 0.55f
private const val LINE_ALPHA = 0.14f

/** Below this width of the pane, the panel of the note is narrower (P6). */
private val NARROW_PANE = 760.dp
private val PANEL_WIDTH = 340.dp
private val PANEL_WIDTH_NARROW = 320.dp

/** The bounds of the panel dragged by its edge, and what the reader keeps of the tab (P15). */
private val PANEL_MIN_WIDTH = 260.dp
private val PANEL_MAX_WIDTH = 640.dp
private val READER_MIN_WIDTH = 280.dp
private val PANEL_PADDING = 18.dp
private val READER_PADDING = 18.dp
private val READER_BOTTOM_PADDING = 64.dp
private val MIN_PAGE_WIDTH = 120.dp
private val PAGE_ELEVATION = 2.dp

/**
 * The number of a page in the reader (`.pg .pn`): its size and its gap to the bottom, of the width.
 */
private val FLOAT_ELEVATION = 3.dp
private val ZOOM_INSET = 2.dp
/** The buttons of the zoom (`.zoom .dib`, 28 px): the zoom 32 high (21d, MP12). */
private val ZOOM_BUTTON = 28.dp
private val EDIT_BUTTON_HEIGHT = 36.dp
private val EDIT_BUTTON_INSET = 10.dp
private val STRIP_WIDTH = 104.dp
/** Thumbnails of 76 (`.vstrip`: 104 less 14 on each side), room for the line of the one chosen. */
private val THUMB_WIDTH = 76.dp
private val STRIP_PADDING = 8.dp
private val STRIP_PAGE_PADDING = 6.dp
private val SELECTED_BORDER = 2.5.dp
private val SELECTED_GAP = 3.dp
/** The tabs and two lines of text (`.txtbar`, 21d MP10). */
private val TEXT_ZONE_HEIGHT = 92.dp
private val TAB_UNDERLINE = 2.dp
private val DASH = 8.dp
private val EMPTY_TEXT_WIDTH = 440.dp
private val DROP_LINE = 3.dp
private const val DRAGGED_ALPHA = 0.85f
