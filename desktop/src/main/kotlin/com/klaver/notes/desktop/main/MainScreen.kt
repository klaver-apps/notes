package com.klaver.notes.desktop.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.klaver.notes.desktop.ardoise.ArdoiseChip
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseEmptyState
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseSectionCaption
import com.klaver.notes.desktop.ardoise.ArdoiseSegmentedControl
import com.klaver.notes.desktop.ardoise.ArdoiseVerticalScrollbar
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.ardoise.rememberArdoiseScrollbarAdapter
import com.klaver.notes.desktop.backup.ExportNotesDialog
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.reminders.reminderEntries
import com.klaver.notes.desktop.reminders.reminderRows
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.all
import com.klaver.notes.desktop.resources.archived
import com.klaver.notes.desktop.resources.archived_chip
import com.klaver.notes.desktop.resources.color
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_forever_consequence
import com.klaver.notes.desktop.resources.delete_notes_forever_title
import com.klaver.notes.desktop.resources.deleted_chip
import com.klaver.notes.desktop.resources.desktop_empty_documents_message
import com.klaver.notes.desktop.resources.desktop_empty_hidden_notes_message
import com.klaver.notes.desktop.resources.documents
import com.klaver.notes.desktop.resources.elapsed
import com.klaver.notes.desktop.resources.empty_archived_title
import com.klaver.notes.desktop.resources.empty_bin_title
import com.klaver.notes.desktop.resources.empty_deleted_message
import com.klaver.notes.desktop.resources.empty_deleted_title
import com.klaver.notes.desktop.resources.empty_documents_title
import com.klaver.notes.desktop.resources.empty_hidden_documents_title
import com.klaver.notes.desktop.resources.empty_hidden_lists_title
import com.klaver.notes.desktop.resources.empty_hidden_notes_title
import com.klaver.notes.desktop.resources.empty_label_title
import com.klaver.notes.desktop.resources.empty_lists_message
import com.klaver.notes.desktop.resources.empty_lists_title
import com.klaver.notes.desktop.resources.empty_notes_message
import com.klaver.notes.desktop.resources.empty_notes_title
import com.klaver.notes.desktop.resources.empty_reminders_title
import com.klaver.notes.desktop.resources.empty_search_title
import com.klaver.notes.desktop.resources.header_with_info
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.move_notes_to_bin_title
import com.klaver.notes.desktop.resources.move_to_bin
import com.klaver.notes.desktop.resources.move_to_bin_consequence
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.others
import com.klaver.notes.desktop.resources.pinned
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.title
import com.klaver.notes.desktop.resources.upcoming
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val SEARCH_FIELD_TAG = "search-field"
const val NOTES_LIST_TAG = "notes-list"

/** The scrollbar of the column of the notes (only while it is longer than the window). */
const val NOTES_SCROLLBAR_TAG = "notes-scrollbar"
const val SELECTION_BAR_TAG = "selection-bar"
const val NEW_NOTE_TAG = "new-note"
const val VIEW_MENU_TAG = "view-menu"
const val FOLDER_CHIP_TAG = "folder-chip-"
const val HIDDEN_FOLDER_CHIP_TAG = "hidden-folder-chip-"
const val HIDDEN_NOTES_BAR_TAG = "hidden-notes-bar"
const val REMINDER_FILTER_TAG = "reminder-filter"
const val HIDDEN_TYPE_TABS_TAG = "hidden-type-tabs"

/**
 * Where the column of the notes is scrolled, kept by the window (`App.kt`) while the column is not
 * composed: in a narrow window, the editor takes its place, and the list comes back where it was
 * left. Another screen, tab of the overview or search gets a new state (at the top).
 */
@Stable
class NotesListScroll {
    private var shownFor: Any? = null
    private var state = LazyStaggeredGridState()

    /** The state of the grid for [what] (screen, tab, search): a new one when it changed. */
    fun stateFor(what: Any): LazyStaggeredGridState {
        if (what != shownFor) {
            shownFor = what
            state = LazyStaggeredGridState()
        }
        return state
    }
}

