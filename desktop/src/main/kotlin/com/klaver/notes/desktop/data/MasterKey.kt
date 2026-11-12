package com.klaver.notes.desktop.data

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The one secret of the app on this computer: 32 random bytes, kept by a [SecretStore] (the wallet
 * of the desktop, else a file of the data folder). Everything that is encrypted on the disk is
 * encrypted with a key derived from it ([hkdfSha256], one key per use):
 * - the database ([databaseKey]),
 * - the files of the attachments ([attachmentsKey]),
 * - the file that holds the private key of this computer for the synchronisation
 *   ([identityPassword]),
 * - the file that holds the password of the backups ([backupPasswordKey]).
 *
 * Losing it loses what is on this computer (not what is on the phone: the notes come back with the
 * next synchronisation, after a new pairing).
 */
class MasterKey(bytes: ByteArray) {
    private val bytes = bytes.copyOf()

    init {
        require(bytes.size == SIZE) { "A master key is $SIZE bytes" }
    }

    fun encoded(): ByteArray = bytes.copyOf()

    /** The raw key of the database (SQLCipher 4: 256 bits). */
    fun databaseKey(): ByteArray = derive("database")

    /** The key the keys of the files of the attachments are derived from ([AttachmentCipher]). */
    fun attachmentsKey(): ByteArray = derive("attachments")

    /** The password of the PKCS #12 file of the identity of this computer (`sync/identity.p12`). */
    fun identityPassword(): CharArray =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(derive("sync identity"))
            .toCharArray()

    /** The key of the file that keeps the password of the backups (`backup-password.bin`). */
    fun backupPasswordKey(): ByteArray = derive("backup password")

    private fun derive(use: String): ByteArray =
        hkdfSha256(bytes, salt = ByteArray(0), info = "$INFO_PREFIX$use".toByteArray(), SIZE)

    override fun equals(other: Any?): Boolean =
        other is MasterKey && java.security.MessageDigest.isEqual(bytes, other.bytes)

    override fun hashCode(): Int = bytes.contentHashCode()

    /** Never the key itself: this text can end up in a log. */
    override fun toString(): String = "MasterKey"

    companion object {
        const val SIZE = 32
        private const val INFO_PREFIX = "com.klaver.notes desktop v1 "

        fun generate(random: SecureRandom = SecureRandom()): MasterKey =
            MasterKey(ByteArray(SIZE).also(random::nextBytes))
    }
}

/** HKDF with HMAC-SHA256 (RFC 5869): [length] bytes derived from [key] for the use [info]. */
internal fun hkdfSha256(key: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
    require(length in 1..255 * HASH_BYTES)
    val mac = Mac.getInstance(HMAC)
    mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(HASH_BYTES) else salt, HMAC))
    val pseudoRandomKey = mac.doFinal(key)
    mac.init(SecretKeySpec(pseudoRandomKey, HMAC))
    val output = ByteArray(length)
    var block = ByteArray(0)
    var written = 0
    var counter = 1
    while (written < length) {
        mac.update(block)
        mac.update(info)
        mac.update(counter.toByte())
        block = mac.doFinal()
        val take = minOf(block.size, length - written)
        block.copyInto(output, written, 0, take)
        written += take
        counter++
    }
    return output
}

private const val HMAC = "HmacSHA256"
private const val HASH_BYTES = 32
