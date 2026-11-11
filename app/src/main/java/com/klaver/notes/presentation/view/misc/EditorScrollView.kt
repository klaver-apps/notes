package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.util.AttributeSet
import com.klaver.notes.presentation.dp
import me.zhanghai.android.fastscroll.FastScrollNestedScrollView

/**
 * Scroll view of the note editor that keeps a margin between the focused line (the cursor) and the
 * edges of the visible area, e.g. the bottom bar above the keyboard.
 *
 * `NestedScrollView` already leaves room for the vertical fading edge when scrolling a child
 * rectangle into view (`requestChildRectangleOnScreen`, used by `EditText.bringPointIntoView`): the
 * fading edge length is used as margin, without drawing the fading edge itself.
 */
class EditorScrollView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    FastScrollNestedScrollView(context, attrs, defStyleAttr) {

    init {
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(CURSOR_MARGIN_DP.dp)
    }

    override fun getTopFadingEdgeStrength() = 0f

    private val scrollListeners = ArrayList<() -> Unit>()

    /**
     * Calls [listener] as soon as the content scrolls, before it is drawn again (unlike
     * `ViewTreeObserver.OnScrollChangedListener`): e.g. when a scroll capture scrolls it and draws
     * it right away.
     */
    fun addScrollListener(listener: () -> Unit) {
        scrollListeners.add(listener)
    }

    fun removeScrollListener(listener: () -> Unit) {
        scrollListeners.remove(listener)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        for (i in scrollListeners.indices.reversed()) scrollListeners[i]()
    }

    override fun getBottomFadingEdgeStrength() = 0f

    companion object {
        private const val CURSOR_MARGIN_DP = 40
    }
}
