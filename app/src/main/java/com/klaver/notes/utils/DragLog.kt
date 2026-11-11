package com.klaver.notes.utils

import android.os.SystemClock
import android.util.Log
import android.view.View
import com.klaver.notes.BuildConfig

/**
 * Logs of the debug builds (logcat tag [TAG]) on dragging the items of a list and on the scrolling
 * of the note around it, to find where the note jumps to. Never any content of a note: positions,
 * ids, offsets and the code that asked for a scroll.
 */
object DragLog {
    const val TAG = "NotesDrag"

    /** How long the scrolling of the note is still logged once the dragged item is settled. */
    private const val AFTER_DRAG_MS = 3000L

    private var dragging = false
    private var activeUntil = 0L

    /** Whether an item is being dragged, or was a moment ago: the note's scrolling is logged. */
    val active: Boolean
        get() = BuildConfig.DEBUG && (dragging || SystemClock.uptimeMillis() < activeUntil)

    fun onDragStarted() {
        dragging = true
    }

    fun onDragSettled() {
        dragging = false
        activeUntil = SystemClock.uptimeMillis() + AFTER_DRAG_MS
    }

    inline fun d(message: () -> String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message())
    }

    /** The code that called the caller of this, frame by frame (the app's and the views' code). */
    fun stack(frames: Int = 16): String =
        Throwable().stackTrace.drop(2).take(frames).joinToString(" <- ") {
            "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
        }

    /** A view in a few words: its class, id name and bounds, never its text. */
    fun describe(view: View?): String {
        if (view == null) return "null"
        val id =
            if (view.id == View.NO_ID) "no-id"
            else
                try {
                    view.resources.getResourceEntryName(view.id)
                } catch (e: Exception) {
                    "${view.id}"
                }
        return "${view.javaClass.simpleName}#$id[top=${view.top} bottom=${view.bottom}" +
            " ty=${view.translationY} h=${view.height}]"
    }
}
