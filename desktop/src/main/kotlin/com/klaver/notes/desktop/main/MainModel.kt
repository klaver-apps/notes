package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.LabelFilter
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.data.StoredLabel
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.EditorEvent
import com.klaver.notes.desktop.editor.EditorStore
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.sql.SQLException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the main window shows. The root screens (overview, a label, the notes without label) have
 * the search bar and the filter chips, as the root screens of Notes Android; the others are
 * secondary screens with a bar and "Back".
 */
sealed interface Screen {
    /** The notes overview: the notes or the lists ([MainModel.overviewType]). */
    data object Overview : Screen

    /** The notes and the archived notes of a label (chip of the label). */
    data class LabelNotes(val label: String) : Screen

    /** The notes without label. */
    data object Unlabeled : Screen

    data object Archived : Screen

    data object Deleted : Screen

    /** Management of the labels: create, rename, delete, order. */
    data object Labels : Screen

    /** The paired devices (sous-étape 05). */
    data object Devices : Screen

    /**
     * A note in the editor (sous-étape 10), [id] `null` for a new note that is not saved yet
     * ([draft] is then the new note, else the note as it was when it was opened). [session] keeps
     * the identity of a new note once it is created, for when the editor is shown again (back from
     * a note opened by a link).
     */
    data class Editor(
        val id: String?,
        val draft: Note,
        val session: EditorSession = EditorSession(id),
    ) : Screen

    /** Reserved for the sous-étape 17: hidden until [DesktopFeatures.reminders]. */
    data object Reminders : Screen

    /** Reserved for the sous-étape 13: hidden until [DesktopFeatures.hiddenNotes]. */
    data object HiddenNotes : Screen

    /** Reserved for the sous-étape 14: hidden until [DesktopFeatures.settings]. */
    data object Settings : Screen

    /** Whether this screen has the search bar and the chips (root screen). */
    val isRoot: Boolean
        get() = this == Overview || this is LabelNotes || this == Unlabeled || this == Reminders
}

/**
 * The places of the navigation kept for the next sous-étapes: each one turns its flag on once its
 * screen exists (menu entry or chip shown).
 */
object DesktopFeatures {
    /** Chip "Reminders" and the reminder of the cards (sous-étape 17). */
    const val reminders = false

    /** Entry "Hidden notes" of the menu and action "Hide" of the selection (sous-étape 13). */
    const val hiddenNotes = false

    /** Entry "Settings" of the menu (sous-étape 14). */
    const val settings = false
}

/** How the notes are laid out: one column, or cards side by side. */
enum class NotesView {
    LIST,
    GRID,
}

/**
 * What the cards show, with the defaults of Notes Android (`NotesPreferences`). The settings
 * (sous-étape 14) will change them.
 *
 * @property textSize the size of the title, in sp; the text is 2sp smaller, the metadata 4sp
 * @property maxItems items of a list shown in its card
 * @property maxLines lines of the text of a note shown in its card
 */
data class CardOptions(
    val textSize: Float = 16f,
    val maxItems: Int = 4,
    val maxLines: Int = 8,
    val maxTitleLines: Int = 1,
    val hideLabels: Boolean = false,
    val hideImages: Boolean = false,
    val showDate: Boolean = false,
)

/** The options of the "View and sort" menu, and those of the cards. */
data class DisplayOptions(
    val view: NotesView = NotesView.GRID,
    val sort: NoteSort = NoteSort(),
    val cards: CardOptions = CardOptions(),
)

/** What the notes of the overview say about the labels and the tabs. */
data class OverviewSummary(
    /** Notes of each type, shown in the tabs. */
    val counts: Map<NoteType, Int> = emptyMap(),
    /** The labels of the notes of each type: the chips of each tab. */
    val labelsByType: Map<NoteType, Set<String>> = emptyMap(),
    /** Notes of each label (the notes of the folder Notes), shown by the management. */
    val labelCounts: Map<String, Int> = emptyMap(),
    /** Whether some notes have no label while others have one. */
    val hasUnlabeled: Boolean = false,
)

