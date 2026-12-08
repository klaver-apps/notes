package com.klaver.notes.utils

import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.VisibleForTesting
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.doOnLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.google.android.material.appbar.AppBarLayout
import com.klaver.notes.BuildConfig

/**
 * Logs of the debug builds (logcat tag [TAG]) on the scroll of the home screen: touches of the list
 * of notes, its scroll and flings, the offset of the header (large title, Notes / Lists / Documents
 * segments, chips) and the nested scrolling between them. One compact line per event, prefixed by
 * the uptime in milliseconds (the clock of [MotionEvent.getEventTime]). Never any content of a
 * note. Does nothing in the release builds.
 *
 * Follow it with `adb logcat -v time -s NotesHomeScroll:D`.
 */
object HomeScrollLog {
    const val TAG = "NotesHomeScroll"

    /** Whether anything is logged or installed: the debug builds only. */
    @VisibleForTesting @PublishedApi internal var enabled = BuildConfig.DEBUG

    /** Where the lines go, replaced by the tests. */
    @VisibleForTesting internal var sink: (String) -> Unit = { Log.d(TAG, it) }

    val isEnabled: Boolean
        get() = enabled

    /** Logs the line [message] builds, which is not even built in the release builds. */
    inline fun log(message: () -> String) {
        if (enabled) write(message())
    }

    @PublishedApi
    internal fun write(message: String) {
        val now = SystemClock.uptimeMillis()
        sink("${now / 1000}.${(now % 1000).toString().padStart(3, '0')} $message")
    }

    /** Name of a [RecyclerView.SCROLL_STATE_IDLE]… state. */
    fun scrollState(state: Int) =
        when (state) {
            RecyclerView.SCROLL_STATE_IDLE -> "IDLE"
            RecyclerView.SCROLL_STATE_DRAGGING -> "DRAGGING"
            RecyclerView.SCROLL_STATE_SETTLING -> "SETTLING"
            else -> "$state"
        }

    /** First visible position of [list] and the top of its view, `pos/top`. */
    fun firstItem(list: RecyclerView): String {
        val position =
            when (val layoutManager = list.layoutManager) {
                is LinearLayoutManager -> layoutManager.findFirstVisibleItemPosition()
                is StaggeredGridLayoutManager ->
                    layoutManager.findFirstVisibleItemPositions(null).minOrNull()
                else -> null
            }
        val top = if (list.childCount > 0) list.getChildAt(0).top else null
        return "first=$position/$top"
    }

    /** Top of [view] on the screen, in pixels. */
    fun screenTop(view: View): Int {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return location[1]
    }

