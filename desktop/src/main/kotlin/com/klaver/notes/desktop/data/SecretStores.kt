package com.klaver.notes.desktop.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.Base64

/** A place that keeps one secret (the [MasterKey]) between two launches of the app. */
interface SecretStore {
    /**
     * The secret, `null` if this place holds none.
     *
     * @throws IOException if the place can't be reached (wallet closed and not opened by the user,
     *   no session bus, file unreadable): nothing is known about the secret
     */
    fun read(): ByteArray?

    /** @throws IOException if the secret could not be kept */
    fun write(secret: ByteArray)

    /** Forgets the secret (trials and tests; the app never does it by itself). */
    fun delete()
}

/**
 * The secret in a file that only the user of the session can read (`rw-------`), like a key of SSH:
 * what protects it is the rights of the file, nothing else. Used when the desktop has no wallet,
 * and for every data folder that is not the one of the user (trials, tests).
 */
class FileSecretStore(private val file: File) : SecretStore {
    override fun read(): ByteArray? {
        if (!file.isFile) return null
        return try {
            Base64.getDecoder().decode(file.readText().trim())
        } catch (e: IllegalArgumentException) {
            throw IOException("Key file unreadable: ${file.path}", e)
        }
    }

    override fun write(secret: ByteArray) {
        val folder = file.absoluteFile.parentFile
        folder.mkdirs()
        // Made closed to the others before anything is written in it, then put in place in one go
        val temporary = File(folder, file.name + ".tmp")
        Files.deleteIfExists(temporary.toPath())
        Files.createFile(
            temporary.toPath(),
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
        )
        temporary.writeText(Base64.getEncoder().encodeToString(secret) + "\n")
        Files.move(
            temporary.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    override fun delete() {
        Files.deleteIfExists(file.toPath())
    }
}

/**
 * The wallet answered that it was not opened: the user refused to open it (or to let Notes use it).
 * Asking again at once would ask the user again (sous-étape 16: the start with the session waits
 * for the wallet, but not after a refusal).
 */
class WalletRefusedException(message: String) : IOException(message)

/**
 * The secret in KDE Wallet (the password manager of Plasma, opened with the session): the entry
 * [entry] of the folder [folder] of the wallet [wallet], as text (Base64). The app talks to the
 * wallet daemon on the session bus ([SessionBus]); the tool `kwallet-query` is not used (the one of
 * KDE Frameworks 6.13 can't create an entry, and a secret has no place on a command line).
 *
 * If the wallet is closed, the daemon asks the user for its password and the call waits
 * ([OPEN_TIMEOUT_MILLIS]). Depending on the settings of the wallet, it can also ask whether the app
 * "Notes" may use it.
 *
 * @param wallet `null`: the default wallet of the user (usually `kdewallet`)
 */
internal class KWalletSecretStore(
    private val wallet: String? = null,
    private val folder: String = FOLDER,
    private val entry: String,
    private val connect: () -> SessionBus = { SessionBus.connect() },
) : SecretStore {

    override fun read(): ByteArray? = withWallet { session ->
        if (!session.callBoolean("hasFolder", "is", session.handle, folder)) return@withWallet null
        if (!session.callBoolean("hasEntry", "iss", session.handle, folder, entry)) {
            return@withWallet null
        }
        val text = session.call("readPassword", "iss", session.handle, folder, entry) as String
        try {
            Base64.getDecoder().decode(text.trim())
        } catch (e: IllegalArgumentException) {
            throw IOException("Entry of the wallet unreadable: $folder/$entry", e)
        }
    }

    override fun write(secret: ByteArray) = withWallet { session ->
        if (!session.callBoolean("hasFolder", "is", session.handle, folder)) {
            if (!session.callBoolean("createFolder", "is", session.handle, folder)) {
                throw IOException("Folder not made in the wallet: $folder")
            }
        }
        val text = Base64.getEncoder().encodeToString(secret)
        val result = session.call("writePassword", "isss", session.handle, folder, entry, text)
        if (result != 0) throw IOException("Entry not written in the wallet (code $result)")
        session.sync()
    }

    override fun delete() = withWallet { session ->
        if (
            session.callBoolean("hasFolder", "is", session.handle, folder) &&
                session.callBoolean("hasEntry", "iss", session.handle, folder, entry)
        ) {
            session.call("removeEntry", "iss", session.handle, folder, entry)
            session.sync()
        }
    }

    private class WalletSession(
        private val bus: SessionBus,
        private val service: Service,
        val handle: Int,
    ) {
        /** Every call of the wallet ends with the name of the app that makes it. */
        fun call(member: String, signature: String, vararg arguments: Any): Any? =
            bus.call(
                    service.name,
                    service.path,
                    INTERFACE,
                    member,
                    signature + "s",
                    arguments.toList() + APP_ID,
                )
                .firstOrNull()

        fun callBoolean(member: String, signature: String, vararg arguments: Any): Boolean =
            call(member, signature, *arguments) == true

        /** Asks the daemon to write the wallet to the disk now (a method that never answers). */
        fun sync() {
            bus.call(
                service.name,
                service.path,
                INTERFACE,
                "sync",
                "is",
                listOf(handle, APP_ID),
                expectReply = false,
            )
            // A call that is answered, so that the one before is known to have been received
            // before the connection is closed
            callBoolean("hasFolder", "is", handle, FOLDER)
        }
    }

    private fun <T> withWallet(block: (WalletSession) -> T): T =
        try {
            connect().use { bus ->
                val service = service(bus)
                val name =
                    wallet
                        ?: bus.call(service.name, service.path, INTERFACE, "localWallet").single()
                val handle =
                    bus.call(
                            service.name,
                            service.path,
                            INTERFACE,
                            "open",
                            "sxs",
                            listOf(name, 0L, APP_ID),
                            timeoutMillis = OPEN_TIMEOUT_MILLIS,
                        )
                        .single() as Int
                if (handle < 0) throw WalletRefusedException("Wallet not opened: $name")
                block(WalletSession(bus, service, handle))
            }
        } catch (e: ClassCastException) {
            throw IOException("Unexpected answer of the wallet", e)
        } catch (e: NoSuchElementException) {
            throw IOException("Unexpected answer of the wallet", e)
        }

    private data class Service(val name: String, val path: String)

    companion object {
        /** The name the wallet shows for the app, and the folder of its entries. */
        const val APP_ID = "Notes"
        const val FOLDER = "Notes"
        const val OPEN_TIMEOUT_MILLIS = 120_000L
        private const val INTERFACE = "org.kde.KWallet"
        private val SERVICES =
            listOf(
                Service("org.kde.kwalletd6", "/modules/kwalletd6"),
                Service("org.kde.kwalletd5", "/modules/kwalletd5"),
            )

        /** The wallet daemon that answers on this bus and is enabled by the user. */
        private fun service(bus: SessionBus): Service {
            var failure: IOException? = null
            for (service in SERVICES) {
                try {
                    val enabled =
                        bus.call(service.name, service.path, INTERFACE, "isEnabled").single()
                    if (enabled == true) return service
                    failure = IOException("KDE Wallet is disabled")
                } catch (e: BusCallException) {
                    failure = failure ?: e
                }
            }
            throw failure ?: IOException("No KDE Wallet")
        }

        /**
         * Whether a wallet could keep a secret here: a session bus and an enabled wallet daemon.
         * Opens nothing and asks the user nothing.
         */
        fun isAvailable(connect: () -> SessionBus = { SessionBus.connect() }): Boolean =
            try {
                connect().use { service(it) }
                true
            } catch (_: IOException) {
                false
            }
    }
}
