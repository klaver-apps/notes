package com.klaver.notes.desktop.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.list.ItemMatch
import com.klaver.notes.desktop.editor.list.ListEditorState
import com.klaver.notes.desktop.editor.list.ListItemSort
import com.klaver.notes.desktop.editor.list.listItemsOfText
import com.klaver.notes.desktop.main.isEmpty
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.shared.merge.outOfTheBinIfRewritten
import com.klaver.notes.shared.model.MAX_NOTE_TEXT_LENGTH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.dateWithoutMove
import com.klaver.notes.shared.model.datedForSave
import com.klaver.notes.shared.model.isSameAs
import com.klaver.notes.shared.text.ArrowReplacement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the editor tells the window. */
sealed interface EditorEvent {
    /** A note was created: the identity of the note of the editor. */
    data class Created(val id: String) : EditorEvent

    /** Text typed or pasted beyond [max] characters was cut. */
    data class TextTruncated(val max: Int) : EditorEvent

    /** [label] was taken from the note: "Undo" gives it back. */
    data class LabelRemoved(val label: String, val undo: () -> Unit) : EditorEvent

    /**
     * The note [id] was moved from the editor (archived, put in the bin, restored) and saved:
     * "Undo" puts it back in [from], with [dateWithoutMove] when the bin is involved.
     */
    data class Moved(
        val id: String,
        val from: NoteFolder,
        val to: NoteFolder,
        val dateWithoutMove: Long,
    ) : EditorEvent

    /**
     * The note [id] was hidden ([hidden]) or shown again from the editor and saved: "Undo" gives it
     * back its place (sous-étape 13).
     */
    data class HiddenChanged(val id: String, val hidden: Boolean) : EditorEvent

    /** The note was deleted for good by something else while it was open: the editor closes. */
    data object NoteGone : EditorEvent
}

/**
 * A note in the editor: its title and its text as the fields show them (with the selection and the
 * formatting), the rest of the note, the history of "Undo", and the saves. As `NoteModel` and
 * `EditActivity` of Notes Android:
 * - the note is saved a short moment after each change ([SAVE_DELAY_MILLIS]) and when the editor
 *   closes ([close]), with the dates of Android ([datedForSave]); a new note is created once it has
 *   some content; a note closed empty is deleted for good;
 * - the editor holds the note for the synchronisation (`EditingNotes`) only while it has changes
 *   not saved yet, from the first one to the save that writes them: what is received for it then
 *   waits (the text being typed is not changed under the cursor). Otherwise, the note is not held:
 *   what the synchronisation receives for it is written at once, and shown in the editor
 *   (sous-étape 27);
 * - what changes the note in the database while it is open (a change received by the
 *   synchronisation, a label renamed, an action of the main window, a test command) is merged into
 *   the editor ([onStored]), and a save never writes over it ([EditorStore.save]).
 *
 * Its functions are called on the thread of the interface, the saves run in [scope] (the one of its
 * tab, in the window: [EditorTabs]), the last one in [writes] (which outlives the window). The text
 * fields call [onTitleChange] and [onBodyChange]. It lives out of the composition, as long as its
 * tab: shown or not, it saves and follows its note.
 */
