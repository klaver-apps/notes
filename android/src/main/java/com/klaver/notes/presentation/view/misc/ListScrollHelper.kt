package com.klaver.notes.presentation.view.misc

import android.graphics.Canvas
import android.view.MotionEvent
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import kotlin.math.abs
import kotlin.math.roundToInt
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.Predicate

/**
 * How the fast scroller (`me.zhanghai.android.fastscroll`) follows and scrolls a list that only
 * lays out the rows on screen, as it followed the scroll view of a note: the list editor
 * ([EditorListView]) and the lists of notes of the home screen (in a list or a staggered grid). The
 * size of the content and how far the list is scrolled in it come from the heights of the rows seen
 * ([metrics]), the rows never laid out being estimated.
 *
 * As the estimates are corrected (a row seen for the first time, taller or shorter than estimated),
 * the thumb doesn't jump: when the list scrolls, the thumb moves on in the same direction by its
 * share of the way left to the end (or to the top) of the content, as estimated then. It so moves
 * on steadily, and reaches the end of its track with the end of the content (and the top with the
 * top). When the rows change without a scroll (folded, checked, added...), it moves as far as the
 * estimate moves. Dragged, the thumb scrolls the list by its share of the way left (the rows in
 * between laid out), or farther than [JUMP_SCREENS] screens, to the row the estimate puts there,
 * and stays under the finger; dragged to an end of its track, it takes the list to that end.
 *
 * With [grabsThumbOnly], only a touch on the thumb shown drags it (as the scroller of RecyclerView
 * did on the home screen): a finger scrolling the list along its edge scrolls it, instead of taking
 * it to where the finger is on the track.
 */
