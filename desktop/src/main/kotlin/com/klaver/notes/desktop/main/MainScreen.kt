package com.klaver.notes.desktop.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseBarAction
import com.klaver.notes.desktop.ardoise.ArdoiseChip
import com.klaver.notes.desktop.ardoise.ArdoiseConfirmationDialog
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseEmptyState
import com.klaver.notes.desktop.ardoise.ArdoiseFab
import com.klaver.notes.desktop.ardoise.ArdoiseIconButton
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseOverflowMenu
import com.klaver.notes.desktop.ardoise.ArdoisePillShape
import com.klaver.notes.desktop.ardoise.ArdoiseSearchField
import com.klaver.notes.desktop.ardoise.ArdoiseSegmentedControl
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseTopAppBar
import com.klaver.notes.desktop.ardoise.ArdoiseTopBarNavigation
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.backup.ExportNotesDialog
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.reminders.reminderEntries
import com.klaver.notes.desktop.reminders.reminderRows
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.all
import com.klaver.notes.desktop.resources.app_title
import com.klaver.notes.desktop.resources.archived
import com.klaver.notes.desktop.resources.archived_chip
import com.klaver.notes.desktop.resources.color
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_forever_consequence
import com.klaver.notes.desktop.resources.delete_notes_forever_title
import com.klaver.notes.desktop.resources.deleted
import com.klaver.notes.desktop.resources.deleted_chip
import com.klaver.notes.desktop.resources.desktop_empty_hidden_notes_message
import com.klaver.notes.desktop.resources.edit_labels
import com.klaver.notes.desktop.resources.elapsed
import com.klaver.notes.desktop.resources.empty_archived_title
import com.klaver.notes.desktop.resources.empty_bin
import com.klaver.notes.desktop.resources.empty_bin_title
import com.klaver.notes.desktop.resources.empty_deleted_message
import com.klaver.notes.desktop.resources.empty_deleted_title
import com.klaver.notes.desktop.resources.empty_hidden_lists_title
import com.klaver.notes.desktop.resources.empty_hidden_notes_title
import com.klaver.notes.desktop.resources.empty_label_title
import com.klaver.notes.desktop.resources.empty_lists_message
import com.klaver.notes.desktop.resources.empty_lists_title
import com.klaver.notes.desktop.resources.empty_notes_message
import com.klaver.notes.desktop.resources.empty_notes_title
import com.klaver.notes.desktop.resources.empty_reminders_title
import com.klaver.notes.desktop.resources.empty_search_title
import com.klaver.notes.desktop.resources.empty_unlabeled_title
import com.klaver.notes.desktop.resources.grid
import com.klaver.notes.desktop.resources.header_with_info
import com.klaver.notes.desktop.resources.hidden_notes
import com.klaver.notes.desktop.resources.list
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.move_notes_to_bin_title
import com.klaver.notes.desktop.resources.move_to_bin_consequence
import com.klaver.notes.desktop.resources.new_list
import com.klaver.notes.desktop.resources.new_note
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.others
import com.klaver.notes.desktop.resources.pinned
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.search
import com.klaver.notes.desktop.resources.search_hidden_notes
import com.klaver.notes.desktop.resources.search_lists
import com.klaver.notes.desktop.resources.search_notes
import com.klaver.notes.desktop.resources.settings
import com.klaver.notes.desktop.resources.sort_a_z
import com.klaver.notes.desktop.resources.sort_by
import com.klaver.notes.desktop.resources.sort_creation_date
import com.klaver.notes.desktop.resources.sort_info_color
import com.klaver.notes.desktop.resources.sort_info_creation_date
import com.klaver.notes.desktop.resources.sort_info_modified_date
import com.klaver.notes.desktop.resources.sort_info_title
import com.klaver.notes.desktop.resources.sort_modified_date
import com.klaver.notes.desktop.resources.sort_newest_first
import com.klaver.notes.desktop.resources.sort_oldest_first
import com.klaver.notes.desktop.resources.sort_palette_order
import com.klaver.notes.desktop.resources.sort_reverse_order
import com.klaver.notes.desktop.resources.sort_z_a
import com.klaver.notes.desktop.resources.title
import com.klaver.notes.desktop.resources.unlabeled
import com.klaver.notes.desktop.resources.upcoming
import com.klaver.notes.desktop.resources.view_and_sort
import com.klaver.notes.desktop.settings.LocalBackups
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Tags for the tests. */
const val SEARCH_FIELD_TAG = "search-field"
const val NOTES_LIST_TAG = "notes-list"
const val SELECTION_BAR_TAG = "selection-bar"
const val NEW_NOTE_TAG = "new-note"
const val VIEW_MENU_TAG = "view-menu"
const val CHIP_TAG = "chip-"
const val FOLDER_CHIP_TAG = "folder-chip-"
const val HIDDEN_FOLDER_CHIP_TAG = "hidden-folder-chip-"
const val HIDDEN_NOTES_BAR_TAG = "hidden-notes-bar"
const val REMINDER_FILTER_TAG = "reminder-filter"

