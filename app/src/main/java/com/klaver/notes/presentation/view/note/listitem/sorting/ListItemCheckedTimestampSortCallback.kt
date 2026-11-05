package com.klaver.notes.presentation.view.note.listitem.sorting

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem

/**
 * Sort algorithm by [ListItem.checkedTimestamp], the most recently checked first, then by
 * [ListItem.order] for the items checked at the same time. A children is always below it's parent
 * and above parents with a lower order.
 */
class ListItemCheckedTimestampSortCallback(adapter: RecyclerView.Adapter<*>?) :
    ListItemParentSortCallback(adapter) {

    /**
     * Items checked at the same time (a task with its subtasks, every item checked at once, a
     * checked subtask unindented or dragged out of its task) are in the order of the list. They
     * used to compare equal: the [androidx.recyclerview.widget.SortedList] then inserted an item
     * anywhere among them, between a task and its subtask when the deletion of a checked task was
     * undone, and the subtask was saved under the wrong task.
     */
    override fun compareItems(item1: ListItem, item2: ListItem): Int {
        val byTimestamp = (item2.checkedTimestamp ?: 0L).compareTo(item1.checkedTimestamp ?: 0L)
        return if (byTimestamp != 0) byTimestamp else super.compareItems(item1, item2)
    }

    /** A task above its subtasks, whenever they were checked. */
    override fun compareParentAndChild(item1: ListItem, item2: ListItem): Int =
        if (item1.isChild) 1 else -1

    override fun areContentsTheSame(oldItem: ListItem?, newItem: ListItem?): Boolean {
        return oldItem == newItem
    }

    override fun areItemsTheSame(item1: ListItem?, item2: ListItem?): Boolean {
        return item1?.id == item2?.id
    }
}
