package com.klaver.notes.utils

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import com.klaver.notes.BuildConfig

/**
 * Probes of the debug builds (logcat tag [TAG]), to find what blocks the screen: the messages of
 * the main thread that take long, the frames drawn late, and timed steps. Never any content of a
 * note.
 */
object Probe {
    const val TAG = "NotesProbe"

    /** A message of the main thread, or a frame, slower than this is logged. */
    private const val SLOW_MS = 32L

    private var installed = false

    fun log(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    /** Runs [block] and logs how long it took. */
    inline fun <T> time(label: String, block: () -> T): T {
        if (!BuildConfig.DEBUG) return block()
        val start = SystemClock.uptimeMillis()
        return block().also { log("$label: ${SystemClock.uptimeMillis() - start} ms") }
    }

    /**
     * Logs the messages of the main thread slower than [SLOW_MS] (what they run, from the logging
     * of the Looper), and the frames of [activity] drawn slower than [SLOW_MS], step by step.
     */
    fun install(activity: Activity) {
        if (!BuildConfig.DEBUG) return
        if (!installed) {
            installed = true
            var dispatchedAt = 0L
            var dispatched: String? = null
            Looper.getMainLooper().setMessageLogging { line ->
                if (line.startsWith(">>>>> Dispatching")) {
                    dispatchedAt = SystemClock.uptimeMillis()
                    dispatched = line
                } else if (line.startsWith("<<<<< Finished") && dispatched != null) {
                    val duration = SystemClock.uptimeMillis() - dispatchedAt
                    if (duration >= SLOW_MS) {
                        log("main thread blocked $duration ms: ${dispatched?.drop(19)}")
                    }
                    dispatched = null
                }
            }
        }
        val thread = HandlerThread("NotesProbeFrames").apply { start() }
        activity.window.addOnFrameMetricsAvailableListener(
            { _, metrics, _ ->
                val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000
                if (total >= SLOW_MS) {
                    fun ms(id: Int) = metrics.getMetric(id) / 1_000_000
                    log(
                        "slow frame $total ms (input ${ms(FrameMetrics.INPUT_HANDLING_DURATION)}," +
                            " animation ${ms(FrameMetrics.ANIMATION_DURATION)}," +
                            " layout ${ms(FrameMetrics.LAYOUT_MEASURE_DURATION)}," +
                            " draw ${ms(FrameMetrics.DRAW_DURATION)}," +
                            " sync ${ms(FrameMetrics.SYNC_DURATION)}," +
                            " gpu ${ms(FrameMetrics.GPU_DURATION)}," +
                            " delay ${ms(FrameMetrics.UNKNOWN_DELAY_DURATION)})"
                    )
                }
            },
            Handler(thread.looper),
        )
    }
}
