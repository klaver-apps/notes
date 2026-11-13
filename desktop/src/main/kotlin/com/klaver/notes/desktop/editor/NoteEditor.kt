package com.klaver.notes.desktop.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseIntegers
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseOverflowMenu
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.ardoiseColors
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
import com.klaver.notes.desktop.main.Screen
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
import com.klaver.notes.desktop.resources.back
import com.klaver.notes.desktop.resources.change_color
import com.klaver.notes.desktop.resources.check_all_items
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.convert_to_list_note
import com.klaver.notes.desktop.resources.convert_to_text_note
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_checked_items
import com.klaver.notes.desktop.resources.delete_checked_items_message
import com.klaver.notes.desktop.resources.delete_checked_items_title
import com.klaver.notes.desktop.resources.delete_forever_consequence
import com.klaver.notes.desktop.resources.delete_note_forever
import com.klaver.notes.desktop.resources.hide_note
import com.klaver.notes.desktop.resources.next
import com.klaver.notes.desktop.resources.pin_note
import com.klaver.notes.desktop.resources.previous
import com.klaver.notes.desktop.resources.redo
import com.klaver.notes.desktop.resources.restore
import com.klaver.notes.desktop.resources.save_as
import com.klaver.notes.desktop.resources.search
import com.klaver.notes.desktop.resources.text_formatting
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
const val EDITOR_COMPACT_TITLE_TAG = "editor-compact-title"

/** The panels above the bottom bar of the editor: one at a time, as on Android. */
private enum class EditorPanel {
    FORMATTING,
    COLORS,
}

/** What "Link note" does with the note chosen: a new link, or the note of [link] changed. */
private data class NotePick(val link: StyleRun?)

/**
 * The editor of a note (sous-étape 10), opened by [screen]: as `EditActivity` and
 * `EditNoteActivity` of Notes Android, a top bar (back, title once it scrolled away, pin, menu with
 * the dates and the actions), the title, the labels, the text with its formatting (the "Aa" panel,
 * keyboard shortcuts, links), the colours, "Undo" and "Redo" in the bottom bar. A list shows its
 * progress under its title and its items ([ListEditor], sous-étape 11) in place of the text.
 *
 * The note is saved as it changes and when the editor closes ("Back", Escape); see
 * [NoteEditorState].
 */
@Composable
fun NoteEditor(model: MainModel, screen: Screen.Editor, attachments: NoteAttachments? = null) {
    val scope = rememberCoroutineScope()
    val newNote = remember(screen) { screen.id == null && screen.session.id == null }
    val state =
        remember(screen) {
            NoteEditorState(
                store = model.editorStore,
                scope = scope,
                id = screen.session.id ?: screen.id,
                initial = screen.draft,
                writes = model.writes::launch,
                clock = model.clock,
                onEvent = { event ->
                    when (event) {
                        is EditorEvent.Created -> screen.session.id = event.id
                        EditorEvent.NoteGone -> if (model.screen.value == screen) model.back()
                        else -> model.onEditorEvent(event)
                    }
                },
            )
        }
    DisposableEffect(state) { onDispose { state.close() } }
    val id = state.id
    LaunchedEffect(id) {
        if (id != null) model.editorStore.observe(id).collect { state.onStored(it) }
    }
    NoteEditorScreen(state, model, newNote, scope, attachments)
}

