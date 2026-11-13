package com.klaver.notes.shared.transport

import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * A device this one was paired with: the user compared the codes on both screens, since then its
 * key is trusted.
 *
 * @property id its identity ([deviceIdOf] of its key): the `origin` of the changes it sends
 * @property name the name it gave when it was paired or last seen, for the lists
 * @property publicKey its public key (X.509 SubjectPublicKeyInfo, Base64): what is compared each
 *   time a channel is opened
 * @property pairedAt when, on the clock of this device (milliseconds), for information
 * @property host where it listened the last time this device reached it (never set for a device
 *   that doesn't listen, like a phone)
 * @property port see [host]
 */
@Serializable
data class PairedDevice(
    val id: String,
    val name: String,
    val kind: DeviceKind = DeviceKind.DESKTOP,
    val publicKey: String,
    val pairedAt: Long = 0,
    val host: String? = null,
    val port: Int = 0,
) {
    fun hasKey(key: PublicKey): Boolean =
        try {
            Base64.getDecoder().decode(publicKey).contentEquals(key.encoded)
        } catch (_: IllegalArgumentException) {
            false
        }

    /** @throws IOException if the key kept is unreadable */
    fun key(): PublicKey =
        try {
            KeyFactory.getInstance(SelfSignedCertificate.KEY_ALGORITHM)
                .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)))
        } catch (e: IllegalArgumentException) {
            throw IOException("Key of the device $id unreadable", e)
        } catch (e: java.security.GeneralSecurityException) {
            throw IOException("Key of the device $id unreadable", e)
        }

    companion object {
        fun of(
            key: PublicKey,
            name: String,
            kind: DeviceKind,
            pairedAt: Long = System.currentTimeMillis(),
        ) =
            PairedDevice(
                id = deviceIdOf(key),
                name = name,
                kind = kind,
                publicKey = Base64.getEncoder().encodeToString(key.encoded),
                pairedAt = pairedAt,
            )
    }
}

/**
 * How long what the synchronisation keeps for a device is kept once the device is forgotten (where
 * it stood, the bases of the merges, the traces of deletion it has not got): paired again within
 * this time, it picks up where it stood. After it, what was kept is erased (a device given away or
 * set up again never comes back for it): paired again then, everything is compared again, and a
 * note deleted for good meanwhile on one device comes back from the other.
 */
const val FORGOTTEN_DEVICE_KEPT_MILLIS = 90L * 24 * 60 * 60 * 1000

/** The devices paired with this one. Safe to call from any thread. */
interface PairedDeviceStore {
    fun all(): List<PairedDevice>

    /**
     * Whether the list could be read. `false` while what keeps it can't be read now (a failure of
     * the disk, rights): [all] is then empty, which says nothing of the devices paired. Nobody is
     * to be told that it is not paired, or that it was forgotten, in the meantime (sous-étape 25).
     */
    fun canBeRead(): Boolean = true

    fun get(id: String): PairedDevice? = all().firstOrNull { it.id == id }

    /** Adds the device, or replaces the one of the same identity. */
    fun save(device: PairedDevice)

    /**
     * Changes what is kept of the device [id] (its name, where it was reached), only if it is still
     * paired: a device forgotten meanwhile is not brought back, as [save] would. Returns whether it
     * was there.
     */
    fun update(id: String, edit: (PairedDevice) -> PairedDevice): Boolean

    /** Forgets the device: it can't open a channel any more. Returns whether it was known. */
    fun remove(id: String): Boolean

    /**
     * The devices forgotten ([remove]) and not paired again since, with when they were
     * (milliseconds): what the synchronisation still keeps for them is erased after
     * [FORGOTTEN_DEVICE_KEPT_MILLIS] ([expiredForgotten]).
     */
    fun forgotten(): Map<String, Long>

    /**
     * Notes that the device [id], which is not paired, is forgotten since [timestamp], unless it is
     * noted already.
     */
    fun markForgotten(id: String, timestamp: Long)

    /** Nothing is kept for the forgotten device [id] any more: it is not remembered at all. */
    fun dropForgotten(id: String)

    /** [listener] is called with the new list after each change, on the thread that made it. */
    fun addListener(listener: (List<PairedDevice>) -> Unit)

    fun removeListener(listener: (List<PairedDevice>) -> Unit)
}

/**
 * The devices, among those the synchronisation keeps something for ([kept]: where it stood, bases),
 * whose time is over: forgotten for [FORGOTTEN_DEVICE_KEPT_MILLIS] or more at [now]. What is kept
 * for them is to erase, then [PairedDeviceStore.dropForgotten].
 *
 * A device something is kept for that is neither paired nor noted as forgotten (kept by a version
 * of before, or the list of the devices was lost) is noted as forgotten now. One noted as forgotten
 * for which nothing is kept is not remembered any more.
 *
 * @throws IOException if the list of the devices can't be written
 */
fun PairedDeviceStore.expiredForgotten(kept: Collection<String>, now: Long): List<String> {
    val paired = all().mapTo(HashSet()) { it.id }
    val away = kept.filter { it !in paired }
    for (id in forgotten().keys - away.toSet()) dropForgotten(id)
    val since = forgotten()
    for (id in away) if (id !in since) markForgotten(id, now)
    return away.filter { id -> since[id]?.let { now - it >= FORGOTTEN_DEVICE_KEPT_MILLIS } == true }
}

/**
 * The paired devices in memory only: tests, and the base of [FilePairedDeviceStore].
 *
 * @param clock milliseconds, for the date a device is forgotten
 */
