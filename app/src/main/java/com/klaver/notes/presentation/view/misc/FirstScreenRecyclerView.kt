package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.RecyclerView

/**
 * [RecyclerView] in a scroll view, where it lays out all its items (it is measured without height
 * limit): [limitToFirstScreen] limits it to the items that are visible when the scroll view is at
 * its top until [removeFirstScreenLimit], so that a long list is displayed without waiting for all
 * of them to be created.
 *
 * In an [EditorScrollView], only the items in its visible area are drawn. Each text field drawn is
 * followed by the system (stylus handwriting area, areas to keep clear): every frame where it
 * moves, the main thread handles two messages for it, before the frame. With all the items of a
 * long list drawn, a scroll was slowed down to about 25 frames per second.
 */
class FirstScreenRecyclerView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    RecyclerView(context, attrs, defStyleAttr) {

    /** Height of the visible area of the scroll view, evaluated when the list is measured. */
    private var visibleHeight: (() -> Int)? = null

    /**
     * Lays out only the items within [visibleHeight], the height of the visible area of the scroll
     * view.
     */
    fun limitToFirstScreen(visibleHeight: () -> Int) {
        this.visibleHeight = visibleHeight
        requestLayout()
    }

    /** Lays out all the items again, returns whether the list was limited. */
    fun removeFirstScreenLimit(): Boolean {
        if (visibleHeight == null) return false
        visibleHeight = null
        requestLayout()
        return true
    }

    /** The scroll view the list is in, whose visible area limits the items drawn. */
    private var scrollView: EditorScrollView? = null

    /** Visible part of the list, in its coordinates: its items are drawn, see [dispatchDraw]. */
    private var drawnTop = Int.MIN_VALUE
    private var drawnBottom = Int.MAX_VALUE

    /** The items drawn: contiguous, known by the first, the last and their number. */
    @VisibleForTesting
    internal var firstDrawn: View? = null
        private set

    @VisibleForTesting
    internal var lastDrawn: View? = null
        private set

    @VisibleForTesting
    internal var drawnCount = 0
        private set

    private val visibleRect = Rect()

    private val onScrolled: () -> Unit = { invalidateIfDrawnItemsChanged() }

    /** The visible area also changes with the layout (e.g. the keyboard) and the animations. */
    private val onPreDraw = ViewTreeObserver.OnPreDrawListener {
        invalidateIfDrawnItemsChanged()
        true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        var ancestor = parent
        while (ancestor != null && ancestor !is EditorScrollView) ancestor = ancestor.parent
        scrollView = (ancestor as? EditorScrollView)?.also { it.addScrollListener(onScrolled) }
        viewTreeObserver.addOnPreDrawListener(onPreDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(onPreDraw)
        scrollView?.removeScrollListener(onScrolled)
        scrollView = null
        drawnTop = Int.MIN_VALUE
        drawnBottom = Int.MAX_VALUE
        firstDrawn = null
        lastDrawn = null
        super.onDetachedFromWindow()
    }

    /**
     * Updates [visibleRect] to the visible part of the list in its coordinates, empty if none, and
     * returns whether its items are limited to it (in a scroll view).
     */
    private fun updateVisibleArea(): Boolean {
        if (scrollView == null) return false
        if (!getLocalVisibleRect(visibleRect)) visibleRect.setEmpty()
        return true
    }

    private fun View.isWithin(top: Int, bottom: Int): Boolean {
        val translation = translationY
        return this.bottom + translation > top && this.top + translation < bottom
    }

    /** Draws the list again when other items become visible, or stop being visible. */
    private fun invalidateIfDrawnItemsChanged() {
        if (!updateVisibleArea()) return
        var first: View? = null
        var last: View? = null
        var count = 0
        if (!visibleRect.isEmpty) {
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.isWithin(visibleRect.top, visibleRect.bottom)) {
                    if (first == null) first = child
                    last = child
                    count++
                }
            }
        }
        if (first !== firstDrawn || last !== lastDrawn || count != drawnCount) invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!updateVisibleArea()) {
            drawnTop = Int.MIN_VALUE
            drawnBottom = Int.MAX_VALUE
        } else if (visibleRect.isEmpty) {
            // No item drawn
            drawnTop = Int.MAX_VALUE
            drawnBottom = Int.MIN_VALUE
        } else {
            drawnTop = visibleRect.top
            drawnBottom = visibleRect.bottom
        }
        firstDrawn = null
        lastDrawn = null
        drawnCount = 0
        super.dispatchDraw(canvas)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        if (!child.isWithin(drawnTop, drawnBottom)) return false
        if (firstDrawn == null) firstDrawn = child
        lastDrawn = child
        drawnCount++
        return super.drawChild(canvas, child, drawingTime)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val visible = visibleHeight
        if (visible != null && MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
            // At most: the list wraps its items, and stops laying them out past the limit
            val limit = (visible() - topInParent()).coerceAtLeast(0)
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
        } else {
            super.onMeasure(widthSpec, heightSpec)
        }
    }

    /**
     * Top of the list in a vertical [LinearLayout], from the views above it: they are measured
     * before it.
     */
    private fun topInParent(): Int {
        val parent = parent as? LinearLayout ?: return 0
        if (parent.orientation != LinearLayout.VERTICAL) return 0
        var top = parent.paddingTop + ((layoutParams as? MarginLayoutParams)?.topMargin ?: 0)
        for (i in 0 until parent.indexOfChild(this)) {
            val child = parent.getChildAt(i)
            if (child.visibility == GONE) continue
            val params = child.layoutParams as? MarginLayoutParams
            top += child.measuredHeight + (params?.topMargin ?: 0) + (params?.bottomMargin ?: 0)
        }
        return top
    }
}
