package com.klaver.notes.desktop.editor

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Stable
import com.klaver.notes.desktop.editor.document.DocumentViewerState
import com.klaver.notes.desktop.main.isEmpty
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A note open in a tab of the editor. What the tab shows of its note (title, type, colour, hidden
 * or not) is read from [note], which follows what is typed and what the database receives.
 */
@Stable
class EditorTab
internal constructor(
    /** The identity of the tab while it is open (a new note has no identity of its own yet). */
    val key: Long,
    /** Where the tab follows its note in the database and saves it; cancelled when it closes. */
    internal val scope: CoroutineScope,
    stateOf: (EditorTab) -> NoteEditorState,
    viewerOf: (EditorTab) -> DocumentViewerState? = { null },
) {
    /** The note of the tab and its editor: it lives as long as the tab, shown or not. */
    val state: NoteEditorState = stateOf(this)

    /**
     * The viewer of a document (its mode, zoom, page chosen, exports: sous-étape 18 of
     * `archive/document-scanning`), `null` for a note or a list. A note never becomes a document
     * (D27).
     */
    val viewer: DocumentViewerState? =
        if (state.note.type == NoteType.DOCUMENT) viewerOf(this) else null

    /** The identity of the note, `null` while a new note is not created. */
    val noteId: String?
        get() = state.id

    /** The note as the tab has it now. */
    val note: Note
        get() = state.note

    /**
     * Where the note of the tab is scrolled: kept while another tab is shown (or the list in its
     * place, in a narrow window), the tab shown again where it was left.
     */
    val scroll = ScrollState(0)

    private var textFocusRequested = false

    /** Asks the editor, when it is shown, to give the focus to the text of the note. */
    internal fun requestTextFocus(requested: Boolean = true) {
        textFocusRequested = requested
    }

    /**
     * Whether the tab was shown again since the editor last read this (a tab chosen, not a note
     * just opened): its text takes the focus, to be typed in at once. Read once.
     */
    fun takeTextFocusRequest(): Boolean = textFocusRequested.also { textFocusRequested = false }
}

/**
 * The notes open in the editor, one a tab (nouveau design, sous-étape 03): several notes stay open
 * at once, and the editor of each one ([NoteEditorState]) lives here, out of the composition, so
 * that it goes on while another tab is shown. For each tab, the rules of one editor hold:
 * - saved a short moment after each change, by Ctrl+S, **and when the tab is left** (another tab
 *   shown, [saveAll] when another screen takes its place or the app is locked) or closed (the last
 *   save runs in `writes`, which outlive the window: `PendingWrites`);
 * - its note is held for the synchronisation only while it has changes not saved yet;
 * - what the database receives for its note is merged into its editor, **shown or not**; a note
 *   deleted for good closes its tab; a note hidden by something else while the hidden notes are
 *   locked closes its tab too (nothing of it stays shown);
 * - a note is open once: opening it again shows its tab.
 *
 * The tab closed, the tab shown before it is shown again (the most recent first).
 *
 * Its functions are called on the thread of the interface; what an editor tells (a note created, a
 * note gone) may come from the coroutine of a save.
 *
 * @param scope the scope of the window: the saves and the observation of the tabs run in it
 * @param writes the writes that end even when the window closes (the last save of a tab)
 * @param hiddenNotesLocked whether the hidden notes are locked now: none is opened or kept
 * @param awaitUnlisted waits until the lists of the window don't show the note of this identity
 *   among the notes that are not hidden any more (it was hidden by something else): its tab closes
 *   then. Closed before, the screen the editor gives way to would be drawn with a list that still
 *   has the note, and its images would be read and kept in memory again
 * @param onEvent what the editors tell the window (the snackbar of a move, of a label taken away…)
 */