/** How often the screen of the reminders looks at the time again (what is due, what is past). */
private const val REMINDERS_REFRESH_MILLIS = 30_000L

/**
 * A screen of notes: the root screens (overview, a label, the notes without label: large title,
 * search bar, Notes / Lists tabs, chips) or the archived notes and the bin (bar with "Back"), as
 * the screens of Notes Android. Selecting notes puts the selection bar in place of the search bar
 * or of the bar of the screen.
 */
@Composable
fun NotesScreen(
    model: MainModel,
    thumbnails: Thumbnails?,
    searchFocus: FocusRequester,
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
    val title = rememberCollapsingTitle()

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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().nestedScroll(title.connection)) {
            if (screen.isRoot) {
                ContentWidth(display.view) {
                    CollapsingTitle(title, stringResource(Res.string.app_title))
                }
                ContentWidth(display.view) {
                    if (selection.isNotEmpty()) {
                        SelectionBar(
                            selection.size,
                            context,
                            selectedPinned(model, selection),
                            actions,
                        )
                    } else {
                        SearchBar(model, keyword, searchFocus)
                    }
                }
            } else if (selection.isNotEmpty()) {
                SelectionBar(
                    selection.size,
                    context,
                    selectedPinned(model, selection),
                    actions,
                    hidden = hiddenScreen,
                )
            } else if (hiddenScreen) {
                HiddenNotesBar(screen as Screen.HiddenNotes, model, onEmptyBin = model::askEmptyBin)
                ContentWidth(display.view) { SearchBar(model, keyword, searchFocus, menu = false) }
            } else {
                SecondaryBar(screen, model, onEmptyBin = model::askEmptyBin)
            }
            NotesList(
                model = model,
                screen = screen,
                notes = notes,
                display = display,
                selection = selection,
                keyword = if (searching) keyword.trim() else "",
                searching = searching,
                thumbnails = thumbnails,
            )
        }
        if (model.hasNewNote(screen) && selection.isEmpty()) {
            val type = model.fabType()
            ArdoiseFab(
                icon = if (type == NoteType.LIST) NotesIcons.Checkbox else NotesIcons.Edit,
                label =
                    stringResource(
                        if (type == NoteType.LIST) Res.string.new_list else Res.string.new_note
                    ),
                onClick = { model.newNote(type) },
                extended = true,
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(ArdoiseDimens.space4)
                        .testTag(NEW_NOTE_TAG),
            )
        }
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
        searching && screen != Screen.Overview && screen != Screen.Unlabeled -> NoteFolder.NOTES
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
                confirmLabel = stringResource(Res.string.delete),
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

// --- Header ---

/**
 * The large title of the root screens, folded while the notes scroll down and unfolded at their top
 * (as the large title of Android, which follows the scroll of the list).
 */
private class CollapsingTitle {
    var offset by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(0f)

    val connection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero
                val new = (offset - available.y).coerceAtMost(height)
                val consumed = new - offset
                offset = new
                return Offset(0f, -consumed)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y <= 0f) return Offset.Zero
                val new = (offset - available.y).coerceAtLeast(0f)
                val used = offset - new
                offset = new
                return Offset(0f, used)
            }
        }
}

