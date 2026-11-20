package com.klaver.notes.presentation.view.note.listitem

import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH

/*
 * The list of the list editor shows several adapters one after the other (a ConcatAdapter): the
 * header of the note, the items, "Add item", the checked items, the recordings. The positions of
 * the items (those of the ListManager, of their adapter) are not those of the list.
 */

/**
 * Position in this list of the item at [position] of [adapter], one of its adapters; the same
 * position when the list shows [adapter] alone, [RecyclerView.NO_POSITION] when it doesn't show it.
 */
fun RecyclerView.positionInList(adapter: RecyclerView.Adapter<*>, position: Int): Int {
    val concat = this.adapter as? ConcatAdapter ?: return position
    var offset = 0
    for (part in concat.adapters) {
        if (part === adapter) return offset + position
        offset += part.itemCount
    }
    return RecyclerView.NO_POSITION
}

/** The row of the item at [position] of [adapter], if it is laid out. */
fun RecyclerView.rowOf(adapter: RecyclerView.Adapter<*>, position: Int): ListItemVH? {
    val inList = positionInList(adapter, position)
    if (inList == RecyclerView.NO_POSITION) return null
    return findViewHolderForAdapterPosition(inList) as? ListItemVH
}

/** The rows of the items of [adapter] laid out (or kept aside for an animation). */
fun RecyclerView.rowsOf(adapter: RecyclerView.Adapter<*>): List<ListItemVH> =
    (0 until childCount).mapNotNull { index ->
        (getChildViewHolder(getChildAt(index)) as? ListItemVH)?.takeIf {
            it.bindingAdapter === adapter
        }
    }
