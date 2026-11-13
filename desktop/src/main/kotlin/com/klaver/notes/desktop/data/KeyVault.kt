package com.klaver.notes.desktop.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Where the user wants the key of the data to be kept (`--key-store`, `NOTES_KEY_STORE`). */
enum class KeyStorePreference {
    /**
     * The wallet of the desktop for the data folder of the user, when there is one; a file of the
     * data folder otherwise (no wallet, or a data folder given for a trial: the wallet of the user
     * is not filled with the keys of trials).
     */
    AUTO,

    /** The wallet of the desktop, or nothing: the app doesn't start without it. */
    WALLET,

    /** A file of the data folder, protected by its rights only. */
    FILE;

    companion object {
        const val ENV = "NOTES_KEY_STORE"

        /** @throws IllegalArgumentException if [text] is not `auto`, `wallet` or `file` */
        fun parse(text: String): KeyStorePreference =
            entries.firstOrNull { it.name.equals(text.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Stockage de la clé inconnu : $text (auto, wallet ou file)"
                )
    }
}

/** The key of the data can't be had now; the data is untouched. */
open class KeyUnavailableException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * There is data but the place that kept its key holds no key any more: the data can't be read. It
 * is never deleted by the app.
 */
class KeyLostException(message: String) : KeyUnavailableException(message)

/** Where the key of a data folder is kept. */
enum class KeyPlace {
    WALLET,
    FILE,
}

/**
 * Where the key of a data folder is kept, for the settings.
 *
 * @property movedFromFile in the wallet, after having been kept in a file: the file was deleted,
 *   the data can't be read without the wallet any more
 */
data class KeyStatus(val place: KeyPlace, val movedFromFile: Boolean)

/**
 * Finds the [MasterKey] of a data folder, or makes it the first time.
 *
 * Where the key is kept is written in the data folder (`key.json`, nothing secret): the wallet
 * entry or the file. Once chosen, the place doesn't change by itself: a key in the wallet is never
 * looked for in a file, and the other way round.
 * - First launch: the place follows the [KeyStorePreference]. The key is written, read again, and
 *   only then used.
 * - Later: the key is read where `key.json` says. If the place can't be reached (wallet not opened)
 *   the app can't read its data now ([KeyUnavailableException]); if the place holds no key any more
 *   while there is data, the data is lost for the app ([KeyLostException]) and left untouched.
 * - The one exception: the key of the data folder of the user that went to a file only because the
 *   wallet didn't answer when it was made (`"walletLater"` in `key.json`) is moved to the wallet at
 *   the first launch where the wallet answers (sous-étape 21): written there, read back, `key.json`
 *   switched, then `master.key` deleted. Until then, or if any step fails, it stays in its file.
 *
 * @param isUserDataDir whether [dataDir] is the data folder of the user, not one given for a trial
 */
internal class KeyVault(
    private val dataDir: File,
    private val preference: KeyStorePreference = KeyStorePreference.AUTO,
    private val isUserDataDir: Boolean = false,
    private val random: SecureRandom = SecureRandom(),
    private val walletAvailable: () -> Boolean = { KWalletSecretStore.isAvailable() },
    private val walletStore: (entry: String) -> SecretStore = { KWalletSecretStore(entry = it) },
) {
    private val descriptorFile = File(dataDir, DESCRIPTOR_FILE)

    /**
     * What [open] found.
     *
     * @property created whether the key was made by this call
     * @property walletFailure why the wallet was given up for a file when the key was made, or why
     *   the key in a file could not be moved to the wallet this time
     * @property movedToWallet whether this call moved the key from its file to the wallet
     */
    class Opened(
        val key: MasterKey,
        val place: KeyPlace,
        val created: Boolean,
        val walletFailure: IOException? = null,
        val movedToWallet: Boolean = false,
    )

    /**
     * @param hasData whether something encrypted with the key exists already (the database)
     * @throws KeyUnavailableException see the class
     */
    fun open(hasData: Boolean): Opened {
        val descriptor = readDescriptor()
        if (descriptor == null) {
            if (hasData) {
                throw KeyLostException(
                    "${descriptorFile.path} is missing: the key of the data can't be found"
                )
            }
            return create()
        }
        val store = storeOf(descriptor)
        val secret =
            try {
                store.read()
            } catch (e: IOException) {
                throw KeyUnavailableException(
                    "The key of the data can't be read (${descriptor.store}): ${e.message}",
                    e,
                )
            }
        if (secret != null) {
            if (secret.size != MasterKey.SIZE) {
                throw KeyUnavailableException("The key kept (${descriptor.store}) is not a key")
            }
            val key = MasterKey(secret)
            if (
                descriptor.walletLater &&
                    preference == KeyStorePreference.AUTO &&
                    isUserDataDir &&
                    walletAvailable()
            ) {
                return moveToWallet(key)
            }
            return Opened(key, descriptor.place, created = false)
        }
        if (hasData) {
            throw KeyLostException(
                "The key of the data is gone from where it was kept (${descriptor.store})"
            )
        }
        // Nothing was ever encrypted with the lost key: a new one, in the same place
        val key = MasterKey.generate(random)
        try {
            keep(store, key)
        } catch (e: IOException) {
            throw KeyUnavailableException(
                "The key can't be kept (${descriptor.store}): ${e.message}",
                e,
            )
        }
        return Opened(key, descriptor.place, created = true)
    }

    private fun create(): Opened {
        val key = MasterKey.generate(random)
        val useWallet =
            when (preference) {
                KeyStorePreference.WALLET -> true
                KeyStorePreference.FILE -> false
                KeyStorePreference.AUTO -> isUserDataDir && walletAvailable()
            }
        var walletFailure: IOException? = null
        if (useWallet) {
            val descriptor =
                Descriptor(store = STORE_WALLET, entry = ENTRY_PREFIX + randomHex(ENTRY_ID_BYTES))
            try {
                keep(storeOf(descriptor), key)
                writeDescriptor(descriptor)
                return Opened(key, KeyPlace.WALLET, created = true)
            } catch (e: IOException) {
                if (preference == KeyStorePreference.WALLET) {
                    throw KeyUnavailableException(
                        "The key can't be kept in the wallet: ${e.message}",
                        e,
                    )
                }
                // AUTO: the wallet doesn't work here, the file does
                walletFailure = e
            }
        }
        // In a file only because the wallet doesn't work now: moved there once it does
        val descriptor =
            Descriptor(
                store = STORE_FILE,
                walletLater = preference == KeyStorePreference.AUTO && isUserDataDir,
            )
        try {
            keep(storeOf(descriptor), key)
            writeDescriptor(descriptor)
        } catch (e: IOException) {
            throw KeyUnavailableException("The key can't be kept in a file: ${e.message}", e)
        }
        return Opened(key, KeyPlace.FILE, created = true, walletFailure = walletFailure)
    }

    /**
     * Moves [key], kept in its file because the wallet didn't answer when it was made, to the
     * wallet: written in a new entry and read back, `key.json` switched, then the file deleted. If
     * a step fails, the key stays in its file (an entry written is forgotten) and nothing is lost.
     */
    private fun moveToWallet(key: MasterKey): Opened {
        val wallet =
            Descriptor(
                store = STORE_WALLET,
                entry = ENTRY_PREFIX + randomHex(ENTRY_ID_BYTES),
                movedFromFile = true,
            )
        val store = storeOf(wallet)
        try {
            keep(store, key)
        } catch (e: IOException) {
            return Opened(key, KeyPlace.FILE, created = false, walletFailure = e)
        }
        try {
            writeDescriptor(wallet)
        } catch (e: IOException) {
            try {
                store.delete()
            } catch (_: IOException) {
                // An entry that nothing names: harmless
            }
            return Opened(key, KeyPlace.FILE, created = false, walletFailure = e)
        }
        // The wallet holds the key and key.json says so: the copy in clear goes
        try {
            FileSecretStore(File(dataDir, KEY_FILE)).delete()
        } catch (_: IOException) {
            // Left, never read again (key.json names the wallet)
        }
        return Opened(key, KeyPlace.WALLET, created = false, movedToWallet = true)
    }

    /** Writes the key and checks that the place gives it back: nothing is encrypted before. */
    private fun keep(store: SecretStore, key: MasterKey) {
        store.write(key.encoded())
        val back = store.read()
        if (back == null || !back.contentEquals(key.encoded())) {
            throw IOException("The key written was not read back")
        }
    }

    private fun storeOf(descriptor: Descriptor): SecretStore =
        when (descriptor.store) {
            STORE_WALLET ->
                walletStore(
                    descriptor.entry ?: throw KeyUnavailableException("No wallet entry in key.json")
                )
            STORE_FILE -> FileSecretStore(File(dataDir, KEY_FILE))
            else ->
                throw KeyUnavailableException(
                    "Key kept in a place this version doesn't know: ${descriptor.store}"
                )
        }

    private fun readDescriptor(): Descriptor? {
        if (!descriptorFile.isFile) return null
        return try {
            val content = Json.parseToJsonElement(descriptorFile.readText()).jsonObject
            Descriptor(
                store = content.getValue(KEY_STORE).jsonPrimitive.content,
                entry = (content[KEY_ENTRY] as? JsonPrimitive)?.takeIf { it.isString }?.content,
                walletLater =
                    (content[KEY_WALLET_LATER] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                        ?: false,
                movedFromFile =
                    (content[KEY_MOVED] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
                        ?: false,
            )
        } catch (e: SerializationException) {
            throw KeyUnavailableException("${descriptorFile.path} is unreadable", e)
        } catch (e: IllegalArgumentException) {
            throw KeyUnavailableException("${descriptorFile.path} is unreadable", e)
        } catch (e: NoSuchElementException) {
            throw KeyUnavailableException("${descriptorFile.path} is unreadable", e)
        } catch (e: IOException) {
            throw KeyUnavailableException("${descriptorFile.path} is unreadable", e)
        }
    }

    private fun writeDescriptor(descriptor: Descriptor) {
        dataDir.mkdirs()
        val content = buildJsonObject {
            put(KEY_VERSION, DESCRIPTOR_VERSION)
            put(KEY_STORE, descriptor.store)
            descriptor.entry?.let { put(KEY_ENTRY, it) }
            if (descriptor.walletLater) put(KEY_WALLET_LATER, true)
            if (descriptor.movedFromFile) put(KEY_MOVED, true)
        }
        val temporary = File(dataDir, "$DESCRIPTOR_FILE.tmp")
        temporary.writeText(content.toString() + "\n")
        Files.move(
            temporary.toPath(),
            descriptorFile.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    private fun randomHex(bytes: Int): String =
        ByteArray(bytes).also(random::nextBytes).joinToString("") { "%02x".format(it) }

    /**
     * What `key.json` says.
     *
     * @property store [STORE_WALLET] or [STORE_FILE]
     * @property entry with the wallet: the name of the entry (folder `Notes` of the default wallet)
     * @property walletLater with a file: the key of the data folder of the user went there only
     *   because the wallet didn't answer; moved to the wallet as soon as it does
     * @property movedFromFile with the wallet: the key was first kept in a file, then moved to the
     *   wallet (its file deleted); told in the settings (sous-étape 23)
     */
    private data class Descriptor(
        val store: String,
        val entry: String? = null,
        val walletLater: Boolean = false,
        val movedFromFile: Boolean = false,
    ) {
        val place: KeyPlace
            get() = if (store == STORE_WALLET) KeyPlace.WALLET else KeyPlace.FILE
    }

    companion object {
        /** Says where the key is kept; relative to the data folder. */
        const val DESCRIPTOR_FILE = "key.json"

        /** The key itself when it is kept in a file; relative to the data folder. */
        const val KEY_FILE = "master.key"
        private const val STORE_WALLET = "kwallet"
        private const val STORE_FILE = "file"
        private const val ENTRY_PREFIX = "master-key-"
        private const val ENTRY_ID_BYTES = 8
        private const val DESCRIPTOR_VERSION = 1
        private const val KEY_VERSION = "version"
        private const val KEY_STORE = "store"
        private const val KEY_ENTRY = "entry"
        private const val KEY_WALLET_LATER = "walletLater"
        private const val KEY_MOVED = "movedFromFile"

        /**
         * Where the key of the data folder [dataDir] is kept, as `key.json` says (nothing secret),
         * for the settings; `null` if it can't be told.
         */
        fun status(dataDir: File): KeyStatus? =
            try {
                KeyVault(dataDir).readDescriptor()?.let { KeyStatus(it.place, it.movedFromFile) }
            } catch (_: IOException) {
                null
            }
    }
}