/** How often the screen of the reminders looks at the time again (what is due, what is past). */
private const val REMINDERS_REFRESH_MILLIS = 30_000L

/**
 * A screen of notes, in the column beside the editor (nouveau design, maquette `.list`): the header
 * (name of the screen, its button, search, grid / list, sort; the selection bar in place of the
 * search when notes are selected), then the sections and the cards. The root screens (the notes or
 * the lists of the overview, a label, the reminders), the archived notes, the bin and the hidden
 * notes (their search, their own Notes / Lists and folders) are the screens of Notes Android; the
 * menu on the left of the window leads to them.
 */
@Composable
fun NotesScreen(
    model: MainModel,
    thumbnails: Thumbnails?,
    searchFocus: FocusRequester,
    onSearch: () -> Unit = {},
    /** The editor is beside the column: two columns of cards in its width. */
    beside: Boolean = false,
    /** Where the column is scrolled, kept by the window while the editor is in its place. */
    scroll: NotesListScroll = remember { NotesListScroll() },
) {
    val screen by model.screen.collectAsState()
    val notes by model.notes.collectAsState()
    val display by model.display.collectAsState()
    val selection by model.selection.collectAsState()
    val keyword by model.keyword.collectAsState()
    val searching by model.searching.collectAsState()
    val confirmation by model.confirmation.collectAsState()
    var colorDialog by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var labelsDialog by remember { mutableStateOf(false) }

    val context = selectionContext(screen, searching, model.searchFolder.collectAsState().value)
    val actions =
        SelectionActions(
            onPin = model::togglePinned,
            onColor = { colorDialog = true },
            onLabels = { labelsDialog = true },
            onArchive = model::archive,
            onRestore = model::restore,
            onDelete = model::askDelete,
            onDeleteForever = model::askDelete,
            onSelectAll = model::selectAll,
            onClose = model::clearSelection,
            onHide = model::hide,
            onExport = if (LocalBackups.current != null) ({ exportDialog = true }) else null,
        )
    val hiddenScreen = screen is Screen.HiddenNotes

    Column(modifier = Modifier.fillMaxSize()) {
        ColumnHeader(
            model = model,
            screen = screen,
            keyword = keyword,
            searchFocus = searchFocus,
            onSearch = onSearch,
            onEmptyBin = model::askEmptyBin,
            selectionBar =
                if (selection.isEmpty()) null
                else {
                    {
                        SelectionBar(
                            selection.size,
                            context,
                            selectedPinned(model, selection),
                            actions,
                            hidden = hiddenScreen,
                        )
                    }
                },
        )
        NotesList(
            model = model,
            screen = screen,
            notes = notes,
            display = display,
            selection = selection,
            keyword = if (searching) keyword.trim() else "",
            searching = searching,
            thumbnails = thumbnails,
            beside = beside,
            scroll = scroll,
        )
    }

    confirmation?.let { current ->
        ConfirmationDialog(
            current,
            onDismiss = model::dismissConfirmation,
            onConfirm = model::confirm,
        )
    }
    if (exportDialog) {
        ExportNotesDialog(
            model,
            notes = model.selectedNotes().map { it.note },
            onDismiss = {
                exportDialog = false
                model.clearSelection()
            },
        )
    }
    if (colorDialog) {
        val current = model.selectedNotes().map { it.note.color }.distinct().singleOrNull()
        ColorDialog(
            current = current,
            onColor = {
                colorDialog = false
                model.setColor(it)
            },
            onDismiss = { colorDialog = false },
        )
    }
    if (labelsDialog) {
        LabelsDialog(
            model,
            onDismiss = { changed ->
                labelsDialog = false
                if (changed) model.clearSelection()
            },
        )
    }
}

/** Whether every selected note is pinned (the action is then "Unpin"). */
private fun selectedPinned(model: MainModel, selection: Set<String>): Boolean =
    selection.isNotEmpty() && model.selectedNotes().all { it.note.pinned }

