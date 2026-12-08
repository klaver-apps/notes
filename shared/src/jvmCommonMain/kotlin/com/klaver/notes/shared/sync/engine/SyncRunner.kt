package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.SyncConnection
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * What a session of synchronisation is doing, for the screens and for those that wait for it.
 *
 * @property started the two devices said who they are and where they stand
 * @property settled both devices have everything of each other (until the next change)
 * @property waitingForEditor what was received waits for a note to be closed in its editor
 * @property transferringFiles a file is being received or sent
 * @property filePercent how far that file is, from 0 to 100 ([SyncSession.filePercent]); `null`
 *   when none is on its way
 * @property amount how far the synchronisation is over all it exchanges ([SyncSession.amount]),
 *   what the screens show
 * @property failure why the session can't go on, if it can't
 */
data class SyncProgress(
    val started: Boolean = false,
    val settled: Boolean = false,
    val waitingForEditor: Boolean = false,
    val transferringFiles: Boolean = false,
    val filePercent: Int? = null,
    val amount: SyncAmount = SyncAmount(),
    val failure: SyncFailure? = null,
)

/**
 * How a session ended.
 *
 * @property failure the session could not go on ([SyncSession.failure])
 * @property error the channel was lost, or the device could not be read or written
 */
data class SyncEnd(val failure: SyncFailure? = null, val error: Exception? = null) {
    /** Closed on purpose by either device, nothing went wrong. */
    val isClean: Boolean
        get() = failure == null && error == null
}

/**
 * Runs a [SyncSession] on an open channel: reads what the other device sends on the thread that
 * calls [run], and sends on a thread of its own, so that a device busy sending a long file still
 * reads (two devices that send each other files would otherwise wait for each other for ever).
 *
 * The session goes on until the channel is closed ([close], or the other device): a change on this
 * device told by [localChanged] is sent at once.
 *
 * @param onProgress called each time [progress] changes, on a thread of the runner
 * @param trace when given, told each message sent ("> changes 1234") and received ("< ack 40"): its
 *   kind and its size only, never its content. To find where a session stops
 */
class SyncRunner(
    private val connection: SyncConnection,
    private val session: SyncSession,
    private val onProgress: (SyncProgress) -> Unit = {},
    private val trace: ((String) -> Unit)? = null,
) {
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val changed = lock.newCondition()

    /** Guarded by [lock]: something for the sender to look at. */
    private var pending = true
    private var localChange = false
    private var stopped = false
    private var end: SyncEnd? = null
    private var current = SyncProgress()

    /** What the session is doing now. */
    val progress: SyncProgress
        get() = lock.withLock { current }

    /**
     * Runs the session until the channel is over. Blocks; to call once.
     *
     * @return how it ended
     */
    fun run(): SyncEnd {
        val sender = Thread({ sendLoop() }, "notes-sync-send-${connection.peer.id.take(ID_CHARS)}")
        sender.isDaemon = true
        sender.start()
        var error: Exception? = null
        try {
            while (true) {
                val frame = connection.receive() ?: break
                trace?.invoke("< " + describe(frame))
                var parting: Outgoing? = null
                val failed = lock.withLock {
                    if (stopped) return@withLock true
                    when (frame) {
                        is Frame.Text -> session.receive(frame.text)
                        is Frame.Binary -> session.receive(frame.bytes)
                    }
                    pending = true
                    wake.signalAll()
                    // A session that fails on the versions of the apps before it said hello still
                    // says it: the other device then knows which app is to update
                    if (session.failure != null) parting = session.nextOutgoing()
                    session.failure != null
                }
                publish()
                if (failed) {
                    parting?.let {
                        trace?.invoke("> " + describe(Frame.Text(it.text)))
                        connection.sendText(it.text)
                    }
                    break
                }
            }
        } catch (e: IOException) {
            error = e
        } catch (e: RuntimeException) {
            // The device could not be read or written
            error = e
        } catch (e: InterruptedException) {
            // The thread that runs the session is stopped: the channel is closed with it
            Thread.currentThread().interrupt()
            error = IOException("Synchronisation stopped", e)
        }
        val result = lock.withLock {
            stopped = true
            wake.signalAll()
            session.close()
            val result = end ?: SyncEnd(session.failure, error)
            end = result
            changed.signalAll()
            result
        }
        connection.close()
        publish()
        return result
    }

    private fun sendLoop() {
        try {
            while (true) {
                val outgoing = lock.withLock {
                    while (!pending && !stopped) wake.await()
                    if (stopped) return
                    if (localChange) {
                        localChange = false
                        session.localChanged()
                    }
                    val next = session.nextOutgoing()
                    // Nothing more to say until something is received or changes
                    if (next == null) {
                        pending = false
                        changed.signalAll()
                    }
                    next
                }
                publish()
                if (outgoing == null) continue
                trace?.invoke("> " + describe(Frame.Text(outgoing.text)))
                connection.sendText(outgoing.text)
                outgoing.bytes?.let {
                    trace?.invoke("> " + describe(Frame.Binary(it)))
                    connection.sendBytes(it)
                }
            }
        } catch (e: IOException) {
            stop(e)
        } catch (e: RuntimeException) {
            stop(e)
        }
    }

    /** Something went wrong on the sending side: the channel is closed, [run] returns. */
    private fun stop(error: Exception) {
        lock.withLock {
            if (end == null && !stopped) end = SyncEnd(session.failure, error)
            stopped = true
        }
        connection.close()
    }

    private fun publish() {
        val now = lock.withLock {
            val now =
                SyncProgress(
                    started = session.isStarted,
                    settled = !stopped && session.isSettled,
                    waitingForEditor = session.isWaitingForEditor,
                    transferringFiles = session.isTransferringFiles,
                    filePercent = session.filePercent,
                    amount = session.amount,
                    failure = session.failure,
                )
            if (now == current) return
            current = now
            changed.signalAll()
            now
        }
        onProgress(now)
    }

    /**
     * Something changed on this device (a note, a label, a note closed in its editor): the session
     * looks at it and sends what is to send. Returns at once; safe from any thread.
     */
    fun localChanged() {
        lock.withLock {
            localChange = true
            pending = true
            wake.signalAll()
        }
    }

    /**
     * Waits until both devices have everything of each other.
     *
     * @return `false` if that didn't happen within [timeoutMillis], or if the session ended
     */
    fun awaitSettled(timeoutMillis: Long): Boolean {
        var left = TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        lock.withLock {
            while (true) {
                if (stopped || end != null) return false
                // Nothing told and not looked at yet is not settled
                if (current.settled && !pending) return true
                if (left <= 0) return false
                left = changed.awaitNanos(left)
            }
        }
    }

    /** Closes the channel: [run] returns. */
    fun close() = connection.close()

    /** The kind of a frame and its size: what can be logged of it. */
    private fun describe(frame: Frame): String =
        when (frame) {
            is Frame.Binary -> "bytes ${frame.bytes.size}"
            is Frame.Text ->
                (TYPE.find(frame.text.take(TYPE_WITHIN))?.groupValues?.get(1) ?: "?") +
                    " ${frame.text.length}"
        }

    private companion object {
        const val ID_CHARS = 8
        const val TYPE_WITHIN = 60
        val TYPE = Regex("\"type\":\"([a-z-]+)\"")
    }
}
