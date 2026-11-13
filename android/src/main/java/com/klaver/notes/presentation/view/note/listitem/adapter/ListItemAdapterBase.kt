package com.klaver.notes.presentation.view.note.listitem.adapter

import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.core.view.doOnPreDraw
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.NestedScrollViewItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.databinding.RecyclerListItemBinding
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.closingCheckedSubtasks
import com.klaver.notes.presentation.view.note.listitem.findParentPosition
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp
import com.klaver.notes.presentation.viewmodel.preference.autoSortByCheckedEnabled

data class ListItemHighlight(
    val itemPos: Int,
    val resultPos: Int,
    val startIdx: Int,
    val endIdx: Int,
    var selected: Boolean,
)

/** Payload of the items folded or unfolded: subtasks of a task, or checked subtasks. */
internal const val FOLD_CHECKED_SUBTASKS = "foldCheckedSubtasks"

/**
 * Payload of an item indented or unindented: bound again as it now is, by the same row (a payload
 * keeps the row, its focus and its keyboard, where a change without one would replace it).
 */
internal const val INDENT_CHANGED = "indentChanged"

abstract class ListItemAdapterBase(
    private val adapter: RecyclerView.Adapter<*>,
    @ColorInt var backgroundColor: Int,
    private val textSize: TextSizeSp,
    elevation: Float,
    private val preferences: NotesPreferences,
    private val listManager: ListManager,
    private val isCheckedListAdapter: Boolean,
    scrollView: NestedScrollView,
) {

    private val callback = ListItemDragCallback(elevation, listManager)
    private val touchHelper =
        NestedScrollViewItemTouchHelper(callback, scrollView).also { callback.touchHelper = it }
    private val highlights = mutableMapOf<Int, MutableList<ListItemHighlight>>()

    private var viewMode = NoteViewMode.EDIT

    /** The items shown, as a list. */
    private val shownItems =
        object : AbstractList<ListItem>() {
            override val size: Int
                get() = adapter.itemCount

            override fun get(index: Int) = getItem(index)
        }

    /**
     * Ids of the tasks whose checked subtasks are unfolded: they are folded by default, under a
     * toggle, see [closingCheckedSubtasks].
     */
    private val expandedCheckedSubtasks = mutableSetOf<Int>()

    init {
        callback.isFoldedAway = { position -> isFoldedAway(position) }
    }

    /**
     * The checked subtasks closing the task of the item at [position], if it is one of them. Only
     * with auto-sort, which gathers them there, and among the unchecked items: the checked section
     * is folded as a whole.
     */
    private fun closingCheckedSubtasks(position: Int): IntRange? {
        if (isCheckedListAdapter || !preferences.autoSortByCheckedEnabled) return null
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return null
        return shownItems.closingCheckedSubtasks(position)
    }

    private fun isExpanded(checkedSubtasks: IntRange): Boolean {
        val parentPos = shownItems.findParentPosition(checkedSubtasks.first) ?: return true
        return getItem(parentPos).id in expandedCheckedSubtasks
    }

    /** The task of the subtask at [position], if it is a subtask. */
    private fun parentOf(position: Int): ListItem? {
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return null
        if (!getItem(position).isChild) return null
        return shownItems.findParentPosition(position)?.let { getItem(it) }
    }

    /**
     * Whether the item at [position] is hidden: a subtask of a folded task ([ListItem.collapsed]),
     * or among folded checked subtasks, see [isExpanded].
     */
    private fun isFoldedAway(position: Int): Boolean {
        if (parentOf(position)?.collapsed == true) return true
        val checkedSubtasks = closingCheckedSubtasks(position) ?: return false
        return position != checkedSubtasks.first && !isExpanded(checkedSubtasks)
    }

    /**
     * Folds or unfolds the subtasks of the task at [position]. Kept with the note: it is saved with
     * it, see [ListItem.collapsed].
     */
    private fun toggleSubtasks(position: Int) {
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return
        val item = getItem(position)
        if (item.isChild || item.children.isEmpty()) return
        item.collapsed = !item.collapsed
        adapter.notifyItemRangeChanged(position, 1 + item.children.size, FOLD_CHECKED_SUBTASKS)
    }

    /** Folds or unfolds the checked subtasks closing a task, the item at [position] among them. */
    private fun toggleCheckedSubtasks(position: Int) {
        val checkedSubtasks = closingCheckedSubtasks(position) ?: return
        val parentPos = shownItems.findParentPosition(checkedSubtasks.first) ?: return
        val parentId = getItem(parentPos).id
        if (!expandedCheckedSubtasks.remove(parentId)) {
            expandedCheckedSubtasks.add(parentId)
        }
        adapter.notifyItemRangeChanged(
            checkedSubtasks.first,
            checkedSubtasks.count(),
            FOLD_CHECKED_SUBTASKS,
        )
    }

    /**
     * Unfolds the checked subtasks among which is the item at [position], e.g. a search result.
     *
     * @return whether they were folded
     */
    fun reveal(position: Int): Boolean {
        val parent = parentOf(position)
        if (parent?.collapsed == true) {
            toggleSubtasks(shownItems.findParentPosition(position)!!)
            reveal(position)
            return true
        }
        val checkedSubtasks = closingCheckedSubtasks(position) ?: return false
        if (isExpanded(checkedSubtasks)) return false
        toggleCheckedSubtasks(position)
        return true
    }

    /**
     * Drags an item from the zone around its handle ([ListItemVH.isInDragZone]): seen by the list
     * ahead of the views of the item, so that the indent of a subtask (the drawer of its swipe)
     * drags it too. Never takes the touch: the taps still reach the controls of the zone.
     */
    private val dragZoneListener =
        object : RecyclerView.SimpleOnItemTouchListener() {
            private var touched: ListItemVH? = null

            override fun onInterceptTouchEvent(
                recyclerView: RecyclerView,
                e: MotionEvent,
            ): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    touched = null
                    val child = recyclerView.findChildViewUnder(e.x, e.y)
                    val holder = child?.let { recyclerView.getChildViewHolder(it) as? ListItemVH }
                    if (
                        holder != null &&
                            holder.isInDragZone(
                                e.x - child.left - child.translationX,
                                e.y - child.top - child.translationY,
                            )
                    ) {
                        touched = holder
                    }
                }
                touched?.onDragZoneTouch(e.actionMasked, e.y)
                if (
                    e.actionMasked == MotionEvent.ACTION_UP ||
                        e.actionMasked == MotionEvent.ACTION_CANCEL
                ) {
                    touched = null
                }
                return false
            }

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
                // Swiped sideways (indent): no longer a drag
                if (disallowIntercept) {
                    touched?.onDragZoneTouch(MotionEvent.ACTION_CANCEL, 0f)
                    touched = null
                }
            }
        }

    fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        // Ahead of the touch helper: it takes the touch as soon as the drag starts
        recyclerView.removeOnItemTouchListener(dragZoneListener)
        recyclerView.addOnItemTouchListener(dragZoneListener)
        touchHelper.attachToRecyclerView(recyclerView)
        if (isCheckedListAdapter) return
        // Which subtask is the last of its task, or the first of its checked ones, changes with
        // the items around it
        val refresh = Runnable { refreshAddSubtask(recyclerView) }
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() = post()

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = post()

                override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) =
                    post()

                private fun post() {
                    recyclerView.removeCallbacks(refresh)
                    recyclerView.post(refresh)
                }
            }
        )
        listManager.onIndentChanged = {
            recyclerView.removeCallbacks(refresh)
            recyclerView.post(refresh)
        }
        listManager.onItemMovedAway = { itemId -> follow(recyclerView, itemId) }
        callback.onDraggingChanged = {
            refreshAddSubtask(recyclerView)
            if (!callback.isDragging) {
                toFollow?.let { itemId ->
                    toFollow = null
                    follow(recyclerView, itemId)
                }
            }
        }
    }

    /** An item moved away while an item was being dragged, followed once it settles. */
    private var toFollow: Int? = null

    /**
     * Follows the item [itemId], moved away by a change other than a drag (a subtask unindented out
     * of its task goes after the task and its subtasks, maybe out of sight): the note scrolls to it
     * and it is highlighted, as a dropped task. Once its row is laid out at its new place, and once
     * the item dragged left and dropped in place has settled (its row is then itself again).
     */
    private fun follow(recyclerView: RecyclerView, itemId: Int) {
        if (callback.isDragging) {
            toFollow = itemId
            return
        }
        recyclerView.doOnPreDraw {
            for (i in 0 until recyclerView.childCount) {
                val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
                if (holder is ListItemVH && holder.boundItemId == itemId) {
                    holder.showMovedAway()
                    break
                }
            }
        }
        recyclerView.invalidate()
    }

    /**
     * Whether the item at [position] gets the button adding a subtask after it: the last subtask of
     * a task, unless it closes its checked subtasks (the button is then above them).
     */
    private fun showsAddSubtask(position: Int, checkedSubtasks: IntRange?): Boolean {
        if (isCheckedListAdapter || viewMode != NoteViewMode.EDIT) return false
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return false
        if (checkedSubtasks != null) return false
        val next = if (position + 1 < adapter.itemCount) getItem(position + 1) else null
        return getItem(position).isChild && next?.isChild != true
    }

    private fun refreshAddSubtask(recyclerView: RecyclerView) {
        for (i in 0 until recyclerView.childCount) {
            val holder = recyclerView.getChildViewHolder(recyclerView.getChildAt(i))
            if (
                holder is ListItemVH && holder.absoluteAdapterPosition != RecyclerView.NO_POSITION
            ) {
                decorate(holder, holder.absoluteAdapterPosition)
                holder.fold(
                    callback.isCollapsed(holder.boundItemId) ||
                        isFoldedAway(holder.absoluteAdapterPosition)
                )
            }
        }
    }

    /**
     * Shows around the item at [position] what depends on the items around it: "Subtask" after the
     * last subtask of a task, or the header of its checked subtasks above the first of them, which
     * hides the item when they are folded.
     */
    private fun decorate(holder: ListItemVH, position: Int, animate: Boolean = false) {
        val item = getItem(position)
        holder.showFoldSubtasks(
            if (item.isChild) 0 else item.children.size,
            folded = item.collapsed,
            animate = animate,
        )
        val checkedSubtasks = closingCheckedSubtasks(position)
        val expanded = checkedSubtasks != null && isExpanded(checkedSubtasks)
        holder.showAddSubtask(
            showsAddSubtask(position, checkedSubtasks),
            hidden = callback.isDragging,
        )
        holder.showCheckedSubtasks(
            count = if (checkedSubtasks?.first == position) checkedSubtasks.count() else 0,
            expanded = expanded,
            canAdd = viewMode == NoteViewMode.EDIT,
            dragging = callback.isDragging,
            animate = animate,
        )
        holder.showRow(checkedSubtasks == null || expanded, fadeIn = animate)
    }

    /** [foldToggled] when bound as its checked subtasks are folded or unfolded. */
    fun onBindViewHolder(
        holder: ListItemVH,
        position: Int,
        viewMode: NoteViewMode,
        foldToggled: Boolean = false,
    ) {
        this.viewMode = viewMode
        val item = getItem(position)
        holder.bind(
            backgroundColor,
            item,
            position,
            highlights[position],
            preferences.listItemSorting.value,
            viewMode,
            collapsed = callback.isCollapsed(item.id) || isFoldedAway(position),
            subtasksFolded = callback.subtasksFolded,
            fadeIn = foldToggled,
        )
        decorate(holder, position, animate = foldToggled)
    }

    /**
     * A row put back in the list without being bound again: kept aside by the list while it was
     * left out of it, e.g. a subtask folded during a drag, after the last item shown, left out when
     * the list closed up. It shows the item as the list now is: unfolded once the drag is over,
     * without the badge of the folded subtasks, its cursor visible.
     */
    fun onViewAttachedToWindow(holder: ListItemVH) {
        val position = holder.absoluteAdapterPosition
        if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount) return
        holder.fold(
            callback.isCollapsed(holder.boundItemId) || isFoldedAway(position),
            fadeIn = true,
        )
        holder.showSubtaskBadge(callback.subtasksFolded)
        holder.setCursorVisible(!callback.isDragging)
    }

    abstract fun getItem(position: Int): ListItem

    fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ListItemVH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = RecyclerListItemBinding.inflate(inflater, parent, false)
        binding.root.background = parent.background
        return ListItemVH(
            binding,
            listManager,
            touchHelper,
            textSize,
            isCheckedListAdapter,
            ::toggleCheckedSubtasks,
            ::toggleSubtasks,
        )
    }

    internal fun setBackgroundColor(@ColorInt color: Int) {
        backgroundColor = color
        adapter.notifyDataSetChanged()
    }

    internal fun clearHighlights(): Set<Int> {
        val highlightedItemPos =
            highlights.entries.flatMap { (_, value) -> value.map { it.itemPos } }.toSet()
        highlights.clear()
        highlightedItemPos.forEach { adapter.notifyItemChanged(it) }
        return highlightedItemPos
    }

    fun highlightText(highlight: ListItemHighlight) {
        if (highlights.containsKey(highlight.itemPos)) {
            highlights[highlight.itemPos]!!.add(highlight)
        } else {
            highlights[highlight.itemPos] = mutableListOf(highlight)
        }
        adapter.notifyItemChanged(highlight.itemPos)
    }

    internal fun selectHighlight(pos: Int): Int {
        var selectedItemPos = -1
        highlights.entries.forEach { (_, value) ->
            value.forEach {
                val isSelected = it.selected
                it.selected = it.resultPos == pos
                if (isSelected != it.selected) {
                    adapter.notifyItemChanged(it.itemPos)
                }
                if (it.selected) {
                    selectedItemPos = it.itemPos
                }
            }
        }
        return selectedItemPos
    }
}
