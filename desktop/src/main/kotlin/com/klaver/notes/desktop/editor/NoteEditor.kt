package com.klaver.notes.desktop.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import com.klaver.notes.desktop.ardoise.ArdoiseColors
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseIntegers
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseToolButton
import com.klaver.notes.desktop.ardoise.ArdoiseToolButtonShape
import com.klaver.notes.desktop.ardoise.ArdoiseToolbar
import com.klaver.notes.desktop.ardoise.ArdoiseToolbarSeparator
import com.klaver.notes.desktop.ardoise.ArdoiseVerticalScrollbar
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.LocalArdoiseColors
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.ardoise.rememberArdoiseScrollbarAdapter
import com.klaver.notes.desktop.attachments.LocalAudioDevices
import com.klaver.notes.desktop.attachments.LocalFileOpener
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.backup.ExportNotesDialog
import com.klaver.notes.desktop.editor.list.CompactProgress
import com.klaver.notes.desktop.editor.list.ListColors
import com.klaver.notes.desktop.editor.list.ListEditor
import com.klaver.notes.desktop.editor.list.ListProgress
import com.klaver.notes.desktop.editor.list.ListSearch
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.LabelsDialog
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.isEmpty
import com.klaver.notes.desktop.main.needsLightInk
import com.klaver.notes.desktop.main.noteColor
import com.klaver.notes.desktop.main.noteInk
import com.klaver.notes.desktop.reminders.NoteRemindersDialog
import com.klaver.notes.desktop.reminders.ReminderChip
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.action_delete_forever
import com.klaver.notes.desktop.resources.action_export
import com.klaver.notes.desktop.resources.action_labels
import com.klaver.notes.desktop.resources.action_reminder
import com.klaver.notes.desktop.resources.add_images
import com.klaver.notes.desktop.resources.archive
import com.klaver.notes.desktop.resources.attach_file
import com.klaver.notes.desktop.resources.change_color
import com.klaver.notes.desktop.resources.check_all_items
import com.klaver.notes.desktop.resources.clear_formatting
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.convert_to_list_note
import com.klaver.notes.desktop.resources.convert_to_text_note
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_checked_items
import com.klaver.notes.desktop.resources.delete_checked_items_message
import com.klaver.notes.desktop.resources.delete_checked_items_title
import com.klaver.notes.desktop.resources.delete_forever_consequence
import com.klaver.notes.desktop.resources.delete_note_forever
import com.klaver.notes.desktop.resources.desktop_attach
import com.klaver.notes.desktop.resources.hide_note
import com.klaver.notes.desktop.resources.link_note
import com.klaver.notes.desktop.resources.more_options
import com.klaver.notes.desktop.resources.move_to_bin
import com.klaver.notes.desktop.resources.next
import com.klaver.notes.desktop.resources.pin_note
import com.klaver.notes.desktop.resources.previous
import com.klaver.notes.desktop.resources.redo
import com.klaver.notes.desktop.resources.restore
import com.klaver.notes.desktop.resources.save_as
import com.klaver.notes.desktop.resources.search
import com.klaver.notes.desktop.resources.title
import com.klaver.notes.desktop.resources.unarchive
import com.klaver.notes.desktop.resources.uncheck_all_items
import com.klaver.notes.desktop.resources.undo
import com.klaver.notes.desktop.resources.unhide_note
import com.klaver.notes.desktop.resources.unpin
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val EDITOR_TITLE_TAG = "editor-title"
const val EDITOR_BODY_TAG = "editor-body"
const val EDITOR_CONTENT_TAG = "editor-content"
const val EDITOR_TOOLBAR_TAG = "editor-toolbar"
const val EDITOR_DATES_TAG = "editor-dates"

/** What "Link note" does with the note chosen: a new link, or the note of [link] changed. */
private data class NotePick(val link: StyleRun?)

/**
 * The editor of a note (sous-étape 10), the one of [tab], as the panel of the maquette (nouveau
 * design, sous-étape 06): a toolbar at the top (undo, redo, the styles of the text, then pin,
 * reminder, colours, attachments and the menu), then the document in the middle: its dates, its
 * title, its labels and its reminder, the text with its formatting (keyboard shortcuts, links) or
 * the items of a list ([ListEditor], sous-étape 11), and the attachments (images above the dates,
 * files under the title, recordings at the end). The whole panel has the colour of the note.
 *
 * The note is saved as it changes and when its tab is left or closed (its "×", Ctrl+W); see
 * [NoteEditorState]. The editor of the note lives in its [tab] ([EditorTabs]), not here: it goes on
 * (saves, changes of the database merged) while another tab is shown.
 */
@Composable
fun NoteEditor(model: MainModel, tab: EditorTab, attachments: NoteAttachments? = null) {
    val scope = rememberCoroutineScope()
    val state = tab.state
    // A note not created yet when its tab is shown is ready to be written
    val newNote = remember(tab) { state.id == null }
    // A tab chosen again (clicked, Ctrl+Tab): its text is ready to be typed in
    val focusText = remember(tab) { tab.takeTextFocusRequest() }
    NoteEditorScreen(
        state,
        model,
        newNote,
        focusText,
        scope,
        attachments,
        scroll = tab.scroll,
        onClose = { model.editors.close(tab) },
    )
}

