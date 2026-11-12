package com.klaver.notes.shared.transport

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.UnrecoverableKeyException
import java.security.cert.X509Certificate
import kotlinx.serialization.Serializable

/** What a device is, for its icon and its wording in the lists of devices. */
@Serializable
enum class DeviceKind {
    PHONE,
    DESKTOP,
}

/**
 * The key pair of this device and the certificate that carries its public key. The private key
 * never leaves the device (on Android it never leaves the Keystore).
 */
class DeviceIdentity(val privateKey: PrivateKey, val certificate: X509Certificate) {
    val publicKey: PublicKey
        get() = certificate.publicKey

    /** See [deviceIdOf]. */
    val id: String = deviceIdOf(certificate.publicKey)
}

/**
 * The identity of a device, the same on every device that knows it: the first 128 bits of the
 * SHA-256 of its public key, 32 hexadecimal characters in lower case. It can't be chosen nor
 * borrowed: a device proves that the key is its own each time a channel is opened. It is the
 * `device` of `SyncHello` and the `origin` of the changes received from this device.
 *
 * The identity is a name, not the proof: the devices compare whole keys ([PairedDevice.publicKey]).
 */
fun deviceIdOf(publicKey: PublicKey): String =
    MessageDigest.getInstance("SHA-256").digest(publicKey.encoded).take(DEVICE_ID_BYTES).toHex()

private const val DEVICE_ID_BYTES = 16

internal fun Iterable<Byte>.toHex(): String = joinToString("") { "%02x".format(it) }

/** This device as the others see it. */
class LocalDevice(val identity: DeviceIdentity, val name: String, val kind: DeviceKind) {
    val id: String
        get() = identity.id
}

/** Where the identity of this device is kept. */
fun interface IdentityStore {
    /**
     * The identity of this device, created the first time. The same one every time after that: a
     * new identity is another device for those it was paired with.
     *
     * @throws IOException if it can be neither read nor created
     */
    fun loadOrCreate(): DeviceIdentity
}

/**
 * The identity in a PKCS #12 file readable by its owner only (like the keys of SSH): what the
 * desktop app does, and the tests.
 *
 * @param password what closes the file. Without one, the file is only protected by its rights
 *   ([UNPROTECTED_PASSWORD], the file format wants a password). With one (the desktop app derives
 *   it from the key of its data, kept by the wallet of the desktop), a file written before without
 *   it is read and written again with it: the identity stays the same
 */
class Pkcs12IdentityStore(
    private val file: File,
    private val password: CharArray = UNPROTECTED_PASSWORD,
) : IdentityStore {
    @Synchronized
    override fun loadOrCreate(): DeviceIdentity {
        try {
            if (file.isFile) return load()
            val keyPair = SelfSignedCertificate.generateKeyPair()
            val certificate =
                SelfSignedCertificate.generate(
                    keyPair,
                    CERTIFICATE_NAME_PREFIX + deviceIdOf(keyPair.public),
                )
            val identity = DeviceIdentity(keyPair.private, certificate)
            store(identity)
            return identity
        } catch (e: GeneralSecurityException) {
            throw IOException("Identity of the device unusable: ${file.path}", e)
        }
    }

    private fun store(identity: DeviceIdentity) {
        val keyStore = KeyStore.getInstance(TYPE).apply { load(null, null) }
        keyStore.setKeyEntry(ALIAS, identity.privateKey, password, arrayOf(identity.certificate))
        file.absoluteFile.parentFile?.mkdirs()
        // Written beside, closed to the others, then put in place in one go
        val temporary = File(file.absoluteFile.parentFile, file.name + ".tmp")
        temporary.delete()
        temporary.createNewFile()
        restrictToOwner(temporary)
        temporary.outputStream().use { keyStore.store(it, password) }
        moveInPlace(temporary, file)
    }

    private fun load(): DeviceIdentity {
        val failure =
            try {
                return read(password)
            } catch (e: IOException) {
                e
            } catch (e: UnrecoverableKeyException) {
                e
            }
        if (!password.contentEquals(UNPROTECTED_PASSWORD)) {
            // Written before the file was closed by a password of its own
            val identity =
                try {
                    read(UNPROTECTED_PASSWORD)
                } catch (_: IOException) {
                    null
                } catch (_: UnrecoverableKeyException) {
                    null
                }
            if (identity != null) {
                store(identity)
                return identity
            }
        }
        throw IOException("The identity can't be read: ${file.path}", failure)
    }

    /** Fails if [password] is not the one of the file (how depends on the platform). */
    private fun read(password: CharArray): DeviceIdentity {
        val keyStore = KeyStore.getInstance(TYPE)
        file.inputStream().use { keyStore.load(it, password) }
        val key = keyStore.getKey(ALIAS, password) as? PrivateKey
        val certificate = keyStore.getCertificate(ALIAS) as? X509Certificate
        if (key == null || certificate == null) {
            throw IOException("No identity in ${file.path}")
        }
        return DeviceIdentity(key, certificate)
    }

    companion object {
        private const val TYPE = "PKCS12"
        private const val ALIAS = "notes-sync"

        /**
         * The password of a file that has none of its own: known to everyone, the key is then
         * protected by the rights of the file only.
         */
        val UNPROTECTED_PASSWORD: CharArray
            get() = "notes-sync".toCharArray()
    }
}

/** Common name written in the certificates: for a human who looks at one, nothing reads it. */
const val CERTIFICATE_NAME_PREFIX = "Notes "

internal fun restrictToOwner(file: File) {
    try {
        Files.setPosixFilePermissions(
            file.toPath(),
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
        )
    } catch (_: UnsupportedOperationException) {
        // Not a POSIX file system: the private folder of the app is the protection
    }
}

internal fun moveInPlace(temporary: File, file: File) {
    Files.move(
        temporary.toPath(),
        file.toPath(),
        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
    )
}