@Composable private fun rememberCollapsingTitle() = remember { CollapsingTitle() }

@Composable
private fun CollapsingTitle(state: CollapsingTitle, text: String) {
    Text(
        text = text,
        style = ArdoiseTheme.textStyles.largeTitle,
        color = ArdoiseTheme.colors.ink,
        maxLines = 1,
        modifier =
            Modifier.fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    state.height = placeable.height.toFloat()
                    val offset = state.offset.toInt().coerceIn(0, placeable.height)
                    layout(placeable.width, placeable.height - offset) {
                        placeable.place(0, -offset)
                    }
                }
                .padding(top = ArdoiseDimens.space4, bottom = ArdoiseDimens.space3)
                .semantics { heading() },
    )
}

/** The width of the notes and of their header: one reading column, or the cards side by side. */
@Composable
private fun ContentWidth(view: NotesView, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier =
                Modifier.widthIn(max = maxContentWidth(view))
                    .padding(horizontal = ArdoiseDimens.space4)
        ) {
            content()
        }
    }
}

private fun maxContentWidth(view: NotesView) =
    if (view == NotesView.LIST) ArdoiseDimens.readingMaxWidth + ArdoiseDimens.space4 * 2
    else GRID_MAX_WIDTH

/**
 * The search bar of the root screens (pill): the search field, "View and sort" and the menu of the
 * other screens (labels, archived notes, bin, devices). Also the search of the hidden notes,
 * without the [menu].
 */
@Composable
private fun SearchBar(
    model: MainModel,
    keyword: String,
    focus: FocusRequester,
    menu: Boolean = true,
) {
    val screen by model.screen.collectAsState()
    val type by model.overviewType.collectAsState()
    val focusManager = LocalFocusManager.current
    val placeholder =
        when {
            screen is Screen.HiddenNotes -> stringResource(Res.string.search_hidden_notes)
            screen != Screen.Overview -> stringResource(Res.string.search)
            type == NoteType.LIST -> stringResource(Res.string.search_lists)
            else -> stringResource(Res.string.search_notes)
        }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .height(ArdoiseDimens.topBar)
                .clip(ArdoisePillShape)
                .background(ArdoiseTheme.colors.surfaceHigh)
                .padding(end = ArdoiseDimens.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArdoiseSearchField(
            query = keyword,
            onQueryChange = model::setKeyword,
            placeholder = placeholder,
            modifier =
                Modifier.weight(1f)
                    .focusRequester(focus)
                    .testTag(SEARCH_FIELD_TAG)
                    .onPreviewKeyEvent { event ->
                        // Échap : vide la recherche, puis rend la main à la liste
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            if (keyword.isNotEmpty()) model.setKeyword("")
                            else focusManager.clearFocus()
                            true
                        } else false
                    },
        )
        ViewMenu(model)
        if (menu) ArdoiseOverflowMenu(mainMenu(model))
    }
}

/**
 * The menu ⋮ of the search bar: the screens of the rare functions, as Android ("Devices" is in the
 * settings, as Android).
 */
@Composable
private fun mainMenu(model: MainModel): List<List<ArdoiseMenuItem>> {
    val labels = stringResource(Res.string.edit_labels)
    val archived = stringResource(Res.string.archived)
    val deleted = stringResource(Res.string.deleted)
    val hidden = stringResource(Res.string.hidden_notes)
    val settings = stringResource(Res.string.settings)
    return listOf(
            buildList {
                add(ArdoiseMenuItem(labels, { model.open(Screen.Labels) }, NotesIcons.Label))
                add(ArdoiseMenuItem(archived, { model.open(Screen.Archived) }, NotesIcons.Archive))
                add(ArdoiseMenuItem(deleted, { model.open(Screen.Deleted) }, NotesIcons.Delete))
                if (DesktopFeatures.hiddenNotes) {
                    add(
                        ArdoiseMenuItem(
                            hidden,
                            // Always there, whether there are hidden notes or not (as Android)
                            model::openHiddenNotes,
                            NotesIcons.VisibilityOff,
                        )
                    )
                }
            },
            buildList {
                if (DesktopFeatures.settings) {
                    add(
                        ArdoiseMenuItem(
                            settings,
                            { model.open(Screen.Settings) },
                            NotesIcons.Settings,
                        )
                    )
                }
            },
        )
        .filter { it.isNotEmpty() }
}

