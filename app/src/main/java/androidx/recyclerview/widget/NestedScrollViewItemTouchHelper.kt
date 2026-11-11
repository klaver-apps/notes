package androidx.recyclerview.widget

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.utils.DragLog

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
        DragLog.d {
            "touchHelper select position=${selected?.absoluteAdapterPosition} state=$actionState" +
                " scrollY=${scrollView.scrollY} item=${DragLog.describe(selected?.itemView)}" +
                " list=${DragLog.describe(mRecyclerView)}"
        }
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

        // We need to use the height of NestedScrollView, not RecyclerView's!
        val actualShowingHeight =
            scrollView.height - mRecyclerView.top - mRecyclerView.paddingBottom

        lm!!.calculateItemDecorationsForChild(mSelected.itemView, tmpRect!!)
        // Where the dragged item is shown, not the finger: a subtask is held among the subtasks of
        // its task, the note mustn't scroll away from it
        val dragCallback = mCallback as? ListItemDragCallback
        val dy = dragCallback?.dragTranslationY(mRecyclerView, mSelected.itemView, mDy) ?: mDy
        var curY = 0
        var checkDy = 0
        var topDiff = 0
        var bottomDiff = 0
        if (lm.canScrollVertically()) {
            // The true current Y of the item in NestedScrollView, not in RecyclerView! mDy follows
            // the scrolling of the note (see below), the item stays under the finger
            curY = (selectedStartY + dy - currentScrollY).toInt()
            // The true mDy should plus the initial scrollY and minus current scrollY of
            // NestedScrollView
            checkDy = (dy + selectedStartScrollY - currentScrollY).toInt()
            topDiff = curY - tmpRect!!.top - mRecyclerView.paddingTop
            bottomDiff = (curY + mSelected.itemView.height - actualShowingHeight) + 10
            if (checkDy < 0 && topDiff < 0) { // User is draging the item out of the top edge.
                scrollY = topDiff
            } else if (checkDy > 0 && bottomDiff >= 0) {
                // User is draging the item out of the bottom edge.
                scrollY = bottomDiff
            }
        }
        val wanted = scrollY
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
                    view.translationY =
                        dragCallback?.dragTranslationY(mRecyclerView, view, mDy)
                            ?: (view.translationY + scrolled)
                }
                mRecyclerView.invalidate()
                logAutoScroll(
                    dy,
                    curY,
                    checkDy,
                    topDiff,
                    bottomDiff,
                    actualShowingHeight,
                    wanted,
                    scrollY,
                    scrolled,
                    currentScrollY,
                )
                return true
            }
        }
        if (wanted != 0) {
            logAutoScroll(
                dy,
                curY,
                checkDy,
                topDiff,
                bottomDiff,
                actualShowingHeight,
                wanted,
                scrollY,
                0,
                currentScrollY,
            )
        }
        dragScrollStartTimeInMs = Long.MIN_VALUE
        return false
    }

    private fun logAutoScroll(
        dy: Float,
        curY: Int,
        checkDy: Int,
        topDiff: Int,
        bottomDiff: Int,
        showingHeight: Int,
        wanted: Int,
        interpolated: Int,
        scrolled: Int,
        scrollYBefore: Int,
    ) {
        DragLog.d {
            "autoScroll mDy=$mDy dy=$dy startY=$selectedStartY startScrollY=$selectedStartScrollY" +
                " curY=$curY checkDy=$checkDy topDiff=$topDiff bottomDiff=$bottomDiff" +
                " showing=$showingHeight wanted=$wanted interpolated=$interpolated" +
                " scrolled=$scrolled scrollY $scrollYBefore -> ${scrollView.scrollY}" +
                " max=${scrollView.childrenHeightsSum - scrollView.height}" +
                " listTop=${mRecyclerView.top} item=${DragLog.describe(mSelected?.itemView)}"
        }
    }

    /**
     * Keeps the dragged item under the finger after [scrollView] was scrolled by [dy] while the
     * content above it changed height by the same amount (subtasks folded during the drag).
     */
    fun onScrolledWhileDragging(dy: Int) {
        if (mSelected == null || dy == 0) return
        DragLog.d {
            "touchHelper scrolled while dragging by $dy: mDy=$mDy initialTouchY=$mInitialTouchY"
        }
        // Same as moving its start by dy: the drag offset is the touch minus mInitialTouchY
        mInitialTouchY -= dy
        mDy += dy
    }

    private val ViewGroup.childrenHeightsSum
        get() = children.map { it.measuredHeight }.sum()
}
