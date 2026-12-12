package com.klaver.notes.desktop.editor.list

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.editor.EditorPastes
import com.klaver.notes.desktop.editor.FieldChange
import com.klaver.notes.desktop.editor.ListStep
import com.klaver.notes.desktop.editor.detectEdit
import com.klaver.notes.desktop.editor.following
import com.klaver.notes.desktop.editor.occurrencesOf
import com.klaver.notes.desktop.editor.typedArrow
import com.klaver.notes.desktop.editor.withArrow
import com.klaver.notes.shared.model.MAX_NOTE_TEXT_LENGTH
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.text.ArrowReplacement

/** A request to give the focus to the item [id], its cursor at [cursor] (`null`: at its end). */
@Immutable data class ItemFocusRequest(val id: Int, val cursor: Int?, val serial: Int)

/** A request to bring the item [id] into view, moved away (see [ListEditorState.movedAway]). */
@Immutable data class ItemRevealRequest(val id: Int, val serial: Int)

/**
 * The checked subtasks closing a task, shown above the first of them: their [count], whether they
 * are [expanded], and the button adding a subtask before them.
 */
@Immutable data class CheckedSubtasksHeader(val count: Int, val expanded: Boolean)

/**
 * An item of the list as the screen shows it (what `ListItemAdapterBase` and `ListItemVH` of
 * Android work out for each item).
 *
 * @property position its place among the unchecked items, or in the checked section ([inChecked])
 * @property subtaskCount the number of subtasks of a task
 * @property openSubtaskCount the number of its subtasks not checked (to do or in progress): the
 *   badge of the task folded by the user (while a task is dragged, the badge shows [subtaskCount])
 * @property foldedAway hidden: a subtask of a folded task, or among the folded checked subtasks
 *   closing a task (but the first, which shows their header)
 * @property rowShown whether the item itself is shown (not only the header above it)
 * @property addSubtaskAfter "Subtask" under it: the last subtask of a task
 * @property draggable whether it can be dragged (not a checked item with auto-sort)
 * @property canIndent whether it can be indented or unindented (not the first item, not checked)
 * @property inProgressSince since when it is shown in progress, `null` if it is not: a task also
 *   while one of its subtasks is (`0`: an unknown time)
 * @property started whether the item itself is started (its own state, checked or not): the action
 *   of the right click is then "Set back to to do"
 */
@Immutable
data class ListRow(
    val id: Int,
    val position: Int,
    val inChecked: Boolean,
    val body: String,
    val checked: Boolean,
    val isChild: Boolean,
    val subtaskCount: Int,
    val openSubtaskCount: Int,
    val collapsed: Boolean,
    val foldedAway: Boolean,
    val rowShown: Boolean,
    val checkedSubtasks: CheckedSubtasksHeader?,
    val addSubtaskAfter: Boolean,
    val draggable: Boolean,
    val canIndent: Boolean,
    val inProgressSince: Long? = null,
    val started: Boolean = false,
)

/** Where the search found its text: in the item [id], at [range] of its text. */
@Immutable data class ItemMatch(val id: Int, val range: IntRange)

/**
 * The items of a list in the editor (sous-étape 11): the rules of Android ([ListManager]), what the
 * screen shows of them ([rows], [checkedRows]), the text fields of the items and their focus, the
 * folds (tasks, checked subtasks, checked section). The screen calls its functions; each change of
 * the user goes to [onStep] (the history, then the note is saved), a change kept with the note
 * without being a step of "Undo" (a task folded) to [onItemsChanged].
 *
 * @param noteKey the note, to remember the checked section expanded while the app runs (Android:
 *   per note, until the app is closed)
 */