/**
 * A message of the snackbar, with "Undo" when [undo] is given; [argument] for the messages that
 * name something (a label).
 */
data class Feedback(
    val kind: FeedbackKind,
    val count: Int = 0,
    val argument: String = "",
    val undo: (suspend () -> Unit)?,
)

enum class FeedbackKind {
    ARCHIVED,
    MOVED_TO_BIN,
    RESTORED,
    DELETED_FOREVER,
    LABEL_EXISTS,
    /** A label taken from the note of the editor ([Feedback.argument]). */
    LABEL_REMOVED_FROM_NOTE,
    /** Text cut at [Feedback.count] characters in the editor. */
    TEXT_TRUNCATED,
    LINK_COPIED,
    CANT_OPEN_LINK,
    CANT_FIND_NOTE,
    /** An attachment saved elsewhere ("Save as…"): [Feedback.argument] is its file name. */
    FILE_SAVED,
    /** No application opens this file. */
    NO_APP_FOUND,
    /** The file of an attachment is still expected from another device. */
    ATTACHMENT_WAITING,
    /** The file of an attachment is not here, or can't be read. */
    CANT_LOAD_FILE,
    SOMETHING_WENT_WRONG,
}

/**
 * What the window keeps of an editor while it is in the back stack: the identity of its note once a
 * new note is created.
 */
class EditorSession(id: String?) {
    @Volatile var id: String? = id
}

/**
 * Writes that end even when the window closes (the last save of an editor, which is made as the
 * editor goes away): the app waits for them ([awaitAll]) before it closes its data.
 */
class PendingWrites {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)

    fun launch(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: IllegalStateException) {
                // The database closed meanwhile (the app stops)
                AppLog.warning("Écriture abandonnée : ${e.message}")
            } catch (e: SQLException) {
                AppLog.error("Écriture impossible", e)
            }
        }
    }

    /**
     * Waits for the writes launched, at most [timeoutMillis]; `false` if some are still running.
     */
    fun awaitAll(timeoutMillis: Long): Boolean = runBlocking {
        withTimeoutOrNull(timeoutMillis) { job.children.toList().joinAll() } != null
    }
}

