package com.klaver.notes.presentation.view.note.listitem

import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.check
import com.klaver.notes.data.model.cycleInProgress
import com.klaver.notes.data.model.findChild
import com.klaver.notes.data.model.plus
import com.klaver.notes.data.model.shouldParentBeUnchecked
import com.klaver.notes.data.model.uncheck
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.INDENT_CHANGED
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.sorting.SortedItemsList
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.autoSortByCheckedEnabled
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.changehistory.ChangeCheckedForAllChange
import com.klaver.notes.utils.changehistory.ChangeHistory
import com.klaver.notes.utils.changehistory.DeleteCheckedChange
import com.klaver.notes.utils.changehistory.EditTextState
import com.klaver.notes.utils.changehistory.ListAddChange
import com.klaver.notes.utils.changehistory.ListBatchChange
import com.klaver.notes.utils.changehistory.ListCheckedChange
import com.klaver.notes.utils.changehistory.ListDeleteChange
import com.klaver.notes.utils.changehistory.ListEditTextChange
import com.klaver.notes.utils.changehistory.ListInProgressChange
import com.klaver.notes.utils.changehistory.ListIsChildChange
import com.klaver.notes.utils.changehistory.ListMoveChange
import com.klaver.notes.utils.lastIndex
import com.klaver.notes.utils.uniqueCurrentMillis

data class ListState(
    val items: MutableList<ListItem>,
    val checkedItems: MutableList<ListItem>?,
    val focusedItemPos: Int? = null,
    val cursorPos: Int? = null,
)

/**
 * Should be used for all changes to the items list. Notifies the [RecyclerView.Adapter] and pushes
 * according changes to the [ChangeHistory]
 */
