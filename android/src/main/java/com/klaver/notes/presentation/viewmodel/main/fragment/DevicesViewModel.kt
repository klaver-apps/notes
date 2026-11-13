package com.klaver.notes.presentation.viewmodel.main.fragment

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.R
import com.klaver.notes.data.sync.DeviceSyncStatus
import com.klaver.notes.data.sync.SyncManager
import com.klaver.notes.data.sync.SyncProblem
import com.klaver.notes.data.sync.transport.DiscoveredDevice
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.RefusedException
import com.klaver.notes.shared.transport.ServiceAdvert
import com.klaver.notes.shared.transport.SyncTransport
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether a paired device can be reached now. */
enum class DeviceStatus {
    /** Being looked for. */
    SEARCHING,

    /** It answers and knows this phone. */
    AVAILABLE,

    /** Not on this network, or switched off. */
    UNREACHABLE,

    /** It answers, but the two apps have no version of the protocol in common. */
    INCOMPATIBLE,
}

/**
 * @property sync where the synchronisation with the device stands, `null` when it is not followed
 */
data class PairedDeviceUi(
    val device: PairedDevice,
    val status: DeviceStatus,
    val sync: DeviceSyncStatus? = null,
)

/**
 * A pairing shown to the user.
 *
 * @property code the code to compare; `null` while the other device is being reached
 * @property waitingForPeer the user accepted here, the other device has not answered yet
 */
data class PairingUi(
    val deviceName: String,
    val code: String? = null,
    val waitingForPeer: Boolean = false,
)

/**
 * @property paired `null` until the paired devices have been read
 * @property nearby devices found on the network that are not paired with this phone
 */
data class DevicesUiState(
    val paired: List<PairedDeviceUi>? = null,
    val nearby: List<DiscoveredDevice> = emptyList(),
    val searching: Boolean = false,
    /** The system refuses to look for devices: the app can't reach the network. */
    val discoveryFailed: Boolean = false,
    val pairing: PairingUi? = null,
)

/** A message for the user: [text] with [argument] when it has a placeholder. */
data class DevicesMessage(@StringRes val text: Int, val argument: String? = null)

/**
 * The screen "Devices": the devices paired with this phone and whether they answer, those found on
 * the local network, the pairing with one of them, and forgetting one.
 *
 * In the app, whether a paired device answers and where its synchronisation stands come from the
 * synchronisation itself ([manager], which keeps a channel open with each of them while the app is
 * on screen): the screen opens no channel of its own, a second one would close the first. Without
 * it, the screen opens a channel to each device, the time to see whether it answers.
 */