/**
 * The state of the main window and what its actions do, as the view models of the main screen of
 * Notes Android (`MainActivity`, `NotesFragmentViewModel`, `NotesViewModel`). Lists come from the
 * observable reads of the database: a change made by the synchronisation shows at once.
 *
 * Every function is called on the thread of the interface; the database is read and written off it
 * (its `suspend` functions and flows).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainModel(
    private val database: NotesDatabase,
    private val scope: CoroutineScope,
    /** The clock of the dates of the notes (the editor dates its saves with it). */
    val clock: () -> Long = System::currentTimeMillis,
    initialScreen: Screen = Screen.Overview,
    /** The writes that outlive the window (see [PendingWrites]). */
    val writes: PendingWrites = PendingWrites(),
) {
    private val _backStack = MutableStateFlow(listOf(initialScreen))
    private val _screen = MutableStateFlow(initialScreen)

    /** The screens opened, the displayed one last. */
    val backStack: StateFlow<List<Screen>> = _backStack.asStateFlow()

    /** The displayed screen (the last of [backStack]), known at once after a change. */
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private fun setBackStack(stack: List<Screen>) {
        _backStack.value = stack
        _screen.value = stack.last()
    }

    /** The tab of the overview: notes or lists. */
    val overviewType = MutableStateFlow(NoteType.NOTE)

    /** The text of the search bar; the root screens show the results while it is not blank. */
    val keyword = MutableStateFlow("")

    /** The folder searched (chips of the search). */
    val searchFolder = MutableStateFlow(NoteFolder.NOTES)

    val display = MutableStateFlow(DisplayOptions())

    val labels: StateFlow<List<StoredLabel>> =
        database.observeLabels().stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The notes of the folder Notes (both types, not hidden), in the order of the sort. */
    private val activeNotes: StateFlow<List<StoredNote>?> =
        display
            .map { it.sort }
            .distinctUntilChanged()
            .flatMapLatest { sort -> database.observeNotes(NoteQuery(sort = sort)) }
            .stateIn(scope, SharingStarted.Eagerly, null)

    val overview: StateFlow<OverviewSummary> =
        activeNotes
            .map { notes -> notes.orEmpty().summary() }
            .stateIn(scope, SharingStarted.Eagerly, OverviewSummary())

    /** Whether the displayed list is the result of a search. */
    val searching: StateFlow<Boolean> =
        combine(screen, keyword) { screen, keyword -> screen.isRoot && keyword.isNotBlank() }
            .stateIn(scope, SharingStarted.Eagerly, false)

    /** The notes of the displayed screen, `null` while they are read. */
    val notes: StateFlow<List<StoredNote>?> =
        combine(screen, overviewType, keyword, searchFolder, display.map { it.sort }) {
                screen,
                type,
                keyword,
                folder,
                sort ->
                ListSource(screen, type, keyword.trim(), folder, sort)
            }
            .distinctUntilChanged()
            .flatMapLatest { source -> notesOf(source) }
            .stateIn(scope, SharingStarted.Eagerly, null)

    private data class ListSource(
        val screen: Screen,
        val type: NoteType,
        val keyword: String,
        val folder: NoteFolder,
        val sort: NoteSort,
    )

    private fun notesOf(source: ListSource): Flow<List<StoredNote>?> {
        val screen = source.screen
        val keyword = if (screen.isRoot) source.keyword else ""
        val sort = source.sort
        val query =
            when (screen) {
                Screen.Overview,
                Screen.Unlabeled ->
                    when {
                        keyword.isNotEmpty() ->
                            NoteQuery(
                                folders = setOf(source.folder),
                                keyword = keyword,
                                sort = sort,
                            )
                        screen == Screen.Overview ->
                            return activeNotes.map { notes ->
                                notes?.filter { it.note.type == source.type }
                            }
                        else -> NoteQuery(labels = LabelFilter.None, sort = sort)
                    }
                is Screen.LabelNotes ->
                    NoteQuery.ofLabel(screen.label, sort).copy(keyword = keyword)
                Screen.Archived -> NoteQuery(folders = setOf(NoteFolder.ARCHIVED), sort = sort)
                Screen.Deleted -> NoteQuery(folders = setOf(NoteFolder.DELETED), sort = sort)
                else -> return flowOf(emptyList())
            }
        return database.observeNotes(query)
    }

    // --- Navigation ---

    /** Opens a secondary screen above the displayed one. */
    fun open(screen: Screen) {
        clearSelection()
        val stack = _backStack.value
        if (stack.last() != screen) setBackStack(stack + screen)
    }

    /**
     * Shows a root screen in place of the displayed one (a chip), or the overview again if it is
     * already displayed (the chip touched again), as on Android.
     */
    fun showRoot(screen: Screen) {
        require(screen.isRoot)
        clearSelection()
        val target = if (_backStack.value.last() == screen) Screen.Overview else screen
        setBackStack(
            if (target == Screen.Overview) listOf(Screen.Overview)
            else listOf(Screen.Overview, target)
        )
    }

    /** Goes back to the previous screen; `false` if the displayed one is the overview. */
    fun back(): Boolean {
        val stack = _backStack.value
        if (stack.size <= 1) return false
        clearSelection()
        setBackStack(stack.dropLast(1))
        return true
    }

    fun selectType(type: NoteType) {
        if (type == overviewType.value) return
        clearSelection()
        overviewType.value = type
    }

    fun setKeyword(value: String) {
        if (value.isBlank() != keyword.value.isBlank()) clearSelection()
        keyword.value = value
    }

    fun setSearchFolder(folder: NoteFolder) {
        if (folder == searchFolder.value) return
        clearSelection()
        searchFolder.value = folder
    }

    /**
     * The search of [folder] (Ctrl+F on the archived notes or the bin): the search bar of the
     * overview, with this folder chosen.
     */
    fun startSearch(folder: NoteFolder = NoteFolder.NOTES) {
        val current = screen.value
        if (!current.isRoot) {
            clearSelection()
            setBackStack(listOf(Screen.Overview))
            searchFolder.value = folder
        } else if (keyword.value.isBlank()) {
            searchFolder.value = folder
        }
    }

    fun setView(view: NotesView) = display.update { it.copy(view = view) }

    fun setSort(sort: NoteSort) = display.update { it.copy(sort = sort) }

    // --- Selection ---

    private val _selection = MutableStateFlow<Set<String>>(emptySet())

    /** The identities of the selected notes, among those of the displayed list. */
    val selection: StateFlow<Set<String>> =
        combine(_selection, notes) { selected, notes ->
                if (selected.isEmpty()) selected
                else {
                    val shown = notes.orEmpty().mapTo(HashSet()) { it.id }
                    selected.filterTo(LinkedHashSet()) { it in shown }
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** The note a range of selection (Shift) starts from. */
    private var anchor: String? = null

    /** The selected notes, as they are now, in the order of the list. */
    fun selectedNotes(): List<StoredNote> {
        val ids = _selection.value
        return notes.value.orEmpty().filter { it.id in ids }
    }

    fun toggleSelection(id: String) {
        _selection.update { if (id in it) it - id else it + id }
        anchor = id
    }

    /** Selects the notes from the last one selected to [id] (Shift + click). */
    fun selectRange(id: String) {
        val list = notes.value.orEmpty()
        val from = list.indexOfFirst { it.id == anchor }
        val to = list.indexOfFirst { it.id == id }
        if (from < 0 || to < 0) {
            toggleSelection(id)
            return
        }
        val range = list.subList(minOf(from, to), maxOf(from, to) + 1).map { it.id }
        _selection.update { it + range }
    }

    fun selectAll() {
        _selection.value = notes.value.orEmpty().mapTo(LinkedHashSet()) { it.id }
    }

    fun clearSelection() {
        _selection.value = emptySet()
        anchor = null
    }

    // --- Actions on the selection ---

    private val _confirmation = MutableStateFlow<Confirmation?>(null)

    /** The question shown before an action that can't be undone, or that empties the bin. */
    val confirmation: StateFlow<Confirmation?> = _confirmation.asStateFlow()

    /**
     * Asks before deleting the selected notes (Delete key, "Delete"): to the bin, or for good in
     * the bin.
     */
    fun askDelete() {
        val count = selectedNotes().size
        if (count == 0) return
        val inBin = selectedNotes().all { it.note.folder == NoteFolder.DELETED }
        _confirmation.value =
            if (inBin) Confirmation.DeleteForever(count) else Confirmation.MoveToBin(count)
    }

    /** Asks before emptying the bin, if there is something in it. */
    fun askEmptyBin() {
        val count = binCount()
        if (count > 0) _confirmation.value = Confirmation.EmptyBin(count)
    }

    fun dismissConfirmation() {
        _confirmation.value = null
    }

    /** Does what the confirmation asked. */
    fun confirm() {
        when (_confirmation.value ?: return) {
            is Confirmation.MoveToBin -> moveToBin()
            is Confirmation.DeleteForever -> deleteForever()
            is Confirmation.EmptyBin -> emptyBin()
        }
        _confirmation.value = null
    }

    private val _feedback = MutableSharedFlow<Feedback>(extraBufferCapacity = FEEDBACK_BUFFER)

    /** The messages of the snackbar. */
    val feedback: SharedFlow<Feedback> = _feedback.asSharedFlow()

    /** Pins the selected notes, or unpins them if they all are (as Android). */
    fun togglePinned() {
        val notes = selectedNotes()
        if (notes.isEmpty()) return
        val pinned = notes.any { !it.note.pinned }
        clearSelection()
        scope.launch { database.updateNotes(notes.map { it.id }) { it.copy(pinned = pinned) } }
    }

    fun setColor(color: String) {
        val ids = selectedNotes().map { it.id }
        clearSelection()
        scope.launch { database.updateNotes(ids) { it.copy(color = color) } }
    }

    /**
     * Gives [label] to every selected note ([checked]), or takes it from them. The selection stays
     * (the labels dialog is open).
     */
    fun setLabelOfSelection(label: String, checked: Boolean) {
        val ids = selectedNotes().map { it.id }
        scope.launch {
            database.updateNotes(ids) { note ->
                when {
                    checked && label !in note.labels -> note.copy(labels = note.labels + label)
                    !checked && label in note.labels -> note.copy(labels = note.labels - label)
                    else -> note
                }
            }
        }
    }

    /** Creates [label] and gives it to the selected notes (labels dialog). */
    fun createLabelForSelection(label: String) {
        val value = label.trim()
        if (value.isEmpty()) return
        scope.launch {
            if (!database.addLabel(value)) {
                _feedback.emit(Feedback(FeedbackKind.LABEL_EXISTS, undo = null))
                return@launch
            }
            setLabelOfSelection(value, true)
        }
    }

    fun archive() = move(NoteFolder.ARCHIVED, FeedbackKind.ARCHIVED)

    /** Moves the selected notes to the bin (once confirmed by the interface). */
    fun moveToBin() = move(NoteFolder.DELETED, FeedbackKind.MOVED_TO_BIN)

    /** Gives the archived or deleted selected notes back to the notes. */
    fun restore() = move(NoteFolder.NOTES, FeedbackKind.RESTORED)

    /**
     * Moves the selected notes to [folder], with "Undo". As Android (`moveBaseNotes`), a note put
     * in the bin takes the date of now as date of modification; "Undo" gives each note back its
     * folder, and its date when the bin is involved.
     */
    private fun move(folder: NoteFolder, kind: FeedbackKind) {
        val before = selectedNotes()
        if (before.isEmpty()) return
        clearSelection()
        val now = clock()
        scope.launch {
            database.updateNotes(before.map { it.id }) { note ->
                if (folder == NoteFolder.DELETED) {
                    note.copy(folder = folder, modifiedTimestamp = now)
                } else note.copy(folder = folder)
            }
            val restoresDate =
                folder == NoteFolder.DELETED || before.any { it.note.folder == NoteFolder.DELETED }
            _feedback.emit(
                Feedback(kind, before.size) {
                    database.write {
                        before.forEach { old ->
                            updateNote(old.id) { note ->
                                if (restoresDate) {
                                    note.copy(
                                        folder = old.note.folder,
                                        modifiedTimestamp = old.note.modifiedTimestamp,
                                    )
                                } else note.copy(folder = old.note.folder)
                            }
                        }
                    }
                }
            )
        }
    }

    /** Deletes the selected notes for good (once confirmed by the interface), with "Undo". */
    fun deleteForever() {
        val ids = selectedNotes().map { it.id }
        if (ids.isEmpty()) return
        clearSelection()
        scope.launch {
            val deleted = database.deleteNotes(ids)
            _feedback.emit(
                Feedback(FeedbackKind.DELETED_FOREVER, deleted.size) {
                    database.restoreNotes(deleted)
                }
            )
        }
    }

    /** How many notes are in the bin (the question of "Empty bin"). */
    fun binCount(): Int = if (screen.value == Screen.Deleted) notes.value.orEmpty().size else 0

    /**
     * Deletes for good every note of the bin, but the hidden ones (once confirmed by the
     * interface). No "Undo", as Android.
     */
    fun emptyBin() {
        clearSelection()
        scope.launch {
            val ids =
                database
                    .read { notes(NoteQuery(folders = setOf(NoteFolder.DELETED))) }
                    .map { it.id }
            database.deleteNotes(ids)
        }
    }

    // --- Labels ---

    /** Adds a label; `false` (and a message) if it exists already. */
    suspend fun addLabel(value: String): Boolean {
        val label = value.trim()
        if (label.isEmpty()) return false
        val added = database.addLabel(label)
        if (!added) _feedback.emit(Feedback(FeedbackKind.LABEL_EXISTS, undo = null))
        return added
    }

    /** Renames a label, in its notes too; `false` (and a message) if the new text exists. */
    suspend fun renameLabel(oldValue: String, newValue: String): Boolean {
        val label = newValue.trim()
        if (label.isEmpty()) return false
        if (label == oldValue) return true
        val renamed = database.renameLabel(oldValue, label)
        if (!renamed) _feedback.emit(Feedback(FeedbackKind.LABEL_EXISTS, undo = null))
        else {
            // The label displayed follows its new name
            setBackStack(
                _backStack.value.map {
                    if (it is Screen.LabelNotes && it.label == oldValue) Screen.LabelNotes(label)
                    else it
                }
            )
        }
        return renamed
    }

    fun deleteLabel(value: String) {
        setBackStack(_backStack.value.filterNot { it is Screen.LabelNotes && it.label == value })
        scope.launch { database.deleteLabel(value) }
    }

    /** Moves a label by [offset] places in the order of the labels (-1: up). */
    fun moveLabel(value: String, offset: Int) {
        val values = labels.value.map { it.value }
        val from = values.indexOf(value)
        val to = (from + offset).coerceIn(0, values.lastIndex)
        if (from < 0 || from == to) return
        reorderLabels(values.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Puts the labels in the order of [values] (drag and drop), the first one first. */
    fun reorderLabels(values: List<String>) {
        if (values == labels.value.map { it.value }) return
        scope.launch { database.write { reorderLabels(values) } }
    }

    // --- Notes ---

    /**
     * Opens a new note of [type] in the editor: in a label, it has the label; nothing is saved
     * before it has some content.
     */
    fun newNote(type: NoteType) {
        val now = clock()
        val label = (screen.value as? Screen.LabelNotes)?.label
        val draft =
            Note(
                type = type,
                timestamp = now,
                modifiedTimestamp = now,
                labels = listOfNotNull(label),
            )
        open(Screen.Editor(null, draft))
    }

    fun openNote(note: StoredNote) = open(Screen.Editor(note.id, note.note))

    /**
     * Opens the note [id] in the editor, above the displayed screen (a link to a note); `false` if
     * there is no such note (or it is hidden: never opened by a link).
     */
    suspend fun openNote(id: String): Boolean {
        val stored = database.note(id)
        if (stored == null || stored.note.hidden) {
            _feedback.emit(Feedback(FeedbackKind.CANT_FIND_NOTE, undo = null))
            return false
        }
        openNote(stored)
        return true
    }

    /**
     * Saves the note of the editor: creates it (and returns its identity) the first time it has
     * some content, updates it after. `null` while a new note is still empty.
     */
    suspend fun saveNote(id: String?, note: Note): String? =
        when {
            id != null -> {
                database.saveNote(id, note)
                id
            }
            note.isEmpty() -> null
            else -> database.createNote(note).id
        }

    /** What the editor reads and writes of the database. */
    val editorStore = EditorStore(database)

    /**
     * The notes a link of the editor can open ("Link note"): the notes and the archived notes,
     * never a hidden one, those with [keyword] if it is not blank, the last modified first.
     */
    fun notesToLink(keyword: String): Flow<List<StoredNote>> =
        database.observeNotes(
            NoteQuery(
                folders = setOf(NoteFolder.NOTES, NoteFolder.ARCHIVED),
                keyword = keyword.trim(),
                sort = NoteSort(NoteSortBy.MODIFIED_DATE, SortDirection.DESC),
            )
        )

    /** What the editor tells: the snackbar of a move (with "Undo"), of a label taken away… */
    fun onEditorEvent(event: EditorEvent) {
        val feedback =
            when (event) {
                is EditorEvent.Moved -> movedFromEditor(event)
                is EditorEvent.LabelRemoved ->
                    Feedback(
                        FeedbackKind.LABEL_REMOVED_FROM_NOTE,
                        undo = { event.undo() },
                        argument = event.label,
                    )
                is EditorEvent.TextTruncated ->
                    Feedback(FeedbackKind.TEXT_TRUNCATED, event.max, undo = null)
                is EditorEvent.Created,
                EditorEvent.NoteGone -> null
            }
        feedback?.let { _feedback.tryEmit(it) }
    }

    /** A message of the editor without action (a link copied, a link that can't be opened…). */
    fun showMessage(kind: FeedbackKind, argument: String = "") {
        _feedback.tryEmit(Feedback(kind, argument = argument, undo = null))
    }

    /**
     * The snackbar of a note moved from the editor, as the list of Android shows it when the editor
     * closes: "Undo" puts it back in its folder, with its date when the bin is involved.
     */
    private fun movedFromEditor(event: EditorEvent.Moved): Feedback {
        val kind =
            when (event.to) {
                NoteFolder.ARCHIVED -> FeedbackKind.ARCHIVED
                NoteFolder.DELETED -> FeedbackKind.MOVED_TO_BIN
                NoteFolder.NOTES -> FeedbackKind.RESTORED
            }
        val restoresDate = event.to == NoteFolder.DELETED || event.from == NoteFolder.DELETED
        return Feedback(kind, 1) {
            database.write {
                updateNote(event.id) { note ->
                    if (restoresDate) {
                        note.copy(folder = event.from, modifiedTimestamp = event.dateWithoutMove)
                    } else note.copy(folder = event.from)
                }
            }
        }
    }

    /**
     * An editor holds the note [id] (it will save it whole): what the synchronisation receives for
     * it waits until [endEditing], after the last save of the editor. See `EditingNotes`.
     */
    fun beginEditing(id: String) = database.editing.begin(id)

    fun endEditing(id: String) = database.editing.end(id)

    /**
     * Runs [block] in the scope of the main window: it goes on when the screen that asked for it is
     * left ("Undo" of a snackbar).
     */
    fun launch(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    /** The type of note "New note" creates on the displayed screen (the tab of the overview). */
    fun fabType(): NoteType =
        if (screen.value == Screen.Overview) overviewType.value else NoteType.NOTE

    private companion object {
        const val FEEDBACK_BUFFER = 8
    }
}

/** A question before an action that can't be undone, or that empties the bin. */
sealed interface Confirmation {
    val count: Int

    data class MoveToBin(override val count: Int) : Confirmation

    data class DeleteForever(override val count: Int) : Confirmation

    data class EmptyBin(override val count: Int) : Confirmation
}

/** Whether this note has nothing in it: an empty new note is not saved. */
fun Note.isEmpty(): Boolean =
    title.isBlank() &&
        body.isEmpty() &&
        // As Android (NoteModel.isEmpty): a list of empty items is empty
        items.none { it.body.isNotEmpty() } &&
        images.isEmpty() &&
        files.isEmpty() &&
        audios.isEmpty()

/** The tabs, the chips and the counts of the labels, from the notes of the folder Notes. */
internal fun List<StoredNote>.summary(): OverviewSummary {
    val counts = HashMap<NoteType, Int>()
    val labelsByType = HashMap<NoteType, MutableSet<String>>()
    val labelCounts = HashMap<String, Int>()
    var unlabeled = 0
    forEach { stored ->
        val note = stored.note
        counts[note.type] = (counts[note.type] ?: 0) + 1
        labelsByType.getOrPut(note.type) { LinkedHashSet() }.addAll(note.labels)
        note.labels.forEach { labelCounts[it] = (labelCounts[it] ?: 0) + 1 }
        if (note.labels.isEmpty()) unlabeled++
    }
    return OverviewSummary(
        counts = counts,
        labelsByType = labelsByType,
        labelCounts = labelCounts,
        hasUnlabeled = unlabeled in 1 until size,
    )
}
