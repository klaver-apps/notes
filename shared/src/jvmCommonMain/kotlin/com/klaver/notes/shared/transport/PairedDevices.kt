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

/** The devices paired with this one. Safe to call from any thread. */
interface PairedDeviceStore {
    fun all(): List<PairedDevice>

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

    /** [listener] is called with the new list after each change, on the thread that made it. */
    fun addListener(listener: (List<PairedDevice>) -> Unit)

    fun removeListener(listener: (List<PairedDevice>) -> Unit)
}

/** The paired devices in memory only: tests, and the base of [FilePairedDeviceStore]. */
open class MemoryPairedDeviceStore(initial: List<PairedDevice> = emptyList()) : PairedDeviceStore {
    private val listeners = CopyOnWriteArrayList<(List<PairedDevice>) -> Unit>()
    private var devices: List<PairedDevice> = initial

    @Synchronized
    override fun all(): List<PairedDevice> {
        reload()?.let { devices = it }
        return devices
    }

    /** Called before the list is read: a list to take in place of the one held, else `null`. */
    protected open fun reload(): List<PairedDevice>? = null

    override fun save(device: PairedDevice) = change { current ->
        if (current.any { it.id == device.id }) {
            current.map { if (it.id == device.id) device else it }
        } else {
            current + device
        }
    }

    override fun update(id: String, edit: (PairedDevice) -> PairedDevice): Boolean {
        var known = false
        change { current ->
            known = current.any { it.id == id }
            // (its identity is never changed)
            current.map { if (it.id == id) edit(it).copy(id = id) else it }
        }
        return known
    }

    override fun remove(id: String): Boolean {
        var removed = false
        change { current ->
            removed = current.any { it.id == id }
            current.filter { it.id != id }
        }
        return removed
    }

    private fun change(transform: (List<PairedDevice>) -> List<PairedDevice>) {
        val changed: List<PairedDevice>
        synchronized(this) {
            val before = all()
            changed = transform(before)
            if (changed == before) return
            persist(changed)
            devices = changed
        }
        listeners.forEach { it(changed) }
    }

    /** Called before a change is taken; throwing keeps the list as it was. */
    protected open fun persist(devices: List<PairedDevice>) = Unit

    protected fun replaceAll(devices: List<PairedDevice>) {
        synchronized(this) { this.devices = devices }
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
 * the list is empty meanwhile, a change is refused ([IOException]), and the file is read again the
 * next time the list is asked for. The pairings are never lost without a word (sous-étape 23).
 */
class FilePairedDeviceStore(private val file: File) : MemoryPairedDeviceStore() {
    /** The file is there and could not be read (or kept beside): it must not be written over. */
    private var unread = false

    init {
        read()?.let(::replaceAll)
    }

    /** The devices of the file; `null`, and [unread] set, when it can't be read now. */
    private fun read(): List<PairedDevice>? {
        unread = false
        if (!file.isFile) return emptyList()
        return try {
            val text = file.readText()
            try {
                json.decodeFromString(StoredDevices.serializer(), text).devices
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

    private fun keepUnreadable(text: String): List<PairedDevice> {
        File(file.path + ".unreadable").writeText(text)
        return emptyList()
    }

    override fun reload(): List<PairedDevice>? = if (unread) read() else null

    override fun persist(devices: List<PairedDevice>) {
        if (unread) throw IOException("The paired devices can't be read: not written over")
        file.absoluteFile.parentFile?.mkdirs()
        val temporary = File(file.absoluteFile.parentFile, file.name + ".tmp")
        temporary.delete()
        temporary.createNewFile()
        restrictToOwner(temporary)
        temporary.writeText(json.encodeToString(StoredDevices.serializer(), StoredDevices(devices)))
        moveInPlace(temporary, file)
    }

    @Serializable
    private data class StoredDevices(val devices: List<PairedDevice>, val version: Int = 1)

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            prettyPrint = true
            encodeDefaults = true
        }
    }
}
