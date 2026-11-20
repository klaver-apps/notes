package com.klaver.notes.presentation.view.misc

import android.graphics.Canvas
import android.view.MotionEvent
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.Predicate

/**
 * How the fast scroller follows and scrolls the list of the list editor ([EditorListView]). The
 * helper of the library takes the height of the first row laid out for the height of all of them:
 * here, the header of the note is much taller than an item. The size of the content comes from the
 * list itself (the average height of the rows laid out), and the thumb dragged scrolls the list to
 * a position, without binding all the rows in between.
 */
class EditorListScrollHelper(private val list: RecyclerView) : FastScroller.ViewHelper {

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

    override fun getScrollOffset(): Int = list.computeVerticalScrollOffset()

    override fun scrollTo(offset: Int) {
        list.stopScroll()
        val count = list.adapter?.itemCount ?: return
        val range = scrollRange
        val layoutManager = list.layoutManager as? LinearLayoutManager ?: return
        if (count == 0 || range <= 0) return
        // The rows as tall as the average of those laid out, as the list counts its size
        val rowHeight = range.toFloat() / count
        val position = (offset / rowHeight).toInt().coerceIn(0, count - 1)
        layoutManager.scrollToPositionWithOffset(position, -(offset - position * rowHeight).toInt())
    }
}