open class MemoryPairedDeviceStore(
    initial: List<PairedDevice> = emptyList(),
    private val clock: () -> Long = System::currentTimeMillis,
) : PairedDeviceStore {
    /** What is kept: the paired devices, and those forgotten with when they were. */
    protected data class Kept(
        val devices: List<PairedDevice> = emptyList(),
        val forgotten: Map<String, Long> = emptyMap(),
    )

    private val listeners = CopyOnWriteArrayList<(List<PairedDevice>) -> Unit>()
    private var kept = Kept(initial)

    @Synchronized
    private fun current(): Kept {
        reload()?.let { kept = it }
        return kept
    }

    override fun all(): List<PairedDevice> = current().devices

    override fun forgotten(): Map<String, Long> = current().forgotten

    /** Called before what is kept is read: what to take in place of what is held, else `null`. */
    protected open fun reload(): Kept? = null

    override fun save(device: PairedDevice) = change { current ->
        val devices =
            if (current.devices.any { it.id == device.id }) {
                current.devices.map { if (it.id == device.id) device else it }
            } else {
                current.devices + device
            }
        // Paired (again): not forgotten any more
        Kept(devices, current.forgotten - device.id)
    }

    override fun update(id: String, edit: (PairedDevice) -> PairedDevice): Boolean {
        var known = false
        change { current ->
            known = current.devices.any { it.id == id }
            // (its identity is never changed)
            current.copy(
                devices = current.devices.map { if (it.id == id) edit(it).copy(id = id) else it }
            )
        }
        return known
    }

    override fun remove(id: String): Boolean {
        var removed = false
        change { current ->
            removed = current.devices.any { it.id == id }
            if (!removed) current
            else Kept(current.devices.filter { it.id != id }, current.forgotten + (id to clock()))
        }
        return removed
    }

    override fun markForgotten(id: String, timestamp: Long) = change { current ->
        if (id in current.forgotten || current.devices.any { it.id == id }) current
        else current.copy(forgotten = current.forgotten + (id to timestamp))
    }

    override fun dropForgotten(id: String) = change { current ->
        current.copy(forgotten = current.forgotten - id)
    }

    private fun change(transform: (Kept) -> Kept) {
        val before: Kept
        val changed: Kept
        synchronized(this) {
            before = current()
            changed = transform(before)
            if (changed == before) return
            persist(changed)
            kept = changed
        }
        if (changed.devices != before.devices) listeners.forEach { it(changed.devices) }
    }

    /** Called before a change is taken; throwing keeps what is kept as it was. */
    protected open fun persist(kept: Kept) = Unit

    protected fun replaceAll(kept: Kept) {
        synchronized(this) { this.kept = kept }
    }

    override fun addListener(listener: (List<PairedDevice>) -> Unit) {
        listeners += listener
    }

    override fun removeListener(listener: (List<PairedDevice>) -> Unit) {
        listeners -= listener
    }
}

/**
 * The paired devices in a JSON file, rewritten whole at each change (beside, then put in place in
 * one go). They are public keys and names, nothing secret; the file is still closed to the other
 * users of the computer.
 *
 * A file whose content can't be understood is kept beside (`.unreadable`) and the list starts
 * empty: the devices have to be paired again, which is safe.
 *
 * A file that is there and can't be read now (a failure of the disk, rights) is never written over:
 * the list is empty meanwhile ([canBeRead] says so), a change is refused ([IOException]), and the
 * file is read again the next time the list is asked for. The pairings are never lost without a
 * word (sous-étape 23).
 */
class FilePairedDeviceStore(
    private val file: File,
    clock: () -> Long = System::currentTimeMillis,
) : MemoryPairedDeviceStore(clock = clock) {
    /** The file is there and could not be read (or kept beside): it must not be written over. */
    @Volatile private var unread = false

    init {
        read()?.let(::replaceAll)
    }

    /** What the file keeps; `null`, and [unread] set, when it can't be read now. */
    private fun read(): Kept? {
        unread = false
        if (!file.isFile) return Kept()
        return try {
            val text = file.readText()
            try {
                val stored = json.decodeFromString(StoredDevices.serializer(), text)
                Kept(stored.devices, stored.forgotten)
            } catch (e: SerializationException) {
                keepUnreadable(text)
            } catch (e: IllegalArgumentException) {
                keepUnreadable(text)
            }
        } catch (e: IOException) {
            unread = true
            null
        }
    }

    private fun keepUnreadable(text: String): Kept {
        File(file.path + ".unreadable").writeText(text)
        return Kept()
    }

    override fun reload(): Kept? = if (unread) read() else null

    override fun canBeRead(): Boolean {
        // (read again if it could not be)
        all()
        return !unread
    }

    override fun persist(kept: Kept) {
        if (unread) throw IOException("The paired devices can't be read: not written over")
        file.absoluteFile.parentFile?.mkdirs()
        val temporary = File(file.absoluteFile.parentFile, file.name + ".tmp")
        temporary.delete()
        temporary.createNewFile()
        restrictToOwner(temporary)
        temporary.writeText(
            json.encodeToString(
                StoredDevices.serializer(),
                StoredDevices(kept.devices, forgotten = kept.forgotten),
            )
        )
        moveInPlace(temporary, file)
    }

    /** @property forgotten the devices forgotten and when (absent from a file of before) */
    @Serializable
    private data class StoredDevices(
        val devices: List<PairedDevice>,
        val version: Int = 1,
        val forgotten: Map<String, Long> = emptyMap(),
    )

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            prettyPrint = true
            encodeDefaults = true
        }
    }
}
