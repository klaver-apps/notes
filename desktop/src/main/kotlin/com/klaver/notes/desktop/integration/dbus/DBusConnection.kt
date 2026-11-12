package com.klaver.notes.desktop.integration.dbus

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.SessionBus
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** An error answered by D-Bus, or to be answered by an object of the app. */
class DBusException(val errorName: String, message: String) : IOException("$errorName: $message")

/** A method called on an object of the app ([DBusConnection.export]). */
class DBusMethodCall(
    val path: String,
    val interfaceName: String?,
    val member: String,
    val signature: String,
    val arguments: List<Any>,
    val sender: String?,
)

/** What a method of the app answers: values of [signature]. */
class DBusReply(val signature: String = "", val values: List<Any> = emptyList()) {
    companion object {
        val EMPTY = DBusReply()
    }
}

/** A signal received ([DBusConnection.onSignal]). */
class DBusSignal(
    val path: String?,
    val interfaceName: String?,
    val member: String?,
    val sender: String?,
    val arguments: List<Any>,
)

/** An object of the app on the bus: answers the methods called on its path. */
fun interface DBusObject {
    /**
     * Answers [call] (on a thread of the connection, one call at a time).
     *
     * @throws DBusException to answer with this error
     */
    fun handle(call: DBusMethodCall): DBusReply
}

/**
 * A connection to a D-Bus bus (the session bus of the desktop, or a bus of the tests): calls
 * methods of other programs, receives their signals, and exports objects of the app whose methods
 * they call (what the system tray needs: `StatusNotifierItem`, `com.canonical.dbusmenu`). No
 * library: the wire format is in [DBusMessage].
 *
 * One thread reads the bus; the calls received and the signals are handled one at a time on
 * another, so that a handler may itself call the bus. Thread-safe.
 */
