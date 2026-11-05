package com.klaver.notes.presentation.view.main.sorting

import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedListAdapterCallback
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.NoteSection
import com.klaver.notes.presentation.viewmodel.preference.SortDirection

abstract class ItemSort(
    adapter: RecyclerView.Adapter<*>?,
    private val sortDirection: SortDirection,
) : SortedListAdapterCallback<Item>(adapter) {

    abstract fun compare(note1: BaseNote, note2: BaseNote, sortDirection: SortDirection): Int

    /**
     * A total order (the [androidx.recyclerview.widget.SortedList] sorts with TimSort, which fails
     * on a comparison that is not transitive): the sections in their order (pinned notes, other
     * notes, archived notes), each header before the notes of its section, then the notes of a
     * section pinned first and by [compare]. The headers used to compare equal to every note: they
     * and the archived notes of the view of a label ended up anywhere, and the sort failed with
     * about thirty notes ("Comparison method violates its general contract!").
     */
    override fun compare(item1: Item?, item2: Item?): Int {
        return when {
            item1 == null && item2 == null -> 0
            item1 == null -> -1
            item2 == null -> 1
            else -> {
                val rankCompare = rank(item1).compareTo(rank(item2))
                when {
                    rankCompare != 0 -> rankCompare
                    item1 is BaseNote && item2 is BaseNote -> {
                        val pinnedCompare = item1.pinned.compareTo(item2.pinned) * -1
                        if (pinnedCompare != 0) pinnedCompare
                        else compare(item1, item2, sortDirection)
                    }
                    item1 is Header && item2 is Header -> item1.label.compareTo(item2.label)
                    else -> 0
                }
            }
        }
    }

    /** Before its section for a header (a header without section first), after it for a note. */
    private fun rank(item: Item): Int =
        when (item) {
            is Header -> item.section?.let { it.ordinal * 2 } ?: -1
            is BaseNote -> NoteSection.of(item).ordinal * 2 + 1
        }

    override fun areContentsTheSame(oldItem: Item?, newItem: Item?): Boolean {
        return oldItem == newItem
    }

    override fun areItemsTheSame(item1: Item?, item2: Item?): Boolean {
        return when {
            item1 is BaseNote && item2 is BaseNote -> item1.id == item2.id
            item1 is Header && item2 is Header -> item1 == item2
            else -> false
        }
    }
}
