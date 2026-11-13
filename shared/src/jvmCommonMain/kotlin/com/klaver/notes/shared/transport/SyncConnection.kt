package com.klaver.notes.shared.transport

import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.PublicKey
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** The device at the other end of a channel, as it proved (key) and said (name) to be. */
data class PeerDevice(
    val id: String,
    val name: String,
    val kind: DeviceKind,
    val publicKey: PublicKey,
)

/** Delays of the transport, in milliseconds; shortened by the tests. */
data class TransportTimings(
    /** To reach the address. */
    val connectMillis: Int = 5_000,
    /** For each step of the handshake and of the first messages. */
    val handshakeMillis: Int = 10_000,
    /** For the users to compare the codes of a pairing. */
    val pairingMillis: Int = 120_000,
    /** A device that has sent nothing for this long says it is still there. */
    val pingIntervalMillis: Long = 15_000,
    /**
     * A channel on which nothing came for this long is lost, and so is one on which what is being
     * sent has not moved forward for this long.
     */
    val idleMillis: Int = 45_000,
    /** For the other end to see that the channel is being closed. */
    val closeMillis: Int = 2_000,
)

/**
 * An open channel with a paired device: encrypted, and both ends have proved who they are. Frames
 * of text and of bytes go both ways, whole and in order.
 *
 * Sending and receiving block: call them off the main thread. Any thread may send (the frames of
 * two threads don't mix), one thread at a time should receive. The channel is closed by [close], by
 * the other end, or when the other device stops answering (it says "still there" every
 * [TransportTimings.pingIntervalMillis]; silent for [TransportTimings.idleMillis], it is lost):
 * [receive] then tells it, and the listeners of [onClose] are called.
 *
 * @property peer the device at the other end
 * @property version the version of the transport protocol the two devices agreed on
 */
