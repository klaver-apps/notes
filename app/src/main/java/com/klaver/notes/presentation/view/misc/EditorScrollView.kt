package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.presentation.dp
import com.klaver.notes.utils.DragLog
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
        // While dragging (or a moment after) every scroll, otherwise only the big jumps
        if (DragLog.active || kotlin.math.abs(t - oldt) > height / 2) {
            DragLog.d {
                "scroll $oldt -> $t (${t - oldt}) max=${maxScrollY()} h=$height" +
                    " drag=${DragLog.active} by ${DragLog.stack()}"
            }
        }
        for (i in scrollListeners.indices.reversed()) scrollListeners[i]()
    }

    override fun getBottomFadingEdgeStrength() = 0f

    private fun maxScrollY() = ((getChildAt(0)?.height ?: 0) - height).coerceAtLeast(0)

    override fun requestChildFocus(child: View?, focused: View?) {
        if (DragLog.active) {
            DragLog.d {
                "requestChildFocus scrollY=$scrollY focused=${DragLog.describe(focused)}" +
                    " ${listPositionOf(focused)} by ${DragLog.stack()}"
            }
        }
        super.requestChildFocus(child, focused)
        if (DragLog.active) DragLog.d { "requestChildFocus done scrollY=$scrollY" }
    }

    override fun requestChildRectangleOnScreen(
        child: View,
        rectangle: Rect?,
        immediate: Boolean,
    ): Boolean {
        val before = scrollY
        val result = super.requestChildRectangleOnScreen(child, rectangle, immediate)
        if (DragLog.active) {
            DragLog.d {
                "requestChildRectangleOnScreen rect=$rectangle child=${DragLog.describe(child)}" +
                    " immediate=$immediate scrollY $before -> $scrollY result=$result" +
                    " by ${DragLog.stack()}"
            }
        }
        return result
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (DragLog.active) {
            DragLog.d {
                "onSizeChanged h $oldh -> $h scrollY=$scrollY focused=${DragLog.describe(findFocus())}"
            }
        }
        super.onSizeChanged(w, h, oldw, oldh)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val before = scrollY
        val contentBefore = getChildAt(0)?.height
        super.onLayout(changed, l, t, r, b)
        if (DragLog.active || before != scrollY) {
            DragLog.d {
                "onLayout changed=$changed scrollY $before -> $scrollY content" +
                    " $contentBefore -> ${getChildAt(0)?.height} h=$height" +
                    " focused=${DragLog.describe(findFocus())} ${listPositionOf(findFocus())}"
            }
        }
    }

    override fun fling(velocityY: Int) {
        if (DragLog.active) {
            DragLog.d { "fling v=$velocityY scrollY=$scrollY by ${DragLog.stack()}" }
        }
        super.fling(velocityY)
    }

    /** The position in its list of the item holding [view], if in a list. */
    private fun listPositionOf(view: View?): String {
        var child = view ?: return ""
        while (true) {
            val parent = child.parent as? View ?: return ""
            if (parent is RecyclerView) {
                return "list=${DragLog.describe(parent)} position=${parent.getChildAdapterPosition(child)}" +
                    " item=${DragLog.describe(child)}"
            }
            child = parent
        }
    }

    companion object {
        private const val CURSOR_MARGIN_DP = 40
    }
}
