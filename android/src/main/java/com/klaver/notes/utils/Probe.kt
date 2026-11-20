package com.klaver.notes.utils

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import androidx.annotation.VisibleForTesting
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.BuildConfig
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * Probes of the debug builds (logcat tag [TAG]), to find what blocks the screen: the messages of
 * the main thread that take long, the frames drawn late, and timed steps. Never any content of a
 * note.
 */
object Probe {
    const val TAG = "NotesProbe"

    /** A message of the main thread, or a frame, slower than this is logged. */
    private const val SLOW_MS = 32L

    /** The stack of the main thread is logged every so often while a message blocks it. */
    private const val STACK_MS = 150L

    /** The frames of the stack logged, from the top. */
    private const val STACK_FRAMES = 45

    private var installed = false

    /** How long after a touch or a key the frames that follow it are followed, milliseconds. */
    private const val REACTION_MS = 4_000L

    /**
     * The last touch lifted or key pressed (uptime, milliseconds), and whether a frame drawn after
     * it was logged: the reaction of the screen to it ([install]).
     */
    @Volatile private var inputAt = 0L
    @Volatile private var inputName = ""
    @Volatile private var reacted = false

    /** Counts of the main thread since the message being run started ([count]). */
    private val counters = LinkedHashMap<String, Int>()

    /** Counts of the main thread since the start of the process ([count]), read by the tests. */
    @VisibleForTesting val totals = HashMap<String, Int>()

    /** Counts [name] (main thread), logged with the message if it is slow. */
    fun count(name: String) {
        if (!BuildConfig.DEBUG) return
        counters[name] = (counters[name] ?: 0) + 1
        totals[name] = (totals[name] ?: 0) + 1
    }

    /** A touch lifted or a key pressed at [at] (uptime, ms): the frames after it are followed. */
    private fun input(name: String, at: Long) {
        inputAt = at
        inputName = name
        reacted = false
        log("$name")
    }

    fun log(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    /** Logs [label] with the stack of the caller (method names only), [frames] frames of it. */
    fun trace(label: String, frames: Int = 30) {
        if (!BuildConfig.DEBUG) return
        val stack = Throwable().stackTrace.drop(1).take(frames).joinToString("\n") { "  at $it" }
        log("$label:\n$stack")
    }

    /** Runs [block] and logs how long it took if it took [minMs] or more. */
    inline fun <T> timeIfSlow(label: String, minMs: Long = 16, block: () -> T): T {
        if (!BuildConfig.DEBUG) return block()
        val start = SystemClock.uptimeMillis()
        return block().also {
            val duration = SystemClock.uptimeMillis() - start
            if (duration >= minMs) log("$label: $duration ms")
        }
    }

    /** Logs what the adapter of the list [name] is told: positions and counts only. */
    fun adapterObserver(name: String): RecyclerView.AdapterDataObserver =
        object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() = log("$name: all changed")

            override fun onItemRangeChanged(start: Int, count: Int) =
                log("$name: changed $start +$count")

            override fun onItemRangeChanged(start: Int, count: Int, payload: Any?) =
                log("$name: changed $start +$count ($payload)")

            override fun onItemRangeInserted(start: Int, count: Int) =
                log("$name: inserted $start +$count")

            override fun onItemRangeRemoved(start: Int, count: Int) =
                log("$name: removed $start +$count")

            override fun onItemRangeMoved(from: Int, to: Int, count: Int) =
                log("$name: moved $from -> $to +$count")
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
            // Samples of the stack of the main thread while a message blocks it: method names only
            val main = Looper.getMainLooper().thread
            val sampler = Handler(HandlerThread("NotesProbeStack").apply { start() }.looper)
            lateinit var sample: Runnable
            sample = Runnable {
                val stack = main.stackTrace.take(STACK_FRAMES).joinToString("\n") { "  at $it" }
                log(
                    "main thread stack after ${SystemClock.uptimeMillis() - dispatchedAt} ms:\n$stack"
                )
                sampler.postDelayed(sample, STACK_MS)
            }
            Looper.getMainLooper().setMessageLogging { line ->
                if (line.startsWith(">>>>> Dispatching")) {
                    dispatchedAt = SystemClock.uptimeMillis()
                    dispatched = line
                    counters.clear()
                    sampler.postDelayed(sample, STACK_MS)
                } else if (line.startsWith("<<<<< Finished") && dispatched != null) {
                    sampler.removeCallbacks(sample)
                    val duration = SystemClock.uptimeMillis() - dispatchedAt
                    if (duration >= SLOW_MS) {
                        log("main thread blocked $duration ms $counters: ${dispatched?.drop(19)}")
                    }
                    dispatched = null
                }
            }
        }
        val name = activity.javaClass.simpleName
        log("$name: probes installed")
        // The touches and keys given to the window: the time from them to the frames that follow
        val window = activity.window
        val original = window.callback
        window.callback =
            Proxy.newProxyInstance(
                Window.Callback::class.java.classLoader,
                arrayOf(Window.Callback::class.java),
            ) { _, method, args ->
                when (val event = args?.firstOrNull()) {
                    is MotionEvent ->
                        if (method.name == "dispatchTouchEvent") {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> log("$name: touch down")
                                MotionEvent.ACTION_UP -> input("touch up", event.eventTime)
                            }
                        }
                    is KeyEvent ->
                        if (
                            method.name == "dispatchKeyEvent" &&
                                event.action == KeyEvent.ACTION_DOWN
                        ) {
                            input("key ${KeyEvent.keyCodeToString(event.keyCode)}", event.eventTime)
                        }
                }
                try {
                    if (args == null) method.invoke(original) else method.invoke(original, *args)
                } catch (e: InvocationTargetException) {
                    throw e.targetException
                }
            } as Window.Callback
        // A menu or a dialog opened (another window takes the focus), the focus of the views
        activity.window.decorView.viewTreeObserver.addOnWindowFocusChangeListener { focused ->
            log("$name: window focus $focused")
        }
        activity.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { old, new ->
            fun View?.describe() =
                this?.let {
                    val id =
                        if (it.id != View.NO_ID)
                            runCatching {
                                it.resources.getResourceEntryName(it.id)
                            }
                                .getOrNull()
                        else null
                    "${it.javaClass.simpleName}${id?.let { "#$it" } ?: ""}"
                }
            log("$name: focus ${old.describe()} -> ${new.describe()}")
        }
        val thread = HandlerThread("NotesProbeFrames").apply { start() }
        activity.window.addOnFrameMetricsAvailableListener(
            { _, metrics, _ ->
                val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000
                // When this frame was done, after the last touch or key
                val end =
                    (metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) +
                        metrics.getMetric(FrameMetrics.TOTAL_DURATION)) / 1_000_000
                val sinceInput = end - inputAt
                if (inputAt > 0 && sinceInput in 0..REACTION_MS && (!reacted || total >= SLOW_MS)) {
                    log(
                        "reaction: frame ${total} ms done ${sinceInput} ms after $inputName" +
                            if (!reacted) " (first frame after it)" else ""
                    )
                    reacted = true
                }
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
