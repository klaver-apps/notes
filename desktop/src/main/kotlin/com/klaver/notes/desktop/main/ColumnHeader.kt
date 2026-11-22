package com.klaver.notes.desktop.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.klaver.notes.desktop.ardoise.ArdoiseButton
import com.klaver.notes.desktop.ardoise.ArdoiseButtonVariant
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseDropdownMenu
import com.klaver.notes.desktop.ardoise.ArdoiseIconSegment
import com.klaver.notes.desktop.ardoise.ArdoiseIconSegmented
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseMenuItem
import com.klaver.notes.desktop.ardoise.ArdoiseSearchBox
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.ArdoiseToolButton
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.editor.shortcut
import com.klaver.notes.desktop.editor.withShortcut
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.archived_chip
import com.klaver.notes.desktop.resources.color
import com.klaver.notes.desktop.resources.deleted_chip
import com.klaver.notes.desktop.resources.desktop_import_documents
import com.klaver.notes.desktop.resources.desktop_import_documents_title
import com.klaver.notes.desktop.resources.desktop_view_mode
import com.klaver.notes.desktop.resources.documents
import com.klaver.notes.desktop.resources.empty_bin
import com.klaver.notes.desktop.resources.grid
import com.klaver.notes.desktop.resources.hidden_notes
import com.klaver.notes.desktop.resources.list
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.new_list
import com.klaver.notes.desktop.resources.new_note
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.search
import com.klaver.notes.desktop.resources.search_documents
import com.klaver.notes.desktop.resources.search_hidden_notes
import com.klaver.notes.desktop.resources.search_lists
import com.klaver.notes.desktop.resources.search_notes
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
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The header of the column of the notes (nouveau design, sous-étape 05, maquette `.list`): the name
 * of the screen and its own button (or "New note"), then the search, the grid / list switch and the
 * sort. The same on every screen of notes; the selection bar takes the place of the second line.
 */

/** The width of the notes and of their header: one reading column, or the cards side by side. */
@Composable
internal fun ContentWidth(view: NotesView, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier =
                Modifier.widthIn(max = maxContentWidth(view))
                    .fillMaxWidth()
                    .padding(horizontal = ArdoiseDimens.space4)
        ) {
            content()
        }
    }
}

internal fun maxContentWidth(view: NotesView) =
    if (view == NotesView.LIST) ArdoiseDimens.readingMaxWidth + ArdoiseDimens.space4 * 2
    else GRID_MAX_WIDTH

/** The cards don't spread beyond this width, on a very wide window. */
internal val GRID_MAX_WIDTH = ArdoiseDimens.readingMaxWidth * 2 + ArdoiseDimens.space4 * 2

/**
 * The header: [title] and the button of the screen on the first line; on the second, [selectionBar]
 * when notes are selected, else the search, the grid / list switch and the sort.
 *
 * @param onSearch asks the window to give the focus to the search field once it is shown
 * @param selectionBar the selection bar, `null` when no note is selected
 */
@Composable
internal fun ColumnHeader(
    model: MainModel,
    screen: Screen,
    keyword: String,
    searchFocus: FocusRequester,
    onSearch: () -> Unit,
    onEmptyBin: () -> Unit,
    selectionBar: (@Composable () -> Unit)?,
) {
    val display by model.display.collectAsState()
    val overviewType by model.overviewType.collectAsState()
    ContentWidth(display.view) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(top = ArdoiseDimens.space4, bottom = ArdoiseDimens.space3)
                    .then(
                        if (screen is Screen.HiddenNotes) Modifier.testTag(HIDDEN_NOTES_BAR_TAG)
                        else Modifier
                    ),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = ArdoiseDimens.controlMd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            ) {
                Text(
                    text = screenTitle(screen, overviewType),
                    style = ArdoiseTheme.textStyles.title,
                    color = ArdoiseTheme.colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (selectionBar == null) ScreenButton(model, screen, onEmptyBin)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            ) {
                if (selectionBar != null) {
                    selectionBar()
                } else {
                    SearchLine(model, screen, keyword, searchFocus, onSearch)
                }
            }
        }
    }
}

/**
 * The name of a screen of notes, as its row of the menu: the notes, the lists, a label, the
 * reminders, the archived notes, the bin, the hidden notes.
 */
@Composable
internal fun screenTitle(screen: Screen, overviewType: NoteType): String =
    when (screen) {
        is Screen.LabelNotes -> screen.label
        Screen.Reminders -> stringResource(Res.string.reminders)
        Screen.Archived -> stringResource(Res.string.archived_chip)
        Screen.Deleted -> stringResource(Res.string.deleted_chip)
        is Screen.HiddenNotes -> stringResource(Res.string.hidden_notes)
        else ->
            stringResource(
                when (overviewType) {
                    NoteType.LIST -> Res.string.lists
                    NoteType.DOCUMENT -> Res.string.documents
                    NoteType.NOTE -> Res.string.notes
                }
            )
    }

/**
 * The button of the screen, at the right of its name: "New note" (or "New list") where one is
 * created, "Empty bin…" in the bin; none in the archived notes.
 */
