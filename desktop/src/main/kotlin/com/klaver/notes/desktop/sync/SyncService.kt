package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.FilePairedDeviceStore
import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.IdentityStore
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.PairedDeviceStore
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Pkcs12IdentityStore
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.shared.transport.SyncConnection
import com.klaver.notes.shared.transport.SyncServer
import com.klaver.notes.shared.transport.SyncTransport
import java.io.File
import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * How the app takes part in the synchronisation on the network.
 *
 * @property port the TCP port to listen on; 0 lets the system choose one (tests)
 * @property discovery whether the computer announces itself on the local network (mDNS)
 */
data class SyncOptions(val port: Int = SyncTransport.PORT, val discovery: Boolean = true)

/** A paired device, for the screen. */
data class DeviceRow(
    val id: String,
    val name: String,
    val kind: DeviceKind,
    val connected: Boolean,
)

/** A device asks to be paired: the code to compare, and whether this side has answered. */
data class PairingRequest(val deviceName: String, val code: String, val waitingForPeer: Boolean)

/** What the screens show of the synchronisation. */
data class SyncState(
    val deviceName: String = "",
    val deviceId: String = "",
    /** The port listened on, or `null` when the app doesn't listen ([error] tells why). */
    val port: Int? = null,
    val error: SyncError? = null,
    val discoverable: Boolean = false,
    val pairingOpen: Boolean = false,
    val pairing: PairingRequest? = null,
    /** How the last pairing ended, until the next one starts or the screen is left. */
    val lastPairing: PairingSession.Result? = null,
    val devices: List<DeviceRow> = emptyList(),
)

enum class SyncError {
    /** The port is taken: probably another instance of the app. */
    PORT_UNAVAILABLE,

    /** The identity of this computer can't be read nor created. */
    IDENTITY_UNAVAILABLE,
}

/**
 * The network side of the app, with or without a window: the identity of this computer and the
 * devices paired with it (folder `sync` of the data folder), the server that waits for them
 * ([SyncServer]), the announcement on the local network ([MdnsResponder]), and what the screens
 * show of all that ([state]).
 */