/** The folder whose actions the selection bar offers. */
private fun selectionContext(screen: Screen, searching: Boolean, searchFolder: NoteFolder) =
    when {
        screen is Screen.HiddenNotes -> if (searching) searchFolder else screen.folder
        screen == Screen.Archived -> NoteFolder.ARCHIVED
        screen == Screen.Deleted -> NoteFolder.DELETED
        searching && screen != Screen.Overview -> NoteFolder.NOTES
        searching -> searchFolder
        else -> NoteFolder.NOTES
    }

@Composable
private fun ConfirmationDialog(
    confirmation: Confirmation,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val count = confirmation.count
    when (confirmation) {
        is Confirmation.MoveToBin ->
            ArdoiseConfirmationDialog(
                title = pluralStringResource(Res.plurals.move_notes_to_bin_title, count, count),
                message = stringResource(Res.string.move_to_bin_consequence),
                confirmLabel = stringResource(Res.string.move_to_bin),
                onConfirm = onConfirm,
                onCancel = onDismiss,
            )
        is Confirmation.DeleteForever ->
            ArdoiseConfirmationDialog(
                title = pluralStringResource(Res.plurals.delete_notes_forever_title, count, count),
                message = stringResource(Res.string.delete_forever_consequence),
                confirmLabel = stringResource(Res.string.delete),
                onConfirm = onConfirm,
                onCancel = onDismiss,
                destructive = true,
            )
        is Confirmation.EmptyBin ->
            ArdoiseConfirmationDialog(
                title = pluralStringResource(Res.plurals.empty_bin_title, count, count),
                message = stringResource(Res.string.delete_forever_consequence),
                confirmLabel = stringResource(Res.string.delete),
                onConfirm = onConfirm,
                onCancel = onDismiss,
                destructive = true,
            )
    }
}

