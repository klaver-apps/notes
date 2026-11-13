package com.klaver.notes.shared.transport

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicReference

/**
 * The end that listens (the computer): waits for the other devices on a TCP port, takes the
 * requests for pairing while [pairingOpen] is set, and opens a channel for the paired devices only.
 * A device that was forgotten ([PairedDeviceStore.remove]) loses its channel at once and can't open
 * another one.
 *
 * @param port the port to listen on; 0 to let the system choose one ([port] tells which)
 */
class SyncServer(
    private val local: LocalDevice,
    private val devices: PairedDeviceStore,
    private val listener: Listener,
    port: Int = SyncTransport.PORT,
    private val bindAddress: InetAddress? = null,
    private val timings: TransportTimings = TransportTimings(),
) {
    /** What happens on the server. Each call comes from a thread of the channel concerned. */
    interface Listener {
        /**
         * A device asks to be paired and the codes are ready: show [session] to the user
         * ([PairingSession.code], [PairingSession.accept], [PairingSession.reject]).
         */
        fun onPairingRequest(session: PairingSession)

        /**
         * A paired device has opened a channel. The thread is the listener's to use for as long as
         * it wants (a whole session of synchronisation); the channel stays open when it returns.
         */
        fun onConnected(connection: SyncConnection)

        /**
         * The channel is over: [error] is `null` if it was closed on purpose by either end, the
         * reason if it was lost.
         */
        fun onDisconnected(connection: SyncConnection, error: IOException?) = Unit

        /** A device was turned away: an unknown device, a pairing while it is closed… */
        fun onRefused(address: String, name: String?, refusal: Refusal) = Unit

        /** A channel failed before it was open (not a device of Notes, cut, wrong version…). */
        fun onFailed(address: String, error: IOException) = Unit
    }

    private val requestedPort = port
    private val serverSocket = AtomicReference<ServerSocket?>()
    private val open = CopyOnWriteArrayList<SyncConnection>()
    private val pairing = AtomicReference<PairingSession?>()

    /**
     * Set by [stop], before anything is closed: a device that was being served then (the thread
     * that waits for the devices can still be handed a connection once the socket is closed) gets
     * no channel and no pairing.
     */
    @Volatile private var stopped = false

    /** Channels being opened, not yet known to come from a paired device: a few at a time. */
    private val pending = Semaphore(MAX_PENDING)
    private val storeListener: (List<PairedDevice>) -> Unit = { paired ->
        val ids = paired.mapTo(HashSet()) { it.id }
        open.filter { it.peer.id !in ids }.forEach { it.unpairAndClose() }
    }

    /**
     * Whether requests for pairing are taken: only while the user is on the screen of the devices,
     * so that nobody on the network can make questions pop up. Closing it leaves a pairing that is
     * going on to its end.
     */
    @Volatile var pairingOpen: Boolean = false

    /** The port listened on, once started. */
    val port: Int
        get() = serverSocket.get()?.localPort ?: requestedPort

    val isRunning: Boolean
        get() = serverSocket.get()?.isClosed == false

    /** The channels open now. */
    val connections: List<SyncConnection>
        get() = open.toList()

    /** The pairing waiting for the users, if any. */
    val pairingSession: PairingSession?
        get() = pairing.get()

    /**
     * Starts listening.
     *
     * @throws IOException if the port can't be taken (another instance of the app?)
     */
    fun start() {
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(bindAddress, requestedPort))
        check(serverSocket.compareAndSet(null, socket)) { "Already started" }
        devices.addListener(storeListener)
        daemon("notes-sync-accept") { acceptLoop(socket) }
    }

    /** Stops listening and closes every channel. */
    fun stop() {
        stopped = true
        devices.removeListener(storeListener)
        try {
            serverSocket.get()?.close()
        } catch (_: IOException) {}
        pairing.get()?.reject()
        open.forEach { it.close() }
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val socket =
                try {
                    server.accept()
                } catch (_: IOException) {
                    // Closed by stop(), or a failed accept: try again unless stopped
                    if (!server.isClosed) Thread.sleep(ACCEPT_RETRY_MILLIS)
                    continue
                }
            if (stopped) {
                // Handed over by the system after the socket was closed
                socket.closeQuietly()
                break
            }
            if (!pending.tryAcquire()) {
                socket.closeQuietly()
                continue
            }
            daemon("notes-sync-open") {
                var released = false
                val release = {
                    if (!released) {
                        released = true
                        pending.release()
                    }
                }
                try {
                    serve(socket, release)
                } catch (e: IOException) {
                    socket.closeQuietly()
                    listener.onFailed(socket.describe(), e)
                } finally {
                    release()
                }
            }
        }
    }

    private fun serve(socket: Socket, authenticated: () -> Unit) {
        socket.soTimeout = timings.handshakeMillis
        socket.tcpNoDelay = true
        val (tls, peerKey) = TlsChannel.handshake(socket, local.identity, null, server = true)
        val channel = ControlChannel(socket, tls, peerKey)
        val hello = channel.expect<Hello>()
        val peer = PeerDevice(deviceIdOf(peerKey), cleanDeviceName(hello.name), hello.kind, peerKey)
        val version = SyncTransport.agreeOnVersion(hello.version, hello.oldest)
        val purpose = hello.purposeOrNull()
        // Stopped while the device was being served: cut, as a server that is gone
        if (stopped) return channel.abort()

        fun refuse(refusal: Refusal) {
            channel.send(hello(refused = refusal))
            channel.closeAfterDelivery(timings.closeMillis)
            listener.onRefused(socket.describe(), peer.name, refusal)
        }
        when {
            version == null -> refuse(Refusal.VERSION)
            // The list of the devices can't be read now: nobody is known, which doesn't mean that
            // the device was forgotten. It must not be told so (it would forget this one)
            purpose != ChannelPurpose.PAIR && purpose != null && !devices.canBeRead() ->
                refuse(Refusal.UNAVAILABLE)
            purpose == ChannelPurpose.CONNECT -> {
                val known = devices.get(peer.id)?.takeIf { it.hasKey(peerKey) }
                if (known == null) return refuse(Refusal.UNPAIRED)
                channel.send(hello())
                authenticated()
                connected(channel, peer, version, known)
            }
            purpose == ChannelPurpose.FORGET -> {
                val known = devices.get(peer.id)?.takeIf { it.hasKey(peerKey) }
                // Forgotten already: that is what it wanted
                if (known == null) return refuse(Refusal.UNPAIRED)
                try {
                    // (its channel, if one is open, is closed by the listener of the devices)
                    devices.remove(peer.id)
                } catch (_: IOException) {
                    // The list can't be written: the device is still in it, and is told so
                    return refuse(Refusal.UNAVAILABLE)
                }
                channel.send(hello())
                channel.closeAfterDelivery(timings.closeMillis)
            }
            purpose == ChannelPurpose.PAIR -> {
                if (!pairingOpen) return refuse(Refusal.PAIRING_CLOSED)
                if (pairing.get() != null) return refuse(Refusal.BUSY)
                channel.send(hello())
                pair(channel, peer)
            }
            else -> refuse(Refusal.OTHER)
        }
    }

    private fun connected(
        channel: ControlChannel,
        peer: PeerDevice,
        version: Int,
        known: PairedDevice,
    ) {
        if (known.name != peer.name || known.kind != peer.kind) {
            try {
                // (never brought back if it was forgotten meanwhile)
                devices.update(peer.id) { it.copy(name = peer.name, kind = peer.kind) }
            } catch (_: IOException) {
                // The name is only for the screens
            }
        }
        val connection =
            SyncConnection(channel, peer, version, timings) {
                // The other device has forgotten this one
                try {
                    devices.remove(peer.id)
                } catch (_: IOException) {}
            }
        // One channel for each device: a new one means the device lost the old one
        open.filter { it.peer.id == peer.id }.forEach { it.close() }
        open += connection
        connection.onClose { error ->
            open -= connection
            listener.onDisconnected(connection, error)
        }
        connection.start()
        // Forgotten while the channel was being opened
        if (devices.get(peer.id) == null) {
            connection.unpairAndClose()
            return
        }
        // Stopped while the channel was being opened: stop() closes the channels it finds open,
        // this one was added before the question is asked, so one of the two closes it
        if (stopped) return connection.close()
        listener.onConnected(connection)
    }

    private fun pair(channel: ControlChannel, peer: PeerDevice) {
        val commitment = channel.expect<PairCommit>().commitment.fromBase64()
        val ownNonce = ByteArray(PairingCode.NONCE_BYTES).also(SecureRandom()::nextBytes)
        channel.send(PairNonce(ownNonce.toBase64()))
        val peerNonce = channel.expect<PairReveal>().nonce.fromBase64()
        val expected = PairingCode.commitment(peerNonce, peer.publicKey, local.identity.publicKey)
        if (!MessageDigest.isEqual(expected, commitment)) {
            throw ProtocolException("The pairing was tampered with")
        }
        val code = PairingCode.code(peer.publicKey, local.identity.publicKey, peerNonce, ownNonce)
        val session =
            PairingSession(channel, peer, code, devices, timings) {
                PairedDevice.of(peer.publicKey, peer.name, peer.kind)
            }
        // Two requests at the very same time: the first one stays
        if (!pairing.compareAndSet(null, session)) return channel.abort()
        session.onResult { pairing.compareAndSet(session, null) }
        if (stopped) {
            // stop() refuses the pairing it finds; this one came after it looked
            pairing.compareAndSet(session, null)
            return channel.abort()
        }
        session.start()
        listener.onPairingRequest(session)
    }

    private fun hello(refused: Refusal? = null) =
        Hello(
            version = SyncTransport.VERSION,
            oldest = SyncTransport.OLDEST_VERSION,
            name = local.name,
            kind = local.kind,
            refused = refused?.name,
        )

    private companion object {
        const val MAX_PENDING = 8
        const val ACCEPT_RETRY_MILLIS = 200L
    }
}

/** The longest name of a device kept and shown. */
internal const val MAX_NAME = 80

/**
 * The name a device gives for itself, made safe to show and to log: it comes from the network,
 * sometimes before the device is known. One line, no control character, [MAX_NAME] characters at
 * most, never empty.
 */
internal fun cleanDeviceName(name: String): String =
    name
        .map { if (it.isISOControl()) ' ' else it }
        .joinToString("")
        .trim()
        .take(MAX_NAME)
        .ifEmpty { UNNAMED_DEVICE }

private const val UNNAMED_DEVICE = "?"

internal fun Socket.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {}
}

internal fun Socket.describe(): String = inetAddress?.hostAddress ?: "?"

internal fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

internal fun String.fromBase64(): ByteArray =
    try {
        Base64.getDecoder().decode(this)
    } catch (e: IllegalArgumentException) {
        throw ProtocolException("Unreadable message of the transport", e)
    }
