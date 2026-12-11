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
 *
 * Also laid out again when attached to the window again with its cards, see [onAttachedToWindow].
 */
class StableStaggeredGridLayoutManager(spanCount: Int) :
    StaggeredGridLayoutManager(spanCount, RecyclerView.VERTICAL) {

    /**
     * Detached from the window, [StaggeredGridLayoutManager] empties its columns and asks for a
     * layout to fill them again, but keeps its cards. Detached during a layout pass (the page of
     * ViewPager2 two tabs away from the displayed one), the view root drops that request: attached
     * again, the grid was never laid out, its cards pointed to empty columns, and the check for
     * gaps at the end of the next scroll crashed (`IndexOutOfBoundsException` in
     * `Span.calculateCachedStart`). The request is made again here, the grid attached.
     */
    override fun onAttachedToWindow(view: RecyclerView) {
        super.onAttachedToWindow(view)
        view.requestLayout()
    }

    override fun onItemsUpdated(
        recyclerView: RecyclerView,
        positionStart: Int,
        itemCount: Int,
        payload: Any?,
    ) {}
}