// --- List ---

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun NotesList(
    model: MainModel,
    screen: Screen,
    notes: List<StoredNote>?,
    display: DisplayOptions,
    selection: Set<String>,
    keyword: String,
    searching: Boolean,
    thumbnails: Thumbnails?,
    beside: Boolean,
    scroll: NotesListScroll,
) {
    val entries = remember(notes) { sectioned(notes.orEmpty()) }
    // The screen of the reminders (sous-étape 17): rows by period, seen at a time that goes on
    val reminderFilter by model.reminderFilter.collectAsState()
    val now by
        produceState(model.clock(), model) {
            while (true) {
                delay(REMINDERS_REFRESH_MILLIS)
                value = model.clock()
            }
        }
    val reminderEntries =
        if (screen == Screen.Reminders && !searching) {
            remember(notes, reminderFilter, now) {
                reminderEntries(notes.orEmpty(), reminderFilter, now)
            }
        } else null
    val selectionActive = selection.isNotEmpty()
    val keyboard = LocalWindowInfo.current
    // A new screen, tab or search starts at the top; the same one again (the list back in front of
    // the editor, its row of the menu clicked) where it was left
    val overviewType by model.overviewType.collectAsState()
    val hiddenType by model.hiddenType.collectAsState()
    val type = if (screen is Screen.HiddenNotes) hiddenType else overviewType
    val gridState = scroll.stateFor(Triple(screen, type, searching))
    val othersInfo =
        if (screen == Screen.Overview && !searching) stringResource(display.sort.by.info())
        else null

    val openNote by model.editors.activeNoteId.collectAsState()
    val thumbs = if (display.view == NotesView.LIST) LIST_THUMBS else GRID_THUMBS
    val hasFilters =
        when {
            screen is Screen.HiddenNotes -> true
            screen.isRoot -> screen == Screen.Reminders || searching && screen !is Screen.LabelNotes
            else -> false
        }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val width = minOf(maxWidth, maxContentWidth(display.view))
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(gridColumns(width, display.view, beside)),
            state = gridState,
            modifier = Modifier.width(width).fillMaxHeight().testTag(NOTES_LIST_TAG),
            contentPadding =
                PaddingValues(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = ArdoiseDimens.space1,
                    bottom = ArdoiseDimens.space4,
                ),
            verticalItemSpacing = ArdoiseDimens.space3,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            if (hasFilters) {
                item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
                    if (screen is Screen.HiddenNotes) HiddenFilters(model, screen, searching)
                    else Filters(model, screen, searching)
                }
            }
            if (reminderEntries != null) {
                reminderRows(
                    reminderEntries,
                    now,
                    selection,
                    onClick = { row ->
                        val modifiers = keyboard.keyboardModifiers
                        when {
                            modifiers.isShiftPressed && selectionActive ->
                                model.selectRange(row.note.id)
                            modifiers.isCtrlPressed || selectionActive ->
                                model.toggleSelection(row.note.id)
                            else -> model.openNote(row.note)
                        }
                    },
                    onSecondaryClick = { model.toggleSelection(it.note.id) },
                )
            } else
                items(
                    entries,
                    key = { it.key },
                    span = {
                        if (it is ListEntry.Header) StaggeredGridItemSpan.FullLine
                        else StaggeredGridItemSpan.SingleLane
                    },
                ) { entry ->
                    when (entry) {
                        is ListEntry.Header ->
                            SectionHeader(
                                entry.section,
                                othersInfo,
                                first = !hasFilters && entry == entries.first(),
                                documents =
                                    model.isDocumentsScreen(screen, overviewType, hiddenType),
                            )
                        is ListEntry.Card -> {
                            val stored = entry.note
                            NoteCard(
                                stored = stored,
                                options = display.cards,
                                sortBy = display.sort.by,
                                keyword = keyword,
                                selected = stored.id in selection,
                                open = stored.id == openNote,
                                selectionActive = selectionActive,
                                thumbnails = thumbnails,
                                maxThumbs = thumbs,
                                onClick = {
                                    val modifiers = keyboard.keyboardModifiers
                                    when {
                                        modifiers.isShiftPressed && selectionActive ->
                                            model.selectRange(stored.id)
                                        modifiers.isCtrlPressed || selectionActive ->
                                            model.toggleSelection(stored.id)
                                        else -> model.openNote(stored)
                                    }
                                },
                                onSecondaryClick = { model.toggleSelection(stored.id) },
                                now = now,
                                view = display.view,
                                documentTexts = model.documentTexts,
                            )
                        }
                    }
                }
            val empty =
                if (reminderEntries != null) notes != null && reminderEntries.isEmpty()
                else notes != null && notes.isEmpty()
            if (empty) {
                item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                    EmptyNotes(model, screen, searching, keyword)
                }
            }
        }
        // On the edge of the column, not of the cards (centred in a list view)
        ArdoiseVerticalScrollbar(
            rememberArdoiseScrollbarAdapter(gridState),
            Modifier.align(Alignment.TopEnd).testTag(NOTES_SCROLLBAR_TAG),
        )
    }
}

/**
 * Under the search bar: the folders of the search, or how the reminders are filtered (upcoming,
 * elapsed, all). The notes, the lists, the labels and the reminders are entries of the menu.
 */
@Composable
private fun Filters(model: MainModel, screen: Screen, searching: Boolean) {
    val folder by model.searchFolder.collectAsState()
    if (searching) {
        // Search of a label: its notes only, no folders to choose
        if (screen is Screen.LabelNotes) return
        Box(modifier = Modifier.padding(bottom = ArdoiseDimens.space2)) {
            SearchFolders(model, folder)
        }
        return
    }
    if (screen != Screen.Reminders) return
    val filter by model.reminderFilter.collectAsState()
    val options = ReminderFilter.entries
    ArdoiseSegmentedControl(
        options =
            options.map {
                stringResource(
                    when (it) {
                        ReminderFilter.UPCOMING -> Res.string.upcoming
                        ReminderFilter.ELAPSED -> Res.string.elapsed
                        ReminderFilter.ALL -> Res.string.all
                    }
                )
            },
        selectedIndex = options.indexOf(filter),
        onSelect = { model.reminderFilter.value = options[it] },
        label = stringResource(Res.string.reminders),
        modifier = Modifier.padding(bottom = ArdoiseDimens.space2).testTag(REMINDER_FILTER_TAG),
    )
}

