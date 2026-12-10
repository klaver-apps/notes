package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.sync.engine.SyncFailure
import com.klaver.notes.shared.sync.engine.SyncProgress
import com.klaver.notes.shared.sync.engine.SyncRunner
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.FORGOTTEN_DEVICE_KEPT_MILLIS
import com.klaver.notes.shared.transport.FilePairedDeviceStore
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
import com.klaver.notes.shared.transport.expiredForgotten
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * How the app takes part in the synchronisation on the network.
 *
 * @property port the TCP port to listen on; 0 lets the system choose one (tests)
 * @property discovery whether the computer announces itself on the local network (mDNS)
 */
data class SyncOptions(val port: Int = SyncTransport.PORT, val discovery: Boolean = true)

/**
 * A paired device, for the screen.
 *
 * @property connected its channel is open: what changes on either device goes to the other at once
 * @property upToDate with [connected]: both devices have everything of each other
 * @property amount with [connected]: how far the synchronisation is over all the two devices
 *   exchange (notes, files, bytes, both ways), `null` when nothing is on its way (C1 of 21f of
 *   `archive/document-scanning`: a long file on a slow network shows that it moves)
 * @property lastSync when they last had (milliseconds), `null` if never
 * @property problem why the last synchronisation stopped, if it did
 */
data class DeviceRow(
    val id: String,
    val name: String,
    val kind: DeviceKind,
    val connected: Boolean,
    val upToDate: Boolean = false,
    val amount: SyncAmount? = null,
    val lastSync: Long? = null,
    val problem: SyncProblem? = null,
)

/** Why the synchronisation with a device stopped. */
enum class SyncProblem {
    /** The other device has a newer version of Notes: this one must be updated. */
    UPDATE_THIS_APP,

    /** The other device has an older version of Notes. */
    UPDATE_OTHER_APP,

    /** It was cut short (network, unexpected answer): tried again the next time. */
    INTERRUPTED;

