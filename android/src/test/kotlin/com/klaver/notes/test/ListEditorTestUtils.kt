package com.klaver.notes.test

import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.rowOf
import com.klaver.notes.presentation.view.note.listitem.rowsOf

/*
 * The list of the list editor (R.id.MainListView of EditListActivity) shows the header of the note,
 * the items, "Add item", the checked items and the recordings, each from its adapter: the positions
 * of the items are not those of the list, and only the rows on screen are laid out.
 */

/** The adapter of the items (not of the checked section) of the list of the list editor. */
val RecyclerView.itemsAdapter: ListItemAdapter
    get() =
        (adapter as? ConcatAdapter)?.adapters?.filterIsInstance<ListItemAdapter>()?.single()
            ?: adapter as ListItemAdapter

/** The adapter of the checked items, while the list shows them (section expanded). */
val RecyclerView.checkedItemsAdapter: CheckedListItemAdapter?
    get() =
        (adapter as? ConcatAdapter)
            ?.adapters
            ?.filterIsInstance<CheckedListItemAdapter>()
            ?.singleOrNull()

/** The row of the item at [position], if laid out. */
fun RecyclerView.itemRow(position: Int): ListItemVH? = rowOf(itemsAdapter, position)

/** The row of the checked item at [position], if laid out. */
fun RecyclerView.checkedRow(position: Int): ListItemVH? = checkedItemsAdapter?.let {
    rowOf(it, position)
}

/** The rows of the items laid out, in their order. */
fun RecyclerView.itemRows(): List<ListItemVH> =
    rowsOf(itemsAdapter).sortedBy { it.bindingAdapterPosition }

/** The rows of the checked items laid out, in their order. */
fun RecyclerView.checkedRows(): List<ListItemVH> =
    checkedItemsAdapter?.let { adapter -> rowsOf(adapter).sortedBy { it.bindingAdapterPosition } }
        ?: listOf()