@Composable
private fun NoteEditorScreen(
    state: NoteEditorState,
    model: MainModel,
    newNote: Boolean,
    scope: CoroutineScope,
    attachments: NoteAttachments?,
) {
    val colors = ArdoiseTheme.colors
    val note = state.note
    val isDefaultColor = note.color == Note.COLOR_DEFAULT
    val background = noteColor(note.color, colors.isDark, colors.bg)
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
    val barColor = if (isDefaultColor) colors.bar.compositeOver(background) else background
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
    var panel by remember { mutableStateOf<EditorPanel?>(null) }
    var linkRequest by remember { mutableStateOf<LinkRequest?>(null) }
    var notePick by remember { mutableStateOf<NotePick?>(null) }
    var labelsDialog by remember { mutableStateOf(false) }
    var remindersDialog by remember { mutableStateOf(false) }
    var confirmDeleteForever by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var confirmDeleteChecked by remember { mutableStateOf(false) }
    var headerBottom by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    var titleBottom by remember { mutableIntStateOf(0) }
    val positions = remember { EditorPositions() }
    var bodyLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var panelHeight by remember { mutableIntStateOf(0) }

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

    fun leave() {
        model.back()
    }

    val formattingActions =
        FormattingActions(
            onToggle = { format ->
                state.toggleFormat(format)
                focus(EditorField.BODY)
            },
            onLink = ::openLinkDialog,
            onLinkNote = { notePick = NotePick(null) },
            onClear = {
                state.clearFormatting()
                focus(EditorField.BODY)
            },
            onSelectWord = { if (state.selectWord()) focus(EditorField.BODY) },
        )

    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val ctrl = event.isCtrlPressed
        val shift = event.isShiftPressed
        return when {
            event.key == Key.Escape -> {
                when {
                    state.searchQuery != null -> {
                        state.closeSearch()
                        focus(EditorField.BODY)
                    }
                    panel != null -> panel = null
                    else -> leave()
                }
                true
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
                state.openSearch()
                scope.launch {
                    withFrameNanos {}
                    try {
                        searchFocus.requestFocus()
                    } catch (_: IllegalStateException) {
                        // Not laid out
                    }
                }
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
        // After the window gave the focus to its content: a new note is ready to be written (a
        // list: its first item, which takes the focus itself), as Android; a note opened is read
        // (no cursor), the editor has the focus for its shortcuts
        withFrameNanos {}
        when {
            state.list?.focusRequest != null || state.list?.focusedId != null -> Unit
            !newNote -> focus(null)
            note.type == NoteType.NOTE -> focus(EditorField.BODY)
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
                line = ink.copy(alpha = INDENT_LINE_ALPHA),
                badge = ink.copy(alpha = BADGE_ALPHA).compositeOver(background),
                track = ink.copy(alpha = LINE_ALPHA).compositeOver(background),
                highlight = noteColors.accentSoft,
                currentHighlight = noteColors.accent,
                currentHighlightInk = noteColors.onAccent,
            )
        }
    val list = state.list

    val selectionColors =
        TextSelectionColors(handleColor = noteColors.accent, backgroundColor = noteColors.selection)
    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .background(background)
                        .onPreviewKeyEvent(::onKey)
                        .focusRequester(editorFocus)
                        .focusable()
                        .fileDropTarget(
                            enabled = controller != null && editable,
                            onHover = { controller?.dropping = it },
                            onDrop = { controller?.drop(it) },
                        )
            ) {
                val hasProgress = list != null && list.progress.second > 0
                val compactHeader =
                    (note.title.isNotBlank() || hasProgress) &&
                        headerBottom > 0 &&
                        scroll.value >= headerBottom
                if (state.searchQuery != null) {
                    EditorSearchBar(state, ink, placeholder, barColor, searchFocus, bodyFocus)
                } else {
                    EditorTopBar(
                        state = state,
                        ink = ink,
                        barColor = barColor,
                        compactTitle = if (compactHeader) note.title else null,
                        compactProgress =
                            if (compactHeader && list != null && hasProgress) {
                                { CompactProgress(list.progress, listColors) }
                            } else null,
                        menu =
                            editorMenu(
                                state,
                                onSearch = {
                                    state.openSearch()
                                    scope.launch {
                                        withFrameNanos {}
                                        try {
                                            searchFocus.requestFocus()
                                        } catch (_: IllegalStateException) {
                                            // Not laid out
                                        }
                                    }
                                },
                                onLabels = { labelsDialog = true },
                                onReminders = {
                                    scope.launch {
                                        // A new note is created first, as Android saves it
                                        if (state.id == null) state.save()
                                        if (state.id != null) remindersDialog = true
                                    }
                                },
                                onExport =
                                    if (LocalBackups.current != null) ({ exportDialog = true })
                                    else null,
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
                            ),
                        showDates = state.id != null,
                        now = model.clock(),
                        onBack = ::leave,
                    )
                }
                HorizontalDivider(
                    thickness = ArdoiseDimens.lineWidth,
                    color = if (scroll.value > 0) line else Color.Transparent,
                )
                ImportProgress(controller?.importing, ink)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier =
                            Modifier.fillMaxSize()
                                .verticalScroll(scroll)
                                .testTag(EDITOR_CONTENT_TAG),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier =
                                Modifier.widthIn(
                                        max =
                                            ArdoiseDimens.readingMaxWidth + ArdoiseDimens.space6 * 2
                                    )
                                    .fillMaxWidth()
                                    .onGloballyPositioned { positions.content = it }
                        ) {
                            if (controller != null) {
                                ImagePager(
                                    images = note.images,
                                    thumbnails = controller.thumbnails,
                                    availability = availability,
                                    ink = ink,
                                    onOpen = { controller.viewedImage = it },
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
                                modifier =
                                    Modifier.onGloballyPositioned {
                                        titleBottom =
                                            (it.positionInParent().y + it.size.height).toInt()
                                        if (list == null) headerBottom = titleBottom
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
                                )
                            }
                            if (list != null) {
                                ListProgress(
                                    list.progress,
                                    listColors,
                                    modifier =
                                        Modifier.onGloballyPositioned {
                                            headerBottom =
                                                (it.positionInParent().y + it.size.height).toInt()
                                        },
                                )
                            }
                            LabelTags(
                                labels = note.labels,
                                ink = ink,
                                editable = note.folder != NoteFolder.DELETED,
                                onRemove = state::removeLabel,
                                onAdd = { labelsDialog = true },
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
                            when (note.type) {
                                NoteType.NOTE ->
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
                            // the
                            // text (as the content of the editor of Android)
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
                            if (panel == EditorPanel.FORMATTING) {
                                // The end of the text can scroll above the panel
                                Spacer(
                                    Modifier.height(
                                        with(LocalDensity.current) { panelHeight.toDp() }
                                    )
                                )
                            }
                        }
                    }
                    if (panel == EditorPanel.FORMATTING) {
                        FormattingPanel(
                            formats = TOGGLED_FORMATS.filter(state::hasFormat).toSet(),
                            hasSelection = !state.body.selection.collapsed,
                            canSelectWord = state.body.text.isNotBlank(),
                            actions = formattingActions,
                            modifier =
                                Modifier.align(Alignment.BottomCenter).onGloballyPositioned {
                                    panelHeight = it.size.height
                                },
                        )
                    }
                    DropOverlay(controller?.dropping == true, noteColors.accent)
                }
                if (panel == EditorPanel.COLORS) {
                    ColorRow(
                        current = note.color,
                        background = barColor,
                        line = line,
                        onColor = state::setColor,
                    )
                }
                EditorBottomBar(
                    state = state,
                    ink = ink,
                    barColor = barColor,
                    line = line,
                    panel = panel,
                    onPanel = { panel = if (panel == it) null else it },
                    onUndo = { state.undo()?.let(::focus) },
                    onRedo = { state.redo()?.let(::focus) },
                    addButton =
                        if (controller != null && editable) {
                            {
                                AddAttachmentButton(
                                    controller,
                                    ink,
                                    onLinkNote =
                                        if (note.type == NoteType.NOTE) {
                                            { notePick = NotePick(null) }
                                        } else null,
                                )
                            }
                        } else null,
                )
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

/** The menu of the editor ("More options"), as the sheet of Android without what the PC lacks. */
@Composable
private fun editorMenu(
    state: NoteEditorState,
    onSearch: () -> Unit,
    onLabels: () -> Unit,
    onReminders: () -> Unit,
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
                    // Sous-étape 17, as the sheet of Android: the reminders of the note (a new note
                    // has some content first)
                    ArdoiseMenuItem(
                        stringResource(Res.string.action_reminder),
                        onReminders,
                        NotesIcons.Notifications,
                        enabled = state.id != null || !note.isEmpty(),
                    ),
                    ArdoiseMenuItem(
                        stringResource(Res.string.action_labels),
                        onLabels,
                        NotesIcons.Label,
                    ),
                    ArdoiseMenuItem(
                        stringResource(
                            if (note.type == NoteType.LIST) Res.string.convert_to_text_note
                            else Res.string.convert_to_list_note
                        ),
                        onConvert,
                        NotesIcons.ConvertToText,
                    ),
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
                        stringResource(Res.string.delete),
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

/**
 * The top bar of the editor: back, the title of the note once it scrolled out of view (as the
 * compact header of Android), pin, and the menu with the dates of the note.
 */
@Composable
private fun EditorTopBar(
    state: NoteEditorState,
    ink: Color,
    barColor: Color,
    compactTitle: String?,
    compactProgress: (@Composable () -> Unit)?,
    menu: List<List<ArdoiseMenuItem>>,
    showDates: Boolean,
    now: Long,
    onBack: () -> Unit,
) {
    val note = state.note
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(barColor)
                .height(ArdoiseDimens.topBar)
                .padding(horizontal = ArdoiseDimens.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArdoiseIconButton(
            ArdoiseIcons.ArrowBack,
            stringResource(Res.string.back),
            onBack,
            tint = ink,
        )
        Box(modifier = Modifier.weight(1f).padding(horizontal = ArdoiseDimens.space2)) {
            CompactTitle(compactTitle, compactProgress, ink)
        }
        ArdoiseIconButton(
            if (note.pinned) NotesIcons.Unpin else NotesIcons.Pin,
            stringResource(if (note.pinned) Res.string.unpin else Res.string.pin_note),
            { state.setPinned(!note.pinned) },
            tint = ink,
        )
        ArdoiseOverflowMenu(
            menu,
            tint = ink,
            header =
                if (showDates) {
                    { NoteDates(note.timestamp, note.modifiedTimestamp, now) }
                } else null,
        )
    }
}

/**
 * The title of the note in the top bar, shown once the title of the content scrolled out of view
 * (`null`: hidden), as the compact header of Android.
 */
@Composable
private fun CompactTitle(title: String?, progress: (@Composable () -> Unit)?, ink: Color) {
    var shown by remember { mutableStateOf(title.orEmpty()) }
    if (title != null) shown = title
    AnimatedVisibility(
        visible = title != null,
        enter =
            fadeIn(tween(ArdoiseIntegers.durationState)) +
                slideInVertically(tween(ArdoiseIntegers.durationState)) { it / COMPACT_OFFSET },
        exit =
            fadeOut(tween(ArdoiseIntegers.durationState)) +
                slideOutVertically(tween(ArdoiseIntegers.durationState)) { it / COMPACT_OFFSET },
    ) {
        Column {
            if (shown.isNotBlank()) {
                Text(
                    text = shown,
                    style = ArdoiseTheme.textStyles.headline,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(EDITOR_COMPACT_TITLE_TAG),
                )
            }
            progress?.invoke()
        }
    }
}

/**
 * The bottom bar of the editor: "+" (the attachments), "Aa" (a note), the colours, then "Undo" and
 * "Redo".
 */
@Composable
private fun EditorBottomBar(
    state: NoteEditorState,
    ink: Color,
    barColor: Color,
    line: Color,
    panel: EditorPanel?,
    onPanel: (EditorPanel) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    addButton: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().background(barColor)) {
        HorizontalDivider(thickness = ArdoiseDimens.lineWidth, color = line)
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(EDITOR_BOTTOM_BAR_HEIGHT)
                    .padding(horizontal = ArdoiseDimens.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            addButton?.invoke()
            if (state.note.type == NoteType.NOTE) {
                BarButton(
                    NotesIcons.TextFormat,
                    stringResource(Res.string.text_formatting),
                    ink,
                    selected = panel == EditorPanel.FORMATTING,
                ) {
                    onPanel(EditorPanel.FORMATTING)
                }
            }
            BarButton(
                NotesIcons.ChangeColor,
                stringResource(Res.string.change_color),
                ink,
                selected = panel == EditorPanel.COLORS,
            ) {
                onPanel(EditorPanel.COLORS)
            }
            Spacer(Modifier.weight(1f))
            BarButton(
                NotesIcons.Undo,
                withShortcut(stringResource(Res.string.undo), shortcut("Z")),
                ink,
                enabled = state.history.canUndo,
                onClick = onUndo,
            )
            BarButton(
                NotesIcons.Redo,
                withShortcut(stringResource(Res.string.redo), shortcut("Z", shift = true)),
                ink,
                enabled = state.history.canRedo,
                onClick = onRedo,
            )
        }
    }
}

/**
 * A button of the bottom bar: it doesn't take the focus from the text (its selection stays, the
 * cursor too), as the buttons of the bar of Android don't close the keyboard.
 */
@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    ink: Color,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: () -> Unit,
) {
    ArdoiseIconButton(
        icon = icon,
        label = label,
        onClick = onClick,
        enabled = enabled,
        tint = ink,
        disabledTint = ink.copy(alpha = ArdoiseDimens.stateDisabled),
        modifier =
            Modifier.focusProperties { canFocus = false }
                .then(
                    if (selected == true) {
                        Modifier.background(ink.copy(alpha = SELECTED_ALPHA), CircleShape)
                    } else Modifier
                ),
    )
}

/** The search in the note, in place of the top bar (as Android): field, count, previous, next. */
@Composable
private fun EditorSearchBar(
    state: NoteEditorState,
    ink: Color,
    placeholder: Color,
    barColor: Color,
    focusRequester: FocusRequester,
    bodyFocus: FocusRequester,
) {
    val query = state.searchQuery.orEmpty()
    val count = state.searchCount
    val style = ArdoiseTheme.textStyles.body.copy(color = ink)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(barColor)
                .height(ArdoiseDimens.topBar)
                .padding(horizontal = ArdoiseDimens.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArdoiseIconButton(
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
            tint = ink,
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
        ArdoiseIconButton(
            NotesIcons.ArrowUpward,
            stringResource(Res.string.previous),
            { state.moveSearch(-1) },
            enabled = count > 0,
            tint = ink,
            disabledTint = ink.copy(alpha = ArdoiseDimens.stateDisabled),
        )
        ArdoiseIconButton(
            NotesIcons.ArrowDownward,
            stringResource(Res.string.next),
            { state.moveSearch(1) },
            enabled = count > 0,
            tint = ink,
            disabledTint = ink.copy(alpha = ArdoiseDimens.stateDisabled),
        )
    }
}

/** The title of the note: one paragraph, Enter goes to the text (as the IME action of Android). */
@Composable
private fun TitleField(
    state: NoteEditorState,
    ink: Color,
    placeholder: Color,
    focusRequester: FocusRequester,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = titleStyle().copy(color = ink)
    BasicTextField(
        value = state.title,
        onValueChange = state::onTitleChange,
        textStyle = style,
        cursorBrush = SolidColor(ink),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space6,
                    end = ArdoiseDimens.space6,
                    top = ArdoiseDimens.space3,
                    bottom = ArdoiseDimens.space1,
                )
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

/** The size of the title in the editor: the one of Android (the size of the text + 4sp). */
@Composable
private fun titleStyle(): TextStyle {
    val title = ArdoiseTheme.textStyles.title
    val body = ArdoiseTheme.textStyles.body
    val size = body.fontSize * TITLE_SCALE
    return title.copy(
        fontSize = size,
        lineHeight = title.lineHeight * (size.value / title.fontSize.value),
    )
}

/** Where the text field is in the content of the editor that scrolls. */
private class EditorPositions {
    var content: LayoutCoordinates? = null
    var field: LayoutCoordinates? = null
    var list: LayoutCoordinates? = null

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

/** Height of the bottom bar of the editor (and the room the snackbar leaves above it). */
val EDITOR_BOTTOM_BAR_HEIGHT = ArdoiseDimens.topBar

private const val LINE_ALPHA = 0.14f
private const val PLACEHOLDER_ALPHA = 0.55f
private const val SELECTED_ALPHA = 0.12f
private const val COMPACT_OFFSET = 4
private const val CONTROLS_ALPHA = 0.72f
private const val INDENT_LINE_ALPHA = 0.12f
private const val BADGE_ALPHA = 0.1f
private const val TITLE_SCALE = 1.25f