@Composable
private fun NoteEditorScreen(
    state: NoteEditorState,
    model: MainModel,
    newNote: Boolean,
    focusText: Boolean,
    scope: CoroutineScope,
    attachments: NoteAttachments?,
    /** Where the note is scrolled, kept by its tab ([EditorTab.scroll]). */
    scroll: ScrollState,
    /** Closes the tab of the note (a note moved, hidden or deleted for good). */
    onClose: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    val note = state.note
    val isDefaultColor = note.color == Note.COLOR_DEFAULT
    // The colour of the note on the whole panel (decision of 14/11/2026); without one, the surface
    // of the cards and of the document of the maquette
    val background = noteColor(note.color, colors.isDark, colors.surface)
    // On a colour, the colours of the theme that read on it (as
    // setControlsContrastColorForAllViews)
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
    val line = ink.copy(alpha = LINE_ALPHA)
    val placeholder =
        if (isDefaultColor) colors.placeholder else ink.copy(alpha = PLACEHOLDER_ALPHA)
    val linkOpener = LocalLinkOpener.current
    val clipboard = LocalClipboard.current

    val editorFocus = remember { FocusRequester() }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    var bodyFocused by remember { mutableStateOf(false) }
    // The focus is in a field of the note (title, text, an item), not on the editor itself
    var inField by remember { mutableStateOf(false) }
    var colorsOpen by remember { mutableStateOf(false) }
    var linkRequest by remember { mutableStateOf<LinkRequest?>(null) }
    var notePick by remember { mutableStateOf<NotePick?>(null) }
    var labelsDialog by remember { mutableStateOf(false) }
    var remindersDialog by remember { mutableStateOf(false) }
    var confirmDeleteForever by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var confirmDeleteChecked by remember { mutableStateOf(false) }
    val positions = remember { EditorPositions() }
    // The progress of a list under its title scrolled out of view: it goes in the toolbar (as
    // updateCompactHeader of Android)
    var progressAway by remember { mutableStateOf(false) }
    // A tab shown again stays where it was scrolled while its text (or an item) takes the focus
    // back: what asks to be brought into view (a cursor) is held until the next key or click
    var holdView by remember { mutableStateOf(focusText) }
    var bodyLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // Attachments (sous-étape 12): absent without their files (some tests)
    val picker = LocalFilePicker.current
    val opener = LocalFileOpener.current
    val devices = LocalAudioDevices.current
    val attachmentTexts =
        AttachmentsController.Texts(
            addImages = stringResource(Res.string.add_images),
            attachFile = stringResource(Res.string.attach_file),
            saveAs = stringResource(Res.string.save_as),
        )
    val controller =
        remember(state, attachments) {
            attachments?.let {
                AttachmentsController(
                    state = state,
                    attachments = it,
                    scope = scope,
                    picker = picker,
                    opener = opener,
                    devices = devices,
                    clock = model.clock,
                    message = model::showMessage,
                    texts = attachmentTexts,
                )
            }
        }
    val availability by
        remember(controller) { controller?.availability ?: flowOf(emptyMap()) }
            .collectAsState(emptyMap())
    val fileDrop =
        rememberFileDropTarget(
            onHover = { controller?.dropping = it },
            onDrop = { controller?.drop(it) },
        )
    val editable = note.folder != NoteFolder.DELETED

    /** Gives the focus to [field], or to the editor itself (`null`: its shortcuts still work). */
    fun focus(field: EditorField?) {
        try {
            when (field) {
                EditorField.TITLE -> titleFocus.requestFocus()
                EditorField.BODY -> bodyFocus.requestFocus()
                // The items of a list take the focus themselves (ListEditorState.focusRequest)
                EditorField.ITEMS -> Unit
                null -> editorFocus.requestFocus()
            }
        } catch (_: IllegalStateException) {
            // Not laid out
        }
    }

    fun openLinkDialog() {
        if (note.type != NoteType.NOTE) return
        val link = state.selectedLink
        if (link != null) {
            linkRequest = LinkRequest(link, state.textOf(link), link.url.orEmpty())
            return
        }
        val text = state.selectedText
        scope.launch {
            // As Android: an address copied is the address of the new link
            val copied = clipboard.plainText()?.trim()?.takeIf { it.isWebAddress() }
            linkRequest = LinkRequest(null, text, copied.orEmpty())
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

    fun openSearch() {
        state.openSearch()
        scope.launch {
            withFrameNanos {}
            try {
                searchFocus.requestFocus()
            } catch (_: IllegalStateException) {
                // Not laid out
            }
        }
    }

    fun leave() {
        onClose()
    }

    /**
     * A button of the styles of the toolbar: on the selected text, as its shortcut; without a
     * selection, on the word of the cursor ("Select word" of the "Aa" panel of before, then the
     * style).
     */
    fun onSelection(action: () -> Unit) {
        if (state.body.selection.collapsed && !(bodyFocused && state.selectWord())) {
            focus(EditorField.BODY)
            return
        }
        action()
        focus(EditorField.BODY)
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val ctrl = event.isCtrlPressed
        val shift = event.isShiftPressed
        return when {
            event.key == Key.Escape -> {
                // Escape does not close the tab (its "×" or Ctrl+W does): it closes the search or
                // the
                // colours, then takes the keyboard out of the text, back to the window (a second
                // Escape clears the selection or the search of the list)
                when {
                    state.searchQuery != null -> {
                        state.closeSearch()
                        focus(EditorField.BODY)
                        true
                    }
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
            }
            ctrl && event.key == Key.Z && !shift -> {
                state.undo()?.let(::focus)
                true
            }
            ctrl && (event.key == Key.Y || (shift && event.key == Key.Z)) -> {
                state.redo()?.let(::focus)
                true
            }
            ctrl && event.key == Key.F -> {
                openSearch()
                true
            }
            ctrl && event.key == Key.S -> {
                scope.launch { state.save() }
                true
            }
            !bodyFocused -> false
            ctrl && shift && event.key == Key.X -> {
                state.toggleFormat(TextFormat.STRIKETHROUGH)
                true
            }
            ctrl && !shift && (event.key == Key.C || event.key == Key.X) -> {
                // The text field copies the text; the formatting is kept for a paste in an editor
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
            ctrl && event.key == Key.K -> {
                openLinkDialog()
                true
            }
            else -> false
        }
    }

    LaunchedEffect(Unit) {
        // After the window gave the focus to its content: a new note is ready to be written, from
        // its title (a list: its first item, which takes the focus itself); a tab chosen again
        // gives its text the focus (a list: the editor itself); a note opened is read (no
        // cursor), the editor has the focus for its shortcuts
        withFrameNanos {}
        when {
            state.list?.focusRequest != null || state.list?.focusedId != null -> Unit
            newNote -> if (note.type == NoteType.NOTE) focus(EditorField.TITLE)
            focusText && note.type == NoteType.NOTE -> focus(EditorField.BODY)
            else -> focus(null)
        }
    }

    val listColors =
        remember(note.color, colors, noteColors, background, ink, placeholder) {
            ListColors(
                ink = ink,
                accent = if (isDefaultColor) colors.accent else ink,
                onAccent = if (isDefaultColor) colors.onAccent else background,
                controls = ink.copy(alpha = CONTROLS_ALPHA),
                placeholder = placeholder,
                danger = if (isDefaultColor) colors.danger else ink,
                lifted = ink.copy(alpha = ArdoiseDimens.stateDragged).compositeOver(background),
                badge = ink.copy(alpha = BADGE_ALPHA).compositeOver(background),
                track = ink.copy(alpha = LINE_ALPHA).compositeOver(background),
                highlight = noteColors.accentSoft,
                currentHighlight = noteColors.accent,
                currentHighlightInk = noteColors.onAccent,
            )
        }
    val list = state.list
    val menu =
        editorMenu(
            state,
            onSearch = ::openSearch,
            onLabels = { labelsDialog = true },
            onClearFormatting =
                if (note.type == NoteType.NOTE) {
                    { onSelection(state::clearFormatting) }
                } else null,
            onExport = if (LocalBackups.current != null) ({ exportDialog = true }) else null,
            onConvert = state::convert,
            onCheckAll = { checked -> list?.checkAll(checked) },
            onDeleteChecked = { confirmDeleteChecked = true },
            onMove = { folder ->
                state.moveTo(folder)
                leave()
            },
            onHide = { hidden ->
                scope.launch {
                    // A note is hidden only where its password can be asked
                    if (!hidden || model.lock.checkCanHide()) {
                        state.setHidden(hidden)
                        leave()
                    }
                }
            },
            onDeleteForever = { confirmDeleteForever = true },
        )

    val selectionColors =
        TextSelectionColors(handleColor = noteColors.accent, backgroundColor = noteColors.selection)
    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(background)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) holdView = false
                                }
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            // Not the release of the keys that showed the tab (Ctrl+Tab)
                            if (event.type == KeyEventType.KeyDown) holdView = false
                            onKey(event)
                        }
                        .focusRequester(editorFocus)
                        .onFocusChanged { inField = it.hasFocus && !it.isFocused }
                        .focusable()
                        .fileDropTarget(
                            // A document takes files as pages: the zone of its tab (P4 A of
                            // archive/document-scanning, `DocumentDropZones`), not as attachments
                            enabled =
                                controller != null &&
                                    editable &&
                                    state.note.type != NoteType.DOCUMENT,
                            target = fileDrop,
                        )
            ) {
                // The bars read on the colour of the note; their menus keep those of the window
                CompositionLocalProvider(LocalArdoiseColors provides noteColors) {
                    if (state.searchQuery != null) {
                        EditorSearchBar(state, ink, placeholder, searchFocus, bodyFocus)
                    } else {
                        EditorToolbar(
                            state = state,
                            windowColors = colors,
                            menu = menu,
                            onUndo = { state.undo()?.let(::focus) },
                            onRedo = { state.redo()?.let(::focus) },
                            onFormat = { format -> onSelection { state.toggleFormat(format) } },
                            onLink = ::openLinkDialog,
                            onReminders =
                                if (editable) {
                                    {
                                        scope.launch {
                                            // A new note is created first, as Android saves it
                                            if (state.id == null) state.save()
                                            if (state.id != null) remindersDialog = true
                                        }
                                    }
                                } else null,
                            onColors = { colorsOpen = !colorsOpen },
                            open =
                                OpenPopups(
                                    color = openButtonColor(background, ink),
                                    colors = colorsOpen,
                                    reminders = remindersDialog,
                                    link = linkRequest != null,
                                ),
                            progress = list?.progress?.takeIf { progressAway && it.second > 0 },
                            listColors = listColors,
                            attachments =
                                if (editable && (controller != null || note.type == NoteType.NOTE))
                                    AttachActions(
                                        controller,
                                        onLinkNote =
                                            if (note.type == NoteType.NOTE) {
                                                { notePick = NotePick(null) }
                                            } else null,
                                    )
                                else null,
                        )
                    }
                }
                if (colorsOpen) {
                    ColorRow(
                        current = note.color,
                        background = background,
                        line = line,
                        onColor = state::setColor,
                    )
                }
                ImportProgress(controller?.importing, ink)
                Box(
                    modifier =
                        Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
                            positions.viewport = it
                        }
                ) {
                    Column(
                        modifier =
                            Modifier.fillMaxSize()
                                .verticalScroll(scroll)
                                .holdInView { holdView }
                                .testTag(EDITOR_CONTENT_TAG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // The document (`.doc`): 640 at most, centred; its fields have their own
                        // margins (DOC_FIELD_MARGIN), the edge of the document the rest
                        Column(
                            modifier =
                                Modifier.widthIn(max = ArdoiseDimens.readingMaxWidth)
                                    .fillMaxWidth()
                                    .padding(
                                        start = DOC_MARGIN,
                                        end = DOC_MARGIN,
                                        top = ArdoiseDimens.space8,
                                    )
                                    .onGloballyPositioned { positions.content = it }
                        ) {
                            if (controller != null) {
                                // Composed without images too: it shows those added
                                ImagePager(
                                    images = note.images,
                                    thumbnails = controller.thumbnails,
                                    availability = availability,
                                    ink = ink,
                                    onOpen = { controller.viewedImage = it },
                                )
                                if (note.images.isNotEmpty()) {
                                    Spacer(Modifier.height(ArdoiseDimens.space4))
                                }
                            }
                            if (state.id != null) {
                                NoteDates(
                                    created = note.timestamp,
                                    modified = note.modifiedTimestamp,
                                    now = rememberNow(model.clock, note.modifiedTimestamp),
                                    color = secondaryInk,
                                    modifier =
                                        Modifier.padding(
                                                start = DOC_FIELD_MARGIN,
                                                end = DOC_FIELD_MARGIN,
                                                bottom = ArdoiseDimens.space3,
                                            )
                                            .testTag(EDITOR_DATES_TAG),
                                )
                            }
                            TitleField(
                                state = state,
                                ink = ink,
                                placeholder = placeholder,
                                focusRequester = titleFocus,
                                onEnter = {
                                    if (list != null) list.focusFirst() else focus(EditorField.BODY)
                                },
                            )
                            if (controller != null) {
                                FileChips(
                                    files = note.files,
                                    availability = availability,
                                    ink = ink,
                                    editable = editable,
                                    onOpen = { file ->
                                        controller.openFile(
                                            file,
                                            availability.of(AttachmentKind.FILE, file.localName),
                                        )
                                    },
                                    onSaveAs = { file ->
                                        controller.saveAs(
                                            AttachmentKind.FILE,
                                            file.localName,
                                            file.originalName.ifEmpty { file.localName },
                                            availability.of(AttachmentKind.FILE, file.localName),
                                        )
                                    },
                                    onDelete = {
                                        controller.deletion = AttachmentDeletion.File(it)
                                    },
                                    onOpenWithDefaultApp = { file ->
                                        controller.openWithDefaultApp(
                                            file,
                                            availability.of(AttachmentKind.FILE, file.localName),
                                        )
                                    },
                                )
                            }
                            if (list != null) {
                                ListProgress(
                                    list.progress,
                                    listColors,
                                    Modifier.padding(bottom = ArdoiseDimens.space4)
                                        .onGloballyPositioned {
                                            progressAway = positions.isAbove(it)
                                        },
                                )
                            }
                            CompositionLocalProvider(LocalArdoiseColors provides noteColors) {
                                LabelTags(
                                    labels = note.labels,
                                    ink = ink,
                                    tonal = !isDefaultColor,
                                    editable = editable,
                                    onOpen = { labelsDialog = true },
                                    onRemove = state::removeLabel,
                                    menuColors = colors,
                                    reminder =
                                        if (note.reminders.isNotEmpty()) {
                                            {
                                                ReminderChip(
                                                    note.reminders,
                                                    model.clock(),
                                                    ink,
                                                    onClick = { remindersDialog = true },
                                                )
                                            }
                                        } else null,
                                )
                            }
                            when (note.type) {
                                // (a document: its text, until its viewer shows its pages)
                                NoteType.NOTE,
                                NoteType.DOCUMENT ->
                                    BodyField(
                                        state = state,
                                        ink = ink,
                                        placeholder = placeholder,
                                        linkColor = noteColors.link,
                                        highlights =
                                            state.searchQuery?.let {
                                                SearchHighlights(
                                                    state.searchResults,
                                                    state.searchPosition,
                                                    noteColors.accentSoft,
                                                    noteColors.accent,
                                                    noteColors.onAccent,
                                                )
                                            },
                                        focusRequester = bodyFocus,
                                        showLinkBubble = linkRequest == null && notePick == null,
                                        onFocusChanged = { bodyFocused = it },
                                        onLayout = { bodyLayout = it },
                                        onOpenLink = ::openLink,
                                        onEditLink = { link ->
                                            linkRequest =
                                                LinkRequest(
                                                    link,
                                                    state.textOf(link),
                                                    link.url.orEmpty(),
                                                )
                                        },
                                        onCopyLink = { link ->
                                            scope.launch {
                                                clipboard.setPlainText(link.url.orEmpty())
                                                model.showMessage(FeedbackKind.LINK_COPIED)
                                            }
                                        },
                                        onChangeNote = { link -> notePick = NotePick(link) },
                                        onPlaced = { positions.field = it },
                                    )
                                NoteType.LIST ->
                                    if (list != null) {
                                        ListEditor(
                                            state = list,
                                            colors = listColors,
                                            search =
                                                state.searchQuery?.let {
                                                    ListSearch(
                                                        state.listMatches,
                                                        state.searchPosition,
                                                    )
                                                },
                                            onDeleteChecked = { confirmDeleteChecked = true },
                                            viewport = {
                                                positions.listTop()?.let { top ->
                                                    val start = scroll.value - top
                                                    start..(start + scroll.viewportSize)
                                                }
                                            },
                                            scrollBy = { scroll.scrollBy(it) },
                                            scrollLeft = {
                                                Pair(
                                                    scroll.value.toFloat(),
                                                    (scroll.maxValue - scroll.value).toFloat(),
                                                )
                                            },
                                            modifier =
                                                Modifier.padding(top = ArdoiseDimens.space2)
                                                    .onGloballyPositioned { positions.list = it },
                                        )
                                    }
                            }
                            if (controller != null) {
                                AudioSection(
                                    audios = note.audios,
                                    controller = controller,
                                    availability = availability,
                                    ink = ink,
                                    accent = if (isDefaultColor) colors.accent else ink,
                                    editable = editable,
                                )
                            }
                            // Clicked, the empty end of the note places the cursor at the end of
                            // the text (as the content of the editor of Android)
                            Spacer(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(ArdoiseDimens.floatingBarClearance)
                                        .clickableWithoutIndication {
                                            if (note.type == NoteType.NOTE) {
                                                state.placeCursorAtEnd()
                                                focus(EditorField.BODY)
                                            }
                                        }
                            )
                        }
                    }
                    // On the colour of the note
                    CompositionLocalProvider(LocalArdoiseColors provides noteColors) {
                        ArdoiseVerticalScrollbar(
                            rememberArdoiseScrollbarAdapter(scroll),
                            Modifier.align(Alignment.CenterEnd).testTag(EDITOR_SCROLLBAR_TAG),
                        )
                    }
                    DropOverlay(controller?.dropping == true, noteColors.accent)
                }
            }
            val viewed = controller?.viewedImage
            if (controller != null && viewed != null) {
                ImageViewer(
                    images = note.images,
                    index = viewed,
                    controller = controller,
                    availability = availability,
                    editable = editable,
                    onIndex = { controller.viewedImage = it },
                    onClose = {
                        controller.viewedImage = null
                        focus(null)
                    },
                )
            }
            // A PDF of the note in the viewer of Notes (P10 of 21c)
            val pdf = controller?.viewedPdf
            if (controller != null && pdf != null) {
                PdfViewer(
                    file = pdf,
                    controller = controller,
                    availability = availability,
                    onClose = {
                        controller.viewedPdf = null
                        focus(null)
                    },
                )
            }
        }
    }

    // Keeps the cursor and the occurrence of a search in view
    KeepInView(state, scroll, bodyLayout, positions::fieldTop, bodyFocused)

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
    notePick?.let { pick ->
        NotePickerDialog(
            model = model,
            exclude = state.id,
            onPick = { picked ->
                notePick = null
                val url = noteUrl(picked.id, picked.note.type)
                val title = picked.note.title.trim()
                val link = pick.link
                when {
                    title.isEmpty() ->
                        // As Android: a note without title asks for the text of its link
                        linkRequest = LinkRequest(link, link?.let(state::textOf).orEmpty(), url)
                    link != null -> state.editLink(link, title, url)
                    else -> state.addLink(title, url)
                }
                focus(EditorField.BODY)
            },
            onDismiss = {
                notePick = null
                focus(EditorField.BODY)
            },
        )
    }
    if (exportDialog) {
        // The note as the editor shows it now, saved or not yet
        ExportNotesDialog(model, listOf(state.note), onDismiss = { exportDialog = false })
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
    if (confirmDeleteChecked) {
        val count = list?.checkedCount ?: 0
        ArdoiseConfirmationDialog(
            title = pluralStringResource(Res.plurals.delete_checked_items_title, count, count),
            message = stringResource(Res.string.delete_checked_items_message),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                confirmDeleteChecked = false
                list?.deleteChecked()
            },
            onCancel = { confirmDeleteChecked = false },
            destructive = true,
        )
    }
    if (controller != null) {
        AttachmentDialogs(
            controller,
            onClosed = { if (controller.viewedImage == null) focus(null) },
        )
        if (controller.recording) {
            RecordAudioDialog(
                controller,
                onClose = {
                    controller.recording = false
                    focus(null)
                },
            )
        }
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

/**
 * The menu of the editor ("More options", ⋮ of the toolbar), as the sheet of Android without what
 * the PC lacks and without what the toolbar has (pin, reminder, colours, attachments).
 */
@Composable
private fun editorMenu(
    state: NoteEditorState,
    onSearch: () -> Unit,
    onLabels: () -> Unit,
    /** "Clear formatting" of a note (the "Aa" panel of before), `null` for a list. */
    onClearFormatting: (() -> Unit)?,
    onExport: (() -> Unit)?,
    onConvert: () -> Unit,
    onCheckAll: (Boolean) -> Unit,
    onDeleteChecked: () -> Unit,
    onMove: (NoteFolder) -> Unit,
    onHide: (Boolean) -> Unit,
    onDeleteForever: () -> Unit,
): List<List<ArdoiseMenuItem>> {
    val note = state.note
    val search =
        ArdoiseMenuItem(
            withShortcut(stringResource(Res.string.search), shortcut("F")),
            onSearch,
            NotesIcons.Search,
        )
    return when (note.folder) {
        NoteFolder.DELETED ->
            listOfNotNull(
                listOf(search),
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
            listOfNotNull(
                listOfNotNull(
                    search,
                    onClearFormatting?.let {
                        ArdoiseMenuItem(
                            withShortcut(
                                stringResource(Res.string.clear_formatting),
                                shortcut("M"),
                            ),
                            it,
                            NotesIcons.FormatClear,
                        )
                    },
                    ArdoiseMenuItem(
                        stringResource(Res.string.action_labels),
                        onLabels,
                        NotesIcons.Label,
                    ),
                    if (state.canConvert) {
                        ArdoiseMenuItem(
                            stringResource(
                                if (note.type == NoteType.LIST) Res.string.convert_to_text_note
                                else Res.string.convert_to_list_note
                            ),
                            onConvert,
                            NotesIcons.ConvertToText,
                        )
                    } else null,
                    // Sous-étape 15, as the sheet of Android: the note to a file
                    onExport?.let {
                        ArdoiseMenuItem(
                            stringResource(Res.string.action_export),
                            it,
                            NotesIcons.Export,
                        )
                    },
                ),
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
                    // Sous-étape 13, as the sheet of Android: "Hide", or "Unhide" a hidden note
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
                ),
                listOf(
                    ArdoiseMenuItem(
                        stringResource(Res.string.move_to_bin),
                        { onMove(NoteFolder.DELETED) },
                        NotesIcons.Delete,
                        destructive = true,
                    )
                ),
                state.list?.let { list ->
                    listActions(list.hasCheckedSection, onCheckAll, onDeleteChecked)
                },
            )
    }
}

/**
 * The actions on the items of a list, at the end of the menu (`MoreListBottomSheet` of Android):
 * "Check all", and without the checked section (which has its own buttons) "Uncheck all" and
 * "Delete checked items…".
 */
@Composable
private fun listActions(
    hasCheckedSection: Boolean,
    onCheckAll: (Boolean) -> Unit,
    onDeleteChecked: () -> Unit,
): List<ArdoiseMenuItem> =
    listOfNotNull(
        ArdoiseMenuItem(
            stringResource(Res.string.check_all_items),
            { onCheckAll(true) },
            ArdoiseIcons.CheckBox,
        ),
        ArdoiseMenuItem(
                stringResource(Res.string.uncheck_all_items),
                { onCheckAll(false) },
                ArdoiseIcons.CheckBoxOutlineBlank,
            )
            .takeUnless { hasCheckedSection },
        ArdoiseMenuItem(
                stringResource(Res.string.delete_checked_items),
                onDeleteChecked,
                NotesIcons.DeleteAll,
                destructive = true,
            )
            .takeUnless { hasCheckedSection },
    )

/** What "Attach…" of the toolbar offers: the files ([controller]), and "Link note" for a note. */
private class AttachActions(val controller: AttachmentsController?, val onLinkNote: (() -> Unit)?)

/**
 * The toolbar of the editor (`.edbar` of the maquette), in place of the top and bottom bars of
 * before: undo, redo | bold, italic, strikethrough, monospace, link (a note) — then pin, reminder,
 * colours, attach and the menu (⋮). Its buttons of the text don't take the focus from it (its
 * selection stays), as the buttons of the bar of Android don't close the keyboard. In a panel too
 * narrow, the buttons of the text scroll; those of the note stay.
 *
 * Its colours are those of the note ([LocalArdoiseColors]); its menus have those of the window
 * ([windowColors]).
 */
@Composable
private fun EditorToolbar(
    state: NoteEditorState,
    windowColors: ArdoiseColors,
    menu: List<List<ArdoiseMenuItem>>,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFormat: (TextFormat) -> Unit,
    onLink: () -> Unit,
    /** The reminders of the note, `null` in the bin. */
    onReminders: (() -> Unit)?,
    onColors: () -> Unit,
    /** Which of its buttons have their popup open, and how they show it. */
    open: OpenPopups,
    /**
     * The progress of a list (checked, total) once the one under its title scrolled away, `null`
     * otherwise.
     */
    progress: Pair<Int, Int>?,
    listColors: ListColors,
    /** "Attach…", `null` where nothing can be attached (the bin). */
    attachments: AttachActions?,
) {
    val note = state.note
    val noFocus = Modifier.focusProperties { canFocus = false }
    ArdoiseToolbar(modifier = Modifier.testTag(EDITOR_TOOLBAR_TAG)) {
        Row(
            // The styles of a note scroll in a narrow panel; a list has none, its progress takes
            // the room left
            modifier =
                Modifier.weight(1f)
                    .then(
                        if (note.type == NoteType.NOTE) {
                            Modifier.horizontalScroll(rememberScrollState())
                        } else Modifier
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            ArdoiseToolButton(
                ArdoiseIcons.Undo,
                withShortcut(stringResource(Res.string.undo), shortcut("Z")),
                onUndo,
                enabled = state.history.canUndo,
                modifier = noFocus,
            )
            ArdoiseToolButton(
                ArdoiseIcons.Redo,
                withShortcut(stringResource(Res.string.redo), shortcut("Z", shift = true)),
                onRedo,
                enabled = state.history.canRedo,
                modifier = noFocus,
            )
            if (note.type == NoteType.NOTE) {
                ArdoiseToolbarSeparator()
                TOOLBAR_FORMATS.forEach { format ->
                    ArdoiseToolButton(
                        format.icon(),
                        withShortcut(stringResource(format.labelRes()), shortcutOf(format)),
                        { if (format == TextFormat.LINK) onLink() else onFormat(format) },
                        shape = ArdoiseToolButtonShape.Format,
                        selected = if (format == TextFormat.LINK) null else state.hasFormat(format),
                        modifier = noFocus,
                        open = format == TextFormat.LINK && open.link,
                        openColor = open.color,
                    )
                }
            }
            // The last progress shown, drawn while it fades out
            val last = remember { LastProgress() }
            if (progress != null) last.value = progress
            AnimatedVisibility(
                visible = progress != null,
                modifier = Modifier.weight(1f),
                enter = fadeIn(tween(ArdoiseIntegers.durationState)),
                exit = fadeOut(tween(ArdoiseIntegers.durationState)),
            ) {
                last.value?.let { shown ->
                    // The name of the list on its left, as the top bar of Android
                    CompactProgress(
                        shown,
                        listColors,
                        title = note.title.trim(),
                        modifier = Modifier.padding(horizontal = ArdoiseDimens.space4),
                    )
                }
            }
        }
        // Two icons, as the bar of Android (EditAction.PIN: pin, then unpin), not a button on and
        // off
        ArdoiseToolButton(
            if (note.pinned) NotesIcons.Unpin else NotesIcons.Pin,
            stringResource(if (note.pinned) Res.string.unpin else Res.string.pin_note),
            { state.setPinned(!note.pinned) },
        )
        if (onReminders != null) {
            ArdoiseToolButton(
                ArdoiseIcons.Notifications,
                stringResource(Res.string.action_reminder),
                onReminders,
                // A new note has some content first, as on Android
                enabled = state.id != null || !note.isEmpty(),
                open = open.reminders,
                openColor = open.color,
            )
        }
        ArdoiseToolButton(
            ArdoiseIcons.Palette,
            stringResource(Res.string.change_color),
            onColors,
            modifier = noFocus,
            open = open.colors,
            openColor = open.color,
        )
        if (attachments != null) AttachButton(attachments, windowColors, open.color)
        ToolbarMenu(menu, windowColors, open.color)
    }
}

/**
 * The popups of the toolbar open now (the menus of "Attach…" and ⋮ know theirs), and the discreet
 * background of their buttons ([color]).
 */
private class OpenPopups(
    val color: Color,
    val colors: Boolean,
    val reminders: Boolean,
    val link: Boolean,
)

/**
 * The background of a button of the toolbar whose popup is open: the colour of the note, lighter (a
 * little on a dark one). A note already near white can't be lighter: a light shade of its ink, the
 * one of the hover.
 */
internal fun openButtonColor(background: Color, ink: Color): Color =
    when {
        background.luminance() > NEAR_WHITE ->
            ink.copy(alpha = ArdoiseDimens.stateHover).compositeOver(background)
        needsLightInk(background) -> lerp(background, Color.White, LIGHTER_ON_DARK)
        else -> lerp(background, Color.White, LIGHTER_ON_LIGHT)
    }

private const val NEAR_WHITE = 0.85f
private const val LIGHTER_ON_LIGHT = 0.45f
private const val LIGHTER_ON_DARK = 0.12f

/** The progress of a list last shown in the toolbar (checked, total). */
private class LastProgress {
    var value: Pair<Int, Int>? = null
}

/** The styles of the toolbar, in the order of the maquette. */
private val TOOLBAR_FORMATS =
    listOf(
        TextFormat.BOLD,
        TextFormat.ITALIC,
        TextFormat.STRIKETHROUGH,
        TextFormat.MONOSPACE,
        TextFormat.LINK,
    )

/** "Attach…" (`attach_file`): images, a file, a recording, and "Link note" for a note. */
@Composable
private fun AttachButton(actions: AttachActions, windowColors: ArdoiseColors, openColor: Color) {
    var expanded by remember { mutableStateOf(false) }
    val controller = actions.controller
    Box {
        ArdoiseToolButton(
            ArdoiseIcons.AttachFile,
            stringResource(Res.string.desktop_attach),
            { expanded = true },
            modifier = Modifier.testTag(EDITOR_ADD_TAG),
            open = expanded,
            openColor = openColor,
        )
        CompositionLocalProvider(LocalArdoiseColors provides windowColors) {
            ArdoiseDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                groups =
                    listOfNotNull(
                        controller?.let { attachmentItems(it) },
                        actions.onLinkNote?.let {
                            listOf(
                                ArdoiseMenuItem(
                                    stringResource(Res.string.link_note),
                                    it,
                                    NotesIcons.Notebook,
                                )
                            )
                        },
                    ),
            )
        }
    }
}

/** The menu of the editor (⋮), with the colours of the window. */
@Composable
internal fun ToolbarMenu(
    groups: List<List<ArdoiseMenuItem>>,
    windowColors: ArdoiseColors,
    openColor: Color,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ArdoiseToolButton(
            ArdoiseIcons.MoreVert,
            stringResource(Res.string.more_options),
            { expanded = true },
            open = expanded,
            openColor = openColor,
        )
        CompositionLocalProvider(LocalArdoiseColors provides windowColors) {
            ArdoiseDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                groups = groups,
            )
        }
    }
}

