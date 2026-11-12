package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.dumpJson
import com.klaver.notes.desktop.data.statusJson
import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ClosedChannelException
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Commands for the running app, sent by a second launch with `--control "<command>"`: how a script
 * (or a person without the window) answers a pairing, lists the devices, forgets one. They go
 * through a Unix socket of the data folder, which only the user of the session can open.
 *
 * ```
 * status                   the state of the synchronisation, in JSON
 * pairing open | close     takes requests for pairing, or stops taking them
 * pairing accept <code>    accepts the pairing going on, if its code is <code>
 * pairing reject           refuses it
 * forget <identity>        forgets a paired device
 * send <identity> <text>   sends a frame of text to a connected device (trials)
 * received                 the last frames of text received (trials), in JSON
 * data status              what the database holds, in a few numbers, in JSON
 * data dump                everything the database holds, notes included, in JSON (trials)
 * ```
 *
 * The answer is `ok` or `error: <reason>`, followed by the JSON asked for.
 */
class ControlSocket(
    private val dataDir: File,
    private val service: SyncService,
    /** What the app keeps (commands `data …`); `null` in the tests of the synchronisation alone. */
    private val storage: NotesStorage? = null,
) : AutoCloseable {
    private var channel: ServerSocketChannel? = null
    private var path: Path? = null

    /**
     * Starts answering.
     *
     * @throws IOException if another instance of the app already answers for this data folder
     */
    fun start() {
        val path = socketPath(dataDir)
        if (Files.exists(path)) {
            if (isAnswering(path)) {
                throw IOException("Another instance uses this data folder: ${dataDir.path}")
            }
            // Left by an instance that was killed
            Files.delete(path)
        }
        Files.createDirectories(path.parent)
        val channel = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
        channel.bind(UnixDomainSocketAddress.of(path))
        Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
        this.channel = channel
        this.path = path
        Thread({ acceptLoop(channel) }, "notes-control").apply {
            isDaemon = true
            start()
        }
    }

    private fun acceptLoop(server: ServerSocketChannel) {
        while (true) {
            val client =
                try {
                    server.accept()
                } catch (_: ClosedChannelException) {
                    return
                } catch (e: IOException) {
                    AppLog.warning("Commande non reçue", e)
                    return
                }
            try {
                client.use { serve(it) }
            } catch (e: IOException) {
                AppLog.warning("Commande interrompue", e)
            }
        }
    }

    private fun serve(client: SocketChannel) {
        val command = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: return
        val answer =
            try {
                execute(command.trim())
            } catch (e: IllegalArgumentException) {
                "error: ${e.message}"
            }
        client.write(ByteBuffer.wrap((answer + "\n").toByteArray(Charsets.UTF_8)))
    }

    internal fun execute(command: String): String {
        val words = command.split(Regex("\\s+"), limit = 3)
        fun ok(done: Boolean, otherwise: String) = if (done) "ok" else "error: $otherwise"
        return when (words[0]) {
            "ping" -> "ok"
            "status" -> "ok\n" + statusJson()
            "pairing" ->
                when (words.getOrNull(1)) {
                    "open" -> "ok".also { service.setPairingOpen(true) }
                    "close" -> "ok".also { service.setPairingOpen(false) }
                    "accept" -> {
                        val code = requireNotNull(words.getOrNull(2)) { "code missing" }
                        ok(service.acceptPairing(code), "no pairing with this code")
                    }
                    "reject" -> ok(service.rejectPairing(), "no pairing")
                    else ->
                        throw IllegalArgumentException("pairing open|close|accept <code>|reject")
                }
            "forget" -> {
                val id = requireNotNull(words.getOrNull(1)) { "identity missing" }
                ok(service.forget(id), "unknown device")
            }
            "send" -> {
                val id = requireNotNull(words.getOrNull(1)) { "identity missing" }
                val text = requireNotNull(words.getOrNull(2)) { "text missing" }
                val connection = service.connection(id) ?: return "error: device not connected"
                try {
                    connection.sendText(text)
                    "ok"
                } catch (e: IOException) {
                    "error: ${e.message}"
                }
            }
            "received" ->
                "ok\n" +
                    synchronized(service.receivedTexts) {
                        JsonArray(service.receivedTexts.map(::JsonPrimitive)).toString()
                    }
            "data" -> {
                val storage = storage ?: return "error: no database"
                when (words.getOrNull(1)) {
                    "status" -> "ok\n" + storage.statusJson()
                    "dump" -> "ok\n" + storage.dumpJson()
                    else -> throw IllegalArgumentException("data status|dump")
                }
            }
            else -> throw IllegalArgumentException("unknown command: ${words[0]}")
        }
    }

    private fun statusJson(): String {
        val state = service.state.value
        return buildJsonObject {
            put("name", state.deviceName)
            put("id", state.deviceId)
            put("port", state.port?.let(::JsonPrimitive) ?: JsonNull)
            put("error", state.error?.name?.let(::JsonPrimitive) ?: JsonNull)
            put("discoverable", state.discoverable)
            put("pairingOpen", state.pairingOpen)
            put(
                "pairing",
                state.pairing?.let {
                    buildJsonObject {
                        put("name", it.deviceName)
                        put("code", it.code)
                        put("waitingForPeer", it.waitingForPeer)
                    }
                } ?: JsonNull,
            )
            put("lastPairing", state.lastPairing?.name?.let(::JsonPrimitive) ?: JsonNull)
            put(
                "devices",
                JsonArray(
                    state.devices.map {
                        buildJsonObject {
                            put("id", it.id)
                            put("name", it.name)
                            put("kind", it.kind.name)
                            put("connected", it.connected)
                        }
                    }
                ),
            )
        }
            .toString()
    }

    override fun close() {
        try {
            channel?.close()
            path?.let(Files::deleteIfExists)
        } catch (_: IOException) {}
    }

    companion object {
        private const val SOCKET_NAME = "control.sock"

        /** The longest path the system takes for a Unix socket is 108 bytes. */
        private const val MAX_PATH_BYTES = 100
        private const val HASH_LENGTH = 16

        /**
         * `control.sock` in the data folder; when that path is too long for a socket, a file named
         * after the data folder in `$XDG_RUNTIME_DIR` (or the temporary folder).
         */
        fun socketPath(dataDir: File, environment: Map<String, String> = System.getenv()): Path {
            val inDataDir = File(dataDir.absoluteFile, SOCKET_NAME).toPath()
            if (inDataDir.toString().toByteArray().size <= MAX_PATH_BYTES) return inDataDir
            val hash =
                MessageDigest.getInstance("SHA-256")
                    .digest(dataDir.absolutePath.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                    .take(HASH_LENGTH)
            val runtimeDir =
                environment["XDG_RUNTIME_DIR"]?.takeIf { it.isNotBlank() }
                    ?: System.getProperty("java.io.tmpdir")
            return File(runtimeDir, "notes-desktop-$hash.sock").toPath()
        }

        private fun isAnswering(path: Path): Boolean =
            try {
                send(path, "ping").startsWith("ok")
            } catch (_: IOException) {
                false
            }

        /**
         * Sends [command] to the app that runs with [dataDir] and returns its answer.
         *
         * @throws IOException if no app runs with this data folder
         */
        fun send(dataDir: File, command: String): String = send(socketPath(dataDir), command)

        private fun send(path: Path, command: String): String =
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(path))
                channel.write(ByteBuffer.wrap((command + "\n").toByteArray(Charsets.UTF_8)))
                channel.shutdownOutput()
                Channels.newReader(channel, Charsets.UTF_8).readText().trim()
            }
    }
}
