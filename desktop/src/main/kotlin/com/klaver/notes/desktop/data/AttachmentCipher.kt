package com.klaver.notes.desktop.data

import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The file of an attachment is damaged, cut short, or was not written with this key. */
class AttachmentUnreadableException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * How the file of an attachment is encrypted on the disk.
 *
 * ```
 * "NOTESATT"   8 bytes
 * version      1 byte (1)
 * salt         16 random bytes: the key of the file is derived from the key of the attachments and it
 * chunks       the content cut in chunks of 64 KiB, each encrypted with AES-256-GCM (16 bytes of
 *              authentication after each); the last chunk is shorter, or empty
 * ```
 *
 * The nonce of a chunk is its number (11 bytes) and whether it is the last one (1 byte): chunks
 * can't be reordered, removed, or the file cut short without the reading failing (the construction
 * "STREAM", as the file format of `age`). Reading can start at any chunk (playing a recording from
 * the middle), writing can go on after an interruption at the end of the last whole chunk (a file
 * received in several times).
 */
internal object AttachmentCipher {
    const val CHUNK_BYTES = 64 * 1024
    const val TAG_BYTES = 16
    private const val SALT_BYTES = 16
    private const val VERSION = 1
    private val MAGIC = "NOTESATT".toByteArray(Charsets.US_ASCII)
    val HEADER_BYTES = MAGIC.size + 1 + SALT_BYTES
    private const val ENCRYPTED_CHUNK_BYTES = CHUNK_BYTES + TAG_BYTES
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = TAG_BYTES * 8
    private const val AES_GCM = "AES/GCM/NoPadding"
    private val FILE_KEY_INFO = "attachment file v1".toByteArray()

    private val random = SecureRandom()

    /**
     * The size of the content of an encrypted file of [encryptedLength] bytes.
     *
     * @throws AttachmentUnreadableException if no file has this length
     */
    fun contentLength(encryptedLength: Long): Long {
        val chunks = encryptedLength - HEADER_BYTES
        val last = chunks % ENCRYPTED_CHUNK_BYTES
        if (chunks < TAG_BYTES || last in 1 until TAG_BYTES) {
            throw AttachmentUnreadableException("Encrypted file cut short")
        }
        val whole = chunks / ENCRYPTED_CHUNK_BYTES
        return whole * CHUNK_BYTES + if (last == 0L) 0 else last - TAG_BYTES
    }

    private fun fileKey(key: ByteArray, salt: ByteArray) =
        SecretKeySpec(hkdfSha256(key, salt, FILE_KEY_INFO, MasterKey.SIZE), "AES")