/**
 * The search in the note, in place of the toolbar (as Android in place of its top bar): close,
 * field, count, previous, next.
 */
@Composable
private fun EditorSearchBar(
    state: NoteEditorState,
    ink: Color,
    placeholder: Color,
    focusRequester: FocusRequester,
    bodyFocus: FocusRequester,
) {
    val query = state.searchQuery.orEmpty()
    val count = state.searchCount
    val style = ArdoiseTheme.textStyles.body.copy(color = ink)
    ArdoiseToolbar {
        ArdoiseToolButton(
            ArdoiseIcons.Close,
            stringResource(Res.string.close),
            {
                state.closeSearch()
                try {
                    bodyFocus.requestFocus()
                } catch (_: IllegalStateException) {
                    // Not laid out
                }
            },
        )
        BasicTextField(
            value = query,
            onValueChange = state::setSearch,
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(ink),
            modifier =
                Modifier.weight(1f)
                    .padding(horizontal = ArdoiseDimens.space2)
                    .focusRequester(focusRequester)
                    .testTag(EDITOR_SEARCH_FIELD_TAG)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                            state.moveSearch(if (event.isShiftPressed) -1 else 1)
                            true
                        } else false
                    },
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.search),
                            style = style.copy(color = placeholder),
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Text(
                text = if (count == 0) "0" else "${state.searchPosition + 1}/$count",
                style = ArdoiseTheme.textStyles.subtext,
                color = ink,
                modifier = Modifier.padding(horizontal = ArdoiseDimens.space2),
            )
        }
        ArdoiseToolButton(
            ArdoiseIcons.ArrowUpward,
            stringResource(Res.string.previous),
            { state.moveSearch(-1) },
            enabled = count > 0,
        )
        ArdoiseToolButton(
            ArdoiseIcons.ArrowDownward,
            stringResource(Res.string.next),
            { state.moveSearch(1) },
            enabled = count > 0,
        )
    }
}

