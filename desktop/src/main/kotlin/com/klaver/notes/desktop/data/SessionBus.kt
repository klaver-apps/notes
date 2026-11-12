package com.klaver.notes.desktop.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.URLDecoder
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path

/**
 * A call refused by the service it was made to (a D-Bus error), as opposed to a bus unreachable.
 */
class BusCallException(val errorName: String, message: String) : IOException("$errorName: $message")

/**
 * A connection to the D-Bus session bus of the desktop, with the little of the protocol the app
 * needs: calling a method whose arguments and results are strings, integers and booleans, and
 * waiting for its answer. It is what lets the app talk to the wallet of the desktop without the
 * secret ever being an argument of a command line (which the other users of the computer can read)
 * and without a library.
 *
 * Wire format: https://dbus.freedesktop.org/doc/dbus-specification.html (authentication `EXTERNAL`
 * with the uid of the user, little-endian messages). Signals and anything else received meanwhile
 * are skipped. Not thread-safe: one call at a time.
 */
internal class SessionBus private constructor(private val channel: SocketChannel) : AutoCloseable {
    private val selector: Selector = Selector.open()
    private var serial = 0

    init {
        channel.configureBlocking(false)
        channel.register(selector, SelectionKey.OP_READ)
    }

    /**
     * Calls [member] of [interfaceName] on the object [path] of the service [destination].
     *
     * @param signature the D-Bus types of [arguments], one character each: `s` (String), `i` (Int),
     *   `x` (Long), `b` (Boolean)
     * @param timeoutMillis how long the answer is waited for; long for a call during which the
     *   service may ask the user something
     * @param expectReply `false` for a method that never answers
     * @return the values of the answer, of the same Kotlin types
     * @throws BusCallException if the service answers with an error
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
        expectReply: Boolean = true,
    ): List<Any> {
        require(signature.length == arguments.size)
        val body = Marshaller()
        signature.forEachIndexed { index, type -> body.write(type, arguments[index]) }
        val mySerial = ++serial
        val fields = Marshaller()
        fields.field(FIELD_PATH, 'o', path)
        fields.field(FIELD_INTERFACE, 's', interfaceName)
        fields.field(FIELD_MEMBER, 's', member)
        fields.field(FIELD_DESTINATION, 's', destination)
        if (signature.isNotEmpty()) fields.field(FIELD_SIGNATURE, 'g', signature)
        val message = Marshaller()
        message.byte('l'.code)
        message.byte(TYPE_METHOD_CALL)
        message.byte(if (expectReply) 0 else FLAG_NO_REPLY_EXPECTED)
        message.byte(PROTOCOL_VERSION)
        message.uint32(body.size)
        message.uint32(mySerial)
        message.uint32(fields.size)
        message.bytes(fields.toByteArray())
        message.align(HEADER_ALIGNMENT)
        message.bytes(body.toByteArray())
        val deadline = System.nanoTime() + timeoutMillis * NANOS_PER_MILLI
        writeFully(ByteBuffer.wrap(message.toByteArray()), deadline)
        if (!expectReply) return emptyList()
        while (true) {
            val reply = readMessage(deadline)
            if (reply.replySerial != mySerial) continue
            when (reply.type) {
                TYPE_METHOD_RETURN -> return reply.values()
                TYPE_ERROR ->
                    throw BusCallException(
                        reply.errorName ?: "error",
                        reply.values().firstOrNull()?.toString().orEmpty(),
                    )
            }
        }
    }

    private class Message(
        val type: Int,
        val replySerial: Int?,
        val errorName: String?,
        val signature: String,
        val body: ByteBuffer,
    ) {
        fun values(): List<Any> {
            val reader = Unmarshaller(body)
            return signature.map { reader.read(it) }
        }
    }

    private fun readMessage(deadline: Long): Message {
        val fixed = ByteBuffer.allocate(FIXED_HEADER_BYTES)
        readFully(fixed, deadline)
        fixed.flip()
        val order =
            when (fixed.get().toInt().toChar()) {
                'l' -> ByteOrder.LITTLE_ENDIAN
                'B' -> ByteOrder.BIG_ENDIAN
                else -> throw IOException("Not a D-Bus message")
            }
        fixed.order(order)
        val type = fixed.get().toInt()
        fixed.get() // flags
        fixed.get() // version
        val bodyLength = fixed.int
        fixed.int // serial
        val fieldsLength = fixed.int
        if (bodyLength !in 0..MAX_MESSAGE_BYTES || fieldsLength !in 0..MAX_MESSAGE_BYTES) {
            throw IOException("D-Bus message too long")
        }
        val fields = ByteBuffer.allocate(fieldsLength + padding(fieldsLength, HEADER_ALIGNMENT))
        readFully(fields, deadline)
        fields.flip().limit(fieldsLength)
        fields.order(order)
        val body = ByteBuffer.allocate(bodyLength)
        readFully(body, deadline)
        body.flip()
        body.order(order)

        var replySerial: Int? = null
        var errorName: String? = null
        var signature = ""
        // The fields start at the offset 16 of the message: aligned the same as from 0
        val reader = Unmarshaller(fields)
        while (fields.hasRemaining()) {
            reader.align(HEADER_ALIGNMENT)
            if (!fields.hasRemaining()) break
            val code = reader.read('y') as Int
            val valueSignature = reader.read('g') as String
            if (valueSignature.length != 1) throw IOException("D-Bus header field unreadable")
            val value = reader.read(valueSignature[0])
            when (code) {
                FIELD_REPLY_SERIAL -> replySerial = (value as Long).toInt()
                FIELD_ERROR_NAME -> errorName = value as String
                FIELD_SIGNATURE -> signature = value as String
            }
        }
        return Message(type, replySerial, errorName, signature, body)
    }

    private fun readFully(buffer: ByteBuffer, deadline: Long) {
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer)
            if (read < 0) throw IOException("D-Bus connection closed")
            if (read == 0) {
                val left = (deadline - System.nanoTime()) / NANOS_PER_MILLI
                if (left <= 0) throw IOException("No answer from the D-Bus service in time")
                selector.select(left)
                selector.selectedKeys().clear()
            }
        }
    }

    private fun writeFully(buffer: ByteBuffer, deadline: Long) {
        while (buffer.hasRemaining()) {
            if (channel.write(buffer) == 0) {
                if (System.nanoTime() > deadline) throw IOException("D-Bus connection stuck")
                Thread.sleep(WRITE_RETRY_MILLIS)
            }
        }
    }

    /** The first exchanges of a connection: who we are, then the name the bus gives us. */
    private fun handshake(uid: Int) {
        val deadline = System.nanoTime() + DEFAULT_TIMEOUT_MILLIS * NANOS_PER_MILLI
        val hexUid = uid.toString().toByteArray().joinToString("") { "%02x".format(it) }
        writeFully(ByteBuffer.wrap(byteArrayOf(0)), deadline)
        writeFully(ByteBuffer.wrap("AUTH EXTERNAL $hexUid\r\n".toByteArray()), deadline)
        val answer = readLine(deadline)
        if (!answer.startsWith("OK")) throw IOException("D-Bus authentication refused")
        writeFully(ByteBuffer.wrap("BEGIN\r\n".toByteArray()), deadline)
        call(BUS_NAME, BUS_PATH, BUS_NAME, "Hello")
    }