/** The folders of a search: Notes, Archived, Bin. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchFolders(model: MainModel, folder: NoteFolder) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
        listOf(
                NoteFolder.NOTES to Res.string.notes,
                NoteFolder.ARCHIVED to Res.string.archived_chip,
                NoteFolder.DELETED to Res.string.deleted_chip,
            )
            .forEach { (value, text) ->
                ArdoiseChip(
                    text = stringResource(text),
                    selected = folder == value,
                    onClick = { model.setSearchFolder(value) },
                    modifier = Modifier.testTag(FOLDER_CHIP_TAG + value),
                )
            }
    }
}

/**
 * Under the search bar of the hidden notes, as Android: their Notes / Lists tabs, then the chips of
 * their archived notes and of their bin when they have some; or the folders of their search.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HiddenFilters(model: MainModel, screen: Screen.HiddenNotes, searching: Boolean) {
    val summary by model.hiddenSummary.collectAsState()
    val type by model.hiddenType.collectAsState()
    val folder by model.searchFolder.collectAsState()
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        if (searching) {
            SearchFolders(model, folder)
            return@Column
        }
        if (screen.folder == NoteFolder.NOTES) {
            // Their notes, lists and documents (design P7: a hidden document is listed only here)
            val tabs =
                listOf(
                    NoteType.NOTE to stringResource(Res.string.notes),
                    NoteType.LIST to stringResource(Res.string.lists),
                    NoteType.DOCUMENT to stringResource(Res.string.documents),
                )
            ArdoiseSegmentedControl(
                options =
                    tabs.map { (tabType, text) -> tabText(text, summary.counts[tabType] ?: 0) },
                selectedIndex = tabs.indexOfFirst { it.first == type }.coerceAtLeast(0),
                onSelect = { model.selectType(tabs[it].first) },
                label = tabs.joinToString(" / ") { it.second },
                modifier = Modifier.testTag(HIDDEN_TYPE_TABS_TAG),
            )
        }
        val chips =
            listOf(
                    NoteFolder.ARCHIVED to Res.string.archived_chip,
                    NoteFolder.DELETED to Res.string.deleted_chip,
                )
                .filter { (value, _) -> value in summary.folders || value == screen.folder }
        if (chips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
                chips.forEach { (value, text) ->
                    ArdoiseChip(
                        text = stringResource(text),
                        selected = screen.folder == value,
                        onClick = { model.showHiddenFolder(value) },
                        modifier = Modifier.testTag(HIDDEN_FOLDER_CHIP_TAG + value),
                    )
                }
            }
        }
    }
}

/** "Notes 7": the title of a tab and its count, as Android. */
private fun tabText(title: String, count: Int) = if (count == 0) title else "$title  $count"

/** "Pinned", "Others · by title": the name of a section (`.cap`). */
@Composable
private fun SectionHeader(
    section: NoteSection,
    othersInfo: String?,
    first: Boolean,
    documents: Boolean = false,
) {
    val text =
        when (section) {
            NoteSection.PINNED -> stringResource(Res.string.pinned)
            NoteSection.OTHERS ->
                othersInfo?.let {
                    stringResource(
                        Res.string.header_with_info,
                        stringResource(Res.string.others),
                        it,
                    )
                } ?: stringResource(Res.string.others)
            NoteSection.ARCHIVED -> stringResource(Res.string.archived)
        }
    val icon =
        when (section) {
            NoteSection.PINNED -> ArdoiseIcons.Keep
            NoteSection.OTHERS -> if (documents) NotesIcons.Document else NotesIcons.Notebook
            NoteSection.ARCHIVED -> null
        }
    ArdoiseSectionCaption(
        text,
        icon = icon,
        modifier =
            Modifier.padding(
                start = ArdoiseDimens.space1,
                top = if (first) ArdoiseDimens.space2 else ArdoiseDimens.space6,
            ),
    )
}