    private fun cipher(mode: Int, key: SecretKeySpec, index: Long, last: Boolean): Cipher {
        val nonce = ByteBuffer.allocate(NONCE_BYTES)
        // 11 bytes of counter (the 8 low ones are enough), 1 byte of flag
        nonce.position(NONCE_BYTES - 1 - Long.SIZE_BYTES)
        nonce.putLong(index)
        nonce.put(if (last) 1 else 0)
        return Cipher.getInstance(AES_GCM).apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce.array()))
        }
    }

    /**
     * Writes an encrypted file from its content, given in order. What is written is kept at the end
     * of each whole chunk: after an interruption, [resume] goes on from [resumableLength].
     */
    class Writer
    private constructor(
        private val file: RandomAccessFile,
        private val key: SecretKeySpec,
        private var chunks: Long,
        private val digest: MessageDigest,
    ) : Closeable {
        private val buffer = ByteArray(CHUNK_BYTES)
        private var buffered = 0
        private var finished = false

        /** The bytes of the content given so far. */
        val length: Long
            get() = chunks * CHUNK_BYTES + buffered

        /** The bytes of the content that are on the disk for good: where [resume] goes on. */
        val resumableLength: Long
            get() = chunks * CHUNK_BYTES

        fun write(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) {
            check(!finished)
            digest.update(bytes, offset, length)
            var from = offset
            var left = length
            while (left > 0) {
                // A whole chunk is only written once more content follows: it is not the last one
                if (buffered == CHUNK_BYTES) writeChunk(last = false)
                val take = minOf(left, CHUNK_BYTES - buffered)
                bytes.copyInto(buffer, buffered, from, from + take)
                buffered += take
                from += take
                left -= take
            }
        }

        fun write(input: InputStream) {
            val bytes = ByteArray(CHUNK_BYTES)
            while (true) {
                val read = input.read(bytes)
                if (read < 0) break
                write(bytes, 0, read)
            }
        }

        private fun writeChunk(last: Boolean) {
            val encrypted =
                cipher(Cipher.ENCRYPT_MODE, key, chunks, last).doFinal(buffer, 0, buffered)
            file.write(encrypted)
            if (!last) {
                chunks++
                buffered = 0
            }
        }

        /**
         * Writes the end of the file and makes sure it is on the disk.
         *
         * @return the SHA-256 of the whole content
         */
        fun finish(): ByteArray {
            check(!finished)
            writeChunk(last = true)
            finished = true
            file.fd.sync()
            file.close()
            return digest.digest()
        }

        /** Without [finish]: the file stays unfinished, to [resume] or to delete. */
        override fun close() = file.close()

        companion object {
            /** Starts [target] anew. */
            fun create(target: File, key: ByteArray): Writer {
                target.absoluteFile.parentFile.mkdirs()
                val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
                val file = RandomAccessFile(target, "rw")
                try {
                    file.setLength(0)
                    file.write(MAGIC)
                    file.write(VERSION)
                    file.write(salt)
                } catch (e: IOException) {
                    file.close()
                    throw e
                }
                return Writer(file, fileKey(key, salt), 0, MessageDigest.getInstance("SHA-256"))
            }

            /**
             * Goes on with the unfinished file [target]: what is after its last whole chunk is
             * dropped, the rest is read again (its fingerprint goes on from there).
             *
             * @throws AttachmentUnreadableException if what is there can't be read: start anew
             */
            fun resume(target: File, key: ByteArray): Writer {
                val file = RandomAccessFile(target, "rw")
                try {
                    val fileKey = fileKey(key, readHeader(file))
                    val whole = (file.length() - HEADER_BYTES) / ENCRYPTED_CHUNK_BYTES
                    file.setLength(HEADER_BYTES + whole * ENCRYPTED_CHUNK_BYTES)
                    val digest = MessageDigest.getInstance("SHA-256")
                    val encrypted = ByteArray(ENCRYPTED_CHUNK_BYTES)
                    for (index in 0 until whole) {
                        file.readFully(encrypted)
                        digest.update(
                            decrypt(fileKey, index, last = false, encrypted, encrypted.size)
                        )
                    }
                    return Writer(file, fileKey, whole, digest)
                } catch (e: IOException) {
                    file.close()
                    throw e
                }
            }
        }
    }

    private fun readHeader(file: RandomAccessFile): ByteArray {
        val header = ByteArray(HEADER_BYTES)
        try {
            file.seek(0)
            file.readFully(header)
        } catch (e: EOFException) {
            throw AttachmentUnreadableException("Encrypted file cut short", e)
        }
        if (
            !header.copyOf(MAGIC.size).contentEquals(MAGIC) || header[MAGIC.size].toInt() != VERSION
        ) {
            throw AttachmentUnreadableException("Not an encrypted attachment of this version")
        }
        return header.copyOfRange(MAGIC.size + 1, HEADER_BYTES)
    }

    private fun decrypt(
        key: SecretKeySpec,
        index: Long,
        last: Boolean,
        encrypted: ByteArray,
        length: Int,
    ): ByteArray =
        try {
            cipher(Cipher.DECRYPT_MODE, key, index, last).doFinal(encrypted, 0, length)
        } catch (e: GeneralSecurityException) {
            throw AttachmentUnreadableException("Encrypted file damaged or of another key", e)
        }

    /**
     * The content of the encrypted file [source]. [skip] jumps without reading what is skipped.
     *
     * @throws AttachmentUnreadableException (when opened or when read) if the file is damaged, cut
     *   short, or of another key
     */
    class Reader(source: File, key: ByteArray) : InputStream() {
        private val file = RandomAccessFile(source, "r")
        private val key: SecretKeySpec
        private val chunkCount: Long

        /** The size of the content. */
        val length: Long
        private var position = 0L
        private var chunk = ByteArray(0)
        private var chunkIndex = -1L

        init {
            try {
                this.key = fileKey(key, readHeader(file))
                length = contentLength(file.length())
                val encrypted = file.length() - HEADER_BYTES
                chunkCount = (encrypted + ENCRYPTED_CHUNK_BYTES - 1) / ENCRYPTED_CHUNK_BYTES
                // Nothing will be read of an empty content: its only chunk is checked now
                if (length == 0L) load(0)
            } catch (e: IOException) {
                file.close()
                throw e
            }
        }

        private fun load(index: Long) {
            if (index == chunkIndex) return
            val last = index == chunkCount - 1
            val start = HEADER_BYTES + index * ENCRYPTED_CHUNK_BYTES
            val size = minOf(ENCRYPTED_CHUNK_BYTES.toLong(), file.length() - start).toInt()
            val encrypted = ByteArray(size)
            file.seek(start)
            file.readFully(encrypted)
            chunk = decrypt(key, index, last, encrypted, size)
            chunkIndex = index
        }

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and BYTE_MASK
        }

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (position >= this.length) return -1
            load(position / CHUNK_BYTES)
            val inChunk = (position % CHUNK_BYTES).toInt()
            val take = minOf(length, chunk.size - inChunk)
            chunk.copyInto(bytes, offset, inChunk, inChunk + take)
            position += take
            return take
        }

        override fun skip(count: Long): Long {
            val skipped = count.coerceIn(0, length - position)
            position += skipped
            return skipped
        }

        override fun available(): Int =
            (length - position).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        override fun close() = file.close()

        private companion object {
            const val BYTE_MASK = 0xFF
        }
    }
}
