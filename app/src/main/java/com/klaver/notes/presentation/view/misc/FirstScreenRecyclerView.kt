package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup.MarginLayoutParams
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView

/**
 * [RecyclerView] in a scroll view, where it lays out all its items (it is measured without height
 * limit): [limitToFirstScreen] limits it to the items that are visible when the scroll view is at
 * its top until [removeFirstScreenLimit], so that a long list is displayed without waiting for all
 * of them to be created.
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