@Stable
class NoteEditorState(
    private val store: EditorStore,
    private val scope: CoroutineScope,
    id: String?,
    initial: Note,
    private val writes: (suspend () -> Unit) -> Unit = { block -> scope.launch { block() } },
    private val clock: () -> Long = System::currentTimeMillis,
    private val onEvent: (EditorEvent) -> Unit = {},
    /**
     * Where the checked items of a list go: the default of Android, which has no such setting any
     * more (preferences schema 4: `listItemSorting` keeps its default).
     */
    private val listSorting: ListItemSort = ListItemSort.DEFAULT,
) {
    /** The identity of the note, `null` while a new note is not created. */
    var id: String? by mutableStateOf(id)
        private set

    /**
     * The note as the editor has it now: [title] trimmed, [body] and its formatting, and all the
     * rest. Its date of modification is the one of the last save.
     */
    var note: Note by mutableStateOf(initial)
        private set

    var title: TextFieldValue by mutableStateOf(TextFieldValue(initial.title))
        private set

    var body: TextFieldValue by mutableStateOf(TextFieldValue(initial.body))
        private set

    /** The formatting of [body]. */
    var runs: List<StyleRun> by
        mutableStateOf(initial.spans.toStyleRuns().within(initial.body.length))
        private set

    val history = EditHistory()

    /** What the fields read from the clipboard: a paste keeps its aliases of arrows. */
    val pastes = EditorPastes()

    /** The note in the database the editor's note comes from; `null` for a new note. */
    private var base: Note? = if (id != null) initial else null

    /**
     * The revision [base] has in the database, once known (a save, a version told by [onStored]): a
     * version told afterwards with an older revision is one the editor has already, merged by a
     * save that came first; merged again it would undo what was typed since and double its lines
     * (sous-étape 28).
     */
    private var baseRevision: Long? = null

    /**
     * Whether the editor holds the note for the synchronisation: while it has changes not saved yet
     * ([changed] to [releaseIfSaved]).
     */
    private var holding = false

    private val mutex = Mutex()
    private var saveJob: Job? = null

    /** Closed: nothing is saved any more but by [close]. */
    var isClosed = false
        private set

    /** Deleted for good (by the editor or by something else): nothing is saved any more. */
    private var deleted = false
    private var deleteOnClose = false

    /** The move made in the editor, told once the note is saved ([EditorEvent.Moved]). */
    private var moveFrom: NoteFolder? = null

    /** Whether the note was hidden when the editor hid it or showed it again. */
    private var hiddenFrom: Boolean? = null

    /** The items of a list, `null` for a note. */
    var list: ListEditorState? by mutableStateOf(null)
        private set

    init {
        if (initial.type == NoteType.LIST) {
            val list = newList(initial.items)
            // As Android: an empty list gets an item to write in, with the focus
            if (list.manager.allItems.isEmpty()) list.focusFirst()
            this.list = list
            // The items as the editor has them (Android saves them so when it closes)
            note = note.copy(items = list.noteItems())
        }
    }

    private fun newList(items: List<NoteItem>): ListEditorState =
        ListEditorState(
            items,
            sorting = listSorting,
            clock = clock,
            noteKey = id,
            onStep = { step ->
                history.push(step)
                itemsChanged()
            },
            onItemsChanged = ::itemsChanged,
            onSeal = history::seal,
            onEndSearch = { if (searchQuery != null) closeSearch() },
            pastes = pastes,
        )

    /** The items of the list changed: the note follows them. */
    private fun itemsChanged() {
        val list = list ?: return
        update { it.copy(items = list.noteItems()) }
    }

    // --- The text fields ---

    /**
     * The title field changed (typing, paste, cut, selection). The alias of an arrow typed becomes
     * its arrow, a step of "Undo" of its own.
     */
    fun onTitleChange(value: TextFieldValue) {
        val old = title
        if (value.text == old.text) {
            if (value.selection != old.selection) history.seal()
            title = value
            return
        }
        val pasted = pastes.take()
        val typed =
            detectEdit(
                old.text,
                old.selection.start,
                old.selection.end,
                value.text,
                value.selection.end,
            ) ?: return
        // One line: a new line pasted is a space (Enter goes to the text, see the screen)
        val edit =
            limited(typed.copy(inserted = typed.inserted.replace('\n', ' ')), old.text.length)
        val newValue =
            if (edit == typed) value
            else
                TextFieldValue(edit.applyTo(old.text), TextRange(edit.start + edit.inserted.length))
        history.push(
            change(
                EditorField.TITLE,
                old.text,
                edit,
                emptyList(),
                emptyList(),
                old.selection,
                newValue.selection,
            )
        )
        title = newValue
        typedArrow(old, newValue, pasted)?.let { arrow ->
            history.push(arrowChange(EditorField.TITLE, newValue, arrow, emptyList(), emptyList()))
            title = newValue.withArrow(arrow)
        }
        note = note.copy(title = title.text.trim())
        changed()
    }

    /**
     * The text field changed (typing, paste, cut, selection, composition of a character). The alias
     * of an arrow typed becomes its arrow, a step of "Undo" of its own; not in monospace text.
     */
    fun onBodyChange(value: TextFieldValue) {
        val old = body
        if (value.text == old.text) {
            if (value.selection != old.selection) history.seal()
            body = value
            return
        }
        val pasted = pastes.take()
        val typed =
            detectEdit(
                old.text,
                old.selection.start,
                old.selection.end,
                value.text,
                value.selection.end,
            ) ?: return
        val edit = limited(typed, old.text.length)
        val newValue =
            if (edit == typed) value
            else
                TextFieldValue(edit.applyTo(old.text), TextRange(edit.start + edit.inserted.length))
        var newRuns = runs.afterEdit(edit)
        if (edit.inserted.length > 1) newRuns = newRuns.withPasted(edit)
        history.push(
            change(
                EditorField.BODY,
                old.text,
                edit,
                runs,
                newRuns,
                old.selection,
                newValue.selection,
            )
        )
        setBody(newValue, newRuns)
        typedArrow(old, newValue, pasted)
            ?.takeUnless { newRuns.hasFormat(it.start, it.end, TextFormat.MONOSPACE) }
            ?.let { arrow ->
                val arrowRuns = newRuns.afterEdit(TextEdit(arrow.start, arrow.end, arrow.arrow))
                history.push(arrowChange(EditorField.BODY, newValue, arrow, newRuns, arrowRuns))
                setBody(newValue.withArrow(arrow), arrowRuns)
            }
        changed()
    }

    /**
     * The step of "Undo" of [arrow] put in place of its alias in [value] of [field]: undone, the
     * alias typed comes back, the cursor after it. Never one step with the typing before or after.
     */
    private fun arrowChange(
        field: EditorField,
        value: TextFieldValue,
        arrow: ArrowReplacement,
        runsBefore: List<StyleRun>,
        runsAfter: List<StyleRun>,
    ) =
        FieldChange(
            field,
            arrow.start,
            value.text.substring(arrow.start, arrow.end),
            arrow.arrow,
            runsBefore,
            runsAfter,
            value.selection,
            TextRange(arrow.start + arrow.arrow.length),
            FieldChange.Kind.OTHER,
            clock(),
        )

    /**
     * The formatting of text pasted at [edit]: the formatting it had when it was copied in an
     * editor of the app, else its web addresses become links (as Android does for a pasted text).
     */
    private fun List<StyleRun>.withPasted(edit: TextEdit): List<StyleRun> {
        val copied = EditorClipboard.formattingOf(edit.inserted)
        var result = this
        if (copied != null) {
            copied.forEach { run ->
                result =
                    result.withFormat(
                        run.start + edit.start,
                        run.end + edit.start,
                        run.format,
                        run.url,
                    )
            }
        } else {
            edit.inserted.findWebUrls().forEach { range ->
                val start = edit.start + range.first
                val end = edit.start + range.last + 1
                if (!result.hasFormat(start, end, TextFormat.LINK)) {
                    result =
                        result.withFormat(
                            start,
                            end,
                            TextFormat.LINK,
                            edit.inserted.substring(range),
                        )
                }
            }
        }
        return result
    }

    /**
     * [edit] cut so that the text stays at most [MAX_NOTE_TEXT_LENGTH] characters long, as the
     * length filter of Android (told by [EditorEvent.TextTruncated]).
     */
    private fun limited(edit: TextEdit, oldLength: Int): TextEdit {
        val room = MAX_NOTE_TEXT_LENGTH - (oldLength - edit.removedLength)
        if (edit.inserted.length <= room) return edit
        var keep = room.coerceAtLeast(0)
        // Never half a character
        if (keep > 0 && edit.inserted[keep - 1].isHighSurrogate()) keep--
        onEvent(EditorEvent.TextTruncated(MAX_NOTE_TEXT_LENGTH))
        return edit.copy(inserted = edit.inserted.take(keep))
    }

    /** The text field copies [selection] of the text: its formatting goes with it, for a paste. */
    fun onCopy(selection: TextRange = body.selection) {
        if (selection.collapsed) return
        val start = selection.min
        val end = selection.max.coerceAtMost(body.text.length)
        EditorClipboard.record(
            body.text.substring(start, end),
            runs
                .filter { it.overlaps(start, end) }
                .map {
                    it.copy(
                        start = maxOf(it.start, start) - start,
                        end = minOf(it.end, end) - start,
                    )
                },
        )
    }

    // --- Formatting ---

    /** The selection of the text, when some text is selected. */
    private val selectedRange: IntRange?
        get() {
            val selection = body.selection
            if (selection.collapsed) return null
            return selection.min until selection.max.coerceAtMost(body.text.length)
        }

    /** Whether the selected text has [format] (the button of the panel is on). */
    fun hasFormat(format: TextFormat): Boolean {
        val range = selectedRange ?: return false
        return runs.hasFormat(range.first, range.last + 1, format)
    }

    /**
     * Puts the selected text in [format], or takes it off if some of it has it already, as the "Aa"
     * panel of Android. Nothing without a selection.
     */
    fun toggleFormat(format: TextFormat) {
        val range = selectedRange ?: return
        val start = range.first
        val end = range.last + 1
        applyRuns(
            if (runs.hasFormat(start, end, format)) runs.withoutFormat(start, end, format)
            else runs.withFormat(start, end, format)
        )
    }

    /** Takes every style off the selected text, links included ("Clear formatting"). */
    fun clearFormatting() {
        val range = selectedRange ?: return
        applyRuns(runs.withoutFormat(range.first, range.last + 1))
    }

    /** Selects the word at (or just before) the cursor ("Select word" of the panel). */
    fun selectWord(): Boolean {
        val word = body.text.wordAt(body.selection.end) ?: return false
        body = body.copy(selection = TextRange(word.first, word.last + 1))
        history.seal()
        return true
    }

    private fun applyRuns(newRuns: List<StyleRun>) {
        if (newRuns == runs) return
        val selection = body.selection
        history.push(
            FieldChange(
                EditorField.BODY,
                0,
                "",
                "",
                runs,
                newRuns,
                selection,
                selection,
                FieldChange.Kind.OTHER,
                clock(),
            )
        )
        history.seal()
        setBody(body, newRuns)
        changed()
    }

    // --- Links ---

    /** The link the cursor is in, or that the selection has a part of. */
    val selectedLink: StyleRun?
        get() = runs.linkAt(body.selection.min, body.selection.max)

    /** The text of [link]. */
    fun textOf(link: StyleRun): String =
        body.text.substring(
            link.start.coerceIn(0, body.text.length),
            link.end.coerceIn(0, body.text.length),
        )

    /** The selected text, which "Link…" makes a link. */
    val selectedText: String
        get() = selectedRange?.let { body.text.substring(it) } ?: ""

    /**
     * Makes [text] a link to [url] in place of the selection (or at the cursor), as the link dialog
     * of Android: the text replaces the selection, the link covers it. A blank text shows [url].
     */
    fun addLink(text: String, url: String) {
        val selection = body.selection
        val display = text.ifBlank { url }
        replaceBody(selection.min, selection.max, display) { runs, start, end ->
            runs
                .withoutFormat(start, end, TextFormat.LINK)
                .withFormat(start, end, TextFormat.LINK, url)
        }
    }

    /** Changes [link]: its text (when it changed) and its address. */
    fun editLink(link: StyleRun, text: String, url: String) {
        val display = text.ifBlank { url }
        val textChanged = display != textOf(link)
        replaceBody(link.start, link.end, if (textChanged) display else null) { runs, start, end ->
            runs
                .filterNot { it == link }
                .withoutFormat(start, end, TextFormat.LINK)
                .withFormat(start, end, TextFormat.LINK, url)
        }
    }

    /**
     * Removes [link]; its text too when it is the address itself or the link opens a note, as
     * "Remove link" of Android (the text would mean nothing without the link).
     */
    fun removeLink(link: StyleRun) {
        val url = link.url.orEmpty()
        if (url.isNoteUrl() || url == textOf(link)) {
            replaceBody(link.start, link.end, "") { runs, _, _ -> runs }
        } else {
            applyRuns(runs.filterNot { it == link })
        }
    }

    /**
     * Replaces the characters [start] to [end] of the text by [inserted] (`null`: the text stays),
     * then [format]s the runs over the new characters, as one step of "Undo".
     */
    private fun replaceBody(
        start: Int,
        end: Int,
        inserted: String?,
        format: (List<StyleRun>, Int, Int) -> List<StyleRun>,
    ) {
        val old = body
        val oldText = old.text
        val from = start.coerceIn(0, oldText.length)
        val to = end.coerceIn(from, oldText.length)
        val edit = inserted?.let { limited(TextEdit(from, to, it), oldText.length) }
        val newText = edit?.applyTo(oldText) ?: oldText
        val newEnd = if (edit != null) from + edit.inserted.length else to
        val newRuns = format(edit?.let { runs.afterEdit(it) } ?: runs, from, newEnd)
        val selection = TextRange(newEnd)
        history.push(
            FieldChange(
                EditorField.BODY,
                from,
                if (edit != null) oldText.substring(from, to) else "",
                edit?.inserted ?: "",
                runs,
                newRuns,
                old.selection,
                selection,
                FieldChange.Kind.OTHER,
                clock(),
            )
        )
        history.seal()
        setBody(TextFieldValue(newText, selection), newRuns)
        changed()
    }

    // --- Undo, redo ---

    /** Takes back the last change of the text; returns the field it was made in. */
    fun undo(): EditorField? = history.undo()?.also { apply(it, undo = true) }?.field

    /** Makes again the change taken back; returns the field it was made in. */
    fun redo(): EditorField? = history.redo()?.also { apply(it, undo = false) }?.field

    private fun apply(step: EditStep, undo: Boolean) {
        when (step) {
            is FieldChange -> apply(step, undo)
            is ListStep -> {
                list?.restore(if (undo) step.before else step.after)
                list?.let { list -> note = note.copy(items = list.noteItems()) }
                changed()
            }
        }
    }

    private fun apply(change: FieldChange, undo: Boolean) {
        val selection = if (undo) change.selectionBefore else change.selectionAfter
        when (change.field) {
            EditorField.TITLE -> {
                val text = if (undo) change.undo(title.text) else change.redo(title.text)
                title = TextFieldValue(text, selection.within(text.length))
                note = note.copy(title = text.trim())
            }
            EditorField.BODY -> {
                val text = if (undo) change.undo(body.text) else change.redo(body.text)
                setBody(
                    TextFieldValue(text, selection.within(text.length)),
                    (if (undo) change.runsBefore else change.runsAfter).within(text.length),
                )
            }
            EditorField.ITEMS -> Unit
        }
        changed()
    }

    // --- The rest of the note ---

    fun setPinned(pinned: Boolean) = update { it.copy(pinned = pinned) }

    fun setColor(color: String) = update { it.copy(color = color) }

    /** Gives [label] to the note ([checked]) or takes it away. */
    fun setLabel(label: String, checked: Boolean) = update { note ->
        when {
            checked && label !in note.labels -> note.copy(labels = note.labels + label)
            !checked && label in note.labels -> note.copy(labels = note.labels - label)
            else -> note
        }
    }

    /**
     * Takes [label] away, with "Undo" ([EditorEvent.LabelRemoved]), as a tag of Android: "Undo"
     * puts it back at its place; after the editor is closed, in the note of the database.
     */
    fun removeLabel(label: String) {
        val index = note.labels.indexOf(label)
        if (index < 0) return
        setLabel(label, false)
        onEvent(
            EditorEvent.LabelRemoved(label) {
                val id = id
                if (!isClosed) update { it.copy(labels = it.labels.withLabelAt(label, index)) }
                else if (id != null) writes { store.addLabel(id, label, index) }
            }
        )
    }

    // --- Attachments (sous-étape 12) ---

    /**
     * Adds [images] (already in the attachments) after the images of the note, as Android adds
     * those chosen. Not a step of "Undo" (as Android).
     */
    fun addImages(images: List<NoteFile>) {
        if (images.isEmpty()) return
        update { it.copy(images = it.images + images.filter { image -> image !in it.images }) }
    }

    /** Takes [image] from the note (its file is deleted later, see `AttachmentStore`). */
    fun removeImage(image: NoteFile) = update { it.copy(images = it.images - image) }

    fun addFiles(files: List<NoteFile>) {
        if (files.isEmpty()) return
        update { it.copy(files = it.files + files.filter { file -> file !in it.files }) }
    }

    fun removeFile(file: NoteFile) = update { it.copy(files = it.files - file) }

    /** Adds a recording just made, after the others. */
    fun addAudio(audio: NoteAudio) = update {
        if (audio in it.audios) it else it.copy(audios = it.audios + audio)
    }

    fun removeAudio(audio: NoteAudio) = update { it.copy(audios = it.audios - audio) }

    /** Whether the menu offers [convert]: a document is never converted, in any direction (D27). */
    val canConvert: Boolean
        get() = note.type != NoteType.DOCUMENT

    /**
     * Makes the note a list, or the list a note ("Convert to list", "Convert to note" of Android,
     * `NoteModel.convertTo`): the lines of the text become items (their list syntax taken off), the
     * items the lines of the text. The history starts again, as in the editor Android opens then.
     */
    fun convert() {
        if (!canConvert) return
        val list = list
        if (list != null) {
            val text = list.shownBodies().joinToString("\n")
            this.list = null
            body = TextFieldValue(text)
            runs = emptyList()
            note =
                note.copy(
                    type = NoteType.NOTE,
                    body = text,
                    spans = emptyList(),
                    items = emptyList(),
                )
        } else {
            val items = listItemsOfText(body.text)
            body = TextFieldValue("")
            runs = emptyList()
            note = note.copy(type = NoteType.LIST, body = "", spans = emptyList(), items = items)
            this.list = newList(items)
        }
        closeSearch()
        history.clear()
        changed()
    }

    /**
     * Moves the note to [folder] (archive, bin, restore): saved when the editor closes, which the
     * screen does next ([EditorEvent.Moved] then offers "Undo").
     */
    fun moveTo(folder: NoteFolder) {
        if (folder == note.folder) return
        if (moveFrom == null) moveFrom = note.folder
        update { it.copy(folder = folder) }
    }

    /**
     * Hides the note ([hidden]) or shows it again: saved when the editor closes, which the screen
     * does next ([EditorEvent.HiddenChanged] then offers "Undo"). A move for the dates.
     */
    fun setHidden(hidden: Boolean) {
        if (hidden == note.hidden) return
        if (hiddenFrom == null) hiddenFrom = note.hidden
        update { it.copy(hidden = hidden) }
    }

    /** Deletes the note for good when the editor closes ("Delete forever" of a note of the bin). */
    fun deleteForever() {
        deleteOnClose = true
    }

    private inline fun update(transform: (Note) -> Note) {
        val updated = transform(note)
        if (updated == note) return
        note = updated
        changed()
    }

    // --- Saves ---

    /** Something changed: the note is saved a short moment later. */
    private fun changed() {
        if (isClosed) return
        // Held until saved: what the synchronisation receives for it meanwhile waits
        id?.let(::hold)
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MILLIS)
            // Once started, a save is never cancelled: its note would be written without the
            // editor knowing it
            withContext(NonCancellable) { save() }
        }
    }

    /**
     * Saves the note now instead of a moment after its last change, without waiting for the save:
     * its tab is left, another screen takes the place of the editor, the app is locked (new design,
     * sous-étape 03). Nothing is written if nothing changed.
     */
    fun saveNow() {
        if (isClosed) return
        saveJob?.cancel()
        saveJob = scope.launch { withContext(NonCancellable) { save() } }
    }

    /** Saves the note now (if it changed); `false` if nothing was written. */
    suspend fun save(): Boolean = mutex.withLock {
        if (isClosed) false else saveLocked().also { releaseIfSaved() }
    }

    private suspend fun saveLocked(): Boolean {
        if (deleted || deleteOnClose) return false
        val snapshot = note
        val id = id
        if (id == null) {
            if (snapshot.isEmpty()) return false
            val created = snapshot.copy(modifiedTimestamp = clock()).canonical()
            val newId = store.create(created)
            this.id = newId
            base = created
            hold(newId)
            onEvent(EditorEvent.Created(newId))
            note = note.copy(modifiedTimestamp = created.modifiedTimestamp)
            return true
        }
        val base = base ?: return false
        // Written in while in the bin: it leaves it (B3 of 21f)
        val toSave =
            snapshot.datedForSave(base, clock())?.outOfTheBinIfRewritten(base) ?: return false
        val saved = store.saveStored(id, base, toSave)
        if (saved == null) {
            gone()
            return false
        }
        val written = saved.note
        this.base = written
        baseRevision = saved.revision
        if (written == toSave.canonical()) {
            note = note.copy(modifiedTimestamp = written.modifiedTimestamp, folder = written.folder)
        } else {
            // Merged with a change of the database: what was typed since the save goes on it
            rebase(snapshot, written)
        }
        return true
    }

    /**
     * The note [stored] in the database changed (or was deleted): what changed is merged into the
     * note of the editor, which is saved again if it differs. Its own saves change nothing.
     */
    suspend fun onStored(stored: StoredNote?) = mutex.withLock {
        val id = id ?: return@withLock
        if (isClosed || deleted) return@withLock
        if (stored == null) {
            gone()
            return@withLock
        }
        val remote = stored.note
        val base = base ?: return@withLock
        // Older than the version the editor comes from: it has it already
        if (baseRevision?.let { stored.revision < it } == true) return@withLock
        baseRevision = stored.revision
        if (remote.canonical() == base.canonical()) return@withLock
        val merged = mergeNote(id, base, note, localDeleted = false, remote).note ?: remote
        this.base = remote
        // Nothing of the note in the log: only that the editor followed it
        AppLog.info("Note ouverte : version changée en base montrée dans l'éditeur")
        applyMerged(merged)
        if (!merged.isSameAs(remote)) changed() else releaseIfSaved()
    }

    /** The note of the editor after the database changed from [from] to [to] meanwhile. */
    private fun rebase(from: Note, to: Note) {
        val merged = mergeNote(id.orEmpty(), from, note, localDeleted = false, to).note ?: to
        applyMerged(merged)
        if (!merged.isSameAs(to)) changed()
    }

    /** The note [merged] in the editor, the fields following its title and its text. */
    private fun applyMerged(merged: Note) {
        val textChanged =
            merged.title != note.title ||
                merged.body != note.body ||
                merged.spans != note.spans ||
                merged.items != note.items
        if (merged.title != note.title) {
            title =
                TextFieldValue(merged.title, title.selection.following(title.text, merged.title))
        }
        if (merged.body != body.text || merged.spans != note.spans) {
            body = TextFieldValue(merged.body, body.selection.following(body.text, merged.body))
            runs = merged.spans.toStyleRuns().within(merged.body.length)
        }
        if (merged.type != note.type) {
            list = if (merged.type == NoteType.LIST) newList(merged.items) else null
        } else if (merged.items != note.items) {
            list?.load(merged.items)
        }
        note = merged
        list?.let { list -> note = note.copy(items = list.noteItems()) }
        if (textChanged) {
            // The steps of "Undo" were made on a text that is not there any more
            history.clear()
        }
    }

    private fun gone() {
        deleted = true
        onEvent(EditorEvent.NoteGone)
    }

    private fun hold(id: String) {
        if (holding) return
        store.beginEditing(id)
        holding = true
    }

    /**
     * The note is not held any more once everything the editor has is saved: what the
     * synchronisation received for it meanwhile is written, then merged here ([onStored]). A change
     * typed during the save keeps it held, until the save that writes it.
     */
    private fun releaseIfSaved() {
        val id = id ?: return
        val base = base ?: return
        if (!holding || isClosed || deleted || deleteOnClose) return
        if (!note.canonical().isSameAs(base.canonical())) return
        store.endEditing(id)
        holding = false
    }

    /**
     * Closes the editor: the last save (or the deletion of a note closed empty, or deleted for
     * good), then the note is not held any more. Runs in [writes]: it ends even when the window
     * closes.
     */
    fun close() {
        if (isClosed) return
        isClosed = true
        saveJob?.cancel()
        writes { withContext(NonCancellable) { mutex.withLock { finalSave() } } }
    }

    private suspend fun finalSave() {
        val snapshot = note
        val id = id
        val base = base
        try {
            when {
                deleted -> Unit
                deleteOnClose && id != null -> store.deleteForever(id)
                id == null || base == null -> {
                    if (!snapshot.isEmpty()) {
                        val newId =
                            store.create(snapshot.copy(modifiedTimestamp = clock()).canonical())
                        // Told as the other creations: the window keeps the tabs it closed
                        this.id = newId
                        onEvent(EditorEvent.Created(newId))
                    }
                }
                snapshot.isEmpty() -> store.deleteEmptied(id, base, snapshot)
                else -> {
                    val now = clock()
                    val toSave = snapshot.datedForSave(base, now)
                    if (toSave != null && store.save(id, base, toSave) != null) {
                        val wasHidden = hiddenFrom
                        if (wasHidden != null && wasHidden != snapshot.hidden) {
                            onEvent(EditorEvent.HiddenChanged(id, snapshot.hidden))
                        }
                        val from = moveFrom
                        if (from != null && from != snapshot.folder) {
                            onEvent(
                                EditorEvent.Moved(
                                    id,
                                    from,
                                    snapshot.folder,
                                    snapshot.dateWithoutMove(base, now),
                                )
                            )
                        }
                    }
                }
            }
        } finally {
            if (holding && id != null) store.endEditing(id)
        }
    }

    // --- Search in the note ---

    /** The search in the note: `null` when it is closed. */
    var searchQuery: String? by mutableStateOf(null)
        private set

    /** The occurrence of the search shown, among [searchResults]. */
    var searchPosition by mutableIntStateOf(-1)
        private set

    /** Where the searched text is in the text of the note. */
    val searchResults: List<IntRange> by derivedStateOf {
        searchQuery?.takeIf { list == null }?.let { body.text.occurrencesOf(it) } ?: emptyList()
    }

    /** Where the searched text is in the items of a list, in the order shown. */
    val listMatches: List<ItemMatch> by derivedStateOf {
        val list = list
        val query = searchQuery
        if (list == null || query == null) emptyList()
        else {
            // Read: the matches follow the changes of the items
            list.version
            list.matches(query)
        }
    }

    /** How many times the searched text is found. */
    val searchCount: Int
        get() = if (list != null) listMatches.size else searchResults.size

    fun openSearch() {
        if (searchQuery == null) searchQuery = ""
    }

    fun setSearch(query: String) {
        searchQuery = query
        searchPosition = if (searchCount == 0) -1 else 0
    }

    /** The next occurrence ([step] 1) or the previous one (-1), around the ends. */
    fun moveSearch(step: Int) {
        val count = searchCount
        if (count == 0) return
        searchPosition = ((searchPosition + step) % count + count) % count
    }

    fun closeSearch() {
        searchQuery = null
        searchPosition = -1
    }

    // --- Helpers ---

    private fun setBody(value: TextFieldValue, newRuns: List<StyleRun>) {
        body = value
        runs = newRuns
        note = note.copy(body = value.text, spans = newRuns.toNoteSpans())
        if (searchQuery != null) {
            searchPosition = searchPosition.coerceAtMost(searchResults.size - 1)
        }
    }

    private fun change(
        field: EditorField,
        oldText: String,
        edit: TextEdit,
        runsBefore: List<StyleRun>,
        runsAfter: List<StyleRun>,
        selectionBefore: TextRange,
        selectionAfter: TextRange,
    ): FieldChange {
        val removed = oldText.substring(edit.start, edit.end)
        return FieldChange(
            field,
            edit.start,
            removed,
            edit.inserted,
            runsBefore,
            runsAfter,
            selectionBefore,
            selectionAfter,
            FieldChange.kindOf(removed, edit.inserted),
            clock(),
        )
    }

    companion object {
        /** A note is saved this long after its last change (and when the editor closes). */
        const val SAVE_DELAY_MILLIS = 1_000L
    }
}

