package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.data.StoredLabel
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.EditorEvent
import com.klaver.notes.desktop.editor.EditorStore
import com.klaver.notes.desktop.editor.EditorTab
import com.klaver.notes.desktop.editor.EditorTabs
import com.klaver.notes.desktop.editor.document.DocumentViewerState
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentImportResult
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.documentTitleOf
import java.io.File
import java.sql.SQLException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the main window shows, chosen in the menu on its left (new design, sous-étape 04): the root
 * screens (the notes or the lists of the overview, a label, the reminders) have the search bar; the
 * archived notes, the bin and the hidden notes are lists of notes too; the others (settings,
 * devices, management of the labels) take the place of the list and of the editor. No screen of the
 * notes without label: Android has no way to it any more (no drawer, start view fixed since its
 * preferences schema 4).
 *
 * The editor is not a screen: the notes open in it are the tabs of [MainModel.editors] (new design,
 * sous-étape 03), shown beside the list of the screens of notes ([hasNoteList]).
 */
sealed interface Screen {
    /** The notes overview: the notes or the lists ([MainModel.overviewType]). */
    data object Overview : Screen

    /** The notes and the archived notes of a label (chip of the label). */
    data class LabelNotes(val label: String) : Screen

    data object Archived : Screen

    data object Deleted : Screen

    /** Management of the labels: create, rename, delete, order. */
    data object Labels : Screen

    /** The paired devices (sous-étape 05). */
    data object Devices : Screen

    /**
     * The notes with reminders (sous-étape 17, chip "Reminders"), upcoming, elapsed or all
     * ([MainModel.reminderFilter]), as `RemindersFragment` of Android.
     */
    data object Reminders : Screen

    /**
     * The hidden notes of [folder] (sous-étape 13): the notes and the lists of [folder] NOTES
     * (their own tabs, [MainModel.hiddenType]), or their archived notes or their bin above them.
     * Only open while they are unlocked ([NotesLock.hiddenNotesLocked]): leaving them locks them
     * again.
     */
    data class HiddenNotes(val folder: NoteFolder = NoteFolder.NOTES) : Screen

    /** The settings (sous-étape 14, `settings/SettingsScreen.kt`). */
    data object Settings : Screen

    /**
     * A screen opened from a section of the settings
     * ([com.klaver.notes.desktop.settings.SettingsPage], "Appearance"): [id] of the page.
     */
    data class SettingsPage(val id: String) : Screen

    /** Whether this screen has the search bar and the chips (root screen). */
    val isRoot: Boolean
        get() = this == Overview || this is LabelNotes || this == Reminders

    /** Whether this screen has a search bar: the root screens, and the hidden notes (their own). */
    val hasSearch: Boolean
        get() = isRoot || this is HiddenNotes

    /**
     * Whether this screen is a list of notes, with the editor beside it; the others (settings,
     * devices, labels) take the place of both.
     */
    val hasNoteList: Boolean
        get() = isRoot || this == Archived || this == Deleted || this is HiddenNotes
}

/** The reminders the screen of the reminders shows (Android: `FilterOptions`). */
enum class ReminderFilter {
    UPCOMING,
    ELAPSED,
    ALL,
}

/** How the notes are laid out: one column, or cards side by side. */
enum class NotesView {
    LIST,
    GRID,
}

/**
 * What the cards show, with the defaults of Notes Android (`NotesPreferences`): fixed, as on
 * Android since its settings of the cards are gone (preferences schema 4).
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

/**
 * The options of the "View and sort" menu (kept by the settings, [AppSettings.View],
 * [AppSettings.SortBy], [AppSettings.SortDirection]), and those of the cards.
 */
data class DisplayOptions(
    val view: NotesView = NotesView.GRID,
    val sort: NoteSort = NoteSort(),
    val cards: CardOptions = CardOptions(),
)

/** What the notes of the overview say about the labels and the menu. */
data class OverviewSummary(
    /** Notes of each type, counted in the menu ("Notes", "Lists"). */
    val counts: Map<NoteType, Int> = emptyMap(),
    /** The labels of the notes of each type. */
    val labelsByType: Map<NoteType, Set<String>> = emptyMap(),
    /**
     * Notes of each label (the notes of the folder Notes), counted in the menu and by the
     * management.
     */
    val labelCounts: Map<String, Int> = emptyMap(),
    /** Notes of the folder Notes (not hidden) with a reminder, upcoming or elapsed. */
    val reminderCount: Int = 0,
) {
    /**
     * Whether a note of the folder Notes (not hidden) has a reminder, upcoming or elapsed: the
     * entry "Reminders" of the menu is shown (Android: `NavigationCounts.hasReminders`).
     */
    val hasReminders: Boolean
        get() = reminderCount > 0
}

/**
 * A message of the snackbar, with "Undo" when [undo] is given, or "Open" when [file] is; [argument]
 * for the messages that name something (a label).
 */
data class Feedback(
    val kind: FeedbackKind,
    val count: Int = 0,
    val argument: String = "",
    /**
     * Said after this one in the same message (« 1 fichier n’a pas pu être importé · 1 fichier
     * laissé de côté… »): a second message would replace the first at once (21c P2).
     */
    val then: Feedback? = null,
    /**
     * What an export wrote (a file, or the folder of several): "Open" opens it with the default
     * application of the desktop (B1 of 21f).
     */
    val file: File? = null,
    val undo: (suspend () -> Unit)?,
)

enum class FeedbackKind {
    ARCHIVED,
    MOVED_TO_BIN,
    /** Notes hidden (sous-étape 13). */
    HIDDEN,
    /** Hidden notes shown again. */
    SHOWN,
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
    /** "Export settings…" (sous-étape 14) done, or failed. */
    SETTINGS_EXPORTED,
    SETTINGS_EXPORT_FAILED,
    /** "Import settings…" done, or the file was not settings. */
    SETTINGS_IMPORTED,
    SETTINGS_IMPORT_FAILED,
    SETTINGS_RESET,
    /** A message already in words ([Feedback.argument]), for the sections of the settings. */
    TEXT,
    /** Images or PDFs that could not be imported into a document ([Feedback.count]). */
    FILES_NOT_IMPORTED,
    /** Files a document doesn't take (neither an image nor a PDF), left out ([Feedback.count]). */
    FILES_LEFT_OUT,
    /** Pages added to the document [Feedback.argument] (its title) by a drop ([Feedback.count]). */
    PAGES_ADDED,
}

