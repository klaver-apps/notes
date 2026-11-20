package com.klaver.notes.desktop.editor.list

/**
 * The lists of an editor at a moment, for "Undo": the unchecked items (with auto-sort, otherwise
 * all of them), the checked section, and the item that had the focus with its cursor.
 */
data class ListState(
    val items: List<ListItem>,
    val checkedItems: List<ListItem>?,
    val focusedItemPos: Int? = null,
    val cursorPos: Int? = null,
)

/** What a change of the list did, for the history. */
enum class ListChangeKind {
    ADD,
    DELETE,
    MOVE,
    TEXT,
    CHECKED,
    /** Put in progress or back to not started ([ListManager.cycleInProgress]). */
    IN_PROGRESS,
    CHECKED_FOR_ALL,
    IS_CHILD,
    DELETE_CHECKED,
    BATCH,
}

/** The list as the screen shows it: which item has the focus, and giving it the focus. */
interface ListFocus {
    /** The position of the focused item among the unchecked items, and its cursor. */
    fun focused(): Pair<Int?, Int?>

    /** Gives the focus to the item at [position] of the unchecked items, the cursor at [cursor]. */
    fun focus(position: Int, cursor: Int?)
}

/**
 * The rules of the lists of Notes Android: a port of its `ListManager`, without the views. Every
 * change of the items of a list goes through it; the changes made by the user are told to
 * [onChange] (the history of "Undo"), with the lists before and after.
 *
 * The unchecked items are [items], in the order shown, each task followed by its subtasks. With
 * auto-sort ([ListItemSort.isAutoSortChecked]), the checked tasks and their subtasks are in
 * [itemsChecked] (the checked section), and the checked subtasks of a task stay at its bottom.
 * Positions are those of [items], or of [itemsChecked] for the functions that take `inCheckedList`.
 *
 * @param clock when an item is checked; each call gives a later time (`uniqueCurrentMillis`)
 */
