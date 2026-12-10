package com.klaver.notes.data.sync

import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.sync.transport.DeviceDiscovery
import com.klaver.notes.data.sync.transport.NetworkPermissions
import com.klaver.notes.data.sync.transport.NsdDeviceDiscovery
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.shared.sync.engine.SyncAmount
import com.klaver.notes.shared.sync.engine.SyncFailure
import com.klaver.notes.shared.sync.engine.SyncProgress
import com.klaver.notes.shared.sync.engine.SyncRunner
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.transport.FORGOTTEN_DEVICE_KEPT_MILLIS
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.RefusedException
import com.klaver.notes.shared.transport.SyncConnection
import com.klaver.notes.shared.transport.expiredForgotten
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Why the synchronisation with a device is not going on. */
enum class SyncProblem {
    /** The other device has a newer version of Notes: this one must be updated. */
    UPDATE_THIS_APP,

    /** The other device has an older version of Notes. */
    UPDATE_OTHER_APP,

    /** Not on this network, or switched off. */
    UNREACHABLE,

    /** Notes is not allowed to reach the local network. */
    NO_PERMISSION,

    /** It was cut short: tried again. */
    INTERRUPTED;

    /**
     * Whether the two apps are not of versions that can talk: it stays so, and stays said, until
     * one is updated (a channel opened again to try doesn't hide it).
     */
    val isVersion: Boolean
        get() = this == UPDATE_THIS_APP || this == UPDATE_OTHER_APP
}

/**
 * Where the synchronisation with a paired device stands, for the screen "Devices".
 *
 * @property connecting the device is being reached
 * @property connected its channel is open: what changes on either device goes to the other at once
 * @property upToDate with [connected]: both devices have everything of each other
 * @property amount with [connected]: how far the synchronisation is over all the two devices
 *   exchange (notes, files, bytes, both ways), `null` when nothing is on its way (C1 of 21f of
 *   `archive/document-scanning`: a long file on a slow network shows that it moves)
 * @property lastSync when they last had (milliseconds), `null` if never
 */
data class DeviceSyncStatus(
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val upToDate: Boolean = false,
    val amount: SyncAmount? = null,
    val lastSync: Long? = null,
    val problem: SyncProblem? = null,
)

/**
 * When and how this phone synchronises with the devices it is paired with. The phone always calls,
 * the computer listens; nothing here runs as a service and nothing is shown in the status bar.
 * - **Notes is open** ([onForeground]): a channel is kept open with each paired device that
 *   answers; what changes on either side goes to the other at once (the changes of the database are
 *   followed, [SyncDao.observeRevision]). A device that doesn't answer is tried again, less and
 *   less often.
 * - **Notes is left** ([onBackground]): what is not sent yet is given a few seconds to leave, then
 *   the channels are closed. If something is still to send (the computer was not there, the phone
 *   left the Wi-Fi), a job without notification sends it as soon as the Wi-Fi is there
 *   ([SyncWorker], expedited).
 * - **Notes is closed**: a periodic job ([SyncWorker], every 15 minutes, on Wi-Fi) opens a channel,
 *   synchronises and closes it; the widgets follow what it receives. A change made without the app
 *   on screen (a widget) leaves the same way as when the app is left.
 *
 * One session at a time with a device: the job waits for the one of the open app when there is one.
 */