class ListScrollHelper(
    private val list: RecyclerView,
    private val metrics: ListScrollMetrics,
    private val grabsThumbOnly: Boolean = false,
) : FastScroller.ViewHelper {

    /** Where the thumb is shown, from 0 (top of the content) to 1 (end of the content). */
    private var fraction = 0.0

    /** The estimate of [fraction] at the last [update] (NaN before the first). */
    private var lastEstimate = Double.NaN

    /**
     * Pixels the list scrolled since the fast scroller follows it, down less up, its jumps not
     * counted.
     */
    private var scrolled = 0L

    /** [scrolled] at the last [update]. */
    private var lastScrolled = 0L

    /** Whether the thumb was dragged to a row the list jumps to ([scrollTo]), not laid out yet. */
    private var jumped = false

    /** The adapter whose changes [adapterObserver] follows. */
    private var adapter: RecyclerView.Adapter<*>? = null

    private val adapterObserver =
        object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = metrics.invalidateRows()

            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) =
                metrics.invalidateRows()

            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) =
                metrics.invalidateRows()

            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) =
                metrics.invalidateRows()

            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) =
                metrics.invalidateRows()
        }

    /** Follows the changes of the rows of the adapter of the list, which may be replaced. */
    private fun followAdapter() {
        val current = list.adapter
        if (current === adapter) return
        adapter?.unregisterAdapterDataObserver(adapterObserver)
        current?.registerAdapterDataObserver(adapterObserver)
        adapter = current
        metrics.invalidateRows()
    }

    private fun offsetRange() = metrics.range(list) - list.height

    /** Updates [fraction] to where the list is, see the class. */
    private fun update() {
        followAdapter()
        val offsetRange = offsetRange()
        val offset = metrics.offset(list)
        val dy = scrolled - lastScrolled
        lastScrolled = scrolled
        if (offsetRange <= 0) {
            fraction = 0.0
            lastEstimate = Double.NaN
            return
        }
        val estimate = offset.toDouble() / offsetRange
        if (jumped) {
            // Dragged: under the finger, until the list is laid out where it was dragged
            if (!list.isLayoutRequested || dy != 0L) jumped = false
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
                    // Laid out again since (a card bound again, an image shown): measured again
                    metrics.invalidateMeasures()
                    onPreDraw.run()
                }
            }
        )
    }

    override fun addOnScrollChangedListener(onScrollChanged: Runnable) {
        list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    // Counted here, just before the scroller asks where the thumb is: the list
                    // calls its scroll listeners from the last added to the first
                    scrolled += dy
                    metrics.invalidateMeasures()
                    onScrollChanged.run()
                }
            }
        )
    }

    override fun addOnTouchEventListener(onTouchEvent: Predicate<MotionEvent>) {
        list.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                /**
                 * Whether the gesture under way goes to the fast scroller, see [grabsThumbOnly].
                 */
                private var follows = true

                private fun dispatch(event: MotionEvent): Boolean {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) follows = true
                    if (!follows) return false
                    val dragging = onTouchEvent.test(event)
                    // Not on the thumb shown: the finger scrolls the list, the fast scroller
                    // doesn't take it from the track once it moves
                    if (grabsThumbOnly && event.actionMasked == MotionEvent.ACTION_DOWN) {
                        follows = dragging
                    }
                    return dragging
                }

                override fun onInterceptTouchEvent(
                    recyclerView: RecyclerView,
                    event: MotionEvent,
                ): Boolean = dispatch(event)

                override fun onTouchEvent(recyclerView: RecyclerView, event: MotionEvent) {
                    dispatch(event)
                }
            }
        )
    }

    override fun getScrollRange(): Int = metrics.range(list)

    override fun getScrollOffset(): Int {
        update()
        val offsetRange = offsetRange()
        return if (offsetRange <= 0) 0 else (fraction * offsetRange).roundToInt()
    }

    override fun scrollTo(offset: Int) {
        list.stopScroll()
        update()
        val offsetRange = offsetRange()
        if (offsetRange <= 0) return
        val target = offset.coerceIn(0, offsetRange)
        val to = target.toDouble() / offsetRange
        val from = fraction
        val scrolledTo = metrics.offset(list)
        // Its share of the way left, as a scroll moves the thumb: a correction of the estimates
        // changes the pace of the list, it doesn't make it jump
        val distance =
            when {
                to > from -> (to - from) / (1 - from) * (offsetRange - scrolledTo)
                to < from -> -(from - to) / from * scrolledTo
                else -> 0.0
            }.roundToInt()
        if (abs(distance) <= JUMP_SCREENS * list.height) {
            // Near: the list scrolls by as much, through the rows in between (seen, measured)
            list.scrollBy(0, distance)
            if (to == 0.0 || to == 1.0) scrollToEnd(toBottom = to == 1.0)
        } else if (to == 1.0) {
            // Far, to the end: the last row at the bottom, whatever the estimates said
            val last = metrics.lastRow(list)
            if (last >= 0) list.scrollToPosition(last)
        } else {
            // Far: to the row the estimates put there
            val (position, inRow) = metrics.rowAt(list, target)
            when (val layoutManager = list.layoutManager) {
                is LinearLayoutManager -> layoutManager.scrollToPositionWithOffset(position, -inRow)
                is StaggeredGridLayoutManager ->
                    layoutManager.scrollToPositionWithOffset(position, -inRow)
                else -> list.scrollToPosition(position)
            }
        }
        fraction = to
        if (list.isLayoutRequested) {
            jumped = true
        } else {
            // Scrolled: not a scroll to follow, the thumb is under the finger
            lastScrolled = scrolled
            lastEstimate =
                offsetRange().takeIf { it > 0 }?.let { metrics.offset(list).toDouble() / it }
                    ?: Double.NaN
        }
    }

    /**
     * The thumb dragged to an end of its track: the list scrolled on to that end, the estimates of
     * the way left corrected as the rows come.
     */
    private fun scrollToEnd(toBottom: Boolean) {
        repeat(SETTLE_SCROLLS) {
            val left = if (toBottom) offsetRange() - metrics.offset(list) else -metrics.offset(list)
            if (if (toBottom) left <= 0 else left >= 0) return
            val before = scrolled
            list.scrollBy(0, left)
            if (scrolled == before) return
        }
    }

    companion object {
        /**
         * Dragged farther than so many screens at once, the thumb takes the list to the row the
         * estimates put there, without laying out the rows in between.
         */
        private const val JUMP_SCREENS = 2

        /** Scrolls at most to take the list to an end of its content, see [scrollToEnd]. */
        private const val SETTLE_SCROLLS = 8
    }
}