    /**
     * Follows the list [list] named [name]: its touches (local and screen `y`, velocities computed
     * on both: the list uses the local one, a list moved under the finger makes it wrong), its
     * scroll, its flings, and its top on the screen when it moves. Nothing in the release builds.
     */
    fun attachList(list: RecyclerView, name: String, isCurrent: () -> Boolean) {
        if (!enabled) return
        val localTracker = VelocityTracker.obtain()
        val rawTracker = VelocityTracker.obtain()
        val maxVelocity = ViewConfiguration.get(list.context).scaledMaximumFlingVelocity.toFloat()
        var lastRawY = 0f
        var lastY = 0f
        list.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    val action = e.actionMasked
                    if (action == MotionEvent.ACTION_DOWN) {
                        localTracker.clear()
                        rawTracker.clear()
                    }
                    localTracker.addMovement(e)
                    // the same event on the screen: what the finger really did
                    val raw = MotionEvent.obtain(e)
                    raw.setLocation(e.rawX, e.rawY)
                    rawTracker.addMovement(raw)
                    raw.recycle()
                    val name0 =
                        when (action) {
                            MotionEvent.ACTION_DOWN -> "DOWN"
                            MotionEvent.ACTION_MOVE -> "MOVE"
                            MotionEvent.ACTION_UP -> "UP"
                            MotionEvent.ACTION_CANCEL -> "CANCEL"
                            MotionEvent.ACTION_POINTER_DOWN -> "POINTER_DOWN"
                            MotionEvent.ACTION_POINTER_UP -> "POINTER_UP"
                            else -> "action$action"
                        }
                    localTracker.computeCurrentVelocity(1000, maxVelocity)
                    rawTracker.computeCurrentVelocity(1000, maxVelocity)
                    val dy = if (action == MotionEvent.ACTION_DOWN) 0f else e.y - lastY
                    val dRaw = if (action == MotionEvent.ACTION_DOWN) 0f else e.rawY - lastRawY
                    lastY = e.y
                    lastRawY = e.rawY
                    log {
                        "$name touch $name0 y=${e.y.toInt()} rawY=${e.rawY.toInt()}" +
                            " dy=${dy.toInt()} dRawY=${dRaw.toInt()}" +
                            " listTop=${screenTop(rv)} vyLocal=${localTracker.yVelocity.toInt()}" +
                            " vyRaw=${rawTracker.yVelocity.toInt()}" +
                            " lag=${SystemClock.uptimeMillis() - e.eventTime}" +
                            " state=${scrollState(rv.scrollState)}" +
                            if (e.pointerCount > 1) " pointers=${e.pointerCount}" else ""
                    }
                    return false
                }
            }
        )
        list.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    log {
                        "$name scrollState ${scrollState(newState)} ${firstItem(recyclerView)}" +
                            " canUp=${recyclerView.canScrollVertically(-1)}" +
                            " canDown=${recyclerView.canScrollVertically(1)}" +
                            " current=${isCurrent()}"
                    }
                }

                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    log {
                        "$name scrolled dy=$dy ${firstItem(recyclerView)}" +
                            " offset=${recyclerView.computeVerticalScrollOffset()}" +
                            " atTop=${!recyclerView.canScrollVertically(-1)}" +
                            " atBottom=${!recyclerView.canScrollVertically(1)}" +
                            " state=${scrollState(recyclerView.scrollState)}" +
                            " current=${isCurrent()}"
                    }
                }
            }
        )
        if (list.onFlingListener == null) {
            list.onFlingListener =
                object : RecyclerView.OnFlingListener() {
                    override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                        log {
                            "$name FLING by list vx=$velocityX vy=$velocityY" +
                                " (finger vyRaw=${rawTracker.yVelocity.toInt()}" +
                                " vyLocal=${localTracker.yVelocity.toInt()})" +
                                " ${firstItem(list)} current=${isCurrent()}"
                        }
                        // the list flings as without this listener
                        return false
                    }
                }
        }
        // The list moved on the screen (the header pushes it down or lets it go up)
        var lastTop = Int.MIN_VALUE
        list.viewTreeObserver.addOnPreDrawListener {
            if (list.isAttachedToWindow && list.isShown && isCurrent()) {
                val top = screenTop(list)
                if (top != lastTop) {
                    log { "$name listTop $lastTop -> $top state=${scrollState(list.scrollState)}" }
                    lastTop = top
                }
            }
            true
        }
        list.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (top != oldTop || bottom != oldBottom) {
                log { "$name list layout $oldTop..$oldBottom -> $top..$bottom" }
            }
        }
    }

    /** Logs the changes of size of [view], named [name], during the gestures. */
    fun attachLayout(view: View, name: String) {
        if (!enabled) return
        view.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (top != oldTop || bottom != oldBottom) {
                log {
                    "layout $name top $oldTop -> $top height ${oldBottom - oldTop} ->" +
                        " ${bottom - top} visible=${view.isShown}"
                }
            }
        }
    }

    /**
     * Replaces the behavior of [appBar] by the same behavior that also logs the nested scrolling
     * and flings it gets and its own drags. Nothing in the release builds.
     */
    fun attachAppBar(appBar: AppBarLayout) {
        if (!enabled) return
        // After the first layout: before it, the CoordinatorLayout would replace it by the behavior
        // the AppBarLayout gives (AttachedBehavior). The header is still expanded then.
        appBar.doOnLayout {
            val params = appBar.layoutParams as? CoordinatorLayout.LayoutParams ?: return@doOnLayout
            val current = params.behavior
            if (current?.javaClass == AppBarLayout.Behavior::class.java) {
                current as AppBarLayout.Behavior
                // the header stays where it is (e.g. folded after a rotation)
                params.behavior =
                    LoggingAppBarBehavior().apply {
                        topAndBottomOffset = current.topAndBottomOffset
                    }
                appBar.requestLayout()
                log { "appBar logging behavior installed" }
            } else log { "appBar behavior ${params.behavior?.javaClass?.name}, not followed" }
        }
    }

    /** [AppBarLayout.Behavior] that logs what it gets, and then does exactly the same. */
    private class LoggingAppBarBehavior : AppBarLayout.Behavior() {
        private fun AppBarLayout.state() = "offset=$topAndBottomOffset/-$totalScrollRange"

        private fun type(type: Int) = if (type == 0) "touch" else "fling"

        override fun onStartNestedScroll(
            parent: CoordinatorLayout,
            child: AppBarLayout,
            directTargetChild: View,
            target: View,
            nestedScrollAxes: Int,
            type: Int,
        ): Boolean =
            super.onStartNestedScroll(
                    parent,
                    child,
                    directTargetChild,
                    target,
                    nestedScrollAxes,
                    type,
                )
                .also { started ->
                    log {
                        "appBar nestedStart ${type(type)} axes=$nestedScrollAxes started=$started" +
                            " ${child.state()}"
                    }
                }

        override fun onNestedPreScroll(
            coordinatorLayout: CoordinatorLayout,
            child: AppBarLayout,
            target: View,
            dx: Int,
            dy: Int,
            consumed: IntArray,
            type: Int,
        ) {
            val before = topAndBottomOffset
            val consumedBefore = consumed[1]
            super.onNestedPreScroll(coordinatorLayout, child, target, dx, dy, consumed, type)
            if (dy != 0) {
                log {
                    "appBar nestedPreScroll ${type(type)} dy=$dy consumed=${consumed[1] - consumedBefore}" +
                        " offset $before -> ${topAndBottomOffset}/-${child.totalScrollRange}"
                }
            }
        }

        override fun onNestedScroll(
            coordinatorLayout: CoordinatorLayout,
            child: AppBarLayout,
            target: View,
            dxConsumed: Int,
            dyConsumed: Int,
            dxUnconsumed: Int,
            dyUnconsumed: Int,
            type: Int,
            consumed: IntArray,
        ) {
            val before = topAndBottomOffset
            super.onNestedScroll(
                coordinatorLayout,
                child,
                target,
                dxConsumed,
                dyConsumed,
                dxUnconsumed,
                dyUnconsumed,
                type,
                consumed,
            )
            if (dyConsumed != 0 || dyUnconsumed != 0) {
                log {
                    "appBar nestedScroll ${type(type)} dyConsumed=$dyConsumed" +
                        " dyUnconsumed=$dyUnconsumed" +
                        " offset $before -> ${topAndBottomOffset}/-${child.totalScrollRange}"
                }
            }
        }

        override fun onStopNestedScroll(
            coordinatorLayout: CoordinatorLayout,
            abl: AppBarLayout,
            target: View,
            type: Int,
        ) {
            val before = topAndBottomOffset
            super.onStopNestedScroll(coordinatorLayout, abl, target, type)
            // the snap of the header (scroll|snap) starts here
            log { "appBar nestedStop ${type(type)} offset=$before (snap may follow)" }
        }

        override fun onNestedPreFling(
            coordinatorLayout: CoordinatorLayout,
            child: AppBarLayout,
            target: View,
            velocityX: Float,
            velocityY: Float,
        ): Boolean =
            super.onNestedPreFling(coordinatorLayout, child, target, velocityX, velocityY).also {
                log {
                    "appBar nestedPreFling vx=${velocityX.toInt()} vy=${velocityY.toInt()}" +
                        " consumed=$it ${child.state()}"
                }
            }

        override fun onNestedFling(
            coordinatorLayout: CoordinatorLayout,
            child: AppBarLayout,
            target: View,
            velocityX: Float,
            velocityY: Float,
            consumed: Boolean,
        ): Boolean =
            super.onNestedFling(coordinatorLayout, child, target, velocityX, velocityY, consumed)
                .also {
                    log {
                        "appBar nestedFling vx=${velocityX.toInt()} vy=${velocityY.toInt()}" +
                            " targetConsumed=$consumed result=$it ${child.state()}"
                    }
                }

        override fun onInterceptTouchEvent(
            parent: CoordinatorLayout,
            child: AppBarLayout,
            ev: MotionEvent,
        ): Boolean =
            super.onInterceptTouchEvent(parent, child, ev).also {
                if (it || ev.actionMasked != MotionEvent.ACTION_MOVE) {
                    log {
                        "appBar intercept action=${ev.actionMasked} rawY=${ev.rawY.toInt()}" +
                            " intercepted=$it ${child.state()}"
                    }
                }
            }

        override fun onTouchEvent(
            parent: CoordinatorLayout,
            child: AppBarLayout,
            ev: MotionEvent,
        ): Boolean =
            super.onTouchEvent(parent, child, ev).also {
                // the header dragged by itself: its own fling starts on the UP
                log {
                    "appBar touch action=${ev.actionMasked} rawY=${ev.rawY.toInt()}" +
                        " handled=$it ${child.state()}"
                }
            }
    }
}