class ListManager(
    private val recyclerView: RecyclerView,
    private val changeHistory: ChangeHistory,
    private val preferences: NotesPreferences,
    private val inputMethodManager: InputMethodManager?,
    private val endSearch: (() -> Unit)?,
    val refreshSearch: ((refocusView: View?) -> Unit)?,
    val onItemSizeChanged: ((items: Int) -> Unit)?,
) {
    lateinit var adapter: ListItemAdapter

    /** Called when an item starts or stops being dragged. */
    var onDragStateChanged: ((dragging: Boolean) -> Unit)? = null

    /** Called when items are indented or unindented in place, without the adapter knowing. */
    var onIndentChanged: (() -> Unit)? = null

    /**
     * Called once the list shows the item [itemId] moved elsewhere by a change other than a drag (a
     * subtask unindented out of its task, see [unindentAfterTask]): the screen follows it, as it
     * does a dropped task.
     */
    var onItemMovedAway: ((itemId: Int) -> Unit)? = null
    var checkedAdapter: CheckedListItemAdapter? = null

    /** Called when the user checks an item (the hint about the state "in progress"). */
    var onItemChecked: (() -> Unit)? = null
    private var nextItemId: Int = 0

    /**
     * Whether undo or redo is giving the focus back to the item being written: it doesn't open the
     * keyboard, see [setState].
     */
    internal var givingFocusBack = false
        private set

    /** Called once the list shows the last one submitted, see [submitList]. */
    private var pendingCommit: Runnable? = null

    /**
     * Submits [list] to the adapter, [onCommitted] called once it shows it. A list submitted before
     * the previous one is shown replaces it, and the adapter then drops the callback of the
     * previous one: it is carried over (a drop waits for its move to be shown).
     */
    private fun submitList(list: MutableList<ListItem>, onCommitted: Runnable? = null) {
        val callbacks = listOfNotNull(pendingCommit, onCommitted)
        if (callbacks.isEmpty()) {
            adapter.submitList(list)
            return
        }
        lateinit var commit: Runnable
        commit = Runnable {
            if (pendingCommit === commit) {
                pendingCommit = null
            }
            callbacks.forEach { it.run() }
        }
        pendingCommit = commit
        adapter.submitList(list, commit)
    }

    /** The lists as they were at the last [getState], i.e. before or after a whole change. */
    private var lastConsistentState: ListState? = null
    private val items: MutableList<ListItem>
        get() = adapter.items

    private var itemsChecked: SortedItemsList? = null
    private var batchChangeBeforeState: ListState? = null

    fun init(
        adapter: ListItemAdapter,
        itemsChecked: SortedItemsList? = null,
        adapterChecked: CheckedListItemAdapter? = null,
    ) {
        this.adapter = adapter
        this.itemsChecked = itemsChecked
        this.checkedAdapter = adapterChecked
        nextItemId = this.items.size + (this.itemsChecked?.size() ?: 0)
    }

    internal fun getState(selectedPos: Int? = null): ListState {
        val (pos, cursorPos) = getFocusedPositionAndCursor()
        return ListState(
                items.cloneList(),
                itemsChecked?.toMutableList()?.cloneList(),
                selectedPos ?: pos,
                cursorPos,
            )
            .also { lastConsistentState = it }
    }

    /**
     * The items to save when the app crashes, possibly in the middle of a change that left the
     * lists half updated (an item removed from one list and not yet added to the other). The
     * current lists when they hold every item of the last consistent state in a valid structure,
     * otherwise that state with the current text of its items. Null when there is nothing safer
     * than what is already saved.
     */
    fun itemsToSaveOnCrash(): List<ListItem>? {
        val current =
            try {
                items.toList() + (itemsChecked?.toMutableList() ?: listOf())
            } catch (e: RuntimeException) {
                null
            }
        val last = lastConsistentState?.let { it.items + (it.checkedItems ?: listOf()) }
        if (current != null && current.isValidStructure()) {
            val currentIds = current.map { it.id }.toSet()
            if (last == null || last.all { it.id in currentIds }) {
                return current
            }
        }
        last ?: return null
        val bodies = current?.associate { it.id to it.body } ?: mapOf()
        return last.onEach { item -> bodies[item.id]?.let { item.body = it } }
    }

    /** The structure of both lists, without any text: safe to log. */
    fun describeStructure(): String {
        fun ListItem.describe() =
            "${if (isChild) ">" else ""}$id:o$order${if (checked) "x" else if (inProgress) "~" else ""}" +
                if (children.isEmpty()) "" else "[${children.joinToString(",") { "${it.id}" }}]"
        val unchecked =
            try {
                items.joinToString(" ") { it.describe() }
            } catch (e: RuntimeException) {
                "unreadable ($e)"
            }
        val checked =
            try {
                itemsChecked?.toMutableList()?.joinToString(" ") { it.describe() }
            } catch (e: RuntimeException) {
                "unreadable ($e)"
            }
        val last = lastConsistentState?.let { state ->
            state.items.joinToString(" ") { it.describe() } +
                " | " +
                state.checkedItems?.joinToString(" ") { it.describe() }
        }
        return "items: $unchecked\nchecked: $checked\nlast consistent: $last"
    }

    internal fun setState(state: ListState) {
        // Undo and redo start from the lists as they are, those of the previous undo or redo
        // included: what to save if the app crashes before the state is set
        saveConsistentState()
        // Folding a task is not a change of the history: undone or redone, the tasks stay folded
        // or unfolded as they are
        val folded =
            (items + (itemsChecked?.toMutableList() ?: listOf())).associate {
                it.id to it.collapsed
            }
        fun MutableList<ListItem>.keepFolds() = onEach { item ->
            folded[item.id]?.let { item.collapsed = it }
        }
        // Undone or redone while an item is being written: the focus goes back where it was, and
        // the keyboard stays as it is, open or not. Otherwise, no item gets the focus: the keyboard
        // would open (e.g. a drag undone), it only opens when the user touches an item to write it
        val writing = focusedRow() != null
        if (writing) givingFocusBack = true
        // Copies: the items shown are changed in place (indented, checked...), which would change
        // the state kept by the history, given again by the next undo or redo
        submitList(state.items.cloneList().keepFolds()) {
            if (writing) {
                state.focusedItemPos?.let { itemPos ->
                    focusItem(itemPos, state.cursorPos, showKeyboard = false)
                }
                // Also given back by the list itself to the row of the item written, replaced by
                // a new one as it changed, once laid out
                recyclerView.doOnPreDraw { recyclerView.post { givingFocusBack = false } }
                recyclerView.invalidate()
            }
        }
        this.itemsChecked?.setItems(state.checkedItems!!.cloneList().keepFolds())
        saveConsistentState()
    }

    /**
     * Shows [items] in place of the items of the list: the note merged with a version received from
     * another device (sous-étape 27). Not a change of the history (the editor starts it again). The
     * items found again (same text, task or subtask) keep their identity: the item being written
     * keeps the focus and its cursor, the keyboard stays as it is. The empty item being written,
     * which is not an item of the note (it is never saved), is put back after the item it followed
     * (sous-étape 28).
     */
    internal fun load(items: List<ListItem>) {
        val before = this.items + (itemsChecked?.toMutableList() ?: listOf())
        val (focusedPos, cursorPos) = getFocusedPositionAndCursor()
        val focusedItem = focusedPos?.let { this.items.getOrNull(it) }
        val focusedId = focusedItem?.id
        val writingEmpty =
            focusedItem != null &&
                focusedItem.body.isEmpty() &&
                focusedItem.children.none { it.body.isNotEmpty() }
        val previousId = focusedPos?.takeIf { it > 0 }?.let { this.items[it - 1].id }
        val wasChild = focusedItem?.isChild == true
        val free = HashMap<Pair<String, Boolean>, ArrayDeque<Int>>()
        before.forEach { free.getOrPut(it.body to it.isChild) { ArrayDeque() }.addLast(it.id) }
        var next = maxOf(nextItemId, (before.maxOfOrNull { it.id } ?: -1) + 1)
        val copies = items.map { item ->
            (item.clone() as ListItem).apply {
                children = mutableListOf()
                id = free[body to isChild]?.removeFirstOrNull() ?: next++
            }
        }
        nextItemId = next
        val loaded = copies.init(resetIds = false)
        val (checked, unchecked) =
            if (itemsChecked != null) loaded.splitByChecked() else Pair(listOf(), loaded)
        val writing = focusedRow() != null
        val target = unchecked.indexOfFirst { it.id == focusedId }
        if (writing) givingFocusBack = true
        submitList(unchecked.toMutableList()) {
            if (writing) {
                if (target >= 0) {
                    focusItem(target, cursorPos, showKeyboard = false)
                } else if (writingEmpty) {
                    putBackEmptyItem(previousId, focusedPos ?: 0, wasChild)
                }
                recyclerView.doOnPreDraw { recyclerView.post { givingFocusBack = false } }
                recyclerView.invalidate()
            }
        }
        itemsChecked?.setItems(checked.toMutableList())
        saveConsistentState()
    }

    /**
     * Adds again the empty item that was being written when the list was loaded ([load]): after the
     * item [previousId] it followed (that one gone: at the [position] it had), a subtask if it was
     * one ([wasChild]) and a task is above. Not a change of the history; it takes the focus.
     */
    private fun putBackEmptyItem(previousId: Int?, position: Int, wasChild: Boolean) {
        var at =
            if (previousId == null) 0
            else
                items
                    .indexOfFirst { it.id == previousId }
                    .let { if (it >= 0) it + 1 else position.coerceAtMost(items.size) }
        val child = wasChild && at > 0
        // (a task never goes between a task and its subtasks)
        if (!child) while (at < items.size && items[at].isChild) at++
        add(at, defaultNewItem(at).apply { isChild = child }, pushChange = false)
        saveConsistentState()
    }

    private fun saveConsistentState() {
        lastConsistentState =
            ListState(items.cloneList(), itemsChecked?.toMutableList()?.cloneList())
    }

    /**
     * Gives the focus to the item at [itemPos], its cursor at [cursorPos], and opens the keyboard
     * when [showKeyboard].
     */
    internal fun focusItem(itemPos: Int, cursorPos: Int?, showKeyboard: Boolean = true) {
        // Focus item's EditText and set cursor position
        recyclerView.post {
            if (itemPos in 0..items.size) {
                withRow(itemPos) { viewHolder ->
                    inputMethodManager?.let { inputManager ->
                        val maxCursorPos = viewHolder.binding.EditText.length()
                        viewHolder.focusEditText(
                            selectionStart = cursorPos?.coerceIn(0, maxCursorPos) ?: maxCursorPos,
                            inputMethodManager = inputManager.takeIf { showKeyboard },
                        )
                    }
                }
            }
        }
    }

    /** The row of the item at [position], if laid out (the list only lays out those on screen). */
    private fun rowOf(position: Int): ListItemVH? = recyclerView.rowOf(adapter, position)

    /**
     * Runs [action] with the row of the item at [position]: at once if it is laid out, otherwise
     * once the list has scrolled to it (if it can be shown, not folded away).
     */
    internal fun withRow(position: Int, action: (ListItemVH) -> Unit) {
        rowOf(position)?.let {
            action(it)
            return
        }
        val inList = recyclerView.positionInList(adapter, position)
        if (inList == RecyclerView.NO_POSITION) return
        recyclerView.scrollToPosition(inList)
        // Run once laid out: the layout asked for comes first
        recyclerView.post { rowOf(position)?.let(action) }
    }

    /** The row of the item being written, if any (not the title, nor a checked item). */
    internal fun focusedRow(): ListItemVH? {
        val view = recyclerView.focusedChild ?: return null
        return (recyclerView.getChildViewHolder(view) as? ListItemVH)?.takeIf {
            it.bindingAdapter === adapter
        }
    }

    fun add(
        position: Int = items.size,
        item: ListItem = defaultNewItem(position.coerceAtMost(items.size)),
        pushChange: Boolean = true,
    ) {
        Probe.log("ListManager.add")
        val stateBefore = getState()
        // A new subtask goes before the checked subtasks, which stay at the bottom of their task
        val at = beforeCheckedSubtasks(position.coerceIn(0, items.size), item)
        (item + item.children).forEach { setIdIfUnset(it) }

        val insertOrder =
            if (at < 1) {
                0
            } else if (at <= items.lastIndex) {
                items[at - 1].order!! + 1
            } else {
                items.lastOrNull()?.let { it.order!! + 1 } ?: 0
            }
        shiftItemOrdersHigher(insertOrder - 1, 1 + item.children.size)
        item.order = insertOrder
        item.children.forEachIndexed { index, child -> child.order = insertOrder + 1 + index }

        val parentPos =
            if (at <= items.lastIndex && items[at].isChild) {
                findParent(items[at])?.first
            } else null

        // Where it was asked for: an order shared by two items would place it elsewhere
        val insertPos = at
        val count = 1 + item.children.size
        items.addAll(insertPos, item + item.children)
        if (item.isChild) {
            items.addToParent(insertPos)
        } else if (parentPos != null) {
            val childrenBelow = items.removeChildrenBelowPositionFromParent(parentPos, insertPos)
            item.children.addAll(childrenBelow)
        }
        adapter.notifyItemRangeInserted(insertPos, count)
        items.notifyPreviousFirstItem(insertPos, count)
        // A checked task given an unchecked subtask is no longer done
        (if (item.isChild) findParent(item)?.second else item)?.updateParentChecked()
        unfoldParentOf(item)
        if (pushChange) {
            changeHistory.push(ListAddChange(stateBefore, getState(selectedPos = insertPos), this))
        }

        recyclerView.post {
            if (!item.checked) {
                withRow(insertPos) { viewHolder ->
                    inputMethodManager?.let { viewHolder.focusEditText(inputMethodManager = it) }
                }
            }
        }
        onItemSizeChanged?.invoke(items.size + (itemsChecked?.size() ?: 0))
    }

    /**
     * Adds a task at the bottom of the list, even after a subtask: subtasks are added with the
     * button of their task.
     */
    fun addTask() {
        add(items.size, defaultNewItem(items.size).apply { isChild = false })
    }

    /**
     * Adds a task after the task at [position] and its subtasks, folded under it: the new item
     * would otherwise be a hidden subtask.
     */
    fun addAfterSubtasks(position: Int) {
        if (position !in items.indices) return
        val parent = items[position]
        val at = (position + 1 + parent.children.size).coerceAtMost(items.size)
        add(at, defaultNewItem(at).apply { isChild = false })
    }

    /**
     * Unfolds the task of [item] when it is a subtask: added, dropped or indented under a folded
     * task, it would be hidden. The list shows it once it is notified of the change.
     */
    private fun unfoldParentOf(item: ListItem) {
        if (!item.isChild) return
        items.findParent(item)?.second?.collapsed = false
    }

    /**
     * Deletes item and its children at given position.
     *
     * @param force if false, deletion can be rejected, e.g. if trying to delete the first item
     * @param childrenToDelete can be used when a [ListAddChange] is undone to pass the item at the
     *   state before the insertion
     * @param allowFocusChange if true the UI will focus the last valid ListItem's EditText
     * @return the removed [ListItem] or null if deletion was rejected
     */
    fun delete(
        position: Int = items.lastIndex,
        inCheckedList: Boolean = false,
        force: Boolean = true,
        pushChange: Boolean = true,
        allowFocusChange: Boolean = true,
    ): Boolean {
        Probe.log("ListManager.delete($position, inChecked=$inCheckedList)")
        // TODO
        //        endSearch?.invoke()
        val stateBefore = getState()
        val items = this.items.toMutableList()
        var result = false
        if (position.isValidPosition(forCheckedList = inCheckedList)) {
            return false
        }
        if (force || position > 0) {
            val item = getItem(position, inCheckedList)
            shiftItemOrdersHigher(item.order!! - 1, 1 + item.children.size, items = items)
            if (inCheckedList) {
                // Removed while still a child of its task: the checked section sorts a subtask
                // by its task, found through it
                itemsChecked!!.removeWithChildren(item)
                itemsChecked!!.removeFromParent(item)
            } else {
                val parent = items.removeFromParent(item)
                parent?.updateParentChecked(items)
                items.removeWithChildren(item)
            }
            result = true
            submitList(items)
        }
        if (!force && allowFocusChange) {
            if (position > 0) {
                this.moveFocusToNext(position - 2)
            } else if (items.size > 1) {
                this.moveFocusToNext(position)
            }
        }
        if (pushChange && result) {
            changeHistory.push(ListDeleteChange(stateBefore, getState(), this))
        }
        onItemSizeChanged?.invoke(items.size + (itemsChecked?.size() ?: 0))
        return result
    }

    /**
     * @param onCommitted called once the list shows the move (the list is diffed in the
     *   background).
     * @return position of the moved item afterwards and the moved item count.
     */
    fun move(positionFrom: Int, positionTo: Int, onCommitted: Runnable? = null): Pair<Int, Int> {
        Probe.log("ListManager.move($positionFrom -> $positionTo)")
        val list = items.toMutableList()
        val movedItem = list[positionFrom]
        // Do not allow to move parent into its own children
        if (
            !movedItem.isChild &&
                positionTo in (positionFrom..positionFrom + movedItem.children.size)
        ) {
            return Pair(-1, -1)
        }

        val isMoveUpwards = positionFrom < positionTo
        // Moved down: just after the item at positionTo, moved up: just before it
        moveOrders(movedItem + movedItem.children, list[positionTo], after = isMoveUpwards, list)

        list.removeFromParent(movedItem)
        list.removeWithChildren(movedItem)

        val (insertIdx, count) = list.addWithChildren(movedItem)
        submitList(list, onCommitted)
        return Pair(insertIdx, count)
    }

    /**
     * Finishes a drag movement by updating [ListItem.isChild] accordingly: a subtask among
     * subtasks, a task at the top, otherwise as [indented] while dragged (when known).
     */
    fun finishMove(
        positionTo: Int,
        count: Int,
        parentBefore: ListItem?,
        stateBefore: ListState,
        pushChange: Boolean,
        indented: Boolean? = null,
    ) {
        Probe.log("ListManager.finishMove")
        val item = items[positionTo]
        val itemBelow = items.getOrNull(positionTo + count)
        val forceIsChild = itemBelow?.isChild == true && !item.isChild
        val canChoose =
            positionTo != 0 &&
                itemBelow?.isChild != true &&
                indented != null &&
                indented != item.isChild &&
                (!indented || item.children.isEmpty())
        val positionFrom = stateBefore.items.indexOfFirst { it.id == item.id }
        var isChildChanged = false
        if (positionTo == 0) {
            item.isChild = false
            items.notifyPreviousFirstItem(0, count)
            isChildChanged = true
        } else if (forceIsChild) {
            item.isChild = true
            isChildChanged = true
        } else if (canChoose) {
            // Dropped after a task or its last subtask: indented as shown while dragged
            item.isChild = indented!!
            isChildChanged = true
        }
        if (positionFrom == 0) {
            adapter.notifyItemChanged(0)
            isChildChanged = true
        }

        if (item.isChild) {
            items.refreshParent(positionTo)?.updateParentChecked()
        }
        unfoldParentOf(item)
        parentBefore?.updateParentChecked()
        if (isChildChanged) {
            // Once the list shows the move: notified now, it would bind the item that was there
            rebindRowOf(item)
        }
        // Dropped among checked subtasks, or checked among unchecked ones: back in its place
        sortSubtasksOf(item)
        parentBefore?.let { sortSubtasks(it) }
        // A checked subtask dragged out of its task: a checked task, in the checked section
        moveIfCheckedTask(item)
        if (pushChange) {
            changeHistory.push(ListMoveChange(stateBefore, getState(), this))
        }
    }

    fun changeText(position: Int, value: EditTextState, pushChange: Boolean = true) {
        val stateBefore = getState()
        //        if(!pushChange) {
        endSearch?.invoke()
        //        }
        val item = items[position]
        item.body = value.getEditableText().toString()
        if (pushChange) {
            changeHistory.push(ListEditTextChange(stateBefore, getState(), this))
            // TODO: fix focus change
            // refreshSearch?.invoke(editText)
        }
    }

    fun changeChecked(
        position: Int,
        checked: Boolean,
        inCheckedList: Boolean = false,
        pushChange: Boolean = true,
    ) {
        Probe.log("ListManager.changeChecked($position, $checked, inChecked=$inCheckedList)")
        val beforeState = getState()
        val item = getItem(position, inCheckedList)
        if (item.checked == checked) {
            return
        }
        val wasInProgress = item.inProgress
        // Unchecked with its box: in progress (its subtasks unchecked with it are not started)
        if (item.isChild) {
            changeCheckedChild(position, item, checked, inCheckedList, inProgress = true)
        } else {
            changeCheckedParent(item, checked, changeChildren = true, inProgress = true)
        }
        stopTaskOf(item, wasInProgress)
        if (pushChange) {
            changeHistory.push(ListCheckedChange(beforeState, getState(), this))
        }
        if (checked) onItemChecked?.invoke()
    }

    /**
     * The gesture "in progress" on the box of the item at [position] (a long press): not started →
     * in progress since now, in progress → not started, checked → not started, unchecked with its
     * subtasks (and its task, which can't stay checked). Only this item otherwise, task or subtask.
     * A change of the history, as checking.
     */
    fun cycleInProgress(position: Int, inCheckedList: Boolean = false, pushChange: Boolean = true) {
        Probe.log("ListManager.cycleInProgress($position, inChecked=$inCheckedList)")
        val beforeState = getState()
        val item = getItem(position, inCheckedList)
        if (item.checked) {
            if (item.isChild) {
                changeCheckedChild(position, item, false, inCheckedList, inProgress = false)
            } else {
                changeCheckedParent(item, false, changeChildren = true, inProgress = false)
            }
        } else {
            val wasInProgress = item.inProgress
            item.cycleInProgress()
            stopTaskOf(item, wasInProgress)
            if (inCheckedList) {
                checkedAdapter?.notifyItemChanged(position)
            } else {
                adapter.notifyItemChanged(position)
                notifyTaskOf(item)
                // A subtask in progress goes up to the top of its task
                if (item.isChild) sortSubtasksOf(item)
            }
        }
        if (pushChange) {
            changeHistory.push(ListInProgressChange(beforeState, getState(), this))
        }
    }

    fun changeCheckedForAll(checked: Boolean, pushChange: Boolean = true) {
        Probe.log("ListManager.changeCheckedForAll($checked)")
        val stateBefore = getState()
        val parents =
            items.findParentsByChecked(!checked) +
                (itemsChecked?.findParentsByChecked(!checked) ?: listOf())
        parents
            .sortedBy { it.order ?: -1 }
            .forEach { parent -> changeCheckedParent(parent, checked, true) }
        if (pushChange) {
            changeHistory.push(ChangeCheckedForAllChange(stateBefore, getState(), this))
        }
    }

    fun changeIsChild(position: Int, isChild: Boolean, pushChange: Boolean = true) {
        Probe.log("ListManager.changeIsChild($position, $isChild)")
        if (items.getOrNull(position)?.isChild == isChild) {
            // Already indented or not, e.g. a swipe started and let go: nothing to change
            return
        }
        val stateBefore = getState()
        items.findParentPosition(position)?.let { parentPos ->
            val nearestParent = items[parentPos]
            val item = items[position]
            item.isChild = isChild
            val movedAway =
                if (isChild) {
                    items.refreshParent(position)
                    false
                } else {
                    unindentAfterTask(item, nearestParent)
                }
            item.updateParentChecked()
            nearestParent.updateParentChecked()
            unfoldParentOf(item)
            sortSubtasksOf(item)
            // A checked subtask unindented: a checked task, in the checked section
            moveIfCheckedTask(item)
            rebindRowOf(item) { if (movedAway) onItemMovedAway?.invoke(item.id) }
        }

        if (pushChange) {
            changeHistory.push(ListIsChildChange(stateBefore, getState(), this))
        }
        onIndentChanged?.invoke()
    }

    /**
     * Binds the row of [item] again once the list shows it, indented or unindented in place: the
     * adapter can't tell (the same item, changed), and the row would still show and fold it as the
     * subtask or task it was, e.g. fold a task away with the subtasks when another one is dragged.
     * [onRebound] then, if it is still among the unchecked items.
     */
    private fun rebindRowOf(item: ListItem, onRebound: (() -> Unit)? = null) {
        submitList(items) {
            val position = items.indexOfFirst { it === item }
            if (position >= 0) {
                adapter.notifyItemChanged(position, INDENT_CHANGED)
                onRebound?.invoke()
            }
        }
    }

    /**
     * Takes the subtask [item], already marked as a task, out of its task [parent]: it goes after
     * the task and all its subtasks, without any of them. The subtasks below it stay with their
     * task: kept where it was, it would cut its task in two and take them.
     *
     * @return whether it moved: not the last subtask, which stays where it is
     */
    private fun unindentAfterTask(item: ListItem, parent: ListItem): Boolean {
        val lastSubtask = parent.children.lastOrNull()
        parent.children.removeAll { it === item }
        item.children.clear()
        if (lastSubtask == null || lastSubtask === item) {
            // Already after them: a task where it is
            return false
        }
        moveOrders(listOf(item), lastSubtask, after = true, items)
        val list = items.toMutableList()
        list.removeAll { it === item }
        list.add(list.indexOfFirst { it === lastSubtask } + 1, item)
        submitList(list)
        return true
    }

    /**
     * Positions where the subtask [item] can be dragged: among the subtasks of its task, above the
     * checked ones kept at its bottom with auto-sort. Null if not a subtask.
     */
    internal fun draggableSubtaskPositions(item: ListItem): IntRange? {
        val (position, parent) = items.findParent(item) ?: return null
        val count =
            if (preferences.autoSortByCheckedEnabled && !item.checked) {
                parent.children.count { !it.checked }
            } else parent.children.size
        return position + 1..position + count
    }

    fun moveFocusToNext(position: Int) {
        // From the items, not their rows: the next one may not be laid out
        val next = items.getOrNull(position + 1)
        when {
            next == null -> add(pushChange = false)
            next.checked -> moveFocusToNext(position + 1)
            else ->
                withRow(position + 1) { viewHolder ->
                    viewHolder.binding.EditText.apply { focusAndSelect(getTextClone().length, -1) }
                }
        }
    }

    fun deleteCheckedItems(pushChange: Boolean = true) {
        Probe.log("ListManager.deleteCheckedItems")
        endSearch?.invoke()
        val stateBefore = getState()
        val itemsUpdated = items.cloneList()
        itemsUpdated.deleteCheckedItems()
        submitList(itemsUpdated)
        itemsChecked?.deleteCheckedItems()
        if (pushChange) {
            changeHistory.push(DeleteCheckedChange(stateBefore, getState(), this))
        }
        onItemSizeChanged?.invoke(items.size + (itemsChecked?.size() ?: 0))
    }

    fun findParent(item: ListItem) = items.findParent(item) ?: itemsChecked?.findParent(item)

    internal fun startBatchChange(cursorPos: Int? = null) {
        batchChangeBeforeState = getState()
        cursorPos?.let { batchChangeBeforeState = batchChangeBeforeState!!.copy(cursorPos = it) }
    }

    internal fun finishBatchChange(focusedItemPos: Int? = null, cursorPos: Int? = null) {
        batchChangeBeforeState?.let {
            val state =
                focusedItemPos?.let {
                    getState().copy(focusedItemPos = focusedItemPos, cursorPos = cursorPos)
                } ?: getState()
            changeHistory.push(ListBatchChange(it, state, this))
        }
    }

    internal fun getItem(position: Int, fromCheckedList: Boolean = false): ListItem {
        return if (fromCheckedList) itemsChecked!![position] else items[position]
    }

    private fun getFocusedPositionAndCursor(): Pair<Int?, Int?> {
        val viewHolder = focusedRow() ?: return Pair(null, null)
        val position = viewHolder.bindingAdapterPosition
        if (position == RecyclerView.NO_POSITION) {
            return Pair(null, null)
        }
        return Pair(position, viewHolder.binding.EditText.selectionStart)
    }

    internal fun defaultNewItem(position: Int) =
        ListItem(
            "",
            false,
            items.isNotEmpty() &&
                ((position < items.size && items[position].isChild) ||
                    (position > 0 && items[position - 1].isChild)),
            null,
            mutableListOf(),
            nextItemId++,
        )

    /** @param inProgress unchecked, the task is in progress (see [check]), else not started */
    private fun changeCheckedParent(
        parent: ListItem,
        checked: Boolean,
        changeChildren: Boolean,
        items: MutableList<ListItem> = this@ListManager.items,
        inProgress: Boolean = false,
    ) {
        if (checked) {
            // A parent from unchecked is checked
            if (preferences.autoSortByCheckedEnabled) {
                checkWithAutoSort(parent, items)
            } else {
                parent.check(true, checkChildren = changeChildren)
                if (items == this@ListManager.items) {
                    adapter.notifyListItemChanged(parent.id)
                }
            }
        } else {
            if (preferences.autoSortByCheckedEnabled) {
                uncheckWithAutoSort(
                    parent,
                    uncheckChildren = changeChildren,
                    inProgress = inProgress,
                )
            } else {
                parent.check(false, checkChildren = changeChildren, inProgress = inProgress)
                if (items == this@ListManager.items) {
                    adapter.notifyListItemChanged(parent.id)
                }
            }
        }
    }

    private fun changeCheckedChild(
        position: Int,
        child: ListItem,
        checked: Boolean,
        inCheckedList: Boolean,
        inProgress: Boolean,
    ) {
        if (checked) {
            child.checked = true
            child.checkedTimestamp = uniqueCurrentMillis()
            adapter.notifyItemChanged(position)
            notifyTaskOf(child)
            val (_, parent) = items.findParent(child)!!
            sortSubtasks(parent)
            parent.updateParentChecked()
        } else {
            if (inCheckedList) {
                uncheckWithAutoSort(child, inProgress = inProgress)
            } else {
                child.uncheck(inProgress)
                adapter.notifyItemChanged(position)
                notifyTaskOf(child)
                checkParent(child, false, inProgress)
            }
            items.findParent(child)?.let { (_, parent) -> sortSubtasks(parent) }
        }
    }

    /**
     * With auto-sort enabled, moves the checked children of [parent] after the unchecked ones, in
     * the order they were checked.
     */
    /**
     * With auto-sort, the position before the checked subtasks just above [position], for an
     * unchecked subtask [item]: they stay at the bottom of their task.
     */
    private fun beforeCheckedSubtasks(position: Int, item: ListItem): Int {
        if (!preferences.autoSortByCheckedEnabled || !item.isChild || item.checked) {
            return position
        }
        var at = position
        while (at > 0 && items[at - 1].isChild && items[at - 1].checked) {
            at--
        }
        return at
    }

    /**
     * Keeps the subtasks in progress of the task of [item] at its top, the checked ones at its
     * bottom, see [sortSubtasks].
     */
    private fun sortSubtasksOf(item: ListItem) {
        val parent = if (item.isChild) items.findParent(item)?.second else item
        parent?.let { sortSubtasks(it) }
    }

    /**
     * With auto-sort, sorts the subtasks of [parent] by their state ([sortChildrenByState]): in
     * progress first, checked last.
     */
    private fun sortSubtasks(parent: ListItem) {
        if (!preferences.autoSortByCheckedEnabled) {
            return
        }
        val parentPos = items.indexOfFirst { it.id == parent.id }
        if (parentPos < 0 || !parent.sortChildrenByState()) {
            return
        }
        val list = items.toMutableList()
        parent.children.forEachIndexed { index, child -> list[parentPos + 1 + index] = child }
        submitList(list)
    }

    private fun checkWithAutoSort(
        parent: ListItem,
        items: MutableList<ListItem> = this@ListManager.items,
    ) {
        if (items.none { it === parent }) {
            // Already in the checked section: moving it would add it twice
            parent.check(true)
            return
        }
        moveToCheckedSection(parent, items) { parent.check(true) }
    }

    /**
     * With auto-sort, moves [item] to the checked section if it is a checked task among the
     * unchecked ones, as a checked subtask becomes once dragged out of its task or unindented. The
     * note would otherwise open with it elsewhere.
     */
    private fun moveIfCheckedTask(item: ListItem) {
        if (
            preferences.autoSortByCheckedEnabled &&
                !item.isChild &&
                item.checked &&
                items.any { it === item }
        ) {
            moveToCheckedSection(item)
        }
    }

    /** Moves the task [parent] and its subtasks from [items] to the checked section. */
    private fun moveToCheckedSection(
        parent: ListItem,
        items: MutableList<ListItem> = this@ListManager.items,
        beforeAdding: () -> Unit = {},
    ) {
        val (pos, count) = items.removeWithChildren(parent)
        if (items == this@ListManager.items) {
            adapter.notifyItemRangeRemoved(pos, count)
            items.notifyPreviousFirstItem(pos, 0)
        }
        beforeAdding()
        itemsChecked!!.addWithChildren(parent)
    }

    /**
     * @param inProgress the item is in progress (unchecked with its box), else not started; its
     *   subtasks unchecked with it and its task unchecked because of it are not started
     */
    private fun uncheckWithAutoSort(
        item: ListItem,
        uncheckChildren: Boolean = true,
        items: MutableList<ListItem> = this@ListManager.items,
        inProgress: Boolean = false,
    ) {
        val inCheckedSection = itemsChecked!!.toMutableList().any { it === item }
        if (!inCheckedSection) {
            // A checked item can be among the unchecked ones (dragged there): unchecked in place,
            // moving it would add it twice
            val parent = if (item.isChild) items.findParent(item)?.second else null
            if (parent == null) {
                item.check(false, uncheckChildren, inProgress)
            } else {
                item.uncheck(inProgress)
                // Unchecked because of its subtask: shown in progress by it if it is, else not
                // started
                if (parent.checked && !inProgress) parent.startedTimestamp = null
                parent.checked = false
            }
            if (items == this@ListManager.items) {
                (item + listOfNotNull(parent) + item.children).forEach { changed ->
                    val position = items.indexOfFirst { it === changed }
                    if (position >= 0) adapter.notifyItemChanged(position)
                }
            }
            return
        }
        if (item.isChild) {
            val (_, parent) = itemsChecked!!.findParent(item)!!
            itemsChecked!!.removeWithChildren(parent)
            parent.findChild(item.id)!!.uncheck(inProgress)
            parent.checked = false
            if (!inProgress) parent.startedTimestamp = null
            val (insertPos, count) = addUncheckedGroup(parent, items)
            if (items == this@ListManager.items) {
                adapter.notifyItemRangeInserted(insertPos, count)
                items.notifyPreviousFirstItem(insertPos, count)
            }
        } else {
            itemsChecked!!.removeWithChildren(item)
            item.check(false, uncheckChildren, inProgress)
            val (insertPos, count) = addUncheckedGroup(item, items)
            if (items == this@ListManager.items) {
                adapter.notifyItemRangeInserted(insertPos, count)
                items.notifyPreviousFirstItem(insertPos, count)
            }
        }
    }

    /**
     * Puts the task [parent] and its subtasks back among the unchecked [items], where its order
     * places it but never among the subtasks of another task (indented since it was checked): then
     * after them. If its orders don't fit there, the group gets those following the item above it,
     * the orders of the items after it shifted, so that the orders keep following the list.
     *
     * @return the position of [parent] and the number of items added
     */
    private fun addUncheckedGroup(parent: ListItem, items: MutableList<ListItem>): Pair<Int, Int> {
        parent.sortGroupOrders()
        var insertIdx = items.findInsertIdx(parent)
        while (insertIdx < items.size && items[insertIdx].isChild) {
            insertIdx++
        }
        val group = parent + parent.children
        val fits =
            (insertIdx == 0 || items[insertIdx - 1].order!! < group.first().order!!) &&
                (insertIdx == items.size || group.last().order!! < items[insertIdx].order!!)
        if (!fits) {
            val insertOrder =
                if (insertIdx > 0) items[insertIdx - 1].order!! + 1 else items.first().order!!
            shiftItemOrdersHigher(insertOrder - 1, group.size, items = items)
            group.forEachIndexed { index, item -> item.order = insertOrder + index }
        }
        items.addAll(insertIdx, group)
        return Pair(insertIdx, group.size)
    }

    /**
     * Unchecks a checked parent with an unchecked child. A parent whose children are all checked
     * stays unchecked: subtasks can still be added to it.
     */
    private fun ListItem.updateParentChecked(
        items: MutableList<ListItem> = this@ListManager.items
    ) {
        if (isChild) {
            return
        }
        if (shouldParentBeUnchecked()) {
            changeCheckedParent(this, false, changeChildren = false, items = items)
        }
    }

    /**
     * @param inProgress unchecked because [item] was unchecked with its box: the task keeps when it
     *   was started (shown in progress by [item]), else it is not started
     */
    /**
     * The task of the subtask [item], which was in progress ([wasInProgress]) and no longer is
     * (checked, or back to to do), goes back to to do if none of its subtasks is in progress any
     * more: it was in progress with them.
     */
    private fun stopTaskOf(item: ListItem, wasInProgress: Boolean) {
        if (!item.isChild || !wasInProgress || item.inProgress) return
        val (position, task) = items.findParent(item) ?: return
        if (task.checked || task.startedTimestamp == null || task.children.any { it.inProgress }) {
            return
        }
        task.startedTimestamp = null
        adapter.notifyItemChanged(position)
    }

    /**
     * Binds again the row of the task of the subtask [item] among the unchecked items: it is shown
     * in progress while one of its subtasks is ([ListItem.shownInProgressSince]).
     */
    private fun notifyTaskOf(item: ListItem) {
        if (!item.isChild) return
        items.findParent(item)?.let { (position, _) -> adapter.notifyItemChanged(position) }
    }

    private fun checkParent(item: ListItem, checked: Boolean, inProgress: Boolean = false) {
        val (parentPos, parent) = items.findParent(item)!!
        if (parent.checked != checked) {
            parent.checked = checked
            parent.checkedTimestamp = if (checked) uniqueCurrentMillis() else null
            if (!checked && !inProgress) parent.startedTimestamp = null
            adapter.notifyItemChanged(parentPos)
        }
    }

    private fun setIdIfUnset(newItem: ListItem) {
        if (newItem.id == -1) {
            newItem.id = nextItemId++
        }
    }

    /** Adds [valueToAdd] to all [ListItem.order] that are higher than [threshold] */
    private fun shiftItemOrdersHigher(
        threshold: Int,
        valueToAdd: Int,
        items: List<ListItem> = this.items,
    ) {
        items.shiftItemOrdersHigher(threshold, valueToAdd)
        itemsChecked?.shiftItemOrdersHigher(threshold, valueToAdd)
    }

    /**
     * Gives [group] the orders that place it just [after] (or before) [anchor], among the unchecked
     * [items] and the checked section. Only the orders between the group and [anchor] change, and
     * they keep their values: those of the items left there follow each other as before.
     *
     * The orders are shared by both sections, and a checked task can have an order within those of
     * a group (subtasks indented around it): the orders of the group don't always follow each
     * other. Shifting the orders by the size of the group would then change the order of the
     * checked items, while the checked section (a sorted list) is not sorted again.
     */
    private fun moveOrders(
        group: List<ListItem>,
        anchor: ListItem,
        after: Boolean,
        items: List<ListItem>,
    ) {
        if (group.any { it === anchor }) {
            // Dropped where it was
            return
        }
        val orders = group.map { it.order!! } + anchor.order!!
        val span = orders.min()..orders.max()
        val all = items + (itemsChecked?.toMutableList() ?: listOf())
        val inSpan = all.filter { it.order!! in span }.sortedBy { it.order!! }
        val spanOrders = inSpan.map { it.order!! }
        val reordered = inSpan.filterNot { item -> group.any { it === item } }.toMutableList()
        val anchorIdx = reordered.indexOfFirst { it === anchor }
        reordered.addAll(if (after) anchorIdx + 1 else anchorIdx, group)
        reordered.forEachIndexed { index, item -> item.order = spanOrders[index] }
    }

    private fun MutableList<ListItem>.notifyPreviousFirstItem(position: Int, count: Int) {
        if (position == 0 && size > count) {
            // To trigger enabling isChild swiping for the item that was previously at pos 0
            adapter.notifyItemChanged(count)
        }
    }

    private fun Int.isValidPosition(forCheckedList: Boolean = false): Boolean {
        return this < 0 ||
            this > (if (forCheckedList) itemsChecked!!.lastIndex else items.lastIndex)
    }
}