class DevicesViewModel(
    private val sync: SyncDevices,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val manager: SyncManager? = null,
) : ViewModel() {

    /** The synchronisation follows the app: it says where each device stands. */
    private val managed: Boolean
        get() = manager?.isStarted == true

    private var syncStatus: Map<String, DeviceSyncStatus> = emptyMap()

    private val _uiState = MutableStateFlow(DevicesUiState())
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<DevicesMessage>(extraBufferCapacity = MESSAGE_BUFFER)
    val messages: SharedFlow<DevicesMessage> = _messages.asSharedFlow()

    private var discovered: List<DiscoveredDevice> = emptyList()
    private val statuses = HashMap<String, DeviceStatus>()

    /** Where each paired device was last looked for, not to ask the same place twice. */
    /** What each paired device was checked at: its address and what its announce said. */
    private val checked = HashMap<String, Pair<InetSocketAddress?, ServiceAdvert?>>()

    /**
     * The last check of each device: the answer of an older one, late (under load), never replaces
     * what a newer one found (an incompatible version seen by a new discovery, sous-étape 21).
     */
    private val lastCheck = HashMap<String, Any>()
    private var session: PairingSession? = null
    private var pairingJob: Job? = null
    private val pairedListener: (List<PairedDevice>) -> Unit = {
        viewModelScope.launch { refresh() }
    }
    private var listening = false

    /**
     * A device says on an open channel that it has forgotten this phone (the pairing is removed by
     * then): the user is told, as when a channel is refused (sous-étape 23). Without the
     * synchronisation of the app only, which tells it itself ([SyncManager.forgotten]).
     */
    private val forgottenListener: (PairedDevice) -> Unit = { device ->
        _messages.tryEmit(DevicesMessage(R.string.sync_forgotten_by_device, device.name))
    }
    private var listeningToClient = false

    init {
        viewModelScope.launch {
            try {
                withContext(io) { sync.paired.all() }
                sync.paired.addListener(pairedListener)
                listening = true
                if (!managed) {
                    // (the identity of the phone is read the first time: off the main thread)
                    withContext(io) { sync.client }.addForgottenListener(forgottenListener)
                    listeningToClient = true
                }
                refresh()
            } catch (e: IOException) {
                Log.w(TAG, "Paired devices unreadable", e)
                _uiState.update { it.copy(paired = emptyList()) }
            }
        }
        val manager = manager
        if (manager != null && managed) {
            viewModelScope.launch {
                manager.status.collect {
                    syncStatus = it
                    refresh()
                }
            }
            viewModelScope.launch {
                manager.forgotten.collect {
                    _messages.tryEmit(DevicesMessage(R.string.sync_forgotten_by_device, it.name))
                }
            }
        }
    }

    private fun statusOf(id: String): DeviceStatus {
        if (!managed) return statuses[id] ?: DeviceStatus.SEARCHING
        val status = syncStatus[id] ?: return DeviceStatus.SEARCHING
        return when {
            status.connected -> DeviceStatus.AVAILABLE
            status.connecting -> DeviceStatus.SEARCHING
            status.problem == SyncProblem.UPDATE_THIS_APP ||
                status.problem == SyncProblem.UPDATE_OTHER_APP -> DeviceStatus.INCOMPATIBLE
            status.problem != null -> DeviceStatus.UNREACHABLE
            else -> DeviceStatus.SEARCHING
        }
    }

    /** The screen is shown: looks for the devices on the local network. */
    fun startDiscovery() {
        _uiState.update { it.copy(searching = true, discoveryFailed = false) }
        sync.discovery.start(
            onChange = { devices ->
                viewModelScope.launch {
                    discovered = devices
                    refresh()
                }
            },
            onFailed = { _uiState.update { it.copy(discoveryFailed = true) } },
        )
        // What was found before the screen left may be gone
        checked.clear()
        viewModelScope.launch { refresh() }
    }

    /** The screen is hidden: nothing is looked for in the background. */
    fun stopDiscovery() {
        sync.discovery.stop()
        discovered = emptyList()
        _uiState.update { it.copy(searching = false, nearby = emptyList()) }
    }

    /** Recomputes the lists, and looks for the paired devices that were not looked for yet. */
    private suspend fun refresh() {
        val paired =
            try {
                withContext(io) { sync.paired.all() }
            } catch (e: IOException) {
                emptyList()
            }
        val pairedIds = paired.mapTo(HashSet()) { it.id }
        statuses.keys.retainAll(pairedIds)
        checked.keys.retainAll(pairedIds)
        _uiState.update { state ->
            state.copy(
                paired =
                    paired.map {
                        PairedDeviceUi(it, statusOf(it.id), syncStatus[it.id].takeIf { managed })
                    },
                nearby =
                    discovered
                        .filter { it.advert.id !in pairedIds }
                        .distinctBy { it.advert.id }
                        .sortedBy { it.advert.name.lowercase() },
            )
        }
        if (_uiState.value.searching) paired.forEach(::check)
    }

    /** Opens a channel to a paired device to see whether it answers, then closes it. */
    private fun check(device: PairedDevice) {
        val found = discovered.firstOrNull { it.advert.id == device.id }
        val address =
            found?.let { InetSocketAddress(it.host, it.port) }
                ?: device.host?.let { InetSocketAddress(it, device.port) }
        // Again when it is seen elsewhere, or announces another version
        val seen = address to found?.advert
        if (checked.containsKey(device.id) && checked[device.id] == seen) return
        checked[device.id] = seen
        val token = Any()
        lastCheck[device.id] = token
        val manager = manager
        if (manager != null && managed) {
            // The synchronisation reaches the device itself: it is told where it was just seen
            if (found != null && found.advert.isCompatible && address != null) {
                manager.deviceFound(device.id, address)
            }
            if (syncStatus[device.id]?.connected != true) manager.retryNow()
            return
        }
        if (found != null && !found.advert.isCompatible) {
            setStatus(device.id, DeviceStatus.INCOMPATIBLE)
            return
        }
        if (address == null) {
            setStatus(device.id, DeviceStatus.UNREACHABLE)
            return
        }
        viewModelScope.launch {
            val status =
                withContext(io) {
                    try {
                        sync.client.connect(device, address).use { it.ping() }
                        DeviceStatus.AVAILABLE
                    } catch (e: RefusedException) {
                        when (e.refusal) {
                            // It has forgotten this phone: nothing is left to keep here
                            Refusal.UNPAIRED -> null.also { forgottenBy(device) }
                            Refusal.VERSION -> DeviceStatus.INCOMPATIBLE
                            else -> DeviceStatus.UNREACHABLE
                        }
                    } catch (e: IOException) {
                        DeviceStatus.UNREACHABLE
                    }
                }
            if (status != null && lastCheck[device.id] === token) setStatus(device.id, status)
        }
    }

    private fun forgottenBy(device: PairedDevice) {
        try {
            // (told once: removed already when it said so on an open channel)
            if (sync.paired.remove(device.id)) {
                _messages.tryEmit(DevicesMessage(R.string.sync_forgotten_by_device, device.name))
            }
        } catch (e: IOException) {
            Log.w(TAG, "Device not removed", e)
        }
    }

    private fun setStatus(id: String, status: DeviceStatus) {
        statuses[id] = status
        _uiState.update { state ->
            state.copy(
                paired =
                    state.paired?.map { if (it.device.id == id) it.copy(status = status) else it }
            )
        }
    }

    /** Asks a device found on the network to be paired. */
    fun pair(device: DiscoveredDevice) =
        pair(device.advert.name, InetSocketAddress.createUnresolved(device.host, device.port))

    /**
     * Asks the device at [address] ("host" or "host:port", the port of Notes by default) to be
     * paired.
     */
    fun pairByAddress(address: String) {
        val target = parseAddress(address)
        if (target == null) {
            _messages.tryEmit(DevicesMessage(R.string.sync_invalid_address))
            return
        }
        pair(target.hostString, target)
    }

    private fun pair(name: String, address: InetSocketAddress) {
        if (_uiState.value.pairing != null) return
        _uiState.update { it.copy(pairing = PairingUi(name)) }
        pairingJob = viewModelScope.launch {
            val started =
                withContext(io) {
                    try {
                        // A name typed by hand is resolved here, off the main thread
                        sync.client.pair(InetSocketAddress(address.hostString, address.port))
                    } catch (e: RefusedException) {
                        _messages.tryEmit(DevicesMessage(refusalMessage(e.refusal)))
                        null
                    } catch (e: IOException) {
                        Log.i(TAG, "Pairing not started: ${e.message}")
                        _messages.tryEmit(DevicesMessage(R.string.sync_device_unreachable))
                        null
                    }
                }
            if (started == null) {
                _uiState.update { it.copy(pairing = null) }
                return@launch
            }
            session = started
            _uiState.update { it.copy(pairing = PairingUi(started.peer.name, started.code)) }
            val result = withContext(io) { started.await() }
            session = null
            _uiState.update { it.copy(pairing = null) }
            when (result) {
                PairingSession.Result.PAIRED ->
                    _messages.tryEmit(DevicesMessage(R.string.sync_paired_with, started.peer.name))
                PairingSession.Result.REJECTED_THERE ->
                    _messages.tryEmit(DevicesMessage(R.string.sync_pairing_refused))
                PairingSession.Result.FAILED ->
                    _messages.tryEmit(DevicesMessage(R.string.sync_pairing_failed))
                // The user knows what they just did
                PairingSession.Result.REJECTED_HERE -> Unit
            }
            refresh()
        }
    }

    private fun refusalMessage(refusal: Refusal): Int =
        when (refusal) {
            Refusal.PAIRING_CLOSED -> R.string.sync_pairing_closed
            Refusal.BUSY -> R.string.sync_pairing_busy
            Refusal.VERSION -> R.string.sync_status_incompatible
            Refusal.UNPAIRED,
            Refusal.UNAVAILABLE,
            Refusal.OTHER -> R.string.sync_device_unreachable
        }

    /** The user says that the code is the same on both devices. */
    fun acceptPairing() {
        val session = session ?: return
        _uiState.update { it.copy(pairing = it.pairing?.copy(waitingForPeer = true)) }
        viewModelScope.launch(io) { session.accept() }
    }

    /** The user closes the pairing, whatever its step. */
    fun cancelPairing() {
        val session = session
        if (session != null) {
            viewModelScope.launch(io) { session.reject() }
        } else {
            // The other device was still being reached
            pairingJob?.cancel()
            _uiState.update { it.copy(pairing = null) }
        }
    }

    /** Forgets a paired device, and tells it if it can be reached. */
    fun forget(device: PairedDevice) {
        val address =
            discovered
                .firstOrNull { it.advert.id == device.id }
                ?.let { InetSocketAddress(it.host, it.port) }
        viewModelScope.launch {
            withContext(io) {
                try {
                    sync.client.forget(device, address)
                } catch (e: IOException) {
                    Log.w(TAG, "Device not forgotten", e)
                    _messages.tryEmit(DevicesMessage(R.string.something_went_wrong))
                }
            }
            refresh()
        }
    }

    override fun onCleared() {
        if (listening) sync.paired.removeListener(pairedListener)
        if (listeningToClient) sync.client.removeForgottenListener(forgottenListener)
        sync.discovery.stop()
        session?.let { session -> Thread { session.reject() }.start() }
    }

    companion object {
        private const val TAG = "NotesSync"
        private const val MESSAGE_BUFFER = 8
        private const val MAX_PORT = 65535

        /** "host" or "host:port" (an IPv6 address between brackets when a port follows). */
        fun parseAddress(text: String): InetSocketAddress? {
            val trimmed = text.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
            val bracketed = Regex("""\[([^\[\]]+)](?::(\d{1,5}))?""").matchEntire(trimmed)
            val (host, port) =
                when {
                    bracketed != null ->
                        bracketed.groupValues[1] to bracketed.groupValues[2].ifEmpty { null }
                    trimmed.count { it == ':' } == 1 ->
                        trimmed.substringBefore(':') to trimmed.substringAfter(':')
                    // No port, or a bare IPv6 address
                    else -> trimmed to null
                }
            val number = if (port == null) SyncTransport.PORT else port.toIntOrNull()
            if (host.isEmpty() || host.any { it in "[]" }) return null
            if (number == null || number !in 1..MAX_PORT) return null
            return InetSocketAddress.createUnresolved(host, number)
        }
    }
}