class EditorTabs(
    private val store: EditorStore,
    private val scope: CoroutineScope,
    private val writes: (suspend () -> Unit) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val hiddenNotesLocked: () -> Boolean = { true },
    private val awaitUnlisted: suspend (id: String) -> Unit = {},
    private val onEvent: (EditorEvent) -> Unit = {},
    /**
     * The viewer of the tab of a document, made with its tab ([EditorTab.viewer]): its note, its
     * identity, the scope of the tab.
     */
    private val documentViewer:
        (note: () -> Note, id: () -> String?, scope: CoroutineScope) -> DocumentViewerState =
        { note, id, scope ->
            DocumentViewerState(note, scope, noteId = id)
        },
) {
    private val lock = Any()
    private var nextKey = 1L

    /** The tabs in the order they were shown, the one shown last at the end. */
    private val recent = ArrayList<EditorTab>()

    private val _tabs = MutableStateFlow<List<EditorTab>>(emptyList())
    private val _active = MutableStateFlow<EditorTab?>(null)
    private val _activeNoteId = MutableStateFlow<String?>(null)

    /** The open tabs, in the order of the tab bar (a new one goes last). */
    val tabs: StateFlow<List<EditorTab>> = _tabs.asStateFlow()

    /** The tab shown, `null` when no note is open. */
    val active: StateFlow<EditorTab?> = _active.asStateFlow()

    /**
     * The identity of the note of the tab shown (its card is the open one), `null` without a tab or
     * while its new note is not created.
     */
    val activeNoteId: StateFlow<String?> = _activeNoteId.asStateFlow()

    /** The tab of the note [id], if it is open. */
    fun tabOf(id: String): EditorTab? = _tabs.value.firstOrNull { it.noteId == id }

    /**
     * Opens the note [id] in a tab and shows it; [note] is the note as it was read (the tab then
     * follows the database). Already open: its tab is shown. `null` for a hidden note while the
     * hidden notes are locked.
     */
    fun open(id: String, note: Note): EditorTab? =
        synchronized(lock) {
            val existing = tabOf(id)
            if (existing != null) {
                activate(existing)
                return existing
            }
            if (note.hidden && hiddenNotesLocked()) return null
            val tab = newTab(id, note)
            watch(tab, id)
            add(tab)
            tab
        }

    /**
     * Opens the new note [draft] in a tab and shows it: nothing is saved before it has some
     * content. It takes the place of the tab shown when that one is a new note still empty (new
     * notes asked in a row don't pile up).
     */
    fun openNew(draft: Note): EditorTab? =
        synchronized(lock) {
            if (draft.hidden && hiddenNotesLocked()) return null
            val empty = _active.value?.takeIf { it.noteId == null && it.note.isEmpty() }
            val tab = newTab(null, draft)
            add(tab)
            empty?.let(::close)
            tab
        }

    /** Shows [tab]; the tab left is saved now. */
    fun activate(tab: EditorTab) {
        synchronized(lock) {
            if (tab !in _tabs.value) return
            val left = _active.value
            if (left === tab) return
            // Leaving a tab saves it, without waiting for the moment after its last change
            left?.state?.saveNow()
            tab.requestTextFocus()
            recent.remove(tab)
            recent.add(tab)
            show(tab)
        }
    }

    /** Shows the tab after the one shown ([step] 1) or before it (-1), around the ends. */
    fun activateNext(step: Int = 1) {
        synchronized(lock) {
            val tabs = _tabs.value
            val index = tabs.indexOf(_active.value)
            if (index < 0 || tabs.size < 2) return
            activate(tabs[((index + step) % tabs.size + tabs.size) % tabs.size])
        }
    }

    fun activatePrevious() = activateNext(-1)

    /**
     * Closes [tab]: its last save (or the deletion of a note closed empty) runs in the writes that
     * outlive the window. The tab shown before it is shown again.
     */
    fun close(tab: EditorTab) {
        synchronized(lock) {
            if (tab !in _tabs.value) return
            _tabs.value -= tab
            recent.remove(tab)
            if (_active.value === tab) show(recent.lastOrNull())
            end(tab)
        }
    }

    /** Closes the tab shown; `false` if there is none. */
    fun closeActive(): Boolean {
        val tab = _active.value ?: return false
        close(tab)
        return true
    }

    /** Closes every tab (the window goes away, the app is quit): each one saves a last time. */
    fun closeAll() {
        synchronized(lock) {
            val tabs = _tabs.value
            _tabs.value = emptyList()
            recent.clear()
            show(null)
            tabs.forEach(::end)
        }
    }

    /** Closes the tabs of the hidden notes (they are locked again), each one saved. */
    fun closeHidden() {
        synchronized(lock) { _tabs.value.filter { it.note.hidden }.forEach(::close) }
    }

    /**
     * Saves now what every tab has not saved yet; the tabs stay open (another screen takes the
     * place of the editor, the app is locked).
     */
    fun saveAll() {
        _tabs.value.forEach { it.state.saveNow() }
    }

    private fun newTab(id: String?, note: Note): EditorTab {
        val parent = scope.coroutineContext
        val tabScope = CoroutineScope(parent + SupervisorJob(parent[Job]))
        return EditorTab(
            nextKey++,
            tabScope,
            stateOf = { tab ->
                NoteEditorState(
                    store = store,
                    scope = tabScope,
                    id = id,
                    initial = note,
                    writes = writes,
                    clock = clock,
                    onEvent = { event -> onTabEvent(tab, event) },
                )
            },
            viewerOf = { tab -> documentViewer({ tab.state.note }, { tab.state.id }, tabScope) },
        )
    }

    /** [tab] after the others, shown. */
    private fun add(tab: EditorTab) {
        _tabs.value += tab
        activate(tab)
        // A note just opened is not "chosen": the editor decides what takes the focus
        tab.requestTextFocus(false)
    }

    private fun show(tab: EditorTab?) {
        _active.value = tab
        _activeNoteId.value = tab?.noteId
    }

    private fun end(tab: EditorTab) {
        tab.state.close()
        tab.scope.cancel()
    }

    /**
     * [tab] follows its note [id] in the database, shown or not: what is written for it (by the
     * synchronisation, the main window, a test command) is merged into its editor.
     */
    private fun watch(tab: EditorTab, id: String) {
        tab.scope.launch {
            store.observe(id).collect { stored ->
                tab.state.onStored(stored)
                // Hidden by something else (the other device, the selection) while the hidden
                // notes are locked: nothing of it stays shown
                if (tab.note.hidden && hiddenNotesLocked()) {
                    awaitUnlisted(id)
                    close(tab)
                }
            }
        }
    }

    private fun onTabEvent(tab: EditorTab, event: EditorEvent) {
        when (event) {
            is EditorEvent.Created ->
                synchronized(lock) {
                    if (tab in _tabs.value) {
                        watch(tab, event.id)
                        if (_active.value === tab) _activeNoteId.value = event.id
                    }
                }
            // Deleted for good by something else: its tab closes
            EditorEvent.NoteGone -> close(tab)
            else -> Unit
        }
        onEvent(event)
    }
}
