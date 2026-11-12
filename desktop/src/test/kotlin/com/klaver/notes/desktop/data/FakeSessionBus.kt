package com.klaver.notes.desktop.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.ClosedChannelException
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A session bus for the tests, in this process: the authentication, `Hello`, and a wallet that
 * answers like the daemon of KDE Wallet (interface `org.kde.KWallet`), with its entries in memory.
 * Its reading and writing of the messages is written apart from the code tested.
 */
internal class FakeSessionBus(folder: File) : AutoCloseable {
    val socket: Path = File(folder, "bus").toPath()
    private val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)

    /** A call received: member and arguments. */
    data class Call(
        val destination: String,
        val path: String,
        val member: String,
        val arguments: List<Any>,
    )

    val calls = CopyOnWriteArrayList<Call>()

    /** The bytes of each message received, as they came. */
    val messages = CopyOnWriteArrayList<ByteArray>()

    /** The wallet: folder to entries. */
    val wallet = LinkedHashMap<String, LinkedHashMap<String, String>>()
    @Volatile var walletEnabled = true
    @Volatile var walletOpens = true
    @Volatile var walletService = "org.kde.kwalletd6"

    /** Milliseconds the wallet takes to answer `open` (the user types a password). */
    @Volatile var openDelayMillis = 0L
    @Volatile var writeResult = 0
    @Volatile var uidSeen: String? = null

    init {
        server.bind(UnixDomainSocketAddress.of(socket))
        Thread({ acceptLoop() }, "fake-bus").apply { isDaemon = true }.start()
    }

    fun connect(): SessionBus = SessionBus.connect(socket, uid = 1234)

    private fun acceptLoop() {
        while (true) {
            val client =
                try {
                    server.accept()
                } catch (_: ClosedChannelException) {
                    return
                } catch (_: IOException) {
                    return
                }
            Thread({ client.use { serve(it) } }, "fake-bus-client")
                .apply { isDaemon = true }
                .start()
        }
    }

    private fun serve(client: SocketChannel) {
        try {
            check(readBytes(client, 1)[0].toInt() == 0)
            val auth = readLine(client)
            check(auth.startsWith("AUTH EXTERNAL "))
            uidSeen =
                auth
                    .removePrefix("AUTH EXTERNAL ")
                    .chunked(2)
                    .map { it.toInt(16).toChar() }
                    .joinToString("")
            client.write(ByteBuffer.wrap("OK 0123456789abcdef0123456789abcdef\r\n".toByteArray()))
            check(readLine(client) == "BEGIN")
            while (true) {
                val message = readMessage(client) ?: return
                answer(client, message)
            }
        } catch (_: IOException) {
            // The client left
        }
    }

    private class Received(
        val serial: Int,
        val flags: Int,
        val fields: Map<Int, Any>,
        val arguments: List<Any>,
    )

    private fun readMessage(client: SocketChannel): Received? {
        val fixed =
            try {
                readBytes(client, 16)
            } catch (_: IOException) {
                return null
            }
        val head = ByteBuffer.wrap(fixed).order(ByteOrder.LITTLE_ENDIAN)
        check(head.get().toInt().toChar() == 'l')
        check(head.get().toInt() == 1) // a method call
        val flags = head.get().toInt()
        check(head.get().toInt() == 1)
        val bodyLength = head.int
        val serial = head.int
        val fieldsLength = head.int
        val padded = (fieldsLength + 7) / 8 * 8
        val fieldBytes = readBytes(client, padded)
        val bodyBytes = readBytes(client, bodyLength)
        messages.add(fixed + fieldBytes + bodyBytes)

        val fields = HashMap<Int, Any>()
        val reader = ByteBuffer.wrap(fieldBytes, 0, fieldsLength).order(ByteOrder.LITTLE_ENDIAN)
        while (reader.hasRemaining()) {
            reader.position((reader.position() + 7) / 8 * 8)
            val code = reader.get().toInt()
            check(reader.get().toInt() == 1)
            val type = reader.get().toInt().toChar()
            check(reader.get().toInt() == 0)
            fields[code] = if (type == 'g') readSignature(reader) else readString(reader)
        }
        val body = ByteBuffer.wrap(bodyBytes).order(ByteOrder.LITTLE_ENDIAN)
        val arguments =
            (fields[8] as String? ?: "").map { type ->
                when (type) {
                    's' -> readString(body)
                    'i' -> {
                        body.position((body.position() + 3) / 4 * 4)
                        body.int
                    }
                    'b' -> {
                        body.position((body.position() + 3) / 4 * 4)
                        body.int != 0
                    }
                    'x' -> {
                        body.position((body.position() + 7) / 8 * 8)
                        body.long
                    }
                    else -> error("type $type")
                }
            }
        check(!body.hasRemaining())
        return Received(serial, flags, fields, arguments)
    }

    private fun readString(buffer: ByteBuffer): String {
        buffer.position((buffer.position() + 3) / 4 * 4)
        val bytes = ByteArray(buffer.int)
        buffer.get(bytes)
        check(buffer.get().toInt() == 0)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readSignature(buffer: ByteBuffer): String {
        val bytes = ByteArray(buffer.get().toInt())
        buffer.get(bytes)
        check(buffer.get().toInt() == 0)
        return String(bytes, Charsets.US_ASCII)
    }

    private var replySerial = 100

    private fun answer(client: SocketChannel, message: Received) {
        val path = message.fields[1] as String
        val member = message.fields[3] as String
        val destination = message.fields[6] as String
        calls.add(Call(destination, path, member, message.arguments))
        if (destination == "org.freedesktop.DBus") {
            check(member == "Hello")
            reply(client, message.serial, 's', ":1.42")
            // What a bus sends by itself is skipped by the client
            signal(client)
            return
        }
        if (destination != walletService) {
            error(
                client,
                message.serial,
                "org.freedesktop.DBus.Error.ServiceUnknown",
                "No such service",
            )
            return
        }
        val arguments = message.arguments
        fun entries(): LinkedHashMap<String, String>? = wallet[arguments[1] as String]
        // Every call but these two ends with the name of the app
        if (member !in setOf("isEnabled", "localWallet")) check(arguments.last() == "Notes")
        when (member) {
            "isEnabled" -> reply(client, message.serial, 'b', walletEnabled)
            "localWallet" -> reply(client, message.serial, 's', "kdewallet")
            "open" -> {
                check(arguments[0] == "kdewallet" && arguments[1] == 0L)
                Thread.sleep(openDelayMillis)
                reply(client, message.serial, 'i', if (walletOpens) HANDLE else -1)
            }
            "hasFolder" -> reply(client, message.serial, 'b', entries() != null)
            "createFolder" -> {
                wallet.getOrPut(arguments[1] as String) { LinkedHashMap() }
                reply(client, message.serial, 'b', true)
            }
            "hasEntry" ->
                reply(client, message.serial, 'b', entries()?.containsKey(arguments[2]) == true)
            "readPassword" ->
                reply(client, message.serial, 's', entries()?.get(arguments[2]).orEmpty())
            "writePassword" -> {
                if (writeResult == 0) entries()!![arguments[2] as String] = arguments[3] as String
                reply(client, message.serial, 'i', writeResult)
            }
            "removeEntry" -> {
                entries()?.remove(arguments[2])
                reply(client, message.serial, 'i', 0)
            }
            // Never answered
            "sync" -> check(message.flags and 1 == 1)
            else ->
                error(client, message.serial, "org.freedesktop.DBus.Error.UnknownMethod", member)
        }
        if (member != "isEnabled" && member != "localWallet" && member != "open") {
            check(arguments[0] == HANDLE)
        }
    }

    private fun reply(client: SocketChannel, to: Int, type: Char, value: Any) =
        send(client, messageType = 2, to, errorName = null, type, value)

    private fun error(client: SocketChannel, to: Int, name: String, text: String) =
        send(client, messageType = 3, to, name, 's', text)

    private fun signal(client: SocketChannel) =
        send(client, messageType = 4, to = null, errorName = null, 's', ":1.42")

    private fun send(
        client: SocketChannel,
        messageType: Int,
        to: Int?,
        errorName: String?,
        type: Char,
        value: Any,
    ) {
        val body = Bytes()
        when (type) {
            's' -> body.string(value as String)
            'i' -> body.int(value as Int)
            'b' -> body.int(if (value as Boolean) 1 else 0)
        }
        val fields = Bytes()
        // In another order than the client writes them, and with a sender it has to skip
        fields.pad(8).byte(8).byte(1).byte('g'.code).byte(0).byte(1).byte(type.code).byte(0)
        fields.pad(8).byte(7).byte(1).byte('s'.code).byte(0).string("org.freedesktop.DBus")
        if (to != null) fields.pad(8).byte(5).byte(1).byte('u'.code).byte(0).int(to)
        if (errorName != null)
            fields.pad(8).byte(4).byte(1).byte('s'.code).byte(0).string(errorName)
        val message = Bytes()
        message.byte('l'.code).byte(messageType).byte(0).byte(1)
        message.int(body.size).int(++replySerial).int(fields.size)
        message.raw(fields.toByteArray()).pad(8).raw(body.toByteArray())
        client.write(ByteBuffer.wrap(message.toByteArray()))
    }

    private class Bytes {
        private val out = ByteArrayOutputStream()
        val size: Int
            get() = out.size()

        fun toByteArray(): ByteArray = out.toByteArray()

        fun byte(value: Int) = apply { out.write(value) }

        fun raw(bytes: ByteArray) = apply { out.write(bytes) }

        fun pad(alignment: Int) = apply { while (out.size() % alignment != 0) out.write(0) }

        fun int(value: Int) = apply {
            pad(4)
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
        }

        fun string(value: String) = apply {
            val bytes = value.toByteArray()
            int(bytes.size)
            out.write(bytes)
            out.write(0)
        }
    }

    private fun readBytes(client: SocketChannel, count: Int): ByteArray {
        val buffer = ByteBuffer.allocate(count)
        while (buffer.hasRemaining()) if (client.read(buffer) < 0) throw IOException("closed")
        return buffer.array()
    }

    private fun readLine(client: SocketChannel): String {
        val line = StringBuilder()
        while (true) {
            val char = readBytes(client, 1)[0].toInt().toChar()
            if (char == '\n') return line.toString().trimEnd('\r')
            line.append(char)
        }
    }

    override fun close() {
        server.close()
        socket.toFile().delete()
    }

    companion object {
        const val HANDLE = 7
    }
}