/**
 * "View and sort", as Android: list or grid, the criterion of the sort, then its direction (whose
 * words depend on the criterion).
 */
@Composable
private fun ViewMenu(model: MainModel) {
    val display by model.display.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val sort = display.sort
    val items =
        listOf(
            listOf(
                ArdoiseMenuItem(
                    stringResource(Res.string.list),
                    { model.setView(NotesView.LIST) },
                    checked = display.view == NotesView.LIST,
                ),
                ArdoiseMenuItem(
                    stringResource(Res.string.grid),
                    { model.setView(NotesView.GRID) },
                    checked = display.view == NotesView.GRID,
                ),
            ),
            listOf(ArdoiseMenuItem.header(stringResource(Res.string.sort_by))) +
                SORT_MENU_ORDER.map { by ->
                    ArdoiseMenuItem(
                        stringResource(by.label()),
                        { model.setSort(NoteSort(by, by.defaultDirection())) },
                        checked = by == sort.by,
                    )
                },
            sort.by.directionLabels().map { (direction, label) ->
                ArdoiseMenuItem(
                    stringResource(label),
                    { model.setSort(sort.copy(direction = direction)) },
                    checked = direction == sort.direction,
                )
            },
        )
    Box {
        ArdoiseIconButton(
            ArdoiseIcons.Sort,
            stringResource(Res.string.view_and_sort),
            { expanded = true },
            modifier = Modifier.testTag(VIEW_MENU_TAG),
        )
        ArdoiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groups = items,
        )
    }
}

/** Criteria in the order of the menu of Android: the dates first, then title and colour. */
private val SORT_MENU_ORDER =
    listOf(NoteSortBy.MODIFIED_DATE, NoteSortBy.CREATION_DATE, NoteSortBy.TITLE, NoteSortBy.COLOR)

private fun NoteSortBy.label(): StringResource =
    when (this) {
        NoteSortBy.TITLE -> Res.string.title
        NoteSortBy.CREATION_DATE -> Res.string.sort_creation_date
        NoteSortBy.MODIFIED_DATE -> Res.string.sort_modified_date
        NoteSortBy.COLOR -> Res.string.color
    }

private fun NoteSortBy.info(): StringResource =
    when (this) {
        NoteSortBy.TITLE -> Res.string.sort_info_title
        NoteSortBy.CREATION_DATE -> Res.string.sort_info_creation_date
        NoteSortBy.MODIFIED_DATE -> Res.string.sort_info_modified_date
        NoteSortBy.COLOR -> Res.string.sort_info_color
    }

/** Newest first for the dates, A → Z otherwise, as Android. */
private fun NoteSortBy.defaultDirection(): SortDirection =
    when (this) {
        NoteSortBy.CREATION_DATE,
        NoteSortBy.MODIFIED_DATE -> SortDirection.DESC
        NoteSortBy.TITLE,
        NoteSortBy.COLOR -> SortDirection.ASC
    }

private fun NoteSortBy.directionLabels(): List<Pair<SortDirection, StringResource>> =
    when (this) {
        NoteSortBy.CREATION_DATE,
        NoteSortBy.MODIFIED_DATE ->
            listOf(
                SortDirection.DESC to Res.string.sort_newest_first,
                SortDirection.ASC to Res.string.sort_oldest_first,
            )
        NoteSortBy.TITLE ->
            listOf(
                SortDirection.ASC to Res.string.sort_a_z,
                SortDirection.DESC to Res.string.sort_z_a,
            )
        NoteSortBy.COLOR ->
            listOf(
                SortDirection.ASC to Res.string.sort_palette_order,
                SortDirection.DESC to Res.string.sort_reverse_order,
            )
    }