@Composable
private fun ScreenButton(model: MainModel, screen: Screen, onEmptyBin: () -> Unit) {
    // The type of the new note follows the tab of the overview or of the hidden notes
    val overviewType by model.overviewType.collectAsState()
    val hiddenType by model.hiddenType.collectAsState()
    if (model.hasNewNote(screen)) {
        // As MainModel.fabType
        val type =
            when (screen) {
                Screen.Overview -> overviewType
                Screen.HiddenNotes() -> hiddenType
                else -> NoteType.NOTE
            }
        // The computer doesn't scan (D23): the documents are imported (design P1)
        if (type == NoteType.DOCUMENT) {
            ImportButton(model)
            return
        }
        val label =
            stringResource(if (type == NoteType.LIST) Res.string.new_list else Res.string.new_note)
        ArdoiseButton(
            text = label,
            tooltip = withShortcut(label, shortcut("N")),
            onClick = { model.newNote(type) },
            icon = if (type == NoteType.LIST) NotesIcons.Checkbox else NotesIcons.Edit,
            compact = true,
            modifier = Modifier.testTag(NEW_NOTE_TAG),
        )
    } else if (screen == Screen.Deleted || screen == Screen.HiddenNotes(NoteFolder.DELETED)) {
        ArdoiseButton(
            text = stringResource(Res.string.empty_bin),
            onClick = onEmptyBin,
            variant = ArdoiseButtonVariant.Danger,
            icon = NotesIcons.DeleteAll,
            compact = true,
            modifier = Modifier.testTag(EMPTY_BIN_TAG),
        )
    }
}

/**
 * "Import…" of the screens of the documents (design P1, P4): the file dialog of the system, then a
 * new document of the files chosen ([MainModel.importDocument]). Ctrl+N asks it too
 * ([MainModel.importRequests]).
 */
@Composable
private fun ImportButton(model: MainModel) {
    val picker = LocalFilePicker.current
    val scope = rememberCoroutineScope()
    val importing by model.importing.collectAsState()
    val label = stringResource(Res.string.desktop_import_documents)
    val title = stringResource(Res.string.desktop_import_documents_title)
    val choose: () -> Unit = {
        scope.launch {
            val files = picker.openFiles(title, PickKind.DOCUMENTS)
            if (files.isNotEmpty()) model.importDocument(files)
        }
    }
    LaunchedEffect(model) { model.importRequests.collect { choose() } }
    ArdoiseButton(
        text = label,
        tooltip = withShortcut(label, shortcut("N")),
        onClick = choose,
        icon = ArdoiseIcons.Upload,
        loading = importing > 0,
        compact = true,
        modifier = Modifier.testTag(IMPORT_DOCUMENTS_TAG),
    )
}

/** Tag of "Import…" of the screens of the documents, for the tests. */
const val IMPORT_DOCUMENTS_TAG = "import-documents"

/** The search field, the grid / list switch and the sort. */
@Composable
private fun RowScope.SearchLine(
    model: MainModel,
    screen: Screen,
    keyword: String,
    searchFocus: FocusRequester,
    onSearch: () -> Unit,
) {
    val type by model.overviewType.collectAsState()
    val focusManager = LocalFocusManager.current
    val placeholder =
        when {
            screen is Screen.HiddenNotes -> stringResource(Res.string.search_hidden_notes)
            screen != Screen.Overview -> stringResource(Res.string.search)
            type == NoteType.LIST -> stringResource(Res.string.search_lists)
            type == NoteType.DOCUMENT -> stringResource(Res.string.search_documents)
            else -> stringResource(Res.string.search_notes)
        }
    // The archived notes and the bin have no search of their own: typing in the field starts the
    // search of their folder, in the overview
    val folder = if (screen == Screen.Deleted) NoteFolder.DELETED else NoteFolder.ARCHIVED
    val searchHere = screen.hasSearch
    ArdoiseSearchBox(
        query = if (searchHere) keyword else "",
        onQueryChange = { text ->
            if (!searchHere) {
                model.startSearch(folder)
                onSearch()
            }
            model.setKeyword(text)
        },
        placeholder = placeholder,
        modifier =
            Modifier.weight(1f)
                .focusRequester(searchFocus)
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
    ViewSwitch(model)
    SortMenu(model)
}

/** Tags for the tests. */
const val EMPTY_BIN_TAG = "empty-bin"

/** Grid or list (`.seg`): writes the display options, as the old menu did. */
@Composable
private fun ViewSwitch(model: MainModel) {
    val display by model.display.collectAsState()
    ArdoiseIconSegmented(
        segments =
            listOf(
                ArdoiseIconSegment(ArdoiseIcons.GridView, stringResource(Res.string.grid)),
                ArdoiseIconSegment(ArdoiseIcons.ViewAgenda, stringResource(Res.string.list)),
            ),
        selectedIndex = if (display.view == NotesView.GRID) 0 else 1,
        onSelect = { model.setView(if (it == 0) NotesView.GRID else NotesView.LIST) },
        label = stringResource(Res.string.desktop_view_mode),
        modifier = Modifier.testTag(VIEW_SWITCH_TAG),
    )
}

/** Tag of the grid / list switch, for the tests. */
const val VIEW_SWITCH_TAG = "view-switch"

/**
 * The sort, as Android's "View and sort" without its view: the criterion of the sort, then its
 * direction (whose words depend on the criterion).
 */
@Composable
private fun SortMenu(model: MainModel) {
    val display by model.display.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val sort = display.sort
    val items =
        listOf(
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
        ArdoiseToolButton(
            ArdoiseIcons.Sort,
            stringResource(Res.string.sort_by),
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

/** What the header of "Others" says of the sort ("by title"). */
internal fun NoteSortBy.info(): StringResource =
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