/**
 * The columns of cards (`.cards`): one in a list; in a grid two beside the editor, else as many as
 * fit in [width] (the grid with its padding) at `cardColumnMinWidth` each, up to [MAX_COLUMNS].
 */
internal fun gridColumns(width: Dp, view: NotesView, beside: Boolean): Int {
    if (view == NotesView.LIST) return 1
    if (beside) return BESIDE_COLUMNS
    val gap = ArdoiseDimens.space3
    val room = width - ArdoiseDimens.space4 * 2
    return ((room + gap) / (ArdoiseDimens.cardColumnMinWidth + gap))
        .toInt()
        .coerceIn(1, MAX_COLUMNS)
}

private const val BESIDE_COLUMNS = 2
private const val MAX_COLUMNS = 4

@Composable
private fun EmptyNotes(model: MainModel, screen: Screen, searching: Boolean, keyword: String) {
    val overviewType by model.overviewType.collectAsState()
    val hiddenType by model.hiddenType.collectAsState()
    val type = if (screen is Screen.HiddenNotes) hiddenType else overviewType
    val (icon, title, message) =
        when {
            searching ->
                Triple(
                    ArdoiseIcons.Search,
                    stringResource(Res.string.empty_search_title, keyword),
                    null,
                )
            screen == Screen.HiddenNotes(NoteFolder.ARCHIVED) ->
                Triple(NotesIcons.Archive, stringResource(Res.string.empty_archived_title), null)
            screen == Screen.HiddenNotes(NoteFolder.DELETED) ->
                Triple(NotesIcons.Delete, stringResource(Res.string.empty_deleted_title), null)
            screen is Screen.HiddenNotes ->
                Triple(
                    NotesIcons.VisibilityOff,
                    stringResource(
                        when (type) {
                            NoteType.LIST -> Res.string.empty_hidden_lists_title
                            NoteType.DOCUMENT -> Res.string.empty_hidden_documents_title
                            NoteType.NOTE -> Res.string.empty_hidden_notes_title
                        }
                    ),
                    stringResource(Res.string.desktop_empty_hidden_notes_message),
                )
            screen == Screen.Overview && type == NoteType.DOCUMENT ->
                Triple(
                    NotesIcons.Document,
                    stringResource(Res.string.empty_documents_title),
                    stringResource(Res.string.desktop_empty_documents_message),
                )
            screen == Screen.Overview && type == NoteType.LIST ->
                Triple(
                    NotesIcons.Checkbox,
                    stringResource(Res.string.empty_lists_title),
                    stringResource(Res.string.empty_lists_message),
                )
            screen == Screen.Overview ->
                Triple(
                    NotesIcons.Notebook,
                    stringResource(Res.string.empty_notes_title),
                    stringResource(Res.string.empty_notes_message),
                )
            screen is Screen.LabelNotes ->
                Triple(NotesIcons.Label, stringResource(Res.string.empty_label_title), null)
            screen == Screen.Archived ->
                Triple(NotesIcons.Archive, stringResource(Res.string.empty_archived_title), null)
            screen == Screen.Reminders ->
                Triple(
                    NotesIcons.Notifications,
                    stringResource(Res.string.empty_reminders_title),
                    null,
                )
            else ->
                Triple(
                    NotesIcons.Delete,
                    stringResource(Res.string.empty_deleted_title),
                    stringResource(Res.string.empty_deleted_message),
                )
        }
    ArdoiseEmptyState(
        icon = icon,
        title = title,
        description = message,
        modifier = Modifier.padding(top = ArdoiseDimens.space10),
    )
}