/** The bar of the archived notes and of the bin ("Empty bin…" in its menu). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecondaryBar(screen: Screen, model: MainModel, onEmptyBin: () -> Unit) {
    val title =
        when (screen) {
            Screen.Archived -> stringResource(Res.string.archived)
            Screen.Deleted -> stringResource(Res.string.deleted)
            else -> ""
        }
    val searchLabel = stringResource(Res.string.search)
    val folder = if (screen == Screen.Deleted) NoteFolder.DELETED else NoteFolder.ARCHIVED
    ArdoiseTopAppBar(
        title = title,
        navigation = ArdoiseTopBarNavigation.Back,
        onNavigate = { model.back() },
        actions =
            listOf(
                ArdoiseBarAction(ArdoiseIcons.Search, searchLabel, { model.startSearch(folder) })
            ),
        menu =
            if (screen == Screen.Deleted) {
                listOf(
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.empty_bin),
                            onEmptyBin,
                            NotesIcons.DeleteAll,
                            destructive = true,
                        )
                    )
                )
            } else emptyList(),
    )
}

/**
 * The bar of the hidden notes (sous-étape 13): "Back" (which locks them again), their title, and
 * "Empty bin…" in their bin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HiddenNotesBar(screen: Screen.HiddenNotes, model: MainModel, onEmptyBin: () -> Unit) {
    ArdoiseTopAppBar(
        title = stringResource(Res.string.hidden_notes),
        navigation = ArdoiseTopBarNavigation.Back,
        onNavigate = { model.back() },
        menu =
            if (screen.folder == NoteFolder.DELETED) {
                listOf(
                    listOf(
                        ArdoiseMenuItem(
                            stringResource(Res.string.empty_bin),
                            onEmptyBin,
                            NotesIcons.DeleteAll,
                            destructive = true,
                        )
                    )
                )
            } else emptyList(),
        modifier = Modifier.testTag(HIDDEN_NOTES_BAR_TAG),
    )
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
    val gridState = rememberLazyStaggeredGridState()
    val selectionActive = selection.isNotEmpty()
    val keyboard = LocalWindowInfo.current
    // A new screen, tab or search starts at the top
    val overviewType by model.overviewType.collectAsState()
    val hiddenType by model.hiddenType.collectAsState()
    val type = if (screen is Screen.HiddenNotes) hiddenType else overviewType
    LaunchedEffect(screen, type, searching) { gridState.scrollToItem(0) }
    val othersInfo =
        if (screen == Screen.Overview && !searching) stringResource(display.sort.by.info())
        else null

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalStaggeredGrid(
            columns =
                if (display.view == NotesView.GRID) StaggeredGridCells.Adaptive(CARD_MIN_WIDTH)
                else StaggeredGridCells.Fixed(1),
            state = gridState,
            modifier =
                Modifier.widthIn(max = maxContentWidth(display.view))
                    .fillMaxSize()
                    .testTag(NOTES_LIST_TAG),
            contentPadding =
                PaddingValues(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = ArdoiseDimens.space3,
                    bottom = ArdoiseDimens.floatingBarClearance,
                ),
            verticalItemSpacing = ArdoiseDimens.space2,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            if (screen.isRoot) {
                item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
                    Filters(model, screen, searching)
                }
            } else if (screen is Screen.HiddenNotes) {
                item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
                    HiddenFilters(model, screen, searching)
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
                        is ListEntry.Header -> SectionHeader(entry.section, othersInfo)
                        is ListEntry.Card -> {
                            val stored = entry.note
                            NoteCard(
                                stored = stored,
                                options = display.cards,
                                sortBy = display.sort.by,
                                keyword = keyword,
                                selected = stored.id in selection,
                                selectionActive = selectionActive,
                                thumbnails = thumbnails,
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
    }
}

/**
 * Under the search bar: the Notes / Lists tabs and the chips of the labels (overview), or the
 * folders of the search.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(model: MainModel, screen: Screen, searching: Boolean) {
    val summary by model.overview.collectAsState()
    val labels by model.labels.collectAsState()
    val type by model.overviewType.collectAsState()
    val folder by model.searchFolder.collectAsState()
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        if (searching) {
            // Search of a label: its notes only, no folders to choose
            if (screen is Screen.LabelNotes) return@Column
            SearchFolders(model, folder)
            return@Column
        }
        if (screen == Screen.Overview) {
            val notesText = stringResource(Res.string.notes)
            val listsText = stringResource(Res.string.lists)
            ArdoiseSegmentedControl(
                options =
                    listOf(
                        tabText(notesText, summary.counts[NoteType.NOTE] ?: 0),
                        tabText(listsText, summary.counts[NoteType.LIST] ?: 0),
                    ),
                selectedIndex = if (type == NoteType.LIST) 1 else 0,
                onSelect = { model.selectType(if (it == 1) NoteType.LIST else NoteType.NOTE) },
                label = "$notesText / $listsText",
            )
        }
        val displayed = (screen as? Screen.LabelNotes)?.label
        val labelsOfTab = summary.labelsByType[type].orEmpty()
        val chips = labels.map { it.value }.filter { it == displayed || it in labelsOfTab }
        val showUnlabeled = screen == Screen.Unlabeled || summary.hasUnlabeled
        if (chips.isNotEmpty() || showUnlabeled || DesktopFeatures.reminders) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
                verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            ) {
                if (DesktopFeatures.reminders) {
                    ArdoiseChip(
                        text = stringResource(Res.string.reminders),
                        selected = screen == Screen.Reminders,
                        onClick = { model.showRoot(Screen.Reminders) },
                    )
                }
                chips.forEach { label ->
                    ArdoiseChip(
                        text = label,
                        selected = label == displayed,
                        onClick = { model.showRoot(Screen.LabelNotes(label)) },
                        modifier = Modifier.testTag(CHIP_TAG + label),
                    )
                }
                if (showUnlabeled) {
                    ArdoiseChip(
                        text = stringResource(Res.string.unlabeled),
                        selected = screen == Screen.Unlabeled,
                        onClick = { model.showRoot(Screen.Unlabeled) },
                    )
                }
            }
        }
        if (screen == Screen.Reminders) {
            // Below the chip "Reminders", which names the screen, as Android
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
                modifier = Modifier.testTag(REMINDER_FILTER_TAG),
            )
        }
    }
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
            val notesText = stringResource(Res.string.notes)
            val listsText = stringResource(Res.string.lists)
            ArdoiseSegmentedControl(
                options =
                    listOf(
                        tabText(notesText, summary.counts[NoteType.NOTE] ?: 0),
                        tabText(listsText, summary.counts[NoteType.LIST] ?: 0),
                    ),
                selectedIndex = if (type == NoteType.LIST) 1 else 0,
                onSelect = { model.selectType(if (it == 1) NoteType.LIST else NoteType.NOTE) },
                label = "$notesText / $listsText",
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

@Composable
private fun SectionHeader(section: NoteSection, othersInfo: String?) {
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
            NoteSection.PINNED -> NotesIcons.Pin
            NoteSection.OTHERS -> NotesIcons.Notebook
            NoteSection.ARCHIVED -> null
        }
    val color = ArdoiseTheme.colors.inkSecondary
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = ArdoiseDimens.space4,
                    end = ArdoiseDimens.space4,
                    top = HEADER_TOP,
                    bottom = ArdoiseDimens.space1,
                )
                .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(HEADER_ICON),
            )
            Spacer(Modifier.size(HEADER_ICON_GAP))
        }
        Text(text = text, style = ArdoiseTheme.textStyles.label, color = color)
    }
}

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
                        if (type == NoteType.LIST) Res.string.empty_hidden_lists_title
                        else Res.string.empty_hidden_notes_title
                    ),
                    stringResource(Res.string.desktop_empty_hidden_notes_message),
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
            screen == Screen.Unlabeled ->
                Triple(NotesIcons.LabelOff, stringResource(Res.string.empty_unlabeled_title), null)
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

/** The narrowest card of the grid: as many columns as the window has room for. */
private val CARD_MIN_WIDTH = 240.dp

/** The cards don't spread beyond this width, on a very wide window. */
private val GRID_MAX_WIDTH = 1440.dp

// Section header of Notes Android (recycler_header.xml, HeaderVH)
private val HEADER_TOP = 14.dp
private val HEADER_ICON = 16.dp
private val HEADER_ICON_GAP = 6.dp
