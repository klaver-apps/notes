package com.klaver.notes.presentation.view.misc

import android.graphics.Canvas
import android.view.MotionEvent
import androidx.recyclerview.widget.EditorLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs
import kotlin.math.roundToInt
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.Predicate

/**
 * How the fast scroller follows and scrolls the list of the list editor ([EditorListView]), as it
 * followed the scroll view of a note: the size of the note and how far the list is scrolled in it
 * come from the heights of the rows seen ([EditorScrollMetrics]), the rows never laid out being
 * estimated.
 *
 * As the estimates are corrected (a row seen for the first time, taller or shorter than estimated),
 * the thumb doesn't jump: when the list scrolls, the thumb moves on in the same direction by its
 * share of the way left to the end (or to the top) of the note, as estimated then. It so moves on
 * steadily, and reaches the end of its track with the end of the note (and the top with the top).
 * When the rows change without a scroll (folded, checked, added...), it moves as far as the
 * estimate moves. Dragged, the thumb scrolls the list to the row the estimate puts there, at a
 * pixel of it, without binding the rows in between, and stays under the finger.
 */
class EditorListScrollHelper(private val list: RecyclerView) : FastScroller.ViewHelper {

    private val layoutManager: EditorLayoutManager?
        get() = list.layoutManager as? EditorLayoutManager

    /** Where the thumb is shown, from 0 (top of the note) to 1 (end of the note). */
    private var fraction = 0.0

    /** The estimate of [fraction] at the last [update] (NaN before the first). */
    private var lastEstimate = Double.NaN

    /** [EditorLayoutManager.getScrolled] at the last [update]. */
    private var lastScrolled = 0L

    /**
     * [EditorLayoutManager.getLayouts] when the thumb was dragged ([scrollTo]), until the list is
     * laid out there: -1 otherwise.
     */
    private var jumpedAtLayout = -1

    /** Updates [fraction] to where the list is, see the class. */
    private fun update() {
        val layoutManager = layoutManager ?: return
        val offsetRange = list.computeVerticalScrollRange() - list.height
        val offset = list.computeVerticalScrollOffset()
        val scrolled = layoutManager.scrolled
        val dy = scrolled - lastScrolled
        lastScrolled = scrolled
        if (offsetRange <= 0) {
            fraction = 0.0
            lastEstimate = Double.NaN
            return
        }
        val estimate = offset.toDouble() / offsetRange
        if (jumpedAtLayout >= 0) {
            // Dragged: under the finger, until the list is laid out where it was dragged
            if (layoutManager.layouts > jumpedAtLayout || dy != 0L) jumpedAtLayout = -1
            lastEstimate = estimate
            if (dy == 0L) return
        }
        fraction =
            when {
                offset <= 0 -> 0.0
                offset >= offsetRange -> 1.0
                lastEstimate.isNaN() -> estimate
                // Its share of the way left, as estimated before the scroll
                dy > 0 -> fraction + (1 - fraction) * dy / (offsetRange - offset + dy)
                dy < 0 -> fraction - fraction * -dy / (offset - dy)
                else -> fraction + estimate - lastEstimate
            }.coerceIn(0.0, 1.0)
        lastEstimate = estimate
    }

    override fun addOnPreDrawListener(onPreDraw: Runnable) {
        list.addItemDecoration(
            object : RecyclerView.ItemDecoration() {
                override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
                    onPreDraw.run()
                }
            }
        )
    }

    override fun addOnScrollChangedListener(onScrollChanged: Runnable) {
        list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    onScrollChanged.run()
                }
            }
        )
    }

    override fun addOnTouchEventListener(onTouchEvent: Predicate<MotionEvent>) {
        list.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(
                    recyclerView: RecyclerView,
                    event: MotionEvent,
                ): Boolean = onTouchEvent.test(event)

                override fun onTouchEvent(recyclerView: RecyclerView, event: MotionEvent) {
                    onTouchEvent.test(event)
                }
            }
        )
    }

    override fun getScrollRange(): Int = list.computeVerticalScrollRange()

    override fun getScrollOffset(): Int {
        update()
        val offsetRange = list.computeVerticalScrollRange() - list.height
        return if (offsetRange <= 0) 0 else (fraction * offsetRange).roundToInt()
    }

    override fun scrollTo(offset: Int) {
        list.stopScroll()
        val layoutManager = layoutManager ?: return
        update()
        val offsetRange = list.computeVerticalScrollRange() - list.height
        if (offsetRange <= 0) return
        val target = offset.coerceIn(0, offsetRange)
        val to = target.toDouble() / offsetRange
        val from = fraction
        val scrolled = list.computeVerticalScrollOffset()
        // Its share of the way left, as a scroll moves the thumb: a correction of the estimates
        // changes the pace of the note, it doesn't make it jump
        val distance =
            when {
                to > from -> (to - from) / (1 - from) * (offsetRange - scrolled)
                to < from -> -(from - to) / from * scrolled
                else -> 0.0
            }.roundToInt()
        if (abs(distance) <= JUMP_SCREENS * list.height) {
            // Near: the list scrolls by as much, through the rows in between (seen, measured)
            list.scrollBy(0, distance)
        } else {
            // Far: to the row the estimates put there
            layoutManager.scrollToOffset(target)
        }
        fraction = to
        if (list.isLayoutRequested) {
            jumpedAtLayout = layoutManager.layouts
        } else {
            // Scrolled: not a scroll to follow, the thumb is under the finger
            lastScrolled = layoutManager.scrolled
            lastEstimate =
                (list.computeVerticalScrollRange() - list.height)
                    .takeIf { it > 0 }
                    ?.let { list.computeVerticalScrollOffset().toDouble() / it } ?: Double.NaN
        }
    }

    companion object {
        /**
         * Dragged farther than so many screens at once, the thumb takes the list to the row the
         * estimates put there, without laying out the rows in between.
         */
        private const val JUMP_SCREENS = 2
    }
}
