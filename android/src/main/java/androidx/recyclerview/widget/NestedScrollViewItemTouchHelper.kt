package androidx.recyclerview.widget

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback

class NestedScrollViewItemTouchHelper(
    callback: Callback,
    private val scrollView: NestedScrollView,
) : ItemTouchHelper(callback) {
    private var selectedStartY: Int = -1
    private var selectedStartScrollY: Float = -1f
    private var selectedView: View? = null
    private var dragScrollStartTimeInMs: Long = 0

    private var tmpRect: Rect? = null

    override fun select(selected: RecyclerView.ViewHolder?, actionState: Int) {
        super.select(selected, actionState)
        if (selected != null) {
            selectedView = selected.itemView
            selectedStartY = selected.itemView.top
            selectedStartScrollY = scrollView.scrollY.toFloat()
        }
    }

    /**
     * Scrolls [scrollView] when an item in [mRecyclerView] is dragged to the top or bottom of the
     * [scrollView].
     *
     * Inspired by
     * [https://stackoverflow.com/a/70699988/9748566](https://stackoverflow.com/a/70699988/9748566)
     */
    override fun scrollIfNecessary(): Boolean {
        if (mSelected == null) {
            dragScrollStartTimeInMs = Long.MIN_VALUE
            return false
        }
        val now = System.currentTimeMillis()
        val scrollDuration =
            if (dragScrollStartTimeInMs == Long.MIN_VALUE) 0 else now - dragScrollStartTimeInMs
        val lm = mRecyclerView.layoutManager
        if (tmpRect == null) {
            tmpRect = Rect()
        }
        var scrollY = 0
        val currentScrollY = scrollView.scrollY
        val dragCallback = mCallback as? ListItemDragCallback
        // Not the room added around the items while the subtasks are folded
        val paddingTop = mRecyclerView.paddingTop - (dragCallback?.roomAbove ?: 0)
        val paddingBottom = mRecyclerView.paddingBottom - (dragCallback?.roomBelow ?: 0)

        // We need to use the height of NestedScrollView, not RecyclerView's!
        val actualShowingHeight = scrollView.height - mRecyclerView.top - paddingBottom

        lm!!.calculateItemDecorationsForChild(mSelected.itemView, tmpRect!!)
        // Where the dragged item is shown, not the finger: a subtask is held among the subtasks of
        // its task, the note mustn't scroll away from it. Its place in the list moves when the
        // subtasks above it fold: its offset from there is bounded, not mDy
        val view = mSelected.itemView
        val translation = selectedStartY + mDy - view.top
        val shown = dragCallback?.dragTranslationY(mRecyclerView, view, translation) ?: translation
        val dy = view.top + shown - selectedStartY
        if (lm.canScrollVertically()) {
            // The true current Y of the item in NestedScrollView, not in RecyclerView! mDy follows
            // the scrolling of the note (see below), the item stays under the finger
            val curY = (selectedStartY + dy - currentScrollY).toInt()
            // The true mDy should plus the initial scrollY and minus current scrollY of
            // NestedScrollView
            val checkDy = (dy + selectedStartScrollY - currentScrollY).toInt()
            val topDiff = curY - tmpRect!!.top - paddingTop
            val bottomDiff = (curY + mSelected.itemView.height - actualShowingHeight) + 10
            if (checkDy < 0 && topDiff < 0) { // User is draging the item out of the top edge.
                scrollY = topDiff
            } else if (checkDy > 0 && bottomDiff >= 0) {
                // User is draging the item out of the bottom edge.
                scrollY = bottomDiff
            }
        }
        if (scrollY != 0) {
            scrollY =
                mCallback.interpolateOutOfBoundsScroll(
                    mRecyclerView,
                    mSelected.itemView.height,
                    scrollY,
                    actualShowingHeight,
                    scrollDuration,
                )
        }
        if (scrollY != 0) {
            val maxScrollY = scrollView.childrenHeightsSum - scrollView.height
            // Check if we can scroll further before applying the scroll
            if (
                (scrollY < 0 && scrollView.scrollY > 0) ||
                    (scrollY > 0 && scrollView.scrollY < maxScrollY)
            ) {
                if (dragScrollStartTimeInMs == Long.MIN_VALUE) {
                    dragScrollStartTimeInMs = now
                }
                scrollView.scrollBy(0, scrollY)
                val scrolled = scrollView.scrollY - currentScrollY
                // The finger stays where it is on screen: the next touch event, relative to the
                // list scrolled by that much, would give the same
                mDy += scrolled
                // Update the dragged item position as well
                selectedView?.let { view ->
                    val translation = selectedStartY + mDy - view.top
                    view.translationY =
                        dragCallback?.dragTranslationY(mRecyclerView, view, translation)
                            ?: (view.translationY + scrolled)
                }
                mRecyclerView.invalidate()
                return true
            }
        }
        dragScrollStartTimeInMs = Long.MIN_VALUE
        return false
    }

    /**
     * The content above the dragged item changed height by [dy] (subtasks folded during the drag),
     * and [scrollView] scrolled by [scrolled] meanwhile: the item is shown at its new place. The
     * finger stays where it is on screen, so moves by [scrolled] in the list, which the next touch
     * event gives: scrolled by as much as [dy], the item stays under the finger; by less, it is
     * shown that much away from it, at its place.
     */
    fun onScrolledWhileDragging(dy: Int, scrolled: Int) {
        if (mSelected == null || (dy == 0 && scrolled == 0)) return
        // The drag offset is the touch minus mInitialTouchY, from the start of the drag: moved by
        // dy, of which the touch gives the part scrolled
        mInitialTouchY -= dy - scrolled
        mDy += dy
    }

    private val ViewGroup.childrenHeightsSum
        get() = children.map { it.measuredHeight }.sum()
}