class SyncService(
    private val dataDir: File,
    private val options: SyncOptions = SyncOptions(),
    /**
     * Where the key of this computer is kept: by default the file `sync/identity.p12` protected by
     * its rights only; the app gives the same file closed by the key of its data
     * (`NotesStorage.identityStore`).
     */
    private val identityStore: IdentityStore =
        Pkcs12IdentityStore(File(File(dataDir, SYNC_DIR), IDENTITY_FILE)),
) : AutoCloseable {
    private val syncDir = File(dataDir, SYNC_DIR)
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private var devices: PairedDeviceStore? = null
    private var server: SyncServer? = null
    private var responder: MdnsResponder? = null

    /**
     * What is done with the channel of a paired device, on a thread of its own. The synchronisation
     * (sous-étape 07) takes this place; until then the channel is only proved to work
     * ([EchoHandler]).
     */
    @Volatile var connectionHandler: (SyncConnection) -> Unit = EchoHandler(this)::handle

    /** The last frames of text received by [EchoHandler], for the trials. */
    internal val receivedTexts = ArrayDeque<String>()

    private val serverListener =
        object : SyncServer.Listener {
            override fun onPairingRequest(session: PairingSession) {
                AppLog.info("Demande d'appairage de « ${session.peer.name} » (${session.peer.id})")
                publish { it.copy(lastPairing = null) }
                session.onResult { result ->
                    AppLog.info("Appairage avec « ${session.peer.name} » : $result")
                    publish { it.copy(lastPairing = result) }
                }
            }

            override fun onConnected(connection: SyncConnection) {
                AppLog.info(
                    "Canal ouvert avec « ${connection.peer.name} » (${connection.peer.id}), " +
                        "protocole ${connection.version}"
                )
                publish()
                connectionHandler(connection)
            }

            override fun onDisconnected(connection: SyncConnection, error: IOException?) {
                AppLog.info(
                    "Canal fermé avec « ${connection.peer.name} »" +
                        (error?.let { " : ${it.message}" } ?: "")
                )
                publish()
            }

            override fun onRefused(address: String, name: String?, refusal: Refusal) {
                AppLog.info("Appareil refusé ($refusal) : « ${name.orEmpty()} », $address")
            }

            override fun onFailed(address: String, error: IOException) {
                AppLog.info("Connexion entrante abandonnée ($address) : ${error.message}")
            }
        }

    /** Starts listening and announcing. A failure is told by [SyncState.error], never thrown. */
    fun start() {
        val name = localDeviceName()
        val identity =
            try {
                identityStore.loadOrCreate()
            } catch (e: IOException) {
                AppLog.error("Identité de l'appareil inutilisable", e)
                _state.update { it.copy(deviceName = name, error = SyncError.IDENTITY_UNAVAILABLE) }
                return
            }
        val local = LocalDevice(identity, name, DeviceKind.DESKTOP)
        val devices = FilePairedDeviceStore(File(syncDir, DEVICES_FILE))
        this.devices = devices
        devices.addListener { publish() }
        _state.update { it.copy(deviceName = name, deviceId = local.id) }
        val server = SyncServer(local, devices, serverListener, options.port)
        try {
            server.start()
        } catch (e: IOException) {
            AppLog.error("Écoute impossible sur le port ${options.port}", e)
            publish { it.copy(error = SyncError.PORT_UNAVAILABLE) }
            return
        }
        this.server = server
        AppLog.info("Synchro : écoute sur le port ${server.port}, appareil « $name » (${local.id})")
        if (options.discovery) {
            try {
                responder =
                    MdnsResponder(ServiceAdvert(local.id, name, DeviceKind.DESKTOP), server.port)
                        .also { it.start() }
            } catch (e: IOException) {
                // The phone can still be given the address by hand
                AppLog.warning("Annonce sur le réseau local impossible (mDNS)", e)
                responder = null
            }
        }
        publish()
    }

    /** Requests for pairing are taken only while the screen of the devices is open. */
    fun setPairingOpen(open: Boolean) {
        val server = server ?: return
        if (server.pairingOpen == open) return
        server.pairingOpen = open
        AppLog.info(if (open) "Appairage ouvert" else "Appairage fermé")
        publish { if (open) it else it.copy(lastPairing = null) }
    }

    /**
     * The user says the code is the same on both devices.
     *
     * @param code when given (scripts), must be the code of the pairing going on
     * @return whether a pairing was waiting for this answer
     */
    fun acceptPairing(code: String? = null): Boolean {
        val session = server?.pairingSession ?: return false
        if (code != null && code != session.code) return false
        session.accept()
        publish()
        return true
    }

    fun rejectPairing(): Boolean {
        val session = server?.pairingSession ?: return false
        session.reject()
        publish()
        return true
    }

    /** Forgets a paired device: its channel is closed, it can't open another one. */
    fun forget(id: String): Boolean {
        val devices = devices ?: return false
        val device = devices.get(id) ?: return false
        return try {
            devices.remove(id).also { AppLog.info("Appareil oublié : « ${device.name} » ($id)") }
        } catch (e: IOException) {
            AppLog.error("Appareil non oublié : la liste n'a pas pu être écrite", e)
            false
        }
    }

    /** The open channel of a paired device, if any. */
    fun connection(id: String): SyncConnection? =
        server?.connections?.firstOrNull { it.peer.id == id }

    private fun publish(change: (SyncState) -> SyncState = { it }) {
        val server = server
        val paired: List<PairedDevice> = devices?.all().orEmpty()
        val connected = server?.connections.orEmpty().mapTo(HashSet()) { it.peer.id }
        val session = server?.pairingSession
        _state.update { before ->
            change(before)
                .copy(
                    port = server?.takeIf { it.isRunning }?.port,
                    discoverable = responder != null,
                    pairingOpen = server?.pairingOpen == true,
                    pairing =
                        session?.let { PairingRequest(it.peer.name, it.code, it.isWaitingForPeer) },
                    devices = paired.map { DeviceRow(it.id, it.name, it.kind, it.id in connected) },
                )
        }
    }

    /** Stops announcing and listening, closes the channels. */
    override fun close() {
        responder?.stop()
        responder = null
        server?.stop()
        server = null
        publish()
    }

    companion object {
        const val SYNC_DIR = "sync"
        const val IDENTITY_FILE = "identity.p12"
        const val DEVICES_FILE = "devices.json"

        /** The name of this computer for the other devices: its host name. */
        fun localDeviceName(): String {
            val fromFile =
                try {
                    File("/etc/hostname").readText().trim()
                } catch (_: IOException) {
                    ""
                }
            if (fromFile.isNotEmpty()) return fromFile
            return try {
                InetAddress.getLocalHost().hostName
            } catch (_: IOException) {
                DEFAULT_NAME
            }
        }

        private const val DEFAULT_NAME = "Linux"
    }
}

/**
 * Stands where the synchronisation will be (sous-étape 07): proves that the channel carries frames
 * both ways. A frame of text is sent back with [PREFIX] before it, a frame of bytes as it is. Only
 * the size of what is received goes to the log; the last texts are kept in memory for the trials.
 */
internal class EchoHandler(private val service: SyncService) {
    fun handle(connection: SyncConnection) {
        try {
            while (true) {
                when (val frame = connection.receive() ?: return) {
                    is Frame.Text -> {
                        AppLog.info(
                            "Trame de texte reçue de « ${connection.peer.name} » : " +
                                "${frame.text.length} caractères"
                        )
                        synchronized(service.receivedTexts) {
                            service.receivedTexts.addLast(frame.text.take(MAX_KEPT_LENGTH))
                            while (service.receivedTexts.size > MAX_KEPT) {
                                service.receivedTexts.removeFirst()
                            }
                        }
                        connection.sendText(PREFIX + frame.text)
                    }
                    is Frame.Binary -> {
                        AppLog.info(
                            "Trame d'octets reçue de « ${connection.peer.name} » : " +
                                "${frame.bytes.size} octets"
                        )
                        connection.sendBytes(frame.bytes)
                    }
                }
            }
        } catch (e: IOException) {
            // Told by onDisconnected
        }
    }

    companion object {
        const val PREFIX = "echo:"
        private const val MAX_KEPT = 20
        private const val MAX_KEPT_LENGTH = 500
    }
}
