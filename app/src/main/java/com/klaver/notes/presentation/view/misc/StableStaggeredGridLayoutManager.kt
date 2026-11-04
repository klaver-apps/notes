package com.klaver.notes.presentation.view.misc

import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager

/**
 * Staggered grid whose cards keep their column when their content is updated.
 *
 * [StaggeredGridLayoutManager] forgets the column of every item after an updated one, then assigns
 * them again to the shortest column: changing the color of a note, or closing the selection (which
 * updates every card), reshuffled the whole grid although no note had moved. An update does not
 * change any position, so the columns are kept; the RecyclerView still lays out the updated items.
 * Insertions, removals and moves still redistribute the items.
 */
class StableStaggeredGridLayoutManager(spanCount: Int) :
    StaggeredGridLayoutManager(spanCount, RecyclerView.VERTICAL) {

    override fun onItemsUpdated(
        recyclerView: RecyclerView,
        positionStart: Int,
        itemCount: Int,
        payload: Any?,
    ) {}
}
