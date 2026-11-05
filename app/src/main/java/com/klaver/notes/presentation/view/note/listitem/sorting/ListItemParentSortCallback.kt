package com.klaver.notes.presentation.view.note.listitem.sorting

import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList
import androidx.recyclerview.widget.SortedListAdapterCallback
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.containsId
import com.klaver.notes.presentation.view.note.listitem.findParent

/**
 * Sort algorithm that only sorts by [ListItem.order]. A children is always below it's parent and
 * above parents with a lower order.
 */
open class ListItemParentSortCallback(adapter: RecyclerView.Adapter<*>?) :
    SortedListAdapterCallback<ListItem>(adapter) {

    protected var items: SortedList<ListItem>? = null

    internal fun setItems(items: SortedList<ListItem>) {
        this.items = items
    }

    override fun compare(item1: ListItem?, item2: ListItem?): Int {
        return when {
            item1 == null && item2 == null -> 0
            item1 == null && item2 != null -> -1
            item1 != null && item2 == null -> 1
            item1!!.id == item2!!.id -> 0
            !item1.isChild && item2.isChild -> {
                val parent2 =
                    if (item1.children.containsId(item2.id)) {
                        item1
                    } else {
                        // Not found while its parent is being added to the list
                        items?.findParent(item2)?.second ?: return compareItems(item1, item2)
                    }
                return when {
                    item1.id == parent2.id -> compareParentAndChild(item1, item2)
                    else -> compare(item1, parent2)
                }
            }

            item1.isChild && !item2.isChild -> {
                val parent1 =
                    if (item2.children.containsId(item1.id)) {
                        item2
                    } else {
                        items?.findParent(item1)?.second ?: return compareItems(item1, item2)
                    }
                when {
                    item2.id == parent1.id -> compareParentAndChild(item1, item2)
                    else -> compare(parent1, item2)
                }
            }
            item1.isChild && item2.isChild -> {
                // Subtasks of different tasks are sorted as their tasks: a subtask indented under
                // a task keeps its own order, which can come after the subtasks of a later task
                val parent1 = items?.findParent(item1)?.second
                val parent2 = items?.findParent(item2)?.second
                if (parent1 != null && parent2 != null && parent1.id != parent2.id) {
                    compare(parent1, parent2)
                } else {
                    compareItems(item1, item2)
                }
            }
            else -> {
                return compareItems(item1, item2)
            }
        }
    }

    /** [item1] and [item2] are a task and one of its subtasks, in any order. */
    protected open fun compareParentAndChild(item1: ListItem, item2: ListItem): Int =
        compareItems(item1, item2)

    protected open fun compareItems(item1: ListItem, item2: ListItem): Int {
        val orderCmp = item1.order!!.compareTo(item2.order!!)
        if (orderCmp == 0 && item1.isChildOf(item2)) {
            return -1 // happens when a parent with children is moved up, the children is
            // moved first
        }
        if (orderCmp == 0 && item2.isChildOf(item1)) {
            return 1 // happens when a parent with children is moved down, the children is
            // moved first
        }
        return orderCmp
    }

    override fun areContentsTheSame(oldItem: ListItem?, newItem: ListItem?): Boolean {
        return oldItem == newItem
    }

    override fun areItemsTheSame(item1: ListItem?, item2: ListItem?): Boolean {
        return item1?.id == item2?.id
    }
}