/**
 * Where files dragged over the window can be dropped (design P4 A, sous-étape 17 of
 * `archive/document-scanning`): on the column of a screen of the documents or of the notes (17.1 of
 * 21e), a new document; on the tab of a document shown, its pages.
 */
enum class DropZone {
    NEW_DOCUMENT,
    OPEN_DOCUMENT,
}

/**
 * Files dragged over the window: the zones they can be dropped on, the one under the pointer, and
 * how many files they are (`null` when the desktop doesn't say it before the drop).
 */
data class FileDrag(
    val zones: Set<DropZone>,
    val over: DropZone? = null,
    val count: Int? = null,
)

/**
 * Writes that end even when the window closes: the last save of each tab of the editor (made as the
 * tab closes), and every write of the actions of the window (pin, colour, move, deletion, labels,
 * import, pages worked again; remark 1 of the final review of `archive/document-scanning`). The app
 * waits for them ([awaitAll]) before it closes its data. The scope of the window is cancelled as it
 * goes: a write launched there could be dropped before it ran, or stopped while it runs.
 */
class PendingWrites {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)

    /** Launches [block] among these writes; a database closed meanwhile is only logged. */
    fun launch(block: suspend () -> Unit): Job = scope.launch {
        try {
            block()
        } catch (e: IllegalStateException) {
            // The database closed meanwhile (the app stops)
            AppLog.warning("Écriture abandonnée : ${e.message}")
        } catch (e: SQLException) {
            AppLog.error("Écriture impossible", e)
        }
    }

    /**
     * Runs [block] among these writes and returns what it returns (its failures are the caller's):
     * the caller cancelled (the window gone), the write goes on, and the app still waits for it.
     */
    suspend fun <T> await(block: suspend () -> T): T = scope.async { block() }.await()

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
    /** The locks of the hidden notes and of the app (sous-étape 13). */
    val lock: NotesLock = NotesLock.unavailable(),
    /**
     * The settings (sous-étape 14): the view, the sort and the tabs are kept there, as Android
     * keeps them in its preferences.
     */
    val settings: SettingsStore = SettingsStore.inMemory(),
    /**
     * The imports of images and PDFs into the documents (sous-étape 17 of
     * `archive/document-scanning`); `null`: none (tests of other screens), "Import…" and the drop
     * do nothing.
     */
    private val documentImporter: DocumentImporter? = null,
    /**
     * The PDF and the other exports of the documents, the files their viewer shows (sous-étape 18
     * of `archive/document-scanning`); `null`: none (tests of other screens), their exports do
     * nothing.
     */
    val documentExports: DocumentExports? = null,
    /**
     * The pages of the documents worked again (sous-étape 19 of `archive/document-scanning`:
     * rotation, colour, crop, order, deletion); `null`: none (tests of other screens), the tools of
     * the pages do nothing.
     */
    val documentReworks: DocumentReworks? = null,
    /**
     * The file of the text of the pages of a name (`PageTexts.read`): its words tell the readable
     * lines the cards of the documents show; `null` (tests of other screens): the index of the
     * search alone, judged on the shape of its lines.
     */
    pageTextFiles: ((String) -> PageTextFile?)? = null,
) {
    /**
     * The images of each note hidden since: what keeps thumbnails in memory forgets them
     * (`NotesDatabase.hiddenImages`, sous-étape 23).
     */
    val hiddenImages: SharedFlow<List<String>>
        get() = database.hiddenImages

    private val _backStack = MutableStateFlow(listOf(initialScreen))
    private val _screen = MutableStateFlow(initialScreen)

    /** The screens opened, the displayed one last. */
    val backStack: StateFlow<List<Screen>> = _backStack.asStateFlow()

    /** The displayed screen (the last of [backStack]), known at once after a change. */
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private fun setBackStack(stack: List<Screen>) {
        val wasInHiddenNotes = _backStack.value.any { it is Screen.HiddenNotes }
        val inHiddenNotes = stack.any { it is Screen.HiddenNotes }
        if (wasInHiddenNotes != inHiddenNotes) {
            // Their search is their own. Emptied before the screen is shown: a word typed as soon
            // as it is shown is never emptied after
            keyword.value = ""
            searchFolder.value = NoteFolder.NOTES
        }
        val wasShowingTabs = _screen.value.hasNoteList
        _backStack.value = stack
        _screen.value = stack.last()
        // A screen in place of the list and of the editor: the tab shown is left, saved at once
        if (wasShowingTabs && !stack.last().hasNoteList) editors.saveAll()
        // Leaving the hidden notes locks them again, as on Android
        if (wasInHiddenNotes && !inHiddenNotes) lock.lockHiddenNotes()
    }

    /**
     * The hidden notes locked again (their screens left, time without use, window minimised, app
     * locked): the tabs of the hidden notes close, each one saved, and their screens are left.
     */
    private fun leaveHiddenNotes() {
        editors.closeHidden()
        val stack = _backStack.value
        val first = stack.indexOfFirst { it is Screen.HiddenNotes }
        if (first < 0) return
        clearSelection()
        setBackStack(stack.subList(0, first).ifEmpty { listOf(Screen.Overview) })
    }

    /** The tab of the overview: notes or lists (kept: [AppSettings.OverviewTab]). */
    val overviewType = MutableStateFlow(settings[AppSettings.OverviewTab])

    /** The tab of the hidden notes, their own (Android: `hiddenOverviewTab`). */
    val hiddenType = MutableStateFlow(settings[AppSettings.HiddenOverviewTab])

    /** The text of the search bar; the root screens show the results while it is not blank. */
    val keyword = MutableStateFlow("")

    /** The folder searched (chips of the search). */
    val searchFolder = MutableStateFlow(NoteFolder.NOTES)

    /** The reminders shown by [Screen.Reminders] (Android: upcoming when the screen opens). */
    val reminderFilter = MutableStateFlow(ReminderFilter.UPCOMING)

    val display =
        MutableStateFlow(
            DisplayOptions(
                view = settings[AppSettings.View],
                sort = NoteSort(settings[AppSettings.SortBy], settings[AppSettings.SortDirection]),
            )
        )

    /** The labels as the last read of the database gave them ([followLabelsOfTheDatabase]). */
    private var labelsRead: List<StoredLabel>? = null

    val labels: StateFlow<List<StoredLabel>> =
        database
            .observeLabels()
            // Before the labels are published: whoever sees a list of labels, the screens have
            // already followed the renamings and deletions it holds
            .onEach(::followLabelsOfTheDatabase)
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The notes of the folder Notes (both types, not hidden), in the order of the sort. */
    private val activeNotes: StateFlow<List<StoredNote>?> =
        display
            .map { it.sort }
            .distinctUntilChanged()
            .flatMapLatest { sort -> database.observeNotes(NoteQuery(sort = sort)) }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * The labels hidden from home (Android: "Hide from home", `labelsHiddenInNavigation`): no chip,
     * and their notes are not in the overview.
     */
    val hiddenLabels: StateFlow<Set<String>> =
        settings.state(AppSettings.LabelsHiddenInNavigation, scope)

    val overview: StateFlow<OverviewSummary> =
        combine(activeNotes, hiddenLabels) { notes, hidden -> notes.orEmpty().summary(hidden) }
            .stateIn(scope, SharingStarted.Eagerly, OverviewSummary())

    /**
     * What the hidden notes have: their notes of each type (their tabs) and the folders they are in
     * (the chips of their archived notes and of their bin). Read only while they are unlocked.
     */
    val hiddenSummary: StateFlow<HiddenSummary> =
        lock.hiddenNotesLocked
            .flatMapLatest { locked ->
                if (locked) flowOf(HiddenSummary())
                else
                    database.observe {
                        HiddenSummary(
                            counts =
                                notes(NoteQuery(hidden = true))
                                    .groupingBy { it.note.type }
                                    .eachCount(),
                            folders = foldersOfHiddenNotes(),
                        )
                    }
            }
            .stateIn(scope, SharingStarted.Eagerly, HiddenSummary())

    /** Whether the displayed list is the result of a search. */
    val searching: StateFlow<Boolean> =
        combine(screen, keyword) { screen, keyword -> screen.hasSearch && keyword.isNotBlank() }
            .stateIn(scope, SharingStarted.Eagerly, false)

    /** The notes of the displayed screen, `null` while they are read. */
    val notes: StateFlow<List<StoredNote>?> =
        combine(
                screen,
                combine(overviewType, hiddenType) { overview, hidden -> overview to hidden },
                keyword,
                searchFolder,
                display.map { it.sort },
            ) { screen, (overviewType, hiddenType), keyword, folder, sort ->
                val type = if (screen is Screen.HiddenNotes) hiddenType else overviewType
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
        val keyword = if (screen.hasSearch) source.keyword else ""
        val sort = source.sort
        if (screen is Screen.HiddenNotes) return hiddenNotesOf(screen, source, keyword)
        val query =
            when (screen) {
                Screen.Overview ->
                    when {
                        keyword.isNotEmpty() ->
                            NoteQuery(
                                folders = setOf(source.folder),
                                keyword = keyword,
                                sort = sort,
                            )
                        else ->
                            return combine(activeNotes, hiddenLabels) { notes, hidden ->
                                notes?.filter {
                                    it.note.type == source.type &&
                                        it.note.labels.none(hidden::contains)
                                }
                            }
                    }
                is Screen.LabelNotes ->
                    NoteQuery.ofLabel(screen.label, sort).copy(keyword = keyword)
                Screen.Reminders ->
                    if (keyword.isNotEmpty()) {
                        NoteQuery(folders = setOf(source.folder), keyword = keyword, sort = sort)
                    } else return database.observe { notesWithReminders() }
                Screen.Archived -> NoteQuery(folders = setOf(NoteFolder.ARCHIVED), sort = sort)
                Screen.Deleted -> NoteQuery(folders = setOf(NoteFolder.DELETED), sort = sort)
                else -> return flowOf(emptyList())
            }
        return database.observeNotes(query)
    }

    /**
     * The hidden notes of [screen], or the result of their search; nothing while they are locked
     * (whatever the screen displayed, they are never read locked).
     */
    private fun hiddenNotesOf(
        screen: Screen.HiddenNotes,
        source: ListSource,
        keyword: String,
    ): Flow<List<StoredNote>?> {
        val query =
            if (keyword.isNotEmpty()) {
                NoteQuery(
                    folders = setOf(source.folder),
                    hidden = true,
                    keyword = keyword,
                    sort = source.sort,
                )
            } else NoteQuery(folders = setOf(screen.folder), hidden = true, sort = source.sort)
        val byType = keyword.isEmpty() && screen.folder == NoteFolder.NOTES
        return lock.hiddenNotesLocked.flatMapLatest { locked ->
            when {
                locked -> flowOf(emptyList())
                byType ->
                    database.observeNotes(query).map { notes ->
                        notes.filter { it.note.type == source.type }
                    }
                else -> database.observeNotes(query)
            }
        }
    }

    // --- Navigation ---

    private val _listInFront = MutableStateFlow(false)

    /**
     * In a window too narrow for the list and the editor side by side, which of the two is shown
     * while a tab is open: the list after a choice of the menu (`true`), the editor once a note is
     * opened (`false`). Not used when both have room.
     */
    val listInFront: StateFlow<Boolean> = _listInFront.asStateFlow()

    /** Opens a secondary screen above the displayed one ("Back" leads to it again). */
    fun open(screen: Screen) {
        clearSelection()
        _listInFront.value = true
        val stack = _backStack.value
        if (stack.last() != screen) setBackStack(stack + screen)
    }

    /**
     * Shows [screen], chosen in the menu, in place of the displayed one: "Back" from it leads to
     * the overview. The tabs of the editor stay open (shown beside the list of a screen of notes).
     */
    fun navigate(screen: Screen) {
        clearSelection()
        _listInFront.value = true
        setBackStack(
            if (screen == Screen.Overview) listOf(Screen.Overview)
            else listOf(Screen.Overview, screen)
        )
    }

    /** The notes or the lists of the overview ("Notes", "Lists" of the menu). */
    fun showType(type: NoteType) {
        navigate(Screen.Overview)
        selectType(type)
    }

    /**
     * Goes back to the previous screen; `false` if the displayed one is the overview. The tabs of
     * the editor are not screens: "Back" leaves them open.
     */
    fun back(): Boolean {
        val stack = _backStack.value
        if (stack.size <= 1) return false
        clearSelection()
        _listInFront.value = true
        setBackStack(stack.dropLast(1))
        return true
    }

    /** The tab of the overview, or of the hidden notes when they are displayed. */
    fun selectType(type: NoteType) {
        val hidden = screen.value is Screen.HiddenNotes
        val tab = if (hidden) hiddenType else overviewType
        if (type == tab.value) return
        clearSelection()
        tab.value = type
        settings.set(if (hidden) AppSettings.HiddenOverviewTab else AppSettings.OverviewTab, type)
    }

    // --- Hidden notes ---

    /**
     * Opens the hidden notes, once unlocked with the password of the session (the dialog of the
     * system); nothing if the user didn't type it.
     */
    fun openHiddenNotes(): Job = scope.launch {
        // Not if they were locked again meanwhile (app locked while the password was asked)
        if (lock.unlockHiddenNotes() && !lock.hiddenNotesLocked.value) {
            navigate(Screen.HiddenNotes())
        }
    }

    /**
     * The archived hidden notes or their bin (their chips), above their notes; the chip touched
     * again goes back to their notes, as on Android.
     */
    fun showHiddenFolder(folder: NoteFolder) {
        val stack = _backStack.value
        val current = stack.last() as? Screen.HiddenNotes ?: return
        clearSelection()
        val base = if (current.folder == NoteFolder.NOTES) stack else stack.dropLast(1)
        setBackStack(
            if (current.folder == folder || folder == NoteFolder.NOTES) base
            else base + Screen.HiddenNotes(folder)
        )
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
        // The list of the results, in front of the editor in a narrow window
        _listInFront.value = true
        val current = screen.value
        if (current is Screen.HiddenNotes) {
            // Their own search
            if (keyword.value.isBlank()) searchFolder.value = current.folder
            return
        }
        if (!current.isRoot) {
            clearSelection()
            setBackStack(listOf(Screen.Overview))
            searchFolder.value = folder
        } else if (keyword.value.isBlank()) {
            searchFolder.value = folder
        }
    }

    fun setView(view: NotesView) {
        display.update { it.copy(view = view) }
        settings.set(AppSettings.View, view)
    }

    fun setSort(sort: NoteSort) {
        display.update { it.copy(sort = sort) }
        settings.edit {
            put(AppSettings.SortBy, sort.by)
            put(AppSettings.SortDirection, sort.direction)
        }
    }

    /**
     * Follows the settings changed elsewhere ("Import settings…", "Reset settings…" of the screen
     * of the settings).
     */
    private fun followSettings() {
        // The settings as they are now read here, before the model is used: a tab chosen at once
        // is never put back by a late first reading of the settings
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settings.values.collect {
                val view = settings[AppSettings.View]
                val sort =
                    NoteSort(settings[AppSettings.SortBy], settings[AppSettings.SortDirection])
                display.update { current ->
                    if (current.view == view && current.sort == sort) current
                    else current.copy(view = view, sort = sort)
                }
                overviewType.value = settings[AppSettings.OverviewTab]
                hiddenType.value = settings[AppSettings.HiddenOverviewTab]
            }
        }
    }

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
        writes.launch { database.updateNotes(notes.map { it.id }) { it.copy(pinned = pinned) } }
    }

    fun setColor(color: String) {
        val ids = selectedNotes().map { it.id }
        clearSelection()
        writes.launch { database.updateNotes(ids) { it.copy(color = color) } }
    }

    /**
     * Gives [label] to every selected note ([checked]), or takes it from them. The selection stays
     * (the labels dialog is open).
     */
    fun setLabelOfSelection(label: String, checked: Boolean) {
        val ids = selectedNotes().map { it.id }
        writes.launch { setLabel(ids, label, checked) }
    }

    private suspend fun setLabel(ids: List<String>, label: String, checked: Boolean) {
        database.updateNotes(ids) { note ->
            when {
                checked && label !in note.labels -> note.copy(labels = note.labels + label)
                !checked && label in note.labels -> note.copy(labels = note.labels - label)
                else -> note
            }
        }
    }

    /** Creates [label] and gives it to the selected notes (labels dialog). */
    fun createLabelForSelection(label: String) {
        val value = label.trim()
        if (value.isEmpty()) return
        val ids = selectedNotes().map { it.id }
        writes.launch {
            if (!database.addLabel(value)) {
                _feedback.emit(Feedback(FeedbackKind.LABEL_EXISTS, undo = null))
                return@launch
            }
            setLabel(ids, value, true)
        }
    }

    fun archive() = move(NoteFolder.ARCHIVED, FeedbackKind.ARCHIVED)

    /**
     * Moves the selected notes to the bin (once confirmed by the interface); the tabs of the notes
     * that are open close.
     */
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
        // A note the user puts in the bin closes its tab, once what is typed in it is saved
        // (new design, sous-étape 11); put there by the synchronisation, or archived, it keeps
        // its tab
        val tabs =
            if (folder == NoteFolder.DELETED) before.mapNotNull { editors.tabOf(it.id) }
            else emptyList()
        val restoresDate =
            folder == NoteFolder.DELETED || before.any { it.note.folder == NoteFolder.DELETED }
        suspend fun write() {
            database.updateNotes(before.map { it.id }) { note ->
                if (folder == NoteFolder.DELETED) {
                    note.copy(folder = folder, modifiedTimestamp = now)
                } else note.copy(folder = folder)
            }
        }
        val feedback =
            Feedback(kind, before.size) {
                writes.await {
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
            }
        if (tabs.isEmpty()) {
            writes.launch {
                write()
                _feedback.emit(feedback)
            }
            return
        }
        // The tabs are saved on the thread of the interface first; then the move outlives the
        // window
        scope.launch {
            tabs.forEach { it.state.save() }
            writes.await { write() }
            tabs.forEach(editors::close)
            _feedback.emit(feedback)
        }
    }

    /** Deletes the selected notes for good (once confirmed by the interface), with "Undo". */
    fun deleteForever() {
        val ids = selectedNotes().map { it.id }
        if (ids.isEmpty()) return
        clearSelection()
        writes.launch {
            val deleted = database.deleteNotes(ids)
            _feedback.emit(
                Feedback(FeedbackKind.DELETED_FOREVER, deleted.size) {
                    writes.await { database.restoreNotes(deleted) }
                }
            )
        }
    }

    /** How many notes are in the bin (the question of "Empty bin"). */
    fun binCount(): Int = if (screen.value.isBin) notes.value.orEmpty().size else 0

    private val Screen.isBin
        get() = this == Screen.Deleted || this == Screen.HiddenNotes(NoteFolder.DELETED)

    /**
     * Deletes for good every note of the bin displayed (once confirmed by the interface): the bin
     * of the notes, but the hidden ones, or the bin of the hidden notes. No "Undo", as Android.
     */
    fun emptyBin() {
        val hidden = screen.value is Screen.HiddenNotes
        clearSelection()
        writes.launch {
            if (hidden && lock.hiddenNotesLocked.value) return@launch
            val ids =
                database
                    .read { notes(NoteQuery(folders = setOf(NoteFolder.DELETED), hidden = hidden)) }
                    .map { it.id }
            database.deleteNotes(ids)
        }
    }

    /**
     * Hides the selected notes ([hidden]), or shows them again, with "Undo": they leave the list.
     * Hiding asks first whether their password can be asked on this computer (else a dialog says
     * why, and nothing is hidden), as `HiddenNotes.checkCanHide` of Android. Their date stays (a
     * move).
     */
    fun hide(hidden: Boolean) {
        val before = selectedNotes()
        if (before.isEmpty()) return
        val change = suspend {
            database.updateNotes(before.map { it.id }) { it.copy(hidden = hidden) }
            _feedback.emit(
                Feedback(
                    if (hidden) FeedbackKind.HIDDEN else FeedbackKind.SHOWN,
                    before.size,
                ) {
                    writes.await {
                        database.write {
                            before.forEach { old ->
                                updateNote(old.id) { it.copy(hidden = old.note.hidden) }
                            }
                        }
                    }
                }
            )
        }
        if (!hidden) {
            clearSelection()
            writes.launch(change)
            return
        }
        // Whether the password can be asked here first (a dialog says why not)
        scope.launch {
            if (!lock.checkCanHide()) return@launch
            clearSelection()
            writes.launch(change)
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
            // Hidden from home under its new name too, as Android
            val hidden = settings[AppSettings.LabelsHiddenInNavigation]
            if (oldValue in hidden) {
                settings.set(AppSettings.LabelsHiddenInNavigation, hidden - oldValue + label)
            }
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
        writes.launch { database.deleteLabel(value) }
        if (value in hiddenLabels.value) {
            settings.set(AppSettings.LabelsHiddenInNavigation, hiddenLabels.value - value)
        }
    }

    /** Hides the label [value] from home ([hiddenLabels]), or shows it there again. */
    fun setLabelHidden(value: String, hidden: Boolean) {
        val current = settings[AppSettings.LabelsHiddenInNavigation]
        settings.set(
            AppSettings.LabelsHiddenInNavigation,
            if (hidden) current + value else current - value,
        )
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
        writes.launch { database.write { reorderLabels(values) } }
    }

    // --- Notes ---

    /**
     * Opens a new note of [type] in a tab of the editor: in a label, it has the label; nothing is
     * saved before it has some content.
     */
    fun newNote(type: NoteType) {
        showNotes()
        val now = clock()
        val label = (screen.value as? Screen.LabelNotes)?.label
        val draft =
            Note(
                type = type,
                timestamp = now,
                modifiedTimestamp = now,
                labels = listOfNotNull(label),
                // A note created among the hidden notes is hidden
                hidden = screen.value is Screen.HiddenNotes,
            )
        clearSelection()
        _listInFront.value = false
        editors.openNew(draft)
    }

    /**
     * What an opening of the editor needs: a screen of notes, where the tabs are shown beside the
     * list (a screen of the settings, of the devices or of the labels takes the place of both).
     */
    private fun showNotes() {
        if (!screen.value.hasNoteList) navigate(Screen.Overview)
    }

    /**
     * A new note asked from outside the window (the system tray, a second launch with
     * `--new-note`), as Ctrl+N from the overview: in a tab, above a root screen (any other screen
     * is left for the overview; the tabs open stay).
     */
    fun newNoteFromOutside() {
        if (!screen.value.isRoot) navigate(Screen.Overview)
        newNote(NoteType.NOTE)
    }

    /**
     * Ctrl+N: a new note of the type of the button of the screen shown ([other]: the other type,
     * Ctrl+Shift+N). From the archived notes or the bin, which have no such button, it is a new
     * note of the overview. The tabs open stay.
     */
    fun newNoteFromShortcut(other: Boolean) {
        if (!hasNewNote(screen.value)) back()
        val type = if (hasNewNote(screen.value)) fabType() else NoteType.NOTE
        // The documents have "Import…" for button: Ctrl+N imports, Ctrl+Shift+N makes a note
        if (type == NoteType.DOCUMENT) {
            if (other) newNote(NoteType.NOTE) else _importRequests.tryEmit(Unit)
            return
        }
        val another = if (type == NoteType.NOTE) NoteType.LIST else NoteType.NOTE
        newNote(if (other) another else type)
    }

    // --- Documents (sous-étape 17 of archive/document-scanning) ---

    private val _importRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * "Import…" asked by the keyboard (Ctrl+N on a screen of the documents): the button of the
     * column opens the file dialog, as when it is clicked.
     */
    val importRequests: SharedFlow<Unit> = _importRequests.asSharedFlow()

    private val _importing = MutableStateFlow(0)

    /** Imports on their way (the button "Import…" waits for them). */
    val importing: StateFlow<Int> = _importing.asStateFlow()

    /**
     * Whether [screen] shows the documents: the documents of the overview, or those of the hidden
     * notes (their own tab).
     */
    fun isDocumentsScreen(
        screen: Screen = this.screen.value,
        overview: NoteType = overviewType.value,
        hidden: NoteType = hiddenType.value,
    ): Boolean =
        when (screen) {
            Screen.Overview -> overview == NoteType.DOCUMENT
            Screen.HiddenNotes() -> hidden == NoteType.DOCUMENT
            else -> false
        }

    /**
     * Whether the screen shows the notes (not the lists): of the overview, or of the hidden notes.
     */
    private fun isNotesScreen(): Boolean =
        when (screen.value) {
            Screen.Overview -> overviewType.value == NoteType.NOTE
            Screen.HiddenNotes() -> hiddenType.value == NoteType.NOTE
            else -> false
        }

    /**
     * Makes a new document of [files] (the button "Import…", a drop on the column), in their order:
     * the images as pages, each PDF as one block; titled after the first file, hidden when it is
     * made among the hidden notes. It opens in a tab once made; the files that could not be read or
     * that a document doesn't take are said.
     */
    fun importDocument(files: List<File>): Job {
        val importer = documentImporter
        val hidden = screen.value is Screen.HiddenNotes
        // As on the phone (A14 of 21b): without the extension of an image or a PDF
        val title = files.firstOrNull()?.name?.let(::documentTitleOf).orEmpty()
        return scope.launch {
            if (importer == null || files.isEmpty()) return@launch
            _importing.update { it + 1 }
            try {
                // Among the writes that outlive the window (the app waits for them)
                val result = writes.await { importer.create(files, title, hidden = hidden) }
                tellImport(result)
                val id = result.noteId ?: return@launch
                // Not among the hidden notes locked meanwhile: it is not even shown
                val stored = database.note(id) ?: return@launch
                if (stored.note.hidden && lock.hiddenNotesLocked.value) return@launch
                openNote(stored)
            } finally {
                _importing.update { it - 1 }
            }
        }
    }

    /**
     * Adds [files] at the end of the document [noteId] (a drop on its tab), in their order; says
     * how many pages were added.
     */
    fun addToDocument(noteId: String, files: List<File>): Job = scope.launch {
        val importer = documentImporter ?: return@launch
        if (files.isEmpty()) return@launch
        _importing.update { it + 1 }
        try {
            val result = writes.await { importer.add(noteId, files) }
            val added =
                if (result.pages.isEmpty()) null
                else {
                    val title = database.note(noteId)?.note?.title.orEmpty()
                    val pages = result.pages.sumOf { it.pageCount }
                    Feedback(FeedbackKind.PAGES_ADDED, pages, title, undo = null)
                }
            tellImport(result, added)
        } finally {
            _importing.update { it - 1 }
        }
    }

    /**
     * Says what an import did, in one message ([added], then the files that could not be imported,
     * then those left out): a message replaces the one before at once (21c P2).
     */
    private suspend fun tellImport(result: DocumentImportResult, added: Feedback? = null) {
        val said =
            listOfNotNull(
                added,
                Feedback(FeedbackKind.FILES_NOT_IMPORTED, result.failed, undo = null).takeIf {
                    result.failed > 0
                },
                Feedback(FeedbackKind.FILES_LEFT_OUT, result.leftOut, undo = null).takeIf {
                    result.leftOut > 0
                },
            )
        val message =
            said.foldRight<Feedback, Feedback?>(null) { each, then -> each.copy(then = then) }
        if (message != null) _feedback.emit(message)
    }

    private val _drag = MutableStateFlow<FileDrag?>(null)

    /** Files dragged over the window from the desktop, `null` while none are. */
    val drag: StateFlow<FileDrag?> = _drag.asStateFlow()

    /**
     * Where files dragged now could be dropped: a new document on a screen of the documents or of
     * the notes whose list is shown ([listShown]; the notes since 17.1 of 21e in
     * `archive/document-scanning`); the pages of the document of the tab shown ([editorShown]). A
     * note in the tab shown has no zone: its editor takes the files as attachments.
     */
    fun dropZones(listShown: Boolean = true, editorShown: Boolean = true): Set<DropZone> =
        buildSet {
            if (documentImporter == null) return@buildSet
            if (listShown && (isDocumentsScreen() || isNotesScreen())) add(DropZone.NEW_DOCUMENT)
            val tab = editors.active.value
            if (editorShown && tab?.noteId != null && tab.note.type == NoteType.DOCUMENT) {
                add(DropZone.OPEN_DOCUMENT)
            }
        }

    /** Files are dragged over the window: the zones show (none: nothing shows). */
    fun startDrag(zones: Set<DropZone>, count: Int?) {
        _drag.value = if (zones.isEmpty()) null else FileDrag(zones, count = count)
    }

    /** The pointer came over [zone], or left it ([over] `false`). */
    fun hoverDrop(zone: DropZone, over: Boolean) {
        _drag.update { drag ->
            when {
                drag == null || zone !in drag.zones -> drag
                over -> drag.copy(over = zone)
                drag.over == zone -> drag.copy(over = null)
                else -> drag
            }
        }
    }

    /** The drag ended (dropped, or left the window): the zones go. */
    fun endDrag() {
        _drag.value = null
    }

    /**
     * [files] dropped on [zone]: a new document, or pages added to the document of the tab shown.
     * Nothing for a zone that was not offered. No question after the drop (P4 A).
     */
    fun drop(zone: DropZone, files: List<File>): Job? {
        val zones = _drag.value?.zones ?: dropZones()
        endDrag()
        if (zone !in zones || files.isEmpty()) return null
        return when (zone) {
            DropZone.NEW_DOCUMENT -> importDocument(files)
            DropZone.OPEN_DOCUMENT -> {
                val id = editors.active.value?.noteId ?: return null
                addToDocument(id, files)
            }
        }
    }

    /**
     * The text read from the pages of the documents, for their cards (the text of the document when
     * it has none, the part found by a search).
     */
    val documentTexts = DocumentCardTexts(database, pageTextFiles)

    /**
     * Shows the tab [step] places after the one shown (-1: before it), around the ends (Ctrl+Tab,
     * Ctrl+Page down); in a narrow window, the editor comes in front of the list.
     */
    fun showTab(step: Int) {
        if (editors.tabs.value.isEmpty()) return
        _listInFront.value = false
        editors.activateNext(step)
    }

    /**
     * In a narrow window, gives the editor its place again, on the tab shown before (the row of the
     * tabs in the menu); from a screen without a list of notes (the settings, the labels, the
     * devices), on the overview. Nothing without a tab.
     */
    fun showEditor() {
        if (editors.active.value == null) return
        showNotes()
        _listInFront.value = false
    }

    /** Opens [note] in a tab of the editor, or shows its tab if it is open already. */
    fun openNote(note: StoredNote) {
        showNotes()
        clearSelection()
        _listInFront.value = false
        editors.open(note.id, note.note)
    }

    /**
     * Opens the note [id] in a tab of the editor, or shows its tab (a link to a note); `false` if
     * there is no such note (or it is hidden and the hidden notes are locked: it is not even said
     * to exist).
     */
    suspend fun openNote(id: String): Boolean {
        val stored = database.note(id)
        if (stored == null || stored.note.hidden && lock.hiddenNotesLocked.value) {
            _feedback.emit(Feedback(FeedbackKind.CANT_FIND_NOTE, undo = null))
            return false
        }
        openNote(stored)
        return true
    }

    /**
     * Opens the note of the notification of a reminder (sous-étape 17), in a tab, on a screen of
     * notes (the overview if the screen shown has none); a hidden note once the hidden notes are
     * unlocked, on their screen (Android: the notification of a hidden note asks for the lock of
     * the screen).
     */
    fun openReminderNote(id: String) {
        scope.launch {
            val stored = database.note(id)
            if (stored == null) {
                _feedback.emit(Feedback(FeedbackKind.CANT_FIND_NOTE, undo = null))
                return@launch
            }
            if (stored.note.hidden) {
                if (!lock.unlockHiddenNotes()) return@launch
                // Their screen shows the tab, as the entry of the menu does
                if (screen.value !is Screen.HiddenNotes) navigate(Screen.HiddenNotes())
            }
            openNote(stored)
        }
    }

    /**
     * Gives the note [id] the reminders [reminders] (sous-étape 17), without changing its date, as
     * Android writes them (`BaseNoteDao.updateReminders`); an editor open on the note merges them.
     */
    suspend fun setReminders(id: String, reminders: List<NoteReminder>) {
        writes.await { database.write { updateNote(id) { it.copy(reminders = reminders) } } }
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
     * The notes open in the editor, one a tab (new design, sous-étape 03): their editors live
     * there, out of the composition. The tabs of the hidden notes close when these are locked
     * again; the app locked, every tab is saved at once and stays (the window then shows only the
     * lock screen).
     */
    val editors =
        EditorTabs(
            store = editorStore,
            scope = scope,
            writes = writes::launch,
            clock = clock,
            hiddenNotesLocked = { lock.hiddenNotesLocked.value },
            awaitUnlisted = ::awaitUnlisted,
            onEvent = ::onEditorEvent,
            documentViewer = { note, id, tabScope ->
                DocumentViewerState(
                    note,
                    tabScope,
                    documentExports,
                    settings,
                    ::showMessage,
                    exported = ::showExported,
                    noteId = id,
                    reworks = documentReworks,
                    writes = writes,
                )
            },
        )

    /**
     * Waits until the displayed list doesn't show the note [id] as a note that is not hidden (it
     * was hidden by something else while it was open in a tab), a short moment at most: the tab
     * closes then, see [EditorTabs].
     */
    private suspend fun awaitUnlisted(id: String) {
        withTimeoutOrNull(UNLISTED_TIMEOUT_MILLIS) {
            notes.first { list -> list.orEmpty().none { it.id == id && !it.note.hidden } }
        }
    }

    /**
     * The window goes away (closed, app quit): every tab closes and saves its note a last time, in
     * [writes] (waited by `Main.kt` before the data is closed). The tabs are kept in the settings:
     * the window opened again opens them again ([reopenTabs]).
     */
    fun closeEditors() {
        val closed = editors.tabs.value to editors.active.value
        closedTabs = closed
        rememberTabs(closed.first, closed.second)
        editors.closeAll()
    }

    /**
     * The tabs and the tab shown when the window closed: a new note among them is created by its
     * last save, after ([EditorEvent.Created]), and kept then. `null` while the window is open.
     */
    @Volatile private var closedTabs: Pair<List<EditorTab>, EditorTab?>? = null

    /**
     * Keeps the notes of [tabs] in the settings ([AppSettings.OpenTabs]), and the one of [shown]:
     * not a new note not created yet (empty, or before its first save), never a hidden note.
     */
    private fun rememberTabs(tabs: List<EditorTab>, shown: EditorTab?) {
        fun EditorTab.keptId() = noteId?.takeIf { !note.hidden }
        val ids = tabs.mapNotNull { it.keptId() }
        val shownId = shown?.keptId().orEmpty()
        if (settings[AppSettings.OpenTabs] == ids && settings[AppSettings.ActiveTab] == shownId) {
            return
        }
        settings.edit {
            put(AppSettings.OpenTabs, ids)
            put(AppSettings.ActiveTab, shownId)
        }
    }

    /**
     * Opens again the notes [ids] that were open in tabs when the window last closed (from the
     * system tray, or the app quit), and shows the tab of [shown]. A note deleted since, or hidden
     * while the hidden notes are locked, is left out. A note opened before them (`--open-note`, the
     * notification of a reminder) stays shown.
     */
    private suspend fun reopenTabs(ids: List<String>, shown: String) {
        if (ids.isEmpty()) return
        val notes = ids.mapNotNull { database.note(it) }
        val shownBefore = editors.active.value
        notes.forEach { editors.open(it.id, it.note) }
        val toShow = shownBefore ?: editors.tabOf(shown)
        if (toShow != null) editors.activate(toShow)
        // Opened again, not chosen: the editor decides what takes the focus
        editors.active.value?.requestTextFocus(false)
    }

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
                is EditorEvent.HiddenChanged ->
                    Feedback(
                        if (event.hidden) FeedbackKind.HIDDEN else FeedbackKind.SHOWN,
                        1,
                    ) {
                        writes.await {
                            database.write {
                                updateNote(event.id) { it.copy(hidden = !event.hidden) }
                            }
                        }
                    }
                is EditorEvent.Created,
                EditorEvent.NoteGone -> null
            }
        feedback?.let { _feedback.tryEmit(it) }
        // A new note created (by its last save, the window closed), hidden or shown: kept or not
        if (event is EditorEvent.Created || event is EditorEvent.HiddenChanged) {
            val (tabs, shown) = closedTabs ?: (editors.tabs.value to editors.active.value)
            rememberTabs(tabs, shown)
        }
    }

    /** A message of the editor without action (a link copied, a link that can't be opened…). */
    fun showMessage(kind: FeedbackKind, argument: String = "") {
        _feedback.tryEmit(Feedback(kind, argument = argument, undo = null))
    }

    /**
     * The [message] of an export done, with "Open" that opens [file] (what was written: a file, or
     * the folder of several) with the default application (B1 of 21f).
     */
    fun showExported(message: String, file: File) {
        _feedback.tryEmit(Feedback(FeedbackKind.TEXT, argument = message, file = file, undo = null))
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
            writes.await {
                database.write {
                    updateNote(event.id) { note ->
                        if (restoresDate) {
                            note.copy(
                                folder = event.from,
                                modifiedTimestamp = event.dateWithoutMove,
                            )
                        } else note.copy(folder = event.from)
                    }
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

    /**
     * The type of note "New note" creates on the displayed screen (the tab of the overview, or of
     * the hidden notes).
     */
    fun fabType(): NoteType =
        when (screen.value) {
            Screen.Overview -> overviewType.value
            Screen.HiddenNotes() -> hiddenType.value
            else -> NoteType.NOTE
        }

    /**
     * Whether "New note" (or "Import…" on the documents) is offered on [screen]: the root screens
     * and the hidden notes.
     */
    fun hasNewNote(screen: Screen): Boolean = screen.isRoot || screen == Screen.HiddenNotes()

    init {
        // Locked while shown (time without use, app locked): their screens are left
        // Each time they are locked again: counted, so that a lock seen late (unlocked then locked
        // before this reads it) is never missed, and the value at the start, read late, never
        // leaves the screens just opened (sous-étape 21)
        // (counted from now, not from when the collection starts: a lock that falls in between is
        // seen, sous-étape 23)
        val relocks = lock.hiddenNotesRelocks.value
        scope.launch {
            lock.hiddenNotesRelocks.filter { it != relocks }.collect { leaveHiddenNotes() }
        }
        // The app locked: what the tabs have not saved yet is written at once (nobody is typing)
        scope.launch { lock.appLocked.filter { it }.collect { editors.saveAll() } }
        followSettings()
        // The tabs open when the window last closed (read before anything is written over them)
        val reopened = settings[AppSettings.OpenTabs]
        val shownBefore = settings[AppSettings.ActiveTab]
        scope.launch {
            reopenTabs(reopened, shownBefore)
            // From then on, the settings follow the tabs (the app may be killed without closing)
            combine(editors.tabs, editors.activeNoteId) { tabs, _ -> tabs }
                .collect { if (closedTabs == null) rememberTabs(it, editors.active.value) }
        }
    }

    /**
     * A label renamed or deleted by something else than this window (the phone, through the
     * synchronisation): the screen of the label follows its new name or is left, and the setting
     * "hidden from home" follows it too (sous-étape 08). Labels are told apart by their identity: a
     * text that disappears next to a new one with the same identity is a renaming.
     */
    private fun followLabelsOfTheDatabase(labels: List<StoredLabel>) {
        val known = labelsRead
        labelsRead = labels
        if (known == null) return
        val byId = labels.associateBy { it.id }
        val renames = HashMap<String, String?>()
        for (old in known) {
            val now = byId[old.id]
            if (now == null) renames[old.value] = null
            else if (now.value != old.value) renames[old.value] = now.value
        }
        if (renames.isNotEmpty()) followLabels(renames)
    }

    /** Applies [renames] (a text and its new text, `null`: the label is gone) to the screens. */
    private fun followLabels(renames: Map<String, String?>) {
        val stack = _backStack.value
        val followed =
            stack
                .mapNotNull { screen ->
                    if (screen !is Screen.LabelNotes || screen.label !in renames) screen
                    else renames.getValue(screen.label)?.let { Screen.LabelNotes(it) }
                }
                .ifEmpty { listOf(Screen.Overview) }
        if (followed != stack) {
            // The selection of the screen left names notes of another list
            if (followed.last() != stack.last()) clearSelection()
            setBackStack(followed)
        }
        val hidden = settings[AppSettings.LabelsHiddenInNavigation]
        if (hidden.any { it in renames }) {
            settings.set(
                AppSettings.LabelsHiddenInNavigation,
                hidden.flatMapTo(LinkedHashSet()) { label ->
                    if (label in renames) listOfNotNull(renames[label]) else listOf(label)
                },
            )
        }
    }

    private companion object {
        const val FEEDBACK_BUFFER = 8

        /**
         * How long a tab waits for the lists before it closes on a note hidden by something else.
         */
        const val UNLISTED_TIMEOUT_MILLIS = 2_000L
    }
}

/** What the hidden notes have (their tabs and chips), see [MainModel.hiddenSummary]. */
data class HiddenSummary(
    val counts: Map<NoteType, Int> = emptyMap(),
    val folders: Set<NoteFolder> = emptySet(),
)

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

/**
 * The counts of the menu, from the notes of the folder Notes. The notes of a label of
 * [hiddenLabels] are not counted in "Notes" and "Lists" (as the tabs of Android); the counts of the
 * labels and of the reminders are those of all the notes.
 */
internal fun List<StoredNote>.summary(hiddenLabels: Set<String> = emptySet()): OverviewSummary {
    val counts = HashMap<NoteType, Int>()
    val labelsByType = HashMap<NoteType, MutableSet<String>>()
    val labelCounts = HashMap<String, Int>()
    var reminderCount = 0
    forEach { stored ->
        val note = stored.note
        note.labels.forEach { labelCounts[it] = (labelCounts[it] ?: 0) + 1 }
        if (note.reminders.isNotEmpty()) reminderCount++
        if (note.labels.any(hiddenLabels::contains)) return@forEach
        counts[note.type] = (counts[note.type] ?: 0) + 1
        labelsByType.getOrPut(note.type) { LinkedHashSet() }.addAll(note.labels)
    }
    return OverviewSummary(
        counts = counts,
        labelsByType = labelsByType,
        labelCounts = labelCounts,
        reminderCount = reminderCount,
    )
}