@Stable
class ListEditorState(
    items: List<NoteItem>,
    val sorting: ListItemSort = ListItemSort.DEFAULT,
    private val clock: () -> Long = System::currentTimeMillis,
    private val noteKey: String? = null,
    private val onStep: (ListStep) -> Unit = {},
    private val onItemsChanged: () -> Unit = {},
    private val onSeal: () -> Unit = {},
    private val onEndSearch: () -> Unit = {},
    /** What the fields read from the clipboard: a paste keeps its aliases of arrows. */
    private val pastes: EditorPastes = EditorPastes(),
) : ListFocus {
    private var lastTime = 0L

    /** A later time at each call, as `uniqueCurrentMillis` of Android. */
    private fun uniqueTime(): Long {
        lastTime = maxOf(clock(), lastTime + 1)
        return lastTime
    }

    val manager =
        ListManager(
            sorting = { sorting },
            focus = this,
            clock = ::uniqueTime,
            onChange = { kind, before, after -> onStep(ListStep(kind, before, after, clock())) },
            endSearch = { onEndSearch() },
        )

    /** The unchecked items (all of them without auto-sort), as shown. */
    var rows: List<ListRow> by mutableStateOf(emptyList())
        private set

    /** The checked section, with auto-sort. */
    var checkedRows: List<ListRow> by mutableStateOf(emptyList())
        private set

    /** How many items are checked, and how many there are (the progress under the title). */
    var progress: Pair<Int, Int> by mutableStateOf(Pair(0, 0))
        private set

    /** The text fields of the items: their text and their selection. */
    private val fields = mutableStateMapOf<Int, TextFieldValue>()

    /** The item whose text field has the focus. */
    var focusedId: Int? by mutableStateOf(null)
        private set

    /** The item to give the focus to (the screen does it, then [onFocusChanged] tells it). */
    var focusRequest: ItemFocusRequest? by mutableStateOf(null)
        private set

    private var focusSerial = 0

    /**
     * The item last moved away by a change other than a drag: a subtask unindented out of its task
     * (Shift+Tab, dragged left and dropped in place) goes after the task and its subtasks, maybe
     * out of view. The screen brings it into view, as Android scrolls to it.
     */
    var movedAway: ItemRevealRequest? by mutableStateOf(null)
        private set

    private var revealSerial = 0

    /**
     * Indents or unindents the item at [position] ([ListManager.changeIsChild]); followed by
     * [movedAway] when it moves away.
     */
    private fun changeIsChild(position: Int, isChild: Boolean) {
        val item = manager.items.getOrNull(position) ?: return
        manager.changeIsChild(position, isChild)
        val now = manager.items.indexOfFirst { it === item }
        if (now >= 0 && now != position) {
            movedAway = ItemRevealRequest(item.id, ++revealSerial)
        }
    }

    /** The tasks whose checked subtasks are unfolded (folded by default, Android). */
    private val expandedCheckedSubtasks = mutableStateMapOf<Int, Boolean>()

    /** Whether the checked section is expanded (collapsed by default, remembered per note). */
    var checkedSectionExpanded: Boolean by
        mutableStateOf(noteKey != null && noteKey in expandedSections)
        private set

    /** Bumped at each change, for what the screen works out from the items. */
    var version by mutableIntStateOf(0)
        private set

    init {
        load(items)
    }

    /** Whether the checked items have their own section. */
    val hasCheckedSection: Boolean
        get() = sorting.isAutoSortChecked

    // --- The note ---

    /**
     * The items of the note, in the order of the list ([com.klaver.notes.shared.model.Note.items]).
     */
    fun noteItems(): List<NoteItem> = manager.allItems.withoutEmptyItems().toNoteItems()

    /**
     * As the editor of Android (`NoteModel.getBaseNote`): an item without text is not an item of
     * the note, it is only shown while it is being written; but a task without text that has
     * subtasks with text, which would otherwise become those of the task above. An item just added,
     * still empty, is thus never sent to the other device, where an open editor would take it away
     * (sous-étape 28).
     */
    private fun List<ListItem>.withoutEmptyItems(): List<ListItem> = filterIndexed { index, item ->
        item.body.isNotEmpty() ||
            (!item.isChild && drop(index + 1).takeWhile { it.isChild }.any { it.body.isNotEmpty() })
    }

    /** The items, unchecked then checked, as the editor shows them ("Convert to note"). */
    fun shownBodies(): List<String> = manager.allItems.map { it.body }

    /**
     * Starts again with [items] (changed by something else than the editor: a merge). The cursor
     * stays in the item it was in, found again by what it is (its text, task or subtask, its rank
     * among the items like it), wherever it is now: at the place it had, the next keys would go to
     * another item (sous-étape 28). The empty item being written, which is not an item of the note,
     * is put back after the item it followed.
     */
    fun load(items: List<NoteItem>) {
        val before = manager.items.toList()
        val focusedPosition =
            focusedId?.let { id -> before.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
        val focused = focusedPosition?.let { before[it] }
        val cursor = focusedId?.let { fields[it]?.selection?.start }
        fun key(item: ListItem) = item.body to item.isChild
        fun rank(position: Int) = before.take(position).count { key(it) == key(before[position]) }
        val focusedKey = focusedPosition?.let { key(before[it]) to rank(it) }
        val previousKey =
            focusedPosition?.takeIf { it > 0 }?.let { key(before[it - 1]) to rank(it - 1) }
        val (unchecked, checked) = openList(items, sorting)
        manager.init(unchecked, checked)
        fields.clear()
        fun find(wanted: Pair<Pair<String, Boolean>, Int>): Int? {
            var seen = 0
            manager.items.forEachIndexed { position, item ->
                if (key(item) == wanted.first && seen++ == wanted.second) return position
            }
            return null
        }
        val position =
            when {
                focused == null || focusedKey == null -> null
                focused.body.isEmpty() && focused.children.none { it.body.isNotEmpty() } -> {
                    // After the item it followed; that one gone, at the place it had
                    var at =
                        when (previousKey) {
                            null -> 0
                            else ->
                                find(previousKey)?.plus(1)
                                    ?: focusedPosition.coerceAtMost(manager.items.size)
                        }
                    val child = focused.isChild && at > 0
                    // (a task never goes between a task and its subtasks)
                    if (!child) while (at < manager.items.size && manager.items[at].isChild) at++
                    val empty = manager.defaultNewItem(at).apply { isChild = child }
                    manager.add(at, empty, pushChange = false)
                    manager.items.indexOfFirst { it === empty }.takeIf { it >= 0 }
                }
                else -> find(focusedKey) ?: focusedPosition.takeIf { it in manager.items.indices }
            }
        refresh()
        if (position != null) focus(position, cursor)
    }

    // --- What the screen shows ---

    /** The text field of the item [id]. */
    fun field(id: Int): TextFieldValue = fields[id] ?: TextFieldValue(bodyOf(id).orEmpty())

    /** The text field of [row] (read by the screen: nothing is written while it composes). */
    fun field(row: ListRow): TextFieldValue = fields[row.id] ?: TextFieldValue(row.body)

    private fun bodyOf(id: Int): String? = manager.allItems.firstOrNull { it.id == id }?.body

    /** Works out [rows], [checkedRows] and [progress] again, after a change of the items. */
    private fun refresh() {
        val items = manager.items
        val checked = manager.itemsChecked?.toMutableList() ?: emptyList()
        rows = items.indices.map { row(items, it, inChecked = false) }
        checkedRows = checked.indices.map { row(checked, it, inChecked = true) }
        val total = items.size + checked.size
        progress = Pair(items.count { it.checked } + checked.size, total)
        // The text fields follow the items (an undo, a merge), their cursor too
        val all = items + checked
        val ids = all.map { it.id }.toSet()
        fields.keys.filter { it !in ids }.forEach { fields.remove(it) }
        all.forEach { item ->
            val field = fields[item.id] ?: return@forEach
            if (field.text != item.body) {
                fields[item.id] =
                    TextFieldValue(item.body, field.selection.following(field.text, item.body))
            }
        }
        expandedCheckedSubtasks.keys
            .filter { it !in ids }
            .forEach { expandedCheckedSubtasks.remove(it) }
        version++
    }

    private fun row(items: List<ListItem>, position: Int, inChecked: Boolean): ListRow {
        val item = items[position]
        val closing =
            if (inChecked || !sorting.isAutoSortChecked) null
            else items.closingCheckedSubtasks(position)
        val expanded = closing != null && isExpanded(items, closing)
        val parent =
            if (item.isChild) items.findParentPosition(position)?.let { items[it] } else null
        val foldedAway =
            parent?.collapsed == true || (closing != null && position != closing.first && !expanded)
        val next = items.getOrNull(position + 1)
        return ListRow(
            id = item.id,
            position = position,
            inChecked = inChecked,
            body = item.body,
            checked = item.checked,
            isChild = item.isChild,
            subtaskCount = if (item.isChild) 0 else item.children.size,
            openSubtaskCount = if (item.isChild) 0 else item.children.count { !it.checked },
            collapsed = !item.isChild && item.children.isNotEmpty() && item.collapsed,
            foldedAway = foldedAway,
            rowShown = closing == null || expanded,
            checkedSubtasks =
                if (closing?.first == position) {
                    CheckedSubtasksHeader(closing.count(), expanded)
                } else null,
            addSubtaskAfter =
                !inChecked && closing == null && item.isChild && next?.isChild != true,
            draggable = !(item.checked && sorting.isAutoSortChecked),
            canIndent = !inChecked && position != 0 && !item.checked,
            inProgressSince = item.shownInProgressSince,
            started = item.startedTimestamp != null,
        )
    }

    private fun isExpanded(items: List<ListItem>, checkedSubtasks: IntRange): Boolean {
        val parentPos = items.findParentPosition(checkedSubtasks.first) ?: return true
        return expandedCheckedSubtasks[items[parentPos].id] == true
    }

    // --- Focus (ListFocus) ---

    override fun focused(): Pair<Int?, Int?> {
        val id = focusedId ?: return Pair(null, null)
        val position = manager.items.indexOfFirst { it.id == id }
        if (position < 0) return Pair(null, null)
        return Pair(position, fields[id]?.selection?.start)
    }

    override fun focus(position: Int, cursor: Int?) {
        val item = manager.items.getOrNull(position) ?: return
        val at = (cursor ?: item.body.length).coerceIn(0, item.body.length)
        fields[item.id] = TextFieldValue(item.body, TextRange(at))
        focusRequest = ItemFocusRequest(item.id, at, ++focusSerial)
    }

    /** The text field of the item [id] got the focus, or lost it. */
    fun onFocusChanged(id: Int, focused: Boolean) {
        if (focused) {
            focusedId = id
            if (focusRequest?.id == id) focusRequest = null
        } else if (focusedId == id) {
            focusedId = null
        }
    }

    /**
     * Gives the focus to the item shown above ([up]) or below the item [id] that can be written (↑
     * on the first line of an item, ↓ on its last line). Whether there is one.
     */
    fun focusNext(id: Int, up: Boolean): Boolean {
        val index = rows.indexOfFirst { it.id == id }
        if (index < 0) return false
        val candidates = if (up) rows.subList(0, index).asReversed() else rows.drop(index + 1)
        val next =
            candidates.firstOrNull { !it.checked && !it.foldedAway && it.rowShown } ?: return false
        focus(next.position, if (up) null else 0)
        return true
    }

    /** Gives the focus to the first item ("Next" from the title); adds one in an empty list. */
    fun focusFirst() {
        manager.moveFocusToNext(-1)
        refresh()
    }

    // --- Changes of the items ---

    /**
     * The text field of the item [id] changed (typing, paste, selection). The alias of an arrow
     * typed becomes its arrow, a step of "Undo" of its own (as Android, `ListManager.changeText`).
     */
    fun onTextChange(id: Int, value: TextFieldValue) {
        val position = manager.items.indexOfFirst { it.id == id }
        val old = fields[id] ?: TextFieldValue(bodyOf(id).orEmpty())
        if (position < 0) return
        if (value.text == old.text) {
            if (value.selection != old.selection) onSeal()
            fields[id] = value
            return
        }
        val pasted = pastes.take()
        val edit =
            detectEdit(
                old.text,
                old.selection.start,
                old.selection.end,
                value.text,
                value.selection.end,
            ) ?: return
        // As the length filter of Android
        val room = MAX_NOTE_TEXT_LENGTH - (old.text.length - edit.removedLength)
        val newValue =
            if (edit.inserted.length <= room) value
            else {
                val kept = edit.inserted.take(room.coerceAtLeast(0))
                val text = old.text.replaceRange(edit.start, edit.end, kept)
                TextFieldValue(text, TextRange(edit.start + kept.length))
            }
        val inserted =
            newValue.text.substring(edit.start, newValue.text.length - (old.text.length - edit.end))
        if (inserted.length > 1 && pasteLines(position, newValue.text, edit.start, inserted)) {
            refresh()
            return
        }
        val before = manager.getState()
        manager.changeText(position, newValue.text, pushChange = false)
        fields[id] = newValue
        val after = manager.getState()
        val removed = old.text.substring(edit.start, edit.end)
        onStep(
            ListStep(
                ListChangeKind.TEXT,
                before,
                after,
                clock(),
                itemId = id,
                textKind = FieldChange.kindOf(removed, inserted),
                inserted = inserted,
            )
        )
        typedArrow(old, newValue, pasted)?.let { arrow ->
            replaceArrow(position, id, newValue, arrow)
        }
        refresh()
    }

    /**
     * [arrow] in place of its alias just typed in [value], the text of the item [id] at [position]:
     * a step of its own, which gives back the alias typed, the cursor after it.
     */
    private fun replaceArrow(
        position: Int,
        id: Int,
        value: TextFieldValue,
        arrow: ArrowReplacement,
    ) {
        val before = manager.getState()
        val withArrow = value.withArrow(arrow)
        manager.changeText(position, withArrow.text, pushChange = false)
        fields[id] = withArrow
        onStep(
            ListStep(
                ListChangeKind.TEXT,
                before,
                manager.getState(),
                clock(),
                itemId = id,
                textKind = FieldChange.Kind.OTHER,
                inserted = arrow.arrow,
            )
        )
    }

    /**
     * Lines pasted in the item at [position] become items (`checkListPasted` of Android), [text]
     * being its text with the paste of [pasted] at [start]. Whether it did: otherwise the paste is
     * a change of the text of the item as any other.
     */
    private fun pasteLines(position: Int, text: String, start: Int, pasted: String): Boolean {
        if (pasted.isBlank() || !pasted.contains("\n")) return false
        val regex =
            pasted.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
                ?: return false
        val items = pasted.extractListItems(regex)
        if (items.isEmpty()) return false
        manager.startBatchChange(start)
        // What the item had before and after the place of the paste is kept: the first line
        // pasted follows the text before, the text after follows the last line pasted
        val textBefore = text.substring(0, start).ifBlank { "" }
        val textAfter = text.substring(start + pasted.length).ifBlank { "" }
        val last = items.last()
        val cursorPos =
            if (items.size == 1) textBefore.length + last.body.length else last.body.length
        last.body += textAfter
        val first = textBefore + items.first().body
        manager.changeText(position, first, pushChange = false)
        fields[manager.items[position].id] = TextFieldValue(first, TextRange(first.length))
        items.drop(1).forEachIndexed { index, item ->
            manager.add(position + 1 + index, item, pushChange = false)
        }
        val focusedPos = position + items.size - 1
        manager.finishBatchChange(focusedPos, cursorPos)
        manager.focusItem(focusedPos, cursorPos)
        return true
    }

    /** Now, on the clock of the editor ("In progress since …"). */
    fun now(): Long = clock()

    /** Checks or unchecks [row] (its check box). */
    fun check(row: ListRow, checked: Boolean) {
        manager.changeChecked(row.position, checked, inCheckedList = row.inChecked)
        refresh()
    }

    /**
     * The gesture "in progress" on the box of [row] (a right click): not started ⇄ in progress,
     * checked → not started ([ListManager.cycleInProgress]).
     */
    fun cycleInProgress(row: ListRow) {
        manager.cycleInProgress(row.position, inCheckedList = row.inChecked)
        refresh()
    }

    /** Checks or unchecks the focused item (Ctrl+Enter). */
    fun checkFocused() {
        val id = focusedId ?: return
        val row = rows.firstOrNull { it.id == id } ?: return
        check(row, !row.checked)
        // It can't be written any more once checked: the focus goes to the item now in its place
        val next = manager.items.getOrNull(row.position)
        if (next != null && !next.checked) focus(row.position, null)
    }

    /** Deletes [row] and its subtasks (its button). */
    fun delete(row: ListRow) {
        manager.delete(row.position, inCheckedList = row.inChecked)
        refresh()
    }

    /** "Add item": a task at the bottom of the unchecked items. */
    fun addTask() {
        manager.addTask()
        refresh()
    }

    /** "Subtask" under the last subtask [row] of a task: a subtask after it. */
    fun addSubtaskAfter(row: ListRow) {
        manager.add(row.position + 1)
        refresh()
    }

    /** "Subtask" above the checked subtasks closing a task, [row] the first of them. */
    fun addSubtaskBefore(row: ListRow) {
        manager.add(row.position)
        refresh()
    }

    /**
     * Enter in the item [id]: an item after it (a task after the subtasks of a folded task, which
     * would otherwise be a hidden subtask).
     */
    fun onEnter(id: Int) {
        val row = rows.firstOrNull { it.id == id } ?: return
        if (row.collapsed) manager.addAfterSubtasks(row.position) else manager.add(row.position + 1)
        refresh()
    }

    /**
     * Backspace in the empty item [id]: it is deleted, the focus goes to the item above (the first
     * item stays). Whether it was.
     */
    fun onBackspaceInEmpty(id: Int): Boolean {
        val position = manager.items.indexOfFirst { it.id == id }
        if (position < 0) return false
        val deleted = manager.delete(position, force = false)
        refresh()
        return deleted
    }

    /**
     * Indents the item [id] under the task above it ([isChild], Tab) or unindents it (Shift+Tab).
     */
    fun indent(id: Int, isChild: Boolean): Boolean {
        val row = rows.firstOrNull { it.id == id } ?: return false
        if (!row.canIndent || row.isChild == isChild) return false
        val cursor = fields[id]?.selection?.start
        changeIsChild(row.position, isChild)
        refresh()
        // The item can have moved (checked subtasks left to their task)
        val position = manager.items.indexOfFirst { it.id == id }
        if (position >= 0) focus(position, cursor)
        return true
    }

    /**
     * Moves the focused item [id] up or [down] with the keyboard (Alt+↑, Alt+↓): a subtask among
     * the subtasks of its task, a task (with its subtasks) over the task above or below with its
     * subtasks, as a drag would drop them.
     */
    fun moveWithKeyboard(id: Int, down: Boolean): Boolean {
        val items = manager.items
        val position = items.indexOfFirst { it.id == id }
        if (position < 0) return false
        val item = items[position]
        val cursor = fields[id]?.selection?.start
        val to =
            if (item.isChild) {
                val siblings = manager.draggableSubtaskPositions(item) ?: return false
                val target = if (down) position + 1 else position - 1
                if (target !in siblings) return false
                target
            } else {
                val tasks = items.indices.filter { !items[it].isChild }
                val index = tasks.indexOf(position)
                if (down) {
                    val next = tasks.getOrNull(index + 1) ?: return false
                    next + items[next].children.size
                } else {
                    tasks.getOrNull(index - 1) ?: return false
                }
            }
        drop(position, to, indented = item.isChild)
        val moved = manager.items.indexOfFirst { it.id == id }
        if (moved >= 0) focus(moved, cursor)
        return true
    }

    /**
     * Drops the item at [from] (dragged) at [to] (`null`: where it was), [indented] as the drag
     * shows it (`null` if not known), as `ListItemDragCallback.onDragEnd` of Android.
     */
    fun drop(from: Int, to: Int?, indented: Boolean?) {
        val item = manager.items.getOrNull(from) ?: return
        val startIndented = item.isChild
        var moved = false
        if (to != null && to != from) {
            val stateBefore = manager.getState(selectedPos = from)
            val parentBefore = if (item.isChild) manager.findParent(item)?.second else null
            val (positionTo, count) = manager.move(from, to)
            if (positionTo != -1) {
                manager.finishMove(
                    positionTo,
                    count,
                    parentBefore,
                    stateBefore,
                    pushChange = true,
                    indented = indented,
                )
                moved = true
            }
        }
        if (!moved && indented != null && indented != startIndented && from > 0) {
            // Dropped where it was, only indented or unindented
            changeIsChild(from, indented)
        }
        refresh()
    }

    /** Positions among which the subtask at [position] can be dragged (see [ListManager]). */
    fun draggableSubtaskPositions(position: Int): IntRange? =
        manager.items.getOrNull(position)?.let { manager.draggableSubtaskPositions(it) }

    /** The subtasks of the task at [position] of the unchecked items (none for a subtask). */
    fun subtaskCountAt(position: Int): Int =
        manager.items.getOrNull(position)?.takeUnless { it.isChild }?.children?.size ?: 0

    /** Checks or unchecks every task ("Check all", "Uncheck all"). */
    fun checkAll(checked: Boolean) {
        manager.changeCheckedForAll(checked)
        refresh()
    }

    /** Deletes the checked items ("Delete checked items"). */
    fun deleteChecked() {
        manager.deleteCheckedItems()
        refresh()
    }

    /** How many items are checked (the question before deleting them). */
    val checkedCount: Int
        get() = manager.allItems.count { it.checked }

    // --- Folds ---

    /**
     * Folds or unfolds the subtasks of the task [row]: kept with the note, not a step of "Undo".
     */
    fun toggleFold(row: ListRow) {
        val item = manager.getItem(row.position, row.inChecked)
        if (item.isChild || item.children.isEmpty()) return
        item.collapsed = !item.collapsed
        refresh()
        onItemsChanged()
    }

    /** Folds or unfolds the checked subtasks closing a task, [row] the first of them. */
    fun toggleCheckedSubtasks(row: ListRow) {
        val items = manager.items
        val parentPos = items.findParentPosition(row.position) ?: return
        val parentId = items[parentPos].id
        if (expandedCheckedSubtasks[parentId] == true) expandedCheckedSubtasks.remove(parentId)
        else expandedCheckedSubtasks[parentId] = true
        refresh()
    }

    /** Expands or collapses the checked section. */
    fun toggleCheckedSection() {
        expandCheckedSection(!checkedSectionExpanded)
    }

    private fun expandCheckedSection(expanded: Boolean) {
        checkedSectionExpanded = expanded
        noteKey?.let { if (expanded) expandedSections.add(it) else expandedSections.remove(it) }
    }

    // --- Undo ---

    /** The lists of [state] ("Undo", "Redo"): the folds of the tasks stay as they are. */
    fun restore(state: ListState) {
        manager.setState(state)
        refresh()
    }

    // --- Search ---

    /**
     * Where [query] is in the items, in the order shown (the unchecked items, then the checked
     * section).
     */
    fun matches(query: String): List<ItemMatch> {
        if (query.isEmpty()) return emptyList()
        return manager.allItems.flatMap { item ->
            item.body.occurrencesOf(query).map { ItemMatch(item.id, it) }
        }
    }

    /**
     * Shows the item [id], found by the search: its task unfolded (kept with the note, as Android),
     * its checked subtasks unfolded, the checked section expanded.
     */
    fun reveal(id: Int) {
        var changed = false
        val inChecked = manager.itemsChecked?.any { it.id == id } == true
        if (inChecked && !checkedSectionExpanded) expandCheckedSection(true)
        val list = if (inChecked) manager.itemsChecked!!.toMutableList() else manager.items
        val position = list.indexOfFirst { it.id == id }
        if (position < 0) return
        if (list[position].isChild) {
            val parent = list.findParentPosition(position)?.let { list[it] }
            if (parent?.collapsed == true) {
                parent.collapsed = false
                changed = true
            }
            if (!inChecked && sorting.isAutoSortChecked) {
                list.closingCheckedSubtasks(position)?.let { closing ->
                    val parentPos = list.findParentPosition(closing.first)
                    if (parentPos != null) expandedCheckedSubtasks[list[parentPos].id] = true
                }
            }
        }
        refresh()
        if (changed) onItemsChanged()
    }

    private companion object {
        /** The notes whose checked section is expanded, while the app runs. */
        val expandedSections = mutableSetOf<String>()
    }
}
