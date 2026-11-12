package com.klaver.notes.desktop.data

import com.klaver.notes.shared.sync.AttachmentKind
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * The files of the attachments of the notes (images, files, recordings), kept encrypted in the data
 * folder ([AttachmentCipher]): a hidden note keeps its images hidden on the disk too.
 *
 * ```
 * attachments/images/<name>     NoteFile.localName of Note.images
 * attachments/files/<name>      NoteFile.localName of Note.files
 * attachments/audios/<name>     NoteAudio.name
 * attachments/partial/<sha256>  a file being received from another device
 * ```
 *
 * A file is named as in the note, the same name on every device; it belongs to one note. Its
 * fingerprint (SHA-256 of its content) and its size are computed while it is written and kept in
 * the database ([StoredAttachment]): the synchronisation exchanges the files by fingerprint.
 *
 * The functions block (they read and write the disk): never call them on the thread of the
 * interface.
 */
class AttachmentStore
internal constructor(
    private val directory: File,
    private val key: ByteArray,
    private val database: NotesDatabase,
) {
    /** Where the encrypted file of an attachment is, existing or not. */
    private fun file(kind: AttachmentKind, name: String): File {
        requireSafeName(name)
        return File(File(directory, kind.folder), name)
    }

    fun exists(kind: AttachmentKind, name: String): Boolean = file(kind, name).isFile

    /**
     * Adds the content read from [source] as the file [name] ([newAttachmentName] for a new
     * attachment) and returns its fingerprint. A file of this name is replaced.
     */
    fun add(kind: AttachmentKind, name: String, source: InputStream): StoredAttachment {
        val target = file(kind, name)
        val temporary = File(target.parentFile, "$name$TEMPORARY_SUFFIX")
        val writer = AttachmentCipher.Writer.create(temporary, key)
        try {
            writer.use {
                it.write(source)
                put(kind, name, temporary, target, it.length, it.finish().toHex())
            }
        } finally {
            Files.deleteIfExists(temporary.toPath())
        }
        return checkNotNull(info(kind, name))
    }

    /** [add] for a file of the computer chosen by the user. */
    fun add(kind: AttachmentKind, name: String, source: File): StoredAttachment =
        source.inputStream().use { add(kind, name, it) }

    private fun put(
        kind: AttachmentKind,
        name: String,
        written: File,
        target: File,
        size: Long,
        sha256: String,
    ) {
        target.parentFile.mkdirs()
        Files.move(
            written.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
        database.writeBlocking { putAttachment(StoredAttachment(kind, name, sha256, size)) }
    }

    /**
     * The fingerprint and the size of the file [name], `null` if this computer doesn't have the
     * file.
     */
    fun info(kind: AttachmentKind, name: String): StoredAttachment? {
        if (!exists(kind, name)) return null
        database
            .readBlocking { attachment(kind, name) }
            ?.let {
                return it
            }
        // A file without its row (put there by something else than this class): read once
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        var size = 0L
        open(kind, name).use { input ->
            val bytes = ByteArray(AttachmentCipher.CHUNK_BYTES)
            while (true) {
                val read = input.read(bytes)
                if (read < 0) break
                digest.update(bytes, 0, read)
                size += read
            }
        }
        val attachment = StoredAttachment(kind, name, digest.digest().toHex(), size)
        database.writeBlocking { putAttachment(attachment) }
        return attachment
    }

    /**
     * The content of the file [name], decrypted as it is read. `skip` jumps without reading (to
     * play a recording from the middle).
     *
     * @throws java.io.FileNotFoundException if this computer doesn't have the file
     * @throws AttachmentUnreadableException if the file is damaged
     */
    fun open(kind: AttachmentKind, name: String): InputStream =
        AttachmentCipher.Reader(file(kind, name), key)

    /** The whole content, for a small file (an image to show). */
    fun readBytes(kind: AttachmentKind, name: String): ByteArray =
        open(kind, name).use { it.readBytes() }

    /**
     * Writes the content of the file [name], decrypted, to [target] ("Save as", open elsewhere).
     */
    fun export(kind: AttachmentKind, name: String, target: File) {
        open(kind, name).use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    /** A file of this computer whose content has the fingerprint [sha256], `null` if none. */
    fun find(sha256: String): StoredAttachment? =
        database
            .readBlocking { attachmentsBySha256(sha256) }
            .firstOrNull { exists(it.kind, it.name) }

    /**
     * Copies the file [from] as [to] (the copy of a note that could not be merged has its own
     * files, `FileCopy`). Returns `null` if this computer doesn't have [from].
     */
    fun copy(kind: AttachmentKind, from: String, to: String): StoredAttachment? {
        val source = info(kind, from) ?: return null
        val target = file(kind, to)
        val temporary = File(target.parentFile, "$to$TEMPORARY_SUFFIX")
        try {
            Files.copy(
                file(kind, from).toPath(),
                temporary.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
            put(kind, to, temporary, target, source.size, source.sha256)
        } finally {
            Files.deleteIfExists(temporary.toPath())
        }
        return info(kind, to)
    }

    /** Deletes the file [name]; returns whether it was there. */
    fun delete(kind: AttachmentKind, name: String): Boolean {
        val deleted = Files.deleteIfExists(file(kind, name).toPath())
        database.writeBlocking { removeAttachment(kind, name) }
        return deleted
    }

    /**
     * Deletes the files no note names any more (the notes of the bin and the hidden ones count),
     * and the files left unfinished, when they were last written more than [olderThanMillis] ago: a
     * file just added to a note that is not saved yet, or just received before its note, is kept.
     * Returns how many files were deleted.
     */
    fun deleteUnused(
        olderThanMillis: Long = UNUSED_AFTER_MILLIS,
        now: Long = System.currentTimeMillis(),
    ): Int {
        val referenced = database.readBlocking { referencedAttachments() }
        var deleted = 0
        for (kind in AttachmentKind.entries) {
            val files = File(directory, kind.folder).listFiles() ?: continue
            for (file in files) {
                if (!file.isFile || now - file.lastModified() < olderThanMillis) continue
                if (file.name.endsWith(TEMPORARY_SUFFIX)) {
                    if (file.delete()) deleted++
                } else if ((kind to file.name) !in referenced && delete(kind, file.name)) {
                    deleted++
                }
            }
        }
        for (file in File(directory, PARTIAL_FOLDER).listFiles().orEmpty()) {
            if (file.isFile && now - file.lastModified() >= olderThanMillis && file.delete()) {
                deleted++
            }
        }
        // Rows of files that are gone
        for (attachment in database.readBlocking { attachments() }) {
            if (!exists(attachment.kind, attachment.name)) {
                database.writeBlocking { removeAttachment(attachment.kind, attachment.name) }
            }
        }
        return deleted
    }

    /**
     * Starts or goes on receiving the content of fingerprint [sha256] from another device. What was
     * received before an interruption is kept (by whole chunks of 64 KiB): ask the other device for
     * the rest from [Incoming.offset].
     */
    fun receive(sha256: String): Incoming {
        val fingerprint = sha256.lowercase()
        require(fingerprint.length == SHA256_HEX_LENGTH && fingerprint.all { it in HEX }) {
            "Not a fingerprint"
        }
        val partial = File(File(directory, PARTIAL_FOLDER), fingerprint)
        val writer =
            if (partial.isFile) {
                try {
                    AttachmentCipher.Writer.resume(partial, key)
                } catch (_: AttachmentUnreadableException) {
                    AttachmentCipher.Writer.create(partial, key)
                }
            } else {
                AttachmentCipher.Writer.create(partial, key)
            }
        return Incoming(fingerprint, partial, writer)
    }

    /** A file being received, see [receive]. */
    inner class Incoming
    internal constructor(
        val sha256: String,
        private val partial: File,
        private val writer: AttachmentCipher.Writer,
    ) : Closeable {
        /** The bytes of the content already kept when the reception (re)started. */
        val offset: Long = writer.resumableLength

        /** The bytes of the content received so far. */
        val length: Long
            get() = writer.length

        fun write(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) =
            writer.write(bytes, offset, length)

        /**
         * The content is complete: checks its fingerprint and puts it in place as the file [name].
         *
         * @throws IOException if the content received doesn't have the fingerprint announced; what
         *   was received is dropped
         */
        fun finish(kind: AttachmentKind, name: String): StoredAttachment {
            val target = file(kind, name)
            val size = writer.length
            val actual = writer.finish().toHex()
            if (actual != sha256) {
                partial.delete()
                throw IOException("Content received of another fingerprint than announced")
            }
            put(kind, name, partial, target, size, actual)
            return StoredAttachment(kind, name, actual, size)
        }

        /** Without [finish]: what was received is kept for the next [receive]. */
        override fun close() = writer.close()
    }

    companion object {
        /** The folder of the attachments, relative to the data folder. */
        const val FOLDER = "attachments"
        private const val PARTIAL_FOLDER = "partial"
        private const val TEMPORARY_SUFFIX = ".tmp"
        private const val MAX_NAME_BYTES = 200
        private const val SHA256_HEX_LENGTH = 64
        private const val HEX = "0123456789abcdef"

        /** A day: see [deleteUnused]. */
        const val UNUSED_AFTER_MILLIS = 24L * 60 * 60 * 1000

        private val AttachmentKind.folder: String
            get() =
                when (this) {
                    AttachmentKind.IMAGE -> "images"
                    AttachmentKind.FILE -> "files"
                    AttachmentKind.AUDIO -> "audios"
                }

        /**
         * A name for the file of a new attachment, as the Android app makes them: random, with the
         * extension of the original file (`jpg`, `m4a`…; empty for none).
         */
        fun newAttachmentName(extension: String = ""): String {
            val clean =
                extension.trim().trimStart('.').filter { it.isLetterOrDigit() }.take(MAX_EXTENSION)
            return UUID.randomUUID().toString() + if (clean.isEmpty()) "" else ".$clean"
        }

        private const val MAX_EXTENSION = 16

        /**
         * Whether [name] can be the name of the file of an attachment. The names come from the
         * notes, so from the other devices: one that would lead out of the folder is refused.
         */
        fun isSafeName(name: String): Boolean =
            name.isNotEmpty() &&
                name.toByteArray().size <= MAX_NAME_BYTES &&
                name != "." &&
                name != ".." &&
                !name.endsWith(TEMPORARY_SUFFIX) &&
                name.none { it == '/' || it == '\\' || it.code < CONTROL_CHARACTERS }

        private const val CONTROL_CHARACTERS = 0x20

        private fun requireSafeName(name: String) =
            require(isSafeName(name)) { "Not the name of an attachment file" }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