    private fun readLine(deadline: Long): String {
        val line = ByteArrayOutputStream()
        val one = ByteBuffer.allocate(1)
        while (line.size() < MAX_AUTH_LINE_BYTES) {
            one.clear()
            readFully(one, deadline)
            val byte = one.get(0).toInt()
            if (byte == '\n'.code) return line.toString(Charsets.US_ASCII).trimEnd('\r')
            line.write(byte)
        }
        throw IOException("D-Bus authentication unreadable")
    }

    override fun close() {
        try {
            selector.close()
        } finally {
            channel.close()
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10_000L
        private const val BUS_NAME = "org.freedesktop.DBus"
        private const val BUS_PATH = "/org/freedesktop/DBus"
        private const val ADDRESS_ENV = "DBUS_SESSION_BUS_ADDRESS"
        private const val RUNTIME_DIR_ENV = "XDG_RUNTIME_DIR"

        private const val TYPE_METHOD_CALL = 1
        private const val TYPE_METHOD_RETURN = 2
        private const val TYPE_ERROR = 3
        private const val FLAG_NO_REPLY_EXPECTED = 1
        private const val PROTOCOL_VERSION = 1
        private const val FIELD_PATH = 1
        private const val FIELD_INTERFACE = 2
        private const val FIELD_MEMBER = 3
        private const val FIELD_ERROR_NAME = 4
        private const val FIELD_REPLY_SERIAL = 5
        private const val FIELD_DESTINATION = 6
        private const val FIELD_SIGNATURE = 8
        private const val FIXED_HEADER_BYTES = 16
        private const val HEADER_ALIGNMENT = 8
        private const val MAX_MESSAGE_BYTES = 16 * 1024 * 1024
        private const val MAX_AUTH_LINE_BYTES = 1024
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val WRITE_RETRY_MILLIS = 5L

        /**
         * The socket of the session bus: `unix:path=` of `DBUS_SESSION_BUS_ADDRESS`, else
         * `$XDG_RUNTIME_DIR/bus`; `null` if there is none (no session, or a kind of address this
         * code doesn't speak).
         */
        fun socketPath(environment: Map<String, String> = System.getenv()): Path? {
            val fromAddress =
                environment[ADDRESS_ENV].orEmpty().split(';').firstNotNullOfOrNull { address ->
                    if (!address.startsWith("unix:")) return@firstNotNullOfOrNull null
                    address
                        .removePrefix("unix:")
                        .split(',')
                        .firstOrNull { it.startsWith("path=") }
                        ?.removePrefix("path=")
                        // Escaped like a URL, where "+" is itself
                        ?.let { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8) }
                }
            val path =
                fromAddress
                    ?: environment[RUNTIME_DIR_ENV]?.takeIf { it.isNotBlank() }?.let { "$it/bus" }
                    ?: return null
            return Path.of(path).takeIf { Files.exists(it) }
        }

        /** @throws IOException if there is no session bus, or it refuses this user */
        fun connect(
            socket: Path? = socketPath(),
            uid: Int = Files.getAttribute(Path.of("/proc/self"), "unix:uid") as Int,
        ): SessionBus {
            if (socket == null) throw IOException("No D-Bus session bus")
            val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
            try {
                channel.connect(UnixDomainSocketAddress.of(socket))
                return SessionBus(channel).also { it.handshake(uid) }
            } catch (e: IOException) {
                channel.close()
                throw e
            } catch (e: RuntimeException) {
                channel.close()
                throw IOException("D-Bus session bus unusable: $socket", e)
            }
        }

        private fun padding(position: Int, alignment: Int): Int =
            (alignment - position % alignment) % alignment
    }

