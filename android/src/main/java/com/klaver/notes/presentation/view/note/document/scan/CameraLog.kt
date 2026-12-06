package com.klaver.notes.presentation.view.note.document.scan

import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.klaver.notes.BuildConfig

/**
 * The journal of the life of the camera (A33 of 21b), debug builds only: one line for each step of
 * the binding, the unbinding, the preview surface, the readers of images and the lifecycle of the
 * editor, with the thread and the time, to put them beside the `ConsumerBase` lines of the system.
 *
 * `adb logcat -v threadtime --pid=$(pidof com.klaver.notes) NotesCamera:V ConsumerBase:E '*:S'`
 */
object CameraLog {
    const val TAG = "NotesCamera"

    /** The lines are written in debug builds only; the tests of the format switch it on. */
    @PublishedApi @Volatile internal var enabled = BuildConfig.DEBUG

    /** Writes [message], with the thread it comes from and the uptime in milliseconds. */
    fun d(message: String) {
        if (!enabled) return
        Log.d(
            TAG,
            format(
                Process.myTid(),
                Thread.currentThread().name,
                SystemClock.uptimeMillis(),
                message,
            ),
        )
    }

    /** Same as [d], the message built only when the journal is on. */
    inline fun d(message: () -> String) {
        if (enabled) d(message())
    }

    internal fun format(tid: Int, thread: String, uptimeMillis: Long, message: String) =
        "up=$uptimeMillis tid=$tid [$thread] $message"

    /** A short name for [any]: its class and its identity, to tell two objects of a class apart. */
    fun ref(any: Any?): String =
        if (any == null) "null"
        else "${any.javaClass.simpleName}@${Integer.toHexString(System.identityHashCode(any))}"
}