/** The title of the note: one paragraph, Enter goes to the text (as the IME action of Android). */
@Composable
internal fun TitleField(
    state: NoteEditorState,
    ink: Color,
    placeholder: Color,
    focusRequester: FocusRequester,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
    /** The style of the title: the one of the document of the maquette (30 sp) by default. */
    textStyle: TextStyle = ArdoiseTheme.textStyles.documentTitle,
    /** The margins around it, those of the fields of the document by default. */
    padding: PaddingValues =
        PaddingValues(
            start = DOC_FIELD_MARGIN,
            end = DOC_FIELD_MARGIN,
            bottom = ArdoiseDimens.space4,
        ),
) {
    val style = textStyle.copy(color = ink)
    BasicTextField(
        value = state.title,
        onValueChange = state::onTitleChange,
        textStyle = style,
        cursorBrush = SolidColor(ink),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(padding)
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    if (
                        event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter)
                    ) {
                        onEnter()
                        true
                    } else false
                }
                .semantics { heading() }
                .testTag(EDITOR_TITLE_TAG),
        decorationBox = { inner ->
            Box {
                if (state.title.text.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.title),
                        style = style.copy(color = placeholder),
                    )
                }
                inner()
            }
        },
    )
}

/** Where the text field is in the content of the editor that scrolls. */
private class EditorPositions {
    var content: LayoutCoordinates? = null
    var field: LayoutCoordinates? = null
    var list: LayoutCoordinates? = null