class DBusConnection private constructor(private val channel: SocketChannel) : AutoCloseable {
    private val serials = AtomicInteger(0)
    private val writeLock = Any()
    private val pending = ConcurrentHashMap<Int, CompletableFuture<DBusMessage>>()
    private val objects = ConcurrentHashMap<String, DBusObject>()
    private val signalHandlers = CopyOnWriteArrayList<SignalHandler>()
    private val closed = AtomicBoolean(false)
    private val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "notes-dbus-dispatch").apply { isDaemon = true }
    }

    /** The name the bus gave this connection (`:1.42`). */
    lateinit var uniqueName: String
        private set

    /** Called once when the connection is lost or closed. */
    @Volatile var onClosed: (() -> Unit)? = null

    val isOpen: Boolean
        get() = !closed.get()

    private class SignalHandler(
        val interfaceName: String?,
        val member: String?,
        val handler: (DBusSignal) -> Unit,
    )

    private fun start() {
        Thread(::readLoop, "notes-dbus-read").apply {
            isDaemon = true
            start()
        }
        uniqueName = call(BUS_NAME, BUS_PATH, BUS_NAME, "Hello").single() as String
    }

    // --- Calls ---

    /**
     * Calls [member] of [interfaceName] on the object [path] of [destination] and waits for its
     * answer.
     *
     * @throws DBusException if it answers with an error
     * @throws IOException if the bus is lost or the answer doesn't come in time
     */
    fun call(
        destination: String,
        path: String,
        interfaceName: String,
        member: String,
        signature: String = "",
        arguments: List<Any> = emptyList(),
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    ): List<Any> {
        val serial = nextSerial()
        val answer = CompletableFuture<DBusMessage>()
        pending[serial] = answer
        try {
            send(
                DBusMessage(
                    DBusMessageType.METHOD_CALL,
                    serial,
                    path = path,
                    interfaceName = interfaceName,
                    member = member,
                    destination = destination,
                    signature = signature,
                    body = arguments,
                )
            )
            val reply =
                try {
                    answer.get(timeoutMillis, TimeUnit.MILLISECONDS)
                } catch (_: TimeoutException) {
                    throw IOException("No answer to $interfaceName.$member in time")
                } catch (e: ExecutionException) {
                    throw e.cause as? IOException ?: IOException("D-Bus call failed", e.cause)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted", e)
                }
            if (reply.type == DBusMessageType.ERROR) {
                throw DBusException(
                    reply.errorName ?: "error",
                    reply.body.firstOrNull()?.toString().orEmpty(),
                )
            }
            return reply.body
        } finally {
            pending.remove(serial)
        }
    }

    /** Sends a signal of the object [path] of the app. */
    fun emitSignal(
        path: String,
        interfaceName: String,
        member: String,
        signature: String = "",
        arguments: List<Any> = emptyList(),
    ) {
        send(
            DBusMessage(
                DBusMessageType.SIGNAL,
                nextSerial(),
                path = path,
                interfaceName = interfaceName,
                member = member,
                signature = signature,
                body = arguments,
            )
        )
    }

    /** Asks the bus for the name [name] for this connection; `false` if another program has it. */
    fun requestName(name: String): Boolean {
        val result =
            call(
                    BUS_NAME,
                    BUS_PATH,
                    BUS_NAME,
                    "RequestName",
                    "su",
                    listOf(name, NAME_FLAG_DO_NOT_QUEUE),
                )
                .single() as UInt
        return result == NAME_PRIMARY_OWNER || result == NAME_ALREADY_OWNER
    }

    /** Whether a program has the name [name] on the bus. */
    fun nameHasOwner(name: String): Boolean =
        call(BUS_NAME, BUS_PATH, BUS_NAME, "NameHasOwner", "s", listOf(name)).single() as Boolean

    // --- Objects of the app ---

    /** Answers the calls made to [path] with [obj] (in place of the one there before). */
    fun export(path: String, obj: DBusObject) {
        ObjectPath(path)
        objects[path] = obj
    }

    fun unexport(path: String) {
        objects.remove(path)
    }

    /**
     * Calls [handler] for the signals that match [rule] (a match rule of D-Bus, which the bus uses
     * to send them), filtered here by [interfaceName] and [member].
     */
    fun onSignal(
        rule: String,
        interfaceName: String?,
        member: String?,
        handler: (DBusSignal) -> Unit,
    ) {
        signalHandlers += SignalHandler(interfaceName, member, handler)
        call(BUS_NAME, BUS_PATH, BUS_NAME, "AddMatch", "s", listOf(rule))
    }

    // --- Wire ---

    private fun nextSerial(): Int {
        while (true) {
            val serial = serials.incrementAndGet()
            if (serial != 0) return serial
        }
    }

    private fun send(message: DBusMessage) {
        if (closed.get()) throw IOException("D-Bus connection closed")
        val buffer = ByteBuffer.wrap(message.encode())
        synchronized(writeLock) {
            try {
                while (buffer.hasRemaining()) channel.write(buffer)
            } catch (e: IOException) {
                close()
                throw e
            }
        }
    }

    private fun readLoop() {
        try {
            while (!closed.get()) {
                val preamble = ByteBuffer.allocate(DBusMessage.PREAMBLE_BYTES)
                readFully(preamble)
                val rest = ByteBuffer.allocate(DBusMessage.remainingLength(preamble))
                readFully(rest)
                val bytes = ByteArray(preamble.capacity() + rest.capacity())
                preamble.array().copyInto(bytes)
                rest.array().copyInto(bytes, preamble.capacity())
                received(DBusMessage.decode(bytes))
            }
        } catch (e: IOException) {
            if (!closed.get()) AppLog.warning("Connexion D-Bus perdue", e)
        } finally {
            close()
        }
    }

    private fun readFully(buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) throw IOException("D-Bus connection closed")
        }
    }

    private fun received(message: DBusMessage) {
        when (message.type) {
            DBusMessageType.METHOD_RETURN,
            DBusMessageType.ERROR -> message.replySerial?.let { pending[it]?.complete(message) }
            DBusMessageType.METHOD_CALL -> dispatch { answer(message) }
            DBusMessageType.SIGNAL -> dispatch { deliver(message) }
        }
    }

    private fun dispatch(task: () -> Unit) {
        try {
            dispatcher.execute {
                try {
                    task()
                } catch (e: IOException) {
                    if (!closed.get()) AppLog.warning("Message D-Bus non traité", e)
                } catch (e: RuntimeException) {
                    AppLog.warning("Message D-Bus non traité", e)
                }
            }
        } catch (_: RejectedExecutionException) {
            // Closed meanwhile
        }
    }

    private fun answer(call: DBusMessage) {
        val path = call.path ?: return
        val member = call.member ?: return
        val reply =
            try {
                when {
                    call.interfaceName == PEER_INTERFACE && member == "Ping" -> DBusReply.EMPTY
                    else -> {
                        val obj =
                            objects[path]
                                ?: throw DBusException(
                                    "org.freedesktop.DBus.Error.UnknownObject",
                                    "No object at $path",
                                )
                        obj.handle(
                            DBusMethodCall(
                                path,
                                call.interfaceName,
                                member,
                                call.signature,
                                call.body,
                                call.sender,
                            )
                        )
                    }
                }
            } catch (e: DBusException) {
                if (call.noReplyExpected) return
                send(
                    DBusMessage(
                        DBusMessageType.ERROR,
                        nextSerial(),
                        errorName = e.errorName,
                        replySerial = call.serial,
                        destination = call.sender,
                        signature = "s",
                        body = listOf(e.message.orEmpty().substringAfter(": ")),
                    )
                )
                return
            }
        if (call.noReplyExpected) return
        send(
            DBusMessage(
                DBusMessageType.METHOD_RETURN,
                nextSerial(),
                replySerial = call.serial,
                destination = call.sender,
                signature = reply.signature,
                body = reply.values,
            )
        )
    }

    private fun deliver(signal: DBusMessage) {
        val received =
            DBusSignal(signal.path, signal.interfaceName, signal.member, signal.sender, signal.body)
        signalHandlers.forEach {
            if (
                (it.interfaceName == null || it.interfaceName == signal.interfaceName) &&
                    (it.member == null || it.member == signal.member)
            ) {
                it.handler(received)
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            channel.close()
        } catch (_: IOException) {
            // Already gone
        }
        dispatcher.shutdown()
        val lost = IOException("D-Bus connection closed")
        pending.values.forEach { it.completeExceptionally(lost) }
        onClosed?.invoke()
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10_000L
        const val BUS_NAME = "org.freedesktop.DBus"
        const val BUS_PATH = "/org/freedesktop/DBus"
        const val PROPERTIES_INTERFACE = "org.freedesktop.DBus.Properties"
        const val INTROSPECTABLE_INTERFACE = "org.freedesktop.DBus.Introspectable"
        const val PEER_INTERFACE = "org.freedesktop.DBus.Peer"
        private val NAME_FLAG_DO_NOT_QUEUE = 4u
        private val NAME_PRIMARY_OWNER = 1u
        private val NAME_ALREADY_OWNER = 4u
        private const val MAX_AUTH_LINE_BYTES = 1024

        /**
         * Connects to the session bus of the desktop (`DBUS_SESSION_BUS_ADDRESS`).
         *
         * @throws IOException if there is none, or it refuses this user
         */
        fun session(environment: Map<String, String> = System.getenv()): DBusConnection =
            connect(SessionBus.socketPath(environment) ?: throw IOException("No D-Bus session bus"))

        /** Connects to the bus listening on the Unix socket [socket]. */
        fun connect(
            socket: Path,
            uid: Int = Files.getAttribute(Path.of("/proc/self"), "unix:uid") as Int,
        ): DBusConnection {
            val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
            try {
                channel.connect(UnixDomainSocketAddress.of(socket))
                authenticate(channel, uid)
                return DBusConnection(channel).also { it.start() }
            } catch (e: IOException) {
                channel.close()
                throw e
            } catch (e: RuntimeException) {
                channel.close()
                throw IOException("D-Bus bus unusable: $socket", e)
            }
        }

        /** The first exchanges: who we are (the uid of the user, `EXTERNAL`), then the messages. */
        private fun authenticate(channel: SocketChannel, uid: Int) {
            val hexUid = uid.toString().toByteArray().joinToString("") { "%02x".format(it) }
            write(channel, byteArrayOf(0) + "AUTH EXTERNAL $hexUid\r\n".toByteArray())
            val answer = readLine(channel)
            if (!answer.startsWith("OK")) throw IOException("D-Bus authentication refused")
            write(channel, "BEGIN\r\n".toByteArray())
        }

        private fun write(channel: SocketChannel, bytes: ByteArray) {
            val buffer = ByteBuffer.wrap(bytes)
            while (buffer.hasRemaining()) channel.write(buffer)
        }

        private fun readLine(channel: SocketChannel): String {
            val line = ByteArrayOutputStream()
            val one = ByteBuffer.allocate(1)
            while (line.size() < MAX_AUTH_LINE_BYTES) {
                one.clear()
                try {
                    if (channel.read(one) < 0) throw IOException("D-Bus connection closed")
                } catch (e: ClosedChannelException) {
                    throw IOException("D-Bus connection closed", e)
                }
                if (one.position() == 0) continue
                val byte = one.get(0).toInt()
                if (byte == '\n'.code) return line.toString(Charsets.US_ASCII).trimEnd('\r')
                line.write(byte)
            }
            throw IOException("D-Bus authentication unreadable")
        }
    }
}