class ListManager(
    private val sorting: () -> ListItemSort,
    private val focus: ListFocus,
    private val clock: () -> Long,
    private val onChange: (kind: ListChangeKind, before: ListState, after: ListState) -> Unit,
    private val endSearch: () -> Unit = {},
) {
    /** The unchecked items (all of them without auto-sort), as shown. */
    var items: MutableList<ListItem> = mutableListOf()
        private set

    /** The checked section, with auto-sort. */
    var itemsChecked: SortedItems? = null
        private set

    private var nextItemId = 0
    private var batchChangeBeforeState: ListState? = null

    private val autoSort: Boolean
        get() = sorting().isAutoSortChecked

    /** Starts with [items] and the checked section [itemsChecked] (with auto-sort). */
    fun init(items: MutableList<ListItem>, itemsChecked: SortedItems? = null) {
        this.items = items
        this.itemsChecked = itemsChecked
        nextItemId =
            (items + (itemsChecked?.toMutableList() ?: listOf())).maxOfOrNull { it.id + 1 } ?: 0
    }

    /** Every item, the unchecked ones then the checked section. */
    val allItems: List<ListItem>
        get() = items + (itemsChecked?.toMutableList() ?: listOf())

    private fun submitList(list: MutableList<ListItem>) {
        items = list
    }

    fun getState(selectedPos: Int? = null): ListState {
        val (pos, cursorPos) = focus.focused()
        return ListState(
            items.cloneList(),
            itemsChecked?.toMutableList()?.cloneList(),
            selectedPos ?: pos,
            cursorPos,
        )
    }

    /** Puts the lists back as they were in [state] ("Undo", "Redo"), the folds of now kept. */
    fun setState(state: ListState) {
        // Folding a task is not a change of the history: undone or redone, the tasks stay folded
        // or unfolded as they are
        val folded = allItems.associate { it.id to it.collapsed }
        fun MutableList<ListItem>.keepFolds() = onEach { item ->
            folded[item.id]?.let { item.collapsed = it }
        }
        // Undone or redone while an item is being written: the focus goes back where it was.
        // Otherwise no item gets it (as Android, where it would open the keyboard): e.g. a drag
        // undone doesn't put the cursor in the item dragged
        val writing = focus.focused().first != null
        // Copies: the items are changed in place, which would change the state kept by the history
        submitList(state.items.cloneList().keepFolds())
        itemsChecked?.setItems(state.checkedItems!!.cloneList().keepFolds())
        nextItemId = maxOf(nextItemId, allItems.maxOfOrNull { it.id + 1 } ?: 0)
        if (writing) state.focusedItemPos?.let { itemPos -> focusItem(itemPos, state.cursorPos) }
    }

    fun focusItem(itemPos: Int, cursorPos: Int?) {
        if (itemPos in items.indices) focus.focus(itemPos, cursorPos)
    }

    fun add(
        position: Int = items.size,
        item: ListItem = defaultNewItem(position.coerceAtMost(items.size)),
        pushChange: Boolean = true,
    ) {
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
                items.findParentPosition(at)
            } else null

        val insertPos = at
        items.addAll(insertPos, item + item.children)
        if (item.isChild) {
            items.addToParent(insertPos)
        } else if (parentPos != null) {
            val childrenBelow = items.removeChildrenBelowPositionFromParent(parentPos, insertPos)
            item.children.addAll(childrenBelow)
        }
        // A checked task given an unchecked subtask is no longer done
        (if (item.isChild) items.findParent(item)?.second else item)?.updateParentChecked()
        unfoldParentOf(item)
        if (pushChange) {
            onChange(ListChangeKind.ADD, stateBefore, getState(selectedPos = insertPos))
        }
        if (!item.checked) focus.focus(insertPos, null)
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

    /** Unfolds the task of [item] when it is a subtask: added under a folded task, it is shown. */
    private fun unfoldParentOf(item: ListItem) {
        if (!item.isChild) return
        items.findParent(item)?.second?.collapsed = false
    }

    /**
     * Deletes the item at [position] and its subtasks.
     *
     * @param force if false, the first item is not deleted (Backspace in an empty item)
     * @param allowFocusChange whether the item above (or below) gets the focus, when not [force]d
     * @return whether it was deleted
     */
    fun delete(
        position: Int = items.lastIndex,
        inCheckedList: Boolean = false,
        force: Boolean = true,
        pushChange: Boolean = true,
        allowFocusChange: Boolean = true,
    ): Boolean {
        val stateBefore = getState()
        val items = this.items.toMutableList()
        var result = false
        if (
            position < 0 ||
                position > if (inCheckedList) itemsChecked!!.lastIndex else items.lastIndex
        ) {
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
                moveFocusToNext(position - 2)
            } else if (items.size > 1) {
                moveFocusToNext(position)
            }
        }
        if (pushChange && result) {
            onChange(ListChangeKind.DELETE, stateBefore, getState())
        }
        return result
    }

    /**
     * Moves the item at [positionFrom] (with its subtasks) just after the item at [positionTo] when
     * moved down, just before it when moved up.
     *
     * @return position of the moved item afterwards and the moved item count, `(-1, -1)` if a task
     *   was moved among its own subtasks.
     */
    fun move(positionFrom: Int, positionTo: Int): Pair<Int, Int> {
        val list = items.toMutableList()
        val movedItem = list[positionFrom]
        // Do not allow to move parent into its own children
        if (
            !movedItem.isChild &&
                positionTo in (positionFrom..positionFrom + movedItem.children.size)
        ) {
            return Pair(-1, -1)
        }

        val isMoveDownwards = positionFrom < positionTo
        moveOrders(movedItem + movedItem.children, list[positionTo], after = isMoveDownwards, list)

        list.removeFromParent(movedItem)
        list.removeWithChildren(movedItem)

        val (insertIdx, count) = list.addWithChildren(movedItem)
        submitList(list)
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
        val item = items[positionTo]
        val itemBelow = items.getOrNull(positionTo + count)
        val forceIsChild = itemBelow?.isChild == true && !item.isChild
        val canChoose =
            positionTo != 0 &&
                itemBelow?.isChild != true &&
                indented != null &&
                indented != item.isChild &&
                (!indented || item.children.isEmpty())
        if (positionTo == 0) {
            item.isChild = false
        } else if (forceIsChild) {
            item.isChild = true
        } else if (canChoose) {
            // Dropped after a task or its last subtask: indented as shown while dragged
            item.isChild = indented!!
        }

        if (item.isChild) {
            items.refreshParent(positionTo)?.updateParentChecked()
        }
        unfoldParentOf(item)
        parentBefore?.updateParentChecked()
        // Dropped among checked subtasks, or checked among unchecked ones: back in its place
        sortSubtasksOf(item)
        parentBefore?.let { sortSubtasks(it) }
        // A checked subtask dragged out of its task: a checked task, in the checked section
        moveIfCheckedTask(item)
        if (pushChange) {
            onChange(ListChangeKind.MOVE, stateBefore, getState())
        }
    }

    /** Changes the text of the item at [position]; the history is told by the caller. */
    fun changeText(position: Int, value: String, pushChange: Boolean = true) {
        val stateBefore = getState()
        endSearch()
        items[position].body = value
        if (pushChange) onChange(ListChangeKind.TEXT, stateBefore, getState())
    }

    fun changeChecked(
        position: Int,
        checked: Boolean,
        inCheckedList: Boolean = false,
        pushChange: Boolean = true,
    ) {
        val beforeState = getState()
        val item = getItem(position, inCheckedList)
        if (item.checked == checked) return
        val wasInProgress = item.inProgress
        // Unchecked with its box: in progress (its subtasks unchecked with it are not started)
        if (item.isChild) {
            changeCheckedChild(item, checked, inCheckedList, inProgress = true)
        } else {
            changeCheckedParent(item, checked, changeChildren = true, inProgress = true)
        }
        stopTaskOf(item, wasInProgress)
        if (pushChange) onChange(ListChangeKind.CHECKED, beforeState, getState())
    }

    /**
     * The gesture "in progress" on the box of the item at [position] (a right click, the long press
     * of Android): not started → in progress since now, in progress → not started, checked → not
     * started, unchecked with its subtasks (and its task, which can't stay checked). Only this item
     * otherwise, task or subtask. A change of the history, as checking.
     */
    fun cycleInProgress(position: Int, inCheckedList: Boolean = false, pushChange: Boolean = true) {
        val beforeState = getState()
        val item = getItem(position, inCheckedList)
        if (item.checked) {
            if (item.isChild) {
                changeCheckedChild(item, false, inCheckedList, inProgress = false)
            } else {
                changeCheckedParent(item, false, changeChildren = true, inProgress = false)
            }
        } else {
            val wasInProgress = item.inProgress
            item.cycleInProgress(clock())
            stopTaskOf(item, wasInProgress)
            // A subtask in progress goes up to the top of its task
            if (item.isChild && !inCheckedList) sortSubtasksOf(item)
        }
        if (pushChange) onChange(ListChangeKind.IN_PROGRESS, beforeState, getState())
    }

    fun changeCheckedForAll(checked: Boolean, pushChange: Boolean = true) {
        val stateBefore = getState()
        val parents =
            items.findParentsByChecked(!checked) +
                (itemsChecked?.findParentsByChecked(!checked) ?: listOf())
        parents
            .sortedBy { it.order ?: -1 }
            .forEach { parent -> changeCheckedParent(parent, checked, true) }
        if (pushChange) onChange(ListChangeKind.CHECKED_FOR_ALL, stateBefore, getState())
    }

    /**
     * Indents the item at [position] under the task above it ([isChild]), or unindents it: after
     * its task and all its subtasks, see [unindentAfterTask].
     */
    fun changeIsChild(position: Int, isChild: Boolean, pushChange: Boolean = true) {
        // Already indented or not: nothing to change
        if (items.getOrNull(position)?.isChild == isChild) return
        val stateBefore = getState()
        items.findParentPosition(position)?.let { parentPos ->
            val nearestParent = items[parentPos]
            val item = items[position]
            item.isChild = isChild
            if (isChild) {
                items.refreshParent(position)
            } else {
                unindentAfterTask(item, nearestParent)
            }
            item.updateParentChecked()
            nearestParent.updateParentChecked()
            unfoldParentOf(item)
            sortSubtasksOf(item)
            // A checked subtask unindented: a checked task, in the checked section
            moveIfCheckedTask(item)
        }
        if (pushChange) onChange(ListChangeKind.IS_CHILD, stateBefore, getState())
    }

    /**
     * Takes the subtask [item], already marked as a task, out of its task [parent]: it goes after
     * the task and all its subtasks, without any of them. The subtasks below it stay with their
     * task: kept where it was, it would cut its task in two and take them.
     */
    private fun unindentAfterTask(item: ListItem, parent: ListItem) {
        val lastSubtask = parent.children.lastOrNull()
        parent.children.removeAll { it === item }
        item.children.clear()
        // Already after them: a task where it is
        if (lastSubtask == null || lastSubtask === item) return
        moveOrders(listOf(item), lastSubtask, after = true, items)
        val list = items.toMutableList()
        list.removeAll { it === item }
        list.add(list.indexOfFirst { it === lastSubtask } + 1, item)
        submitList(list)
    }

    /**
     * Positions where the subtask [item] can be dragged: among the subtasks of its task, above the
     * checked ones kept at its bottom with auto-sort. Null if not a subtask.
     */
    fun draggableSubtaskPositions(item: ListItem): IntRange? {
        val (position, parent) = items.findParent(item) ?: return null
        val count =
            if (autoSort && !item.checked) parent.children.count { !it.checked }
            else parent.children.size
        return position + 1..position + count
    }

    /**
     * Gives the focus to the first unchecked item after [position] (the cursor at its end); adds an
     * item at the end when there is none.
     */
    fun moveFocusToNext(position: Int) {
        var next = position + 1
        while (next in items.indices && items[next].checked) next++
        if (next in items.indices) focus.focus(next, items[next].body.length)
        else add(pushChange = false)
    }

    fun deleteCheckedItems(pushChange: Boolean = true) {
        endSearch()
        val stateBefore = getState()
        val itemsUpdated = items.cloneList()
        itemsUpdated.deleteCheckedItems()
        submitList(itemsUpdated)
        itemsChecked?.deleteCheckedItems()
        if (pushChange) onChange(ListChangeKind.DELETE_CHECKED, stateBefore, getState())
    }

    fun findParent(item: ListItem) = items.findParent(item) ?: itemsChecked?.findParent(item)

    /** Starts a change of several steps (a paste of lines), told once by [finishBatchChange]. */
    fun startBatchChange(cursorPos: Int? = null) {
        batchChangeBeforeState = getState()
        cursorPos?.let { batchChangeBeforeState = batchChangeBeforeState!!.copy(cursorPos = it) }
    }

    fun finishBatchChange(focusedItemPos: Int? = null, cursorPos: Int? = null) {
        batchChangeBeforeState?.let {
            val state =
                focusedItemPos?.let {
                    getState().copy(focusedItemPos = focusedItemPos, cursorPos = cursorPos)
                } ?: getState()
            onChange(ListChangeKind.BATCH, it, state)
        }
        batchChangeBeforeState = null
    }

    fun getItem(position: Int, fromCheckedList: Boolean = false): ListItem =
        if (fromCheckedList) itemsChecked!![position] else items[position]

    fun defaultNewItem(position: Int) =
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
        items: MutableList<ListItem> = this.items,
        inProgress: Boolean = false,
    ) {
        if (checked) {
            if (autoSort) checkWithAutoSort(parent, items)
            else parent.check(true, clock(), checkChildren = changeChildren)
        } else {
            if (autoSort) {
                uncheckWithAutoSort(parent, uncheckChildren = changeChildren, items, inProgress)
            } else {
                parent.check(
                    false,
                    startTime(parent, inProgress),
                    checkChildren = changeChildren,
                    inProgress = inProgress,
                )
            }
        }
    }

    private fun changeCheckedChild(
        child: ListItem,
        checked: Boolean,
        inCheckedList: Boolean,
        inProgress: Boolean,
    ) {
        if (checked) {
            child.checked = true
            child.checkedTimestamp = clock()
            val (_, parent) = items.findParent(child)!!
            sortSubtasks(parent)
            parent.updateParentChecked()
        } else {
            if (inCheckedList) {
                uncheckWithAutoSort(child, inProgress = inProgress)
            } else {
                child.uncheck(inProgress, startTime(child, inProgress))
                checkParent(child, false, inProgress)
            }
            items.findParent(child)?.let { (_, parent) -> sortSubtasks(parent) }
        }
    }

    /**
     * With auto-sort, the position before the checked subtasks just above [position], for an
     * unchecked subtask [item]: they stay at the bottom of their task.
     */
    private fun beforeCheckedSubtasks(position: Int, item: ListItem): Int {
        if (!autoSort || !item.isChild || item.checked) return position
        var at = position
        while (at > 0 && items[at - 1].isChild && items[at - 1].checked) at--
        return at
    }

    /**
     * Keeps the subtasks in progress of the task of [item] at its top, the checked ones at its
     * bottom.
     */
    private fun sortSubtasksOf(item: ListItem) {
        val parent = if (item.isChild) items.findParent(item)?.second else item
        parent?.let { sortSubtasks(it) }
    }

    /**
     * With auto-sort, sorts the subtasks of [parent] by their state ([sortChildrenByState]): in
     * progress first, checked last (the last checked first).
     */
    private fun sortSubtasks(parent: ListItem) {
        if (!autoSort) return
        val parentPos = items.indexOfFirst { it.id == parent.id }
        if (parentPos < 0 || !parent.sortChildrenByState()) return
        val list = items.toMutableList()
        parent.children.forEachIndexed { index, child -> list[parentPos + 1 + index] = child }
        submitList(list)
    }

    private fun checkWithAutoSort(parent: ListItem, items: MutableList<ListItem> = this.items) {
        if (items.none { it === parent }) {
            // Already in the checked section: moving it would add it twice
            parent.check(true, clock())
            return
        }
        moveToCheckedSection(parent, items) { parent.check(true, clock()) }
    }

    /**
     * With auto-sort, moves [item] to the checked section if it is a checked task among the
     * unchecked ones, as a checked subtask becomes once dragged out of its task or unindented.
     */
    private fun moveIfCheckedTask(item: ListItem) {
        if (autoSort && !item.isChild && item.checked && items.any { it === item }) {
            moveToCheckedSection(item)
        }
    }

    /** Moves the task [parent] and its subtasks from [items] to the checked section. */
    private fun moveToCheckedSection(
        parent: ListItem,
        items: MutableList<ListItem> = this.items,
        beforeAdding: () -> Unit = {},
    ) {
        items.removeWithChildren(parent)
        beforeAdding()
        itemsChecked!!.addWithChildren(parent)
    }

    /**
     * @param inProgress the item is in progress (unchecked with its box), else not started; its
     *   subtasks unchecked with it are not started; its task unchecked because of it keeps when it
     *   was started with [inProgress] (shown in progress by it), else is not started
     */
    private fun uncheckWithAutoSort(
        item: ListItem,
        uncheckChildren: Boolean = true,
        items: MutableList<ListItem> = this.items,
        inProgress: Boolean = false,
    ) {
        val inCheckedSection = itemsChecked!!.any { it === item }
        if (!inCheckedSection) {
            // A checked item can be among the unchecked ones (dragged there): unchecked in place,
            // moving it would add it twice
            val parent = if (item.isChild) items.findParent(item)?.second else null
            if (parent == null) {
                item.check(false, startTime(item, inProgress), uncheckChildren, inProgress)
            } else {
                item.uncheck(inProgress, startTime(item, inProgress))
                if (parent.checked && !inProgress) parent.startedTimestamp = null
                parent.checked = false
            }
            return
        }
        if (item.isChild) {
            val (_, parent) = itemsChecked!!.findParent(item)!!
            itemsChecked!!.removeWithChildren(parent)
            parent.findChild(item.id)!!.let { it.uncheck(inProgress, startTime(it, inProgress)) }
            parent.checked = false
            if (!inProgress) parent.startedTimestamp = null
            addUncheckedGroup(parent, items)
        } else {
            itemsChecked!!.removeWithChildren(item)
            item.check(false, startTime(item, inProgress), uncheckChildren, inProgress)
            addUncheckedGroup(item, items)
        }
    }

    /**
     * Puts the task [parent] and its subtasks back among the unchecked [items], where its order
     * places it but never among the subtasks of another task (indented since it was checked): then
     * after them. If its orders don't fit there, the group gets those following the item above it,
     * the orders of the items after it shifted, so that the orders keep following the list.
     */
    private fun addUncheckedGroup(parent: ListItem, items: MutableList<ListItem>) {
        parent.sortGroupOrders()
        var insertIdx = items.findInsertIdx(parent)
        while (insertIdx < items.size && items[insertIdx].isChild) insertIdx++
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
    }

    /**
     * Unchecks a checked parent with an unchecked child. A parent whose children are all checked
     * stays unchecked: subtasks can still be added to it.
     */
    private fun ListItem.updateParentChecked(
        items: MutableList<ListItem> = this@ListManager.items
    ) {
        if (isChild) return
        if (shouldParentBeUnchecked()) {
            changeCheckedParent(this, false, changeChildren = false, items = items)
        }
    }

    /**
     * @param inProgress unchecked because [item] was unchecked with its box: the task keeps when it
     *   was started (shown in progress by [item]), else it is not started
     */
    private fun checkParent(item: ListItem, checked: Boolean, inProgress: Boolean = false) {
        val (_, parent) = items.findParent(item)!!
        if (parent.checked != checked) {
            parent.checked = checked
            parent.checkedTimestamp = if (checked) clock() else null
            if (!checked && !inProgress) parent.startedTimestamp = null
        }
    }

    /**
     * The task of the subtask [item], which was in progress ([wasInProgress]) and no longer is
     * (checked, or back to to do), goes back to to do if none of its subtasks is in progress any
     * more: it was in progress with them (`stopTaskOf` of Android).
     */
    private fun stopTaskOf(item: ListItem, wasInProgress: Boolean) {
        if (!item.isChild || !wasInProgress || item.inProgress) return
        val (_, task) = items.findParent(item) ?: return
        if (task.checked || task.children.any { it.inProgress }) return
        task.startedTimestamp = null
    }

    /**
     * Since when [item], unchecked with its box ([inProgress]), is in progress if it was not
     * started: now. [clock] is only read then (each read gives a later time).
     */
    private fun startTime(item: ListItem, inProgress: Boolean): Long? =
        if (inProgress && item.startedTimestamp == null) clock() else null

    private fun setIdIfUnset(newItem: ListItem) {
        if (newItem.id == -1) newItem.id = nextItemId++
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
     */
    private fun moveOrders(
        group: List<ListItem>,
        anchor: ListItem,
        after: Boolean,
        items: List<ListItem>,
    ) {
        // Dropped where it was
        if (group.any { it === anchor }) return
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
}