    /** The part of the panel where the note scrolls. */
    var viewport: LayoutCoordinates? = null

    /** Whether [element] of the note scrolled out of view, above the top of the panel. */
    fun isAbove(element: LayoutCoordinates): Boolean {
        val viewport = viewport ?: return false
        if (!viewport.isAttached || !element.isAttached) return false
        return viewport.localPositionOf(element, Offset.Zero).y + element.size.height <= 0f
    }

    /** Where the items of a list are in the content of the editor that scrolls. */
    fun listTop(): Float? {
        val content = content ?: return null
        val list = list ?: return null
        if (!content.isAttached || !list.isAttached) return null
        return content.localPositionOf(list, Offset.Zero).y
    }

    fun fieldTop(): Float? {
        val content = content ?: return null
        val field = field ?: return null
        if (!content.isAttached || !field.isAttached) return null
        return content.localPositionOf(field, Offset.Zero).y
    }
}

/** Places the cursor at the end of the text (a click below it). */
private fun NoteEditorState.placeCursorAtEnd() {
    onBodyChange(body.copy(selection = TextRange(body.text.length)))
}

/** Something clickable without the ripple (the empty end of the note). */
@Composable
private fun Modifier.clickableWithoutIndication(onClick: () -> Unit): Modifier =
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    )

/** Name of the search field, for the tests. */
const val EDITOR_SEARCH_FIELD_TAG = "editor-search"

/** The scrollbar of the note, for the tests (only while the note is longer than the panel). */
const val EDITOR_SCROLLBAR_TAG = "editor-scrollbar"

/**
 * The margins of the document (`.doc`, 36 of the maquette, space-10): the edge of the document,
 * then those of its fields (title, text, labels, list), which have space-6 of their own.
 */
internal val DOC_FIELD_MARGIN = ArdoiseDimens.space6
private val DOC_MARGIN = ArdoiseDimens.space10 - DOC_FIELD_MARGIN

private const val LINE_ALPHA = 0.14f
private const val PLACEHOLDER_ALPHA = 0.55f
private const val CONTROLS_ALPHA = 0.72f
private const val BADGE_ALPHA = 0.1f