    /**
     * Whether the two apps are not of versions that can talk: it stays so, and stays said, until
     * one is updated (a channel the phone opens again to try doesn't hide it).
     */
    val isVersion: Boolean
        get() = this == UPDATE_THIS_APP || this == UPDATE_OTHER_APP
}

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
    /**
     * The list of the paired devices can't be read now (`sync/devices.json`: rights, a failure of
     * the disk): [devices] is empty, which doesn't mean that no device is paired (sous-étape 25).
     */
    val devicesUnreadable: Boolean = false,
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
 *
 * With the data of the app ([storage]), each channel a paired phone opens runs a session of
 * synchronisation ([SyncSession] over [DesktopSyncStore]) for as long as it is open: what changes
 * on this computer meanwhile is sent at once.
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
    /** The data to synchronise; without it (tests of the transport) the channels stay idle. */
    private val storage: NotesStorage? = null,
    /** Milliseconds: when a device is forgotten, and when what was kept for it is erased. */
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    private val syncDir = File(dataDir, SYNC_DIR)
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private var devices: PairedDeviceStore? = null
    private var server: SyncServer? = null
    private var responder: MdnsResponder? = null

    private val store = storage?.let(::DesktopSyncStore)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var localId = ""

    /** The sessions running, by device. */
    private val runners = ConcurrentHashMap<String, SyncRunner>()

    /**
     * One session at a time with a device: a new channel of a device waits here until the session
     * of its channel before is over. Two sessions that read and write what is kept for the same
     * device would each see the other's numbers move (`SyncSession.onHello` would take that for an
     * older copy of a database put back).
     */
    private val sessionLocks = ConcurrentHashMap<String, ReentrantLock>()
    private val progress = ConcurrentHashMap<String, SyncProgress>()
    private val lastSync = ConcurrentHashMap<String, Long>()
    private val problems = ConcurrentHashMap<String, SyncProblem>()

    /** When the file on its way with a device started to be exchanged (nanoseconds). */
    private val fileSince = ConcurrentHashMap<String, Long>()
    private val editingListener: () -> Unit = { localChanged() }

    /**
     * What is done with the channel of a paired device, on a thread of its own, for as long as it
     * is open: the synchronisation.
     */
    @Volatile var connectionHandler: (SyncConnection) -> Unit = ::synchronise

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
                if (refusal == Refusal.UNAVAILABLE) {
                    // Not a stranger: the list can't tell. The device keeps its pairing
                    AppLog.warning(
                        "Liste des appareils appairés illisible ou impossible à écrire " +
                            "($DEVICES_FILE) : « ${name.orEmpty()} », $address, réessaiera plus tard"
                    )
                    publish()
                } else {
                    AppLog.info("Appareil refusé ($refusal) : « ${name.orEmpty()} », $address")
                }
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
        localId = local.id
        val devices = FilePairedDeviceStore(File(syncDir, DEVICES_FILE), clock)
        this.devices = devices
        if (!devices.canBeRead()) {
            AppLog.warning(
                "Liste des appareils appairés illisible ($DEVICES_FILE) : jamais réécrite, " +
                    "relue à chaque demande ; les appareils appairés devront réessayer"
            )
        }
        startSynchronisation(devices)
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

    // --- Synchronisation ---

    /**
     * Follows the changes of this computer, to send them to the devices connected.
     *
     * What the database keeps for a device (where the synchronisation stood, the bases, the traces
     * of deletion it has not got) is kept when it is forgotten (sous-étape 21): paired again, it
     * picks up where it stood, and a note deleted meanwhile on either side is deleted on the other
     * one too. That lasts [FORGOTTEN_DEVICE_KEPT_MILLIS] (three months): a device that never comes
     * back (given away, set up again) doesn't leave a copy of each note here for ever
     * ([purgeTraces], sous-étape 23).
     */
    private fun startSynchronisation(devices: PairedDeviceStore) {
        val storage = storage ?: return
        val database = storage.database
        var paired = devices.all().mapTo(HashSet()) { it.id }
        for (state in database.readBlocking { this.devices() }) {
            state.lastSyncTimestamp?.let { lastSync[state.device] = it }
        }
        purgeTraces()
        devices.addListener { now ->
            val ids = now.mapTo(HashSet()) { it.id }
            val forgotten = paired - ids
            paired = ids
            for (id in forgotten) {
                lastSync -= id
                problems -= id
                progress -= id
            }
        }
        database.editing.addListener(editingListener)
        scope.launch {
            // A note or a label changed, on this computer or received from a device
            database.observeRevision().collect { localChanged() }
        }
    }

    /** Something changed on this computer: the sessions running look at it. */
    private fun localChanged() = runners.values.forEach { it.localChanged() }

    /** Runs the synchronisation with the device of [connection] until its channel is over. */
    private fun synchronise(connection: SyncConnection) {
        val store = store
        val id = connection.peer.id
        if (store == null) {
            // Nothing to synchronise: the channel stays open and idle
            try {
                while (connection.receive() != null) Unit
            } catch (_: IOException) {}
            return
        }
        // (the server closed the channel before of this device: its session ends)
        runners[id]?.close()
        sessionLocks.getOrPut(id) { ReentrantLock() }.withLock { synchronise(store, connection) }
    }

    private fun synchronise(store: DesktopSyncStore, connection: SyncConnection) {
        val id = connection.peer.id
        val session = SyncSession(store, localId, id, System::currentTimeMillis)
        // NOTES_SYNC_TRACE=1 : le journal dit le type et la taille de chaque message, jamais son
        // contenu
        val trace: ((String) -> Unit)? =
            if (System.getenv("NOTES_SYNC_TRACE") == "1") {
                { line -> AppLog.info("Synchro ${id.take(TRACE_ID_CHARS)} $line") }
            } else {
                null
            }
        val runner = SyncRunner(connection, session, { now -> onProgress(id, now) }, trace)
        runners[id] = runner
        // (apps of versions that can't talk: said until a session starts, see onProgress)
        if (problems[id]?.isVersion != true) problems -= id
        val end = runner.run()
        // (a new channel of the same device may have taken its place already)
        if (runners.remove(id, runner)) {
            progress -= id
            fileSince.remove(id)?.let {
                AppLog.info(
                    "Échange d'un fichier interrompu avec « ${connection.peer.name} » après " +
                        "${seconds(it)} s : il reprendra où il s'est arrêté"
                )
            }
        }
        when {
            end.failure == SyncFailure.UPDATE_THIS_APP -> problems[id] = SyncProblem.UPDATE_THIS_APP
            end.failure == SyncFailure.UPDATE_OTHER_APP ->
                problems[id] = SyncProblem.UPDATE_OTHER_APP
            end.failure != null -> problems[id] = SyncProblem.INTERRUPTED
            // A channel lost is not a problem to show: the phone comes and goes
            end.error != null && end.error !is IOException -> {
                problems[id] = SyncProblem.INTERRUPTED
                AppLog.error(
                    "Synchronisation interrompue avec « ${connection.peer.name} »",
                    end.error,
                )
            }
        }
        if (end.failure != null) {
            AppLog.warning(
                "Synchronisation impossible avec « ${connection.peer.name} » : ${end.failure}"
            )
        }
        publish()
    }

    private fun onProgress(id: String, now: SyncProgress) {
        val before = progress.put(id, now)
        // The two devices said hello: their apps can talk (again)
        if (now.started && problems[id]?.isVersion == true) problems -= id
        // The journal tells a file that took long (never which one): a slow network shows there.
        // (The channel over, the file was cut short: told when the session ends)
        if (now.transferringFiles && before?.transferringFiles != true) {
            fileSince[id] = System.nanoTime()
        } else if (!now.transferringFiles && connection(id)?.isOpen == true) {
            fileSince.remove(id)?.let {
                val seconds = seconds(it)
                if (seconds >= SLOW_FILE_SECONDS) {
                    AppLog.info("Fichier échangé avec l'appareil $id en $seconds s")
                }
            }
        }
        if (now.settled && before?.settled != true) {
            lastSync[id] = System.currentTimeMillis()
            AppLog.info("Synchronisation à jour avec l'appareil $id")
            purgeTraces()
        }
        publish()
    }

    /**
     * Forgets the traces of deletion that every device ever synchronised has acknowledged: nobody
     * needs them any more. They are kept as long as a device paired, or forgotten but kept
     * ([startSynchronisation]), has not got them, however long it stays away; a device paired that
     * never synchronised needs them all; without any device, none is needed.
     *
     * First, what is kept for a device forgotten for more than [FORGOTTEN_DEVICE_KEPT_MILLIS] is
     * erased (where the synchronisation stood, the bases of the merges): it doesn't hold the traces
     * back any more. Paired again after that, everything is compared again with it.
     */
    internal fun purgeTraces() {
        val database = storage?.database ?: return
        val devices = devices ?: return
        try {
            val kept = database.readBlocking { this.devices() }.map { it.device }
            val expired =
                try {
                    devices.expiredForgotten(kept, clock())
                } catch (e: IOException) {
                    AppLog.warning("Appareils oubliés : la liste n'a pas pu être écrite", e)
                    emptyList()
                }
            val paired = devices.all().map { it.id }
            database.writeBlocking {
                for (id in expired) resetDevice(id)
                val states = this.devices().associateBy { it.device }
                val upTo =
                    (paired + states.keys).minOfOrNull { states[it]?.acknowledgedRevision ?: 0 }
                        ?: revision()
                purgeDeletedNotes(upTo)
                purgeDeletedLabels(upTo)
            }
            for (id in expired) {
                AppLog.info(
                    "Appareil oublié depuis trois mois : ce qui était gardé pour $id est effacé"
                )
                try {
                    devices.dropForgotten(id)
                } catch (e: IOException) {
                    AppLog.warning("Appareils oubliés : la liste n'a pas pu être écrite", e)
                }
            }
        } catch (_: IllegalStateException) {
            // The app is stopping
        }
    }

    /**
     * Waits until every device connected is up to date (trials).
     *
     * @return `false` if one is not within [timeoutMillis], or if none is connected
     */
    fun awaitSettled(timeoutMillis: Long): Boolean {
        val running = runners.values.toList()
        if (running.isEmpty()) return false
        // What was just written is looked at now: a session not told yet of the last change (the
        // database is followed from another thread) would still say "up to date"
        running.forEach { it.localChanged() }
        val deadline = System.nanoTime() + timeoutMillis * NANOS_PER_MILLI
        return running.all { runner ->
            runner.awaitSettled(((deadline - System.nanoTime()) / NANOS_PER_MILLI).coerceAtLeast(1))
        }
    }

    private fun seconds(sinceNanos: Long): Long =
        (System.nanoTime() - sinceNanos) / NANOS_PER_MILLI / MILLIS_PER_SECOND

    private fun publish(change: (SyncState) -> SyncState = { it }) {
        val server = server
        val paired: List<PairedDevice> = devices?.all().orEmpty()
        val unreadable = devices?.canBeRead() == false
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
                    devices =
                        paired.map {
                            DeviceRow(
                                id = it.id,
                                name = it.name,
                                kind = it.kind,
                                connected = it.id in connected,
                                upToDate = it.id in connected && progress[it.id]?.settled == true,
                                amount =
                                    progress[it.id]
                                        ?.takeIf { now -> it.id in connected && !now.settled }
                                        ?.amount
                                        ?.takeUnless { amount -> amount.isEmpty },
                                lastSync = lastSync[it.id],
                                problem = problems[it.id],
                            )
                        },
                    devicesUnreadable = unreadable,
                )
        }
    }

    /** Stops announcing and listening, closes the channels. */
    override fun close() {
        responder?.stop()
        responder = null
        server?.stop()
        server = null
        storage?.database?.editing?.removeListener(editingListener)
        scope.cancel()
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
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val MILLIS_PER_SECOND = 1_000L

        /** A file exchanged faster than this is not worth a line of the journal. */
        private const val SLOW_FILE_SECONDS = 5L
        private const val TRACE_ID_CHARS = 8
    }
}