/** These labels with [label] at [index] (or at the end), if they don't have it. */
internal fun List<String>.withLabelAt(label: String, index: Int): List<String> =
    if (label in this) this else toMutableList().apply { add(index.coerceIn(0, size), label) }

/** The text [this] edit makes of [text]. */
fun TextEdit.applyTo(text: String): String = text.replaceRange(start, end, inserted)

private fun TextRange.within(length: Int) =
    TextRange(start.coerceIn(0, length), end.coerceIn(0, length))

/**
 * This selection of [old] in [new], a text changed by something else than the field: it follows the
 * text around the part that changed (the smallest change between the two texts).
 */
internal fun TextRange.following(old: String, new: String): TextRange {
    if (old == new) return this
    val prefix = old.commonPrefixWith(new).length
    val suffix =
        old.commonSuffixWith(new).length.coerceAtMost(minOf(old.length, new.length) - prefix)
    val oldEnd = old.length - suffix
    val newEnd = new.length - suffix
    fun map(position: Int): Int =
        when {
            position <= prefix -> position
            position >= oldEnd -> position + (newEnd - oldEnd)
            else -> newEnd
        }
    return TextRange(map(start), map(end)).within(new.length)
}

/**
 * The formatting of the last text copied from an editor of the app: pasted in an editor, the text
 * gets it back (the clipboard of the system only keeps the text).
 */
object EditorClipboard {
    private var text: String? = null
    private var runs: List<StyleRun> = emptyList()

    fun record(text: String, runs: List<StyleRun>) {
        this.text = text
        this.runs = runs
    }

    /** The formatting of [text] when it is the text copied last, `null` otherwise. */
    fun formattingOf(text: String): List<StyleRun>? = if (text == this.text) runs else null
}