    /** Writes values in the D-Bus wire format, little-endian. */
    private class Marshaller {
        private val out = ByteArrayOutputStream()
        val size: Int
            get() = out.size()

        fun toByteArray(): ByteArray = out.toByteArray()

        fun byte(value: Int) = out.write(value)

        fun bytes(value: ByteArray) = out.write(value)

        fun align(alignment: Int) {
            repeat(padding(out.size(), alignment)) { out.write(0) }
        }

        fun uint32(value: Int) {
            align(INT_BYTES)
            out.write(
                ByteBuffer.allocate(INT_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
            )
        }

        fun write(type: Char, value: Any) {
            when (type) {
                's',
                'o' -> {
                    val text = (value as String).toByteArray()
                    require(0.toByte() !in text) { "No NUL in a D-Bus string" }
                    uint32(text.size)
                    out.write(text)
                    out.write(0)
                }
                'g' -> {
                    val text = (value as String).toByteArray()
                    out.write(text.size)
                    out.write(text)
                    out.write(0)
                }
                'i' -> uint32(value as Int)
                'b' -> uint32(if (value as Boolean) 1 else 0)
                'x' -> {
                    align(LONG_BYTES)
                    out.write(
                        ByteBuffer.allocate(LONG_BYTES)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .putLong(value as Long)
                            .array()
                    )
                }
                else -> throw IllegalArgumentException("D-Bus type not written: $type")
            }
        }

        /** A field of the header: a struct of its code and of its value as a variant. */
        fun field(code: Int, type: Char, value: String) {
            align(HEADER_ALIGNMENT)
            out.write(code)
            write('g', type.toString())
            write(type, value)
        }
    }

    /**
     * Reads values of basic D-Bus types from [buffer] (its byte order is the one of the message).
     */
    private class Unmarshaller(private val buffer: ByteBuffer) {
        fun align(alignment: Int) {
            val skip = padding(buffer.position(), alignment)
            if (skip > buffer.remaining()) throw IOException("D-Bus message cut short")
            buffer.position(buffer.position() + skip)
        }

        fun read(type: Char): Any =
            try {
                when (type) {
                    'y' -> buffer.get().toInt() and BYTE_MASK
                    'b' -> {
                        align(INT_BYTES)
                        buffer.int != 0
                    }
                    'i' -> {
                        align(INT_BYTES)
                        buffer.int
                    }
                    'u' -> {
                        align(INT_BYTES)
                        buffer.int.toLong() and UINT_MASK
                    }
                    'x',
                    't' -> {
                        align(LONG_BYTES)
                        buffer.long
                    }
                    's',
                    'o' -> {
                        align(INT_BYTES)
                        text(buffer.int)
                    }
                    'g' -> text(buffer.get().toInt() and BYTE_MASK)
                    else -> throw IOException("D-Bus type not read: $type")
                }
            } catch (e: java.nio.BufferUnderflowException) {
                throw IOException("D-Bus message cut short", e)
            }

        private fun text(length: Int): String {
            if (length < 0 || length + 1 > buffer.remaining()) {
                throw IOException("D-Bus message cut short")
            }
            val bytes = ByteArray(length)
            buffer.get(bytes)
            buffer.get() // NUL
            return String(bytes, Charsets.UTF_8)
        }
    }
}

private const val INT_BYTES = 4
private const val LONG_BYTES = 8
private const val BYTE_MASK = 0xFF
private const val UINT_MASK = 0xFFFFFFFFL