class SyncManager(
    private val context: ContextWrapper,
    private val devices: SyncDevices,
    private val newDiscovery: () -> DeviceDiscovery = { NsdDeviceDiscovery(context) },
    private val timings: Timings = Timings(),
    /**
     * Whether the phone is on a local network (Wi-Fi, Ethernet): the paired devices are only looked
     * for there, never through the mobile network.
     */
    private val onLocalNetwork: () -> Boolean = { isOnLocalNetwork(context) },
) {
    /** Delays, in milliseconds; shortened by the tests. */
    data class Timings(
        /** For what is not sent yet to leave once the app is left. */
        val graceMillis: Long = 8_000,
        /**
         * The channels stay open this long after the app is left, even with nothing to send: a
         * screen that only gives way to another one of the app doesn't close them.
         */
        val lingerMillis: Long = 2_000,
        /** Between two tries to reach a device that doesn't answer, at first and at most. */
        val retryMillis: Long = 5_000,
        val retryMaxMillis: Long = 120_000,
        /** For the device to be found on the network when it doesn't answer where it was. */
        val discoveryMillis: Long = 6_000,
        /** Changes made close to each other while the app is not on screen leave together. */
        val backgroundDebounceMillis: Long = 3_000,
        /**
         * The trace of a note deleted for good is kept at least this long, even once every device
         * has got the deletion: "Annuler" then gives the note back under its identity (sous-étape
         * 23; purged at once, the note came back as another note, and a link to it from the
         * computer didn't find it any more).
         */
        val undoKeptMillis: Long = 10 * 60 * 1_000,
    )

    /** Nothing the synchronisation does may stop the app: what fails is logged, and tried again. */
    private val scope =
        CoroutineScope(
            SupervisorJob() +
                Dispatchers.IO +
                CoroutineExceptionHandler { _, error ->
                    Log.w(TAG, "Synchronisation: unexpected failure", error)
                }
        )
    private val _status = MutableStateFlow<Map<String, DeviceSyncStatus>>(emptyMap())

    /** Where the synchronisation stands with each paired device. */
    val status: StateFlow<Map<String, DeviceSyncStatus>> = _status.asStateFlow()

    private val notices = context.getSharedPreferences(NOTICES, Context.MODE_PRIVATE)
    private val _forgottenBy =
        MutableStateFlow(notices.getStringSet(FORGOTTEN_BY, null).orEmpty().sorted())

    /**
     * The names of the devices that have forgotten this phone (they turned it away, or said so on
     * an open channel: the pairing is removed), until a screen has told the user ([forgottenTold]).
     * Kept, and from one start of the app to the next: learnt by a job while Notes is closed, or
     * while no screen listens, it is still told (sous-étape 25).
     */
    val forgottenBy: StateFlow<List<String>> = _forgottenBy.asStateFlow()

    /** The user was told that the devices [names] have forgotten this phone. */
    fun forgottenTold(names: Collection<String>) = changeForgottenBy { it - names.toSet() }

    private fun changeForgottenBy(change: (Set<String>) -> Set<String>) {
        synchronized(notices) {
            val names = change(_forgottenBy.value.toSet())
            notices.edit().putStringSet(FORGOTTEN_BY, names).apply()
            _forgottenBy.value = names.sorted()
        }
    }

    /** Whether the manager follows the app ([start] was called): the screens then read [status]. */
    @Volatile
    var isStarted = false
        private set

    @Volatile private var foreground = false
    private val runners = ConcurrentHashMap<String, SyncRunner>()
    private val loops = ConcurrentHashMap<String, Job>()

    /**
     * One session at a time with a device, from the opening of its channel to its end: the job and
     * the open app never open two channels to the same device at the same moment (the computer
     * would close the first one, and two sessions that read and write what is kept for the same
     * device would each see the other's numbers move).
     */
    private val sessionLocks = ConcurrentHashMap<String, Mutex>()

    private fun sessionLock(id: String): Mutex = sessionLocks.getOrPut(id) { Mutex() }

    /** Where a device was just found on the network, to try before where it was last reached. */
    private val found = ConcurrentHashMap<String, InetSocketAddress>()
    private var backgroundJob: Job? = null
    private var catchUpJob: Job? = null
    private val editingListener: () -> Unit = { runners.values.forEach { it.localChanged() } }

    /**
     * Follows the app from now on: the paired devices, the changes of the database, the notes
     * closed in their editor. To call once, when the app starts.
     */
    fun start() {
        if (isStarted) return
        isStarted = true
        NotesBeingEdited.addListener(editingListener)
        scope.launch {
            val paired =
                try {
                    devices.paired.all()
                } catch (e: IOException) {
                    Log.w(TAG, "Paired devices unreadable", e)
                    return@launch
                }
            devicesChanged(paired)
            devices.paired.addListener { now -> scope.launch { devicesChanged(now) } }
            try {
                // A device that says on the open channel that it has forgotten this phone: told
                // like one that turns it away (sous-étape 23)
                devices.client.addForgottenListener { device ->
                    changeForgottenBy { it + device.name }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Identity of the phone unreadable", e)
            }
        }
        scope.launch {
            // The database can be replaced (encryption turned on or off): the one in use is
            // followed
            NotesDatabase.getDatabase(context).filterNotNull().collectLatest { database ->
                try {
                    follow(database)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    // The database was closed to be replaced: the next one is followed
                    Log.i(TAG, "Database not followed any more: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    private suspend fun follow(database: NotesDatabase) = coroutineScope {
        val dao = database.getSyncDao()
        launch {
            dao.observeDevices().collect { kept ->
                val last = kept.associate { it.device to it.lastSyncTimestamp }
                _status.update { before ->
                    before.mapValues { (id, status) -> status.copy(lastSync = last[id]) }
                }
            }
        }
        dao.observeRevision().collect {
            // A note or a label changed, on this phone or received from a device
            runners.values.forEach { it.localChanged() }
            if (!foreground) changedInBackground()
        }
    }

    /** Stops following the app and closes the channels (the tests). */
    fun close() {
        isStarted = false
        foreground = false
        NotesBeingEdited.removeListener(editingListener)
        scope.cancel()
        runners.values.forEach { it.close() }
    }

    /**
     * The paired devices changed. What the database keeps for a device that is gone (where the
     * synchronisation stood, the bases, the traces of deletion it has not got) is kept (sous-étape
     * 21): paired again, it picks up where it stood, and a note deleted meanwhile on either side is
     * deleted on the other one too, never brought back.
     */
    private suspend fun devicesChanged(paired: List<PairedDevice>) {
        val ids = paired.mapTo(HashSet()) { it.id }
        _status.update { before -> ids.associateWith { before[it] ?: DeviceSyncStatus() } }
        for (id in loops.keys - ids) loops.remove(id)?.cancel()
        for (id in runners.keys - ids) runners[id]?.close()
        schedulePeriodic(ids.isNotEmpty())
        try {
            val database = NotesDatabase.getDatabase(context).value ?: return
            purgeTraces(database, ids)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Forgetting the devices gone failed", e)
        }
        if (foreground) ids.forEach(::ensureLoop)
    }

    // --- The app on screen ---

    /** A screen of the app is shown: a channel is kept open with each paired device. */
    fun onForeground() {
        if (!isStarted) return
        foreground = true
        backgroundJob?.cancel()
        catchUpJob?.cancel()
        scope.launch {
            val paired =
                try {
                    devices.paired.all()
                } catch (_: IOException) {
                    emptyList()
                }
            paired.forEach { ensureLoop(it.id) }
        }
    }

    /**
     * No screen of the app is shown any more: what is not sent yet is given a moment to leave, then
     * the channels are closed; what could not leave is left to a job.
     */
    fun onBackground() {
        if (!isStarted) return
        foreground = false
        backgroundJob?.cancel()
        backgroundJob = scope.launch {
            val deadline = System.nanoTime() + timings.graceMillis * NANOS_PER_MILLI
            // What was just saved may not have been seen yet: the sessions look again
            runners.values.forEach { it.localChanged() }
            for (runner in runners.values.toList()) {
                val left = (deadline - System.nanoTime()) / NANOS_PER_MILLI
                runInterruptible { runner.awaitSettled(left.coerceAtLeast(1)) }
            }
            delay(timings.lingerMillis)
            if (foreground) return@launch
            // Cut before the end (a long file): a job goes on, the system would stop this one
            val unfinished = runners.values.any { !it.progress.settled }
            loops.values.forEach { it.cancel() }
            loops.clear()
            runners.values.forEach { it.close() }
            if (unfinished || somethingToSend()) enqueueCatchUp()
        }
    }

    /** The device was just seen on the network there (the screen "Devices" is looking). */
    fun deviceFound(id: String, address: InetSocketAddress) {
        found[id] = address
    }

    /** Tries now the devices that didn't answer (the user is looking at them). */
    fun retryNow() {
        if (!isStarted || !foreground) return
        scope.launch {
            val paired =
                try {
                    devices.paired.all()
                } catch (_: IOException) {
                    emptyList()
                }
            for (device in paired) {
                // (not one that is being reached right now)
                if (runners[device.id] == null && _status.value[device.id]?.connecting != true) {
                    loops.remove(device.id)?.cancel()
                    ensureLoop(device.id)
                }
            }
        }
    }

    private fun ensureLoop(id: String) {
        if (loops[id]?.isActive == true) return
        loops[id] = scope.launch {
            var wait = timings.retryMillis
            while (isActive && foreground) {
                val device = devices.paired.get(id) ?: break
                val outcome = session(device)
                if (outcome == Outcome.FORGOTTEN || !foreground) break
                // After a session that went well, the device is tried again soon
                if (outcome == Outcome.ENDED) wait = timings.retryMillis
                delay(wait)
                wait = (wait * 2).coerceAtMost(timings.retryMaxMillis)
            }
        }
    }

    // --- One session ---

    private enum class Outcome {
        /** The channel was open, then closed or lost. */
        ENDED,

        /** The two apps are not of versions that can talk: tried again less and less often. */
        INCOMPATIBLE,
        UNREACHABLE,
        FORGOTTEN,
        STOPPED,
    }

    private fun setStatus(id: String, change: (DeviceSyncStatus) -> DeviceSyncStatus) {
        _status.update { before ->
            val status = before[id] ?: return@update before
            before + (id to change(status))
        }
    }

    /**
     * Opens a channel to [device] and synchronises on it until it is over.
     *
     * @param opened told the session once its channel is open, `null` if it could not be
     */
    private suspend fun session(
        device: PairedDevice,
        opened: ((SyncRunner?) -> Unit)? = null,
    ): Outcome = sessionLock(device.id).withLock { lockedSession(device, opened) }

    private suspend fun lockedSession(
        device: PairedDevice,
        opened: ((SyncRunner?) -> Unit)?,
    ): Outcome {
        val id = device.id
        var told = false
        fun tell(runner: SyncRunner?) {
            if (!told) opened?.invoke(runner)
            told = true
        }
        try {
            if (NetworkPermissions.missing(context).isNotEmpty()) {
                setStatus(id) { it.copy(connecting = false, problem = SyncProblem.NO_PERMISSION) }
                return Outcome.STOPPED
            }
            if (!onLocalNetwork()) {
                setStatus(id) { it.copy(connecting = false, problem = SyncProblem.UNREACHABLE) }
                return Outcome.UNREACHABLE
            }
            val database = NotesDatabase.getDatabase(context).value ?: return Outcome.STOPPED
            setStatus(id) { it.copy(connecting = true) }
            val connection =
                try {
                    connect(device)
                } catch (e: RefusedException) {
                    return refused(device, e.refusal)
                }
            if (connection == null) {
                setStatus(id) { it.copy(connecting = false, problem = SyncProblem.UNREACHABLE) }
                return Outcome.UNREACHABLE
            }
            val store = AndroidSyncStore(context, database)
            val runner =
                try {
                    store.prepare()
                    val session =
                        SyncSession(store, devices.local.id, id, System::currentTimeMillis)
                    // adb shell setprop log.tag.NotesSyncTrace DEBUG: the kind and the size of
                    // each message go to the log, never its content
                    val trace: ((String) -> Unit)? =
                        if (Log.isLoggable(TRACE_TAG, Log.DEBUG)) {
                            { line -> Log.d(TRACE_TAG, line) }
                        } else {
                            null
                        }
                    SyncRunner(connection, session, { progress -> onProgress(id, progress) }, trace)
                } catch (e: Exception) {
                    connection.close()
                    throw e
                }
            runners[id] = runner
            // (apps of versions that can't talk: said until a session starts, see onProgress)
            setStatus(id) {
                it.copy(
                    connecting = false,
                    connected = true,
                    problem = it.problem?.takeIf(SyncProblem::isVersion),
                )
            }
            tell(runner)
            val end = runInterruptible { runner.run() }
            runners.remove(id, runner)
            val problem =
                when {
                    end.failure == SyncFailure.UPDATE_THIS_APP -> SyncProblem.UPDATE_THIS_APP
                    end.failure == SyncFailure.UPDATE_OTHER_APP -> SyncProblem.UPDATE_OTHER_APP
                    end.failure != null -> SyncProblem.INTERRUPTED
                    // A channel lost is nothing to show: the phone comes and goes
                    end.error != null && end.error !is IOException -> SyncProblem.INTERRUPTED
                    else -> null
                }
            val error = end.error
            if (error != null && error !is IOException) {
                Log.w(TAG, "Synchronisation interrupted", error)
            } else if (error != null) {
                // Why the channel was lost (what the transport says, nothing of the notes): a
                // network that stops shows here
                Log.i(TAG, "Channel lost: ${error.message}")
            }
            setStatus(id) {
                it.copy(connected = false, upToDate = false, amount = null, problem = problem)
            }
            return if (problem?.isVersion == true) Outcome.INCOMPATIBLE else Outcome.ENDED
        } catch (e: CancellationException) {
            // Stopped from outside (the app left, the device forgotten)
            throw e
        } catch (e: IOException) {
            Log.i(TAG, "Synchronisation not started: ${e.javaClass.simpleName}")
            setStatus(id) { it.copy(connecting = false, problem = SyncProblem.UNREACHABLE) }
            return Outcome.UNREACHABLE
        } catch (e: RuntimeException) {
            // The database is closed or being replaced, the device can't be read
            Log.w(TAG, "Synchronisation not started", e)
            setStatus(id) { it.copy(connecting = false, problem = SyncProblem.INTERRUPTED) }
            return Outcome.UNREACHABLE
        } finally {
            runners[id]?.let { runner ->
                // Stopped from outside (the app left): the channel goes with the session
                if (runners.remove(id, runner)) runner.close()
            }
            setStatus(id) {
                it.copy(
                    connecting = false,
                    connected = false,
                    upToDate = false,
                    amount = null,
                )
            }
            tell(null)
        }
    }

    private fun refused(device: PairedDevice, refusal: Refusal): Outcome {
        val id = device.id
        return when (refusal) {
            Refusal.UNPAIRED -> {
                // It has forgotten this phone: nothing is left to keep here
                try {
                    if (devices.paired.remove(id)) changeForgottenBy { it + device.name }
                } catch (e: IOException) {
                    Log.w(TAG, "Device not removed", e)
                }
                Outcome.FORGOTTEN
            }
            Refusal.VERSION -> {
                setStatus(id) {
                    it.copy(connecting = false, problem = SyncProblem.UPDATE_OTHER_APP)
                }
                Outcome.UNREACHABLE
            }
            else -> {
                setStatus(id) { it.copy(connecting = false, problem = SyncProblem.UNREACHABLE) }
                Outcome.UNREACHABLE
            }
        }
    }

    /**
     * Opens a channel to [device]: where it was just found, where it was last reached, else where
     * the network says it is now.
     *
     * @return `null` if it can't be reached
     * @throws RefusedException if it turns this phone away
     */
    private suspend fun connect(device: PairedDevice): SyncConnection? {
        val client = devices.client
        // Where it was just found first, then where it was last reached (no address given)
        val known: List<InetSocketAddress?> = listOfNotNull(found[device.id]) + null
        for (address in known) {
            try {
                return runInterruptible { client.connect(device, address) }
            } catch (e: RefusedException) {
                throw e
            } catch (_: IOException) {
                // Not there (any more), or another device answers there
                if (address != null) found.remove(device.id, address)
            }
        }
        val address = discover(device.id) ?: return null
        return try {
            runInterruptible { client.connect(device, address) }
        } catch (e: RefusedException) {
            throw e
        } catch (_: IOException) {
            null
        }
    }

    /** Looks for the device on the local network, for a short while. */
    private suspend fun discover(id: String): InetSocketAddress? {
        val discovery = newDiscovery()
        val done = CountDownLatch(1)
        var address: InetSocketAddress? = null
        try {
            discovery.start(
                onChange = { seen ->
                    seen
                        .firstOrNull { it.advert.id == id && it.advert.isCompatible }
                        ?.let {
                            address = InetSocketAddress(it.host, it.port)
                            done.countDown()
                        }
                },
                onFailed = { done.countDown() },
            )
            runInterruptible { done.await(timings.discoveryMillis, TimeUnit.MILLISECONDS) }
        } finally {
            discovery.stop()
        }
        return address
    }

    private fun onProgress(id: String, progress: SyncProgress) {
        val before = _status.value[id]
        setStatus(id) {
            it.copy(
                upToDate = progress.settled,
                amount = progress.amount.takeUnless { it.isEmpty || progress.settled },
                // The two devices said hello: their apps can talk (again)
                problem =
                    it.problem?.takeUnless { problem -> progress.started && problem.isVersion },
            )
        }
        if (progress.settled && before?.upToDate != true) {
            scope.launch {
                try {
                    val database = NotesDatabase.getDatabase(context).value ?: return@launch
                    purgeTraces(database, devices.paired.all().mapTo(HashSet()) { it.id })
                } catch (e: Exception) {
                    Log.w(TAG, "Purging the traces of deletion failed", e)
                }
            }
        }
    }

    /**
     * Forgets the traces of deletion that every device ever synchronised has acknowledged: nobody
     * needs them any more. They are kept as long as a device paired, or forgotten but kept
     * ([devicesChanged]), has not got them, however long it stays away; a device paired that never
     * synchronised needs them all; without any device, none is needed.
     *
     * First, what is kept for a device forgotten for more than [FORGOTTEN_DEVICE_KEPT_MILLIS]
     * (three months) is erased (where the synchronisation stood, the bases of the merges: a copy of
     * each note): a device that never comes back doesn't leave them here for ever, and doesn't hold
     * the traces back any more (sous-étape 23). Paired again after that, everything is compared
     * again with it.
     */
    private suspend fun purgeTraces(database: NotesDatabase, paired: Set<String>) {
        val dao = database.getSyncDao()
        val expired =
            try {
                devices.paired.expiredForgotten(
                    dao.getDevices().map { it.device },
                    System.currentTimeMillis(),
                )
            } catch (e: IOException) {
                Log.w(TAG, "Forgotten devices: the list could not be written", e)
                emptyList()
            }
        for (id in expired) {
            dao.forgetDevice(id)
            Log.i(TAG, "Forgotten for three months: what was kept for a device is erased")
            try {
                devices.paired.dropForgotten(id)
            } catch (e: IOException) {
                Log.w(TAG, "Forgotten devices: the list could not be written", e)
            }
        }
        val kept = dao.getDevices().associateBy { it.device }
        val upTo =
            (paired + kept.keys).minOfOrNull { kept[it]?.acknowledgedRevision ?: 0 }
                ?: dao.getRevision()
        dao.purgeDeletedNotes(upTo, System.currentTimeMillis() - timings.undoKeptMillis)
        dao.purgeDeletedLabels(upTo)
    }

    // --- The app not on screen ---

    /**
     * Synchronises once with every paired device, for the jobs ([SyncWorker]): opens a channel
     * where none is open, waits until both devices have everything of each other, and closes it.
     *
     * @return whether every device is up to date
     */
    suspend fun syncOnce(timeoutMillis: Long): Boolean =
        withContext(Dispatchers.IO) {
            val paired =
                try {
                    devices.paired.all()
                } catch (_: IOException) {
                    return@withContext false
                }
            val deadline = System.nanoTime() + timeoutMillis * NANOS_PER_MILLI
            fun left() = ((deadline - System.nanoTime()) / NANOS_PER_MILLI).coerceAtLeast(1)
            var all = true
            for (device in paired) all = onceWith(device, ::left) && all
            all
        }

    /**
     * Synchronises once with [device] for [syncOnce]: on the session of the open app when there is
     * one, or one is being opened; else on a session of its own, closed once both devices have
     * everything of each other. Never two sessions with the device at the same time.
     *
     * @param left the milliseconds left to the job
     */
    private suspend fun onceWith(device: PairedDevice, left: () -> Long): Boolean {
        val lock = sessionLock(device.id)
        while (true) {
            // The session of the open app does the work
            val running = runners[device.id]
            if (running != null) return runInterruptible { running.awaitSettled(left()) }
            if (lock.tryLock()) break
            // The open app is opening its channel: its session is the one to wait for
            if (left() <= 1) return false
            delay(OPENING_POLL_MILLIS)
        }
        // The session of the job: nobody else opens one meanwhile
        val opened = CountDownLatch(1)
        val started = AtomicReference<SyncRunner?>()
        val job = scope.launch {
            lockedSession(device) {
                started.set(it)
                opened.countDown()
            }
        }
        try {
            runInterruptible { opened.await(left(), TimeUnit.MILLISECONDS) }
            val runner = started.get() ?: return false
            return runInterruptible { runner.awaitSettled(left()) }
        } finally {
            // Done, given up, or stopped by the system (the job is cancelled): the channel is
            // closed, and its session is over before another one may start
            withContext(NonCancellable) {
                started.get()?.close()
                if (started.get() == null) job.cancel()
                job.join()
                lock.unlock()
            }
        }
    }

    /** Whether a paired device has not got a change of this phone yet. */
    private suspend fun somethingToSend(): Boolean =
        try {
            val dao = NotesDatabase.getDatabase(context).value?.getSyncDao()
            val paired = devices.paired.all()
            dao != null &&
                paired.any { device ->
                    val since = dao.getDevice(device.id)?.acknowledgedRevision ?: 0
                    dao.getNoteChangesSince(since, device.id, 1).isNotEmpty() ||
                        dao.getDeletedNotesSince(since, device.id, 1).isNotEmpty() ||
                        dao.getLabelChangesSince(since, device.id, 1).isNotEmpty() ||
                        dao.getDeletedLabelsSince(since, device.id, 1).isNotEmpty()
                }
        } catch (e: Exception) {
            Log.w(TAG, "Looking for what is to send failed", e)
            false
        }

    /** Something changed while no screen of the app is shown (a widget, a reminder). */
    private fun changedInBackground() {
        if (backgroundJob?.isActive == true || catchUpJob?.isActive == true) return
        catchUpJob = scope.launch {
            delay(timings.backgroundDebounceMillis)
            if (!foreground && runners.isEmpty() && somethingToSend()) enqueueCatchUp()
        }
    }

    private fun workManager(): WorkManager? =
        try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            // Not initialised (the screen shown after a crash, some tests)
            null
        }

    private val onWifi = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()

    /**
     * A job that synchronises as soon as the Wi-Fi is there, without notification: expedited, or as
     * a usual job when the system doesn't grant that any more.
     */
    private fun enqueueCatchUp() {
        val request =
            OneTimeWorkRequest.Builder(SyncWorker::class.java)
                .setConstraints(onWifi)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
        workManager()?.enqueueUniqueWork(CATCH_UP_WORK, ExistingWorkPolicy.KEEP, request)
    }

    /** The periodic job exists as long as a device is paired. */
    private fun schedulePeriodic(paired: Boolean) {
        val workManager = workManager() ?: return
        if (!paired) {
            workManager.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        val request =
            PeriodicWorkRequest.Builder(SyncWorker::class.java, PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(onWifi)
                .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        private const val TAG = "NotesSync"
        private const val TRACE_TAG = "NotesSyncTrace"
        /** Preferences of what is still to tell the user: not settings, never exported. */
        private const val NOTICES = "sync_notices"
        private const val FORGOTTEN_BY = "forgotten_by"
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val OPENING_POLL_MILLIS = 50L

        /** The shortest period Android allows. */
        const val PERIOD_MINUTES = 15L
        const val PERIODIC_WORK = "com.klaver.notes.SyncPeriodic"
        const val CATCH_UP_WORK = "com.klaver.notes.SyncCatchUp"

        /**
         * Whether the network the phone uses now is a local one. A network that can't be told (no
         * answer of the system) counts as one: the device is then simply tried.
         */
        fun isOnLocalNetwork(context: Context): Boolean =
            try {
                isOnLocalNetwork(
                    context.getSystemService(ConnectivityManager::class.java),
                    ::localInterfaces,
                )
            } catch (_: SecurityException) {
                true
            }
    }
}