class SyncConnection
internal constructor(
    private val channel: ControlChannel,
    val peer: PeerDevice,
    val version: Int,
    private val timings: TransportTimings,
    private val onUnpaired: () -> Unit,
) : Closeable {
    private val plain: Socket = channel.plain
    private val input: DataInputStream = channel.input
    private val output: DataOutputStream = channel.output
    /** One frame at a time on the wire. */
    private val writeLock = ReentrantLock()

    /**
     * When the frame being written last moved forward (nanoseconds: when it started, then each time
     * a piece of it has left), 0 when none is being written: a write that doesn't move any more
     * means the other end doesn't read any more, and nothing else tells it (see [pingLoop]). A long
     * frame that keeps moving, however slowly, is a slow network: the channel is kept.
     */
    @Volatile private var writingSince = 0L

    /** Guards [received], [receivedBytes] and [end]; [changed] tells when one of them changes. */
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    /** Frames received and not yet taken by [receive]. */
    private val received = ArrayDeque<Frame>()
    private var receivedBytes = 0L

    /** Set once: the channel is over, with the reason when it was lost. */
    private var end: End? = null
    private val closing = AtomicBoolean(false)
    private val closeListeners = CopyOnWriteArrayList<(IOException?) -> Unit>()
    private val pings = ConcurrentHashMap<String, CountDownLatch>()

    @Volatile private var lastSentNanos = System.nanoTime()

    /** Once closed on this side, when the reader stops waiting for the other end. */
    @Volatile private var closeDeadlineNanos = Long.MAX_VALUE

    private class End(val cause: IOException?)

    /** Whether the channel is still usable. */
    val isOpen: Boolean
        get() = lock.withLock { end == null }

    /** The address of the other end. */
    val remoteAddress: java.net.SocketAddress?
        get() = plain.remoteSocketAddress

    internal fun start() {
        plain.soTimeout = timings.idleMillis
        daemon("notes-sync-read-${peer.id.take(ID_IN_THREAD_NAME)}") { readLoop() }
        daemon("notes-sync-ping-${peer.id.take(ID_IN_THREAD_NAME)}") { pingLoop() }
    }

    /**
     * Sends a message of the synchronisation.
     *
     * @throws IOException if the channel is closed or lost
     */
    fun sendText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        send(FrameKind.TEXT, bytes, 0, bytes.size)
    }

    /**
     * Sends raw bytes (a piece of a file, see [SyncTransport.FILE_CHUNK_BYTES]).
     *
     * @throws IOException if the channel is closed or lost
     */
    fun sendBytes(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) =
        send(FrameKind.BINARY, bytes, offset, length)

    private fun send(kind: Int, content: ByteArray, offset: Int, length: Int) {
        if (!isOpen) throw IOException("Channel closed")
        try {
            write {
                output.writeFrame(kind, content, offset, length) {
                    writingSince = System.nanoTime()
                }
            }
            lastSentNanos = System.nanoTime()
        } catch (e: IOException) {
            finish(e)
            throw e
        }
    }

    private inline fun write(block: () -> Unit) {
        writeLock.withLock {
            writingSince = System.nanoTime()
            try {
                block()
            } finally {
                writingSince = 0
            }
        }
    }

    /**
     * Waits for the next frame.
     *
     * @return the frame, or `null` once the channel has been closed on purpose, by either end
     * @throws IOException if the channel was lost (network cut, other device gone)
     */
    fun receive(): Frame? = take(0)

    /**
     * Like [receive], for at most [timeoutMillis].
     *
     * @throws SocketTimeoutException if no frame came in time (the channel stays open)
     */
    fun receive(timeoutMillis: Long): Frame? = take(timeoutMillis.coerceAtLeast(1))

    private fun take(timeoutMillis: Long): Frame? {
        var left = TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        lock.withLock {
            while (true) {
                val frame = received.poll()
                if (frame != null) {
                    receivedBytes -= frame.size()
                    changed.signalAll()
                    return frame
                }
                val end = end
                if (end != null) {
                    if (end.cause != null) throw IOException(end.cause.message, end.cause)
                    return null
                }
                if (timeoutMillis == 0L) {
                    changed.await()
                } else {
                    if (left <= 0) throw SocketTimeoutException("No frame in $timeoutMillis ms")
                    left = changed.awaitNanos(left)
                }
            }
        }
    }

    /**
     * Asks the other end for a sign of life and waits for it.
     *
     * @return the time it took, in milliseconds
     * @throws IOException if it didn't come in time or the channel is closed
     */
    fun ping(timeoutMillis: Long = timings.handshakeMillis.toLong()): Long {
        val nonce = ByteArray(PING_BYTES).also(random::nextBytes)
        val key = nonce.asIterable().toHex()
        val answered = CountDownLatch(1)
        pings[key] = answered
        try {
            val start = System.nanoTime()
            send(FrameKind.PING, nonce, 0, nonce.size)
            if (!answered.await(timeoutMillis, TimeUnit.MILLISECONDS) || !isOpen) {
                throw IOException("No answer from the other device")
            }
            return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        } finally {
            pings.remove(key)
        }
    }

    /**
     * [listener] is called once, when the channel is over: with `null` if it was closed on purpose
     * by either end, with the reason if it was lost. Called at once if it is already over.
     */
    fun onClose(listener: (IOException?) -> Unit) {
        closeListeners += listener
        val end = lock.withLock { end }
        if (end != null && closeListeners.remove(listener)) listener(end.cause)
    }

    /** Closes the channel; the other end sees it as closed on purpose. Does nothing twice. */
    override fun close() {
        close(FrameKind.CLOSE, ByteArray(0))
    }

    /**
     * Tells the other end that this device forgets it, then closes.
     *
     * @return `false` when it could not be said: the channel was over already (closed by the other
     *   end, lost), or is being closed
     */
    internal fun unpairAndClose(): Boolean = close(FrameKind.CONTROL, ControlMessage.encode(Unpair))

    /** @return whether the last frame was written */
    private fun close(lastKind: Int, lastContent: ByteArray): Boolean {
        if (!closing.compareAndSet(false, true)) return false
        val alreadyOver = lock.withLock { end != null }
        if (alreadyOver) return false
        try {
            // Not behind a frame that the other end doesn't read: the channel is then cut
            if (!writeLock.tryLock(timings.closeMillis.toLong(), TimeUnit.MILLISECONDS)) {
                throw IOException("Channel busy")
            }
            try {
                output.writeFrame(lastKind, lastContent, 0, lastContent.size)
                if (lastKind != FrameKind.CLOSE) output.writeFrame(FrameKind.CLOSE, EMPTY, 0, 0)
            } finally {
                writeLock.unlock()
            }
            // The reader goes on until the other end has seen the frame and closed its side:
            // closing the socket now could throw away what it has not read yet
            closeDeadlineNanos =
                System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timings.closeMillis.toLong())
            plain.soTimeout = timings.closeMillis
            markEnd(null)
            return true
        } catch (_: IOException) {
            finish(null)
        } catch (_: InterruptedException) {
            // The thread that closes is being stopped: no time for a last frame
            Thread.currentThread().interrupt()
            finish(null)
        }
        return false
    }

    /** The channel is over for the callers; the socket is closed by [finish]. */
    private fun markEnd(cause: IOException?): Boolean {
        lock.withLock {
            if (end != null) return false
            end = End(cause)
            changed.signalAll()
        }
        pings.values.forEach { it.countDown() }
        closeListeners.forEach { if (closeListeners.remove(it)) it(cause) }
        return true
    }

    private fun finish(cause: IOException?) {
        closing.set(true)
        markEnd(cause)
        try {
            // The plain socket: closes at once, even if a thread is stuck writing to a dead network
            plain.close()
        } catch (_: IOException) {}
    }

    private fun readLoop() {
        try {
            while (true) {
                val frame = input.readFrame() ?: throw IOException("Channel cut by the other end")
                // Closed here: the other end has had its time to see it, whatever it still sends
                if (closing.get() && System.nanoTime() > closeDeadlineNanos) {
                    finish(null)
                    return
                }
                when (frame.kind) {
                    FrameKind.TEXT -> queue(Frame.Text(frame.content.toString(Charsets.UTF_8)))
                    FrameKind.BINARY -> queue(Frame.Binary(frame.content))
                    FrameKind.PING -> answerPing(frame.content)
                    FrameKind.PONG -> pings[frame.content.asIterable().toHex()]?.countDown()
                    FrameKind.CONTROL -> control(frame.content)
                    FrameKind.CLOSE -> {
                        finish(null)
                        return
                    }
                    // A kind of frame of a newer version, harmless to leave out
                    else -> Unit
                }
            }
        } catch (e: SocketTimeoutException) {
            finish(IOException("The other device stopped answering", e))
        } catch (e: IOException) {
            // After close(), the end of the stream is the answer of the other end
            finish(if (closing.get()) null else e)
        }
    }

    /** A message of the transport on an open channel; one of a newer version is left out. */
    private fun control(content: ByteArray) {
        val message =
            try {
                ControlMessage.decode(content)
            } catch (_: ProtocolException) {
                return
            }
        if (message is Unpair) onUnpaired()
    }

    /**
     * Answers a "still there". Never waits behind a frame being sent: this is the thread that
     * reads, and it must go on reading (a device that stopped reading to wait for its turn to
     * write, while the other end does the same, would hang both). The frame being sent tells the
     * other end that this one is there just as well.
     */
    private fun answerPing(content: ByteArray) {
        if (closing.get() || !writeLock.tryLock()) return
        try {
            writingSince = System.nanoTime()
            output.writeFrame(FrameKind.PONG, content, 0, content.size)
            lastSentNanos = System.nanoTime()
        } finally {
            writingSince = 0
            writeLock.unlock()
        }
    }

    /**
     * Keeps the frame for [receive]. When the receiver is late by more than [MAX_QUEUED_BYTES], the
     * reader waits, and so does the sender at the other end.
     */
    private fun queue(frame: Frame) {
        lock.withLock {
            while (
                end == null && receivedBytes > 0 && receivedBytes + frame.size() > MAX_QUEUED_BYTES
            ) {
                changed.await()
            }
            if (end != null) return
            received.add(frame)
            receivedBytes += frame.size()
            changed.signalAll()
        }
    }

    private fun pingLoop() {
        val interval = TimeUnit.MILLISECONDS.toNanos(timings.pingIntervalMillis)
        val stuck = TimeUnit.MILLISECONDS.toNanos(timings.idleMillis.toLong())
        while (!closing.get()) {
            try {
                Thread.sleep((timings.pingIntervalMillis / PING_CHECKS).coerceAtLeast(1))
                val writing = writingSince
                if (writing != 0L) {
                    // A frame is being sent, which says "still there" itself. One that doesn't
                    // move forward any more: the other end doesn't read any more (gone without a
                    // word, network cut while it was written); the channel is lost, and who
                    // writes is set free
                    if (System.nanoTime() - writing >= stuck) {
                        finish(IOException("The other device stopped reading"))
                        return
                    }
                } else if (!closing.get() && System.nanoTime() - lastSentNanos >= interval) {
                    send(FrameKind.PING, EMPTY, 0, 0)
                }
            } catch (_: IOException) {
                return
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    private fun Frame.size(): Long =
        when (this) {
            // Two bytes for each character kept in memory
            is Frame.Text -> text.length * 2L
            is Frame.Binary -> bytes.size.toLong()
        }

    override fun toString() = "SyncConnection(${peer.name}, ${peer.id})"

    private companion object {
        const val PING_BYTES = 8
        const val PING_CHECKS = 3
        const val ID_IN_THREAD_NAME = 8
        val EMPTY = ByteArray(0)
        val random = SecureRandom()
    }
}

/** The most bytes received that wait in memory for [SyncConnection.receive]. */
const val MAX_QUEUED_BYTES = 2L * SyncTransport.MAX_FRAME_BYTES

internal fun daemon(name: String, block: () -> Unit): Thread =
    Thread(block, name).apply {
        isDaemon = true
        start()
    }
