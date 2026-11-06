package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.util.AttributeSet
import androidx.recyclerview.widget.RecyclerView

/**
 * [RecyclerView] in a scroll view, where it lays out all its items (it is measured without height
 * limit): [limitToFirstScreen] limits it to the items that fit on the screen until
 * [removeFirstScreenLimit], so that a long list is displayed without waiting for all of them to be
 * created.
 */
class FirstScreenRecyclerView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    RecyclerView(context, attrs, defStyleAttr) {

    private var maxHeight: Int? = null

    /** Lays out only the items within the height of the screen. */
    fun limitToFirstScreen() {
        maxHeight = resources.displayMetrics.heightPixels
        requestLayout()
    }

    /** Lays out all the items again, returns whether the list was limited. */
    fun removeFirstScreenLimit(): Boolean {
        if (maxHeight == null) return false
        maxHeight = null
        requestLayout()
        return true
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val limit = maxHeight
        if (limit != null && MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
            // At most: the list wraps its items, and stops laying them out past the limit
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
        } else {
            super.onMeasure(widthSpec, heightSpec)
        }
    }
}
