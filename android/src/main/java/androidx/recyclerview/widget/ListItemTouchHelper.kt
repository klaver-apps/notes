package androidx.recyclerview.widget

import android.graphics.Rect
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback

/**
 * The touch helper of the list editor: scrolls the list when the dragged item reaches the top or
 * the bottom of the screen, where the item is shown (a subtask is held among the subtasks of its
 * task, the list mustn't scroll away from it), not where the finger is.
 *
 * The list scrolls under the finger, which stays where it is: the item keeps following it (its
 * offset, from the touch, is relative to the list on screen). [scrollIfNecessary] is
 * package-private, hence this file in the RecyclerView package.
 */
class ListItemTouchHelper(callback: Callback) : ItemTouchHelper(callback) {
    private var selectedStartY = 0
    private var dragScrollStartTimeInMs = Long.MIN_VALUE
    private val tmpRect = Rect()

    override fun select(selected: RecyclerView.ViewHolder?, actionState: Int) {
        super.select(selected, actionState)
        if (selected != null) selectedStartY = selected.itemView.top
    }

    override fun scrollIfNecessary(): Boolean {
        val selected = mSelected
        if (selected == null) {
            dragScrollStartTimeInMs = Long.MIN_VALUE
            return false
        }
        val now = System.currentTimeMillis()
        val scrollDuration =
            if (dragScrollStartTimeInMs == Long.MIN_VALUE) 0 else now - dragScrollStartTimeInMs
        val lm = mRecyclerView.layoutManager ?: return false
        val view = selected.itemView
        val dragCallback = mCallback as? ListItemDragCallback
        // Where the dragged item is shown, offset from its place in the list
        val translation = selectedStartY + mDy - view.top
        val shown = dragCallback?.dragTranslationY(mRecyclerView, view, translation) ?: translation
        val top = view.top + shown
        var scrollY = 0
        if (lm.canScrollVertically()) {
            lm.calculateItemDecorationsForChild(view, tmpRect)
            val topDiff = (top - tmpRect.top - mRecyclerView.paddingTop).toInt()
            val bottomDiff = (top + view.height + 10 - mRecyclerView.height).toInt()
            // By where the finger went since the item was picked up (as ItemTouchHelper), not by
            // where the item is from its place in the list: dragged up far, the list scrolled up
            // and its place went far below the screen; moved back down to the bottom edge, the
            // item was still above its place, and the list didn't scroll down
            if (mDy < 0 && topDiff < 0) {
                // Dragged out of the top edge
                scrollY = topDiff
            } else if (mDy > 0 && bottomDiff >= 0) {
                // Dragged out of the bottom edge
                scrollY = bottomDiff
            }
        }
        if (scrollY != 0) {
            scrollY =
                mCallback.interpolateOutOfBoundsScroll(
                    mRecyclerView,
                    view.height,
                    scrollY,
                    mRecyclerView.height,
                    scrollDuration,
                )
        }
        if (scrollY != 0 && mRecyclerView.canScrollVertically(scrollY)) {
            if (dragScrollStartTimeInMs == Long.MIN_VALUE) {
                dragScrollStartTimeInMs = now
            }
            mRecyclerView.scrollBy(0, scrollY)
            mRecyclerView.invalidate()
            return true
        }
        dragScrollStartTimeInMs = Long.MIN_VALUE
        return false
    }

    /**
     * The place of the dragged item in the list moved on screen by [dy] (the subtasks around it
     * folded or unfolded, and the list couldn't keep it in place): it is shown at its place, [dy]
     * away from the finger, which the next touch event keeps.
     */
    fun onPlaceMoved(dy: Int) {
        if (mSelected == null || dy == 0) return
        // The drag offset is the touch minus mInitialTouchY, from the start of the drag
        mInitialTouchY -= dy
        mDy += dy
    }
}
