package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.EditorLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.BuildConfig
import com.klaver.notes.presentation.dp
import com.klaver.notes.utils.Probe

/**
 * The list of the list editor, which scrolls the whole note: its items, and the parts of the note
 * around them as rows of their own (see `EditListActivity`). Only the rows on screen are created,
 * bound and laid out, whatever the length of the list, and an action only lays out those again. The
 * rows of the items folded away are never laid out, see [EditorLayoutManager].
 *
 * Its size never depends on its rows (it fills the room between the bars): a change of its rows
 * doesn't lay out the rest of the window.
 *
 * Like [EditorScrollView], it keeps a margin between the cursor and the edges of the screen.
 */
class EditorListView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    RecyclerView(context, attrs, defStyleAttr) {

    init {
        layoutManager = EditorLayoutManager(context)
        setHasFixedSize(true)
    }

    private val cursorMargin = EditorScrollView.CURSOR_MARGIN_DP.dp
    private val marginRect = Rect()

    /**
     * Scrolls [rect] of [child] into view with [cursorMargin] above and below it: the line of the
     * cursor ([android.widget.TextView.bringPointIntoView]) isn't left against the bottom bar or
     * the keyboard.
     */
    override fun requestChildRectangleOnScreen(
        child: View,
        rect: Rect,
        immediate: Boolean,
    ): Boolean {
        marginRect.set(rect)
        marginRect.inset(0, -cursorMargin)
        return super.requestChildRectangleOnScreen(child, marginRect, immediate)
    }

    /** Probes: the requests of layout since the last one, the first one traced. */
    private var layoutRequests = 0

    override fun requestLayout() {
        if (BuildConfig.DEBUG) {
            layoutRequests++
            if (layoutRequests == 1) Probe.trace("list requestLayout", frames = 25)
        }
        super.requestLayout()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val requests = layoutRequests
        Probe.timeIfSlow(
            "list onLayout ($childCount rows, $requests requests, " +
                "animating ${itemAnimator?.isRunning})"
        ) {
            super.onLayout(changed, l, t, r, b)
        }
        layoutRequests = 0
        if (BuildConfig.DEBUG && itemAnimator?.isRunning == true && !waitingAnimations) {
            waitingAnimations = true
            val start = SystemClock.uptimeMillis()
            itemAnimator?.isRunning {
                waitingAnimations = false
                Probe.log("list animations done after ${SystemClock.uptimeMillis() - start} ms")
            }
        }
    }

    /** Probes: waiting for the end of the animations of the items, see [onLayout]. */
    private var waitingAnimations = false

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        Probe.count("measure list")
        Probe.timeIfSlow("list onMeasure ($childCount rows)") {
            super.onMeasure(widthSpec, heightSpec)
        }
    }
}
