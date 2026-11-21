package com.klaver.notes.data.sync

import android.content.ContextWrapper
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.Converters
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.log
import com.klaver.notes.utils.resolveAttachmentFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The fingerprints of the files of the attachments (SHA-256 of their content), by which two devices
 * know whether they have the same file without sending it.
 *
 * A fingerprint is computed when it is asked for ([of]) or by [refresh], always on
 * [Dispatchers.IO], then kept in the database ([AttachmentHash]) while the file keeps its size and
 * its date: the file of an attachment is written once, under a name of its own, and never changed.
 */
object AttachmentHashes {

    private const val TAG = "AttachmentHashes"
    private const val BUFFER_SIZE = 256 * 1024

    /**
     * The fingerprint of the attachment [name] of [subfolder] (SUBFOLDER_IMAGES, SUBFOLDER_FILES,
     * SUBFOLDER_AUDIOS), computed if it is not known yet or if the file changed. `null` if the file
     * is missing or can't be read, or if the database is not available.
     */
    suspend fun of(context: ContextWrapper, subfolder: String, name: String): AttachmentHash? =
        withContext(Dispatchers.IO) {
            val dao =
                NotesDatabase.getDatabase(context).value?.getSyncDao() ?: return@withContext null
            of(context, dao, subfolder, name, dao.getAttachmentHash(subfolder, name))
        }

    private suspend fun of(
        context: ContextWrapper,
        dao: SyncDao,
        subfolder: String,
        name: String,
        known: AttachmentHash?,
    ): AttachmentHash? {
        val file = context.resolveAttachmentFile(subfolder, name)
        if (file == null || !file.isFile) return null
        val size = file.length()
        val lastModified = file.lastModified()
        if (known != null && known.size == size && known.lastModified == lastModified) return known
        val sha256 =
            try {
                file.sha256()
            } catch (e: IOException) {
                context.log(TAG, "Could not read the attachment '$name'", throwable = e)
                return null
            }
        // Changed while it was read (never expected): not kept, computed again next time
        if (file.length() != size || file.lastModified() != lastModified) return null
        return AttachmentHash(subfolder, name, sha256, size, lastModified).also {
            dao.insertAttachmentHash(it)
        }
    }

    /**
     * Computes the fingerprints missing for the attachments of all the notes, and forgets those of
     * the attachments no note has any more. Can be stopped (cancelled) and started again: what is
     * computed is kept. Returns how many were computed.
     */
    suspend fun refresh(context: ContextWrapper): Int =
        withContext(Dispatchers.IO) {
            val database = NotesDatabase.getDatabase(context).value ?: return@withContext 0
            val dao = database.getSyncDao()
            val referenced = referenced(database)
            val known = dao.getAttachmentHashes()
            known
                .filter { (it.subfolder to it.name) !in referenced }
                .forEach { dao.deleteAttachmentHash(it.subfolder, it.name) }
            val knownByKey = known.associateBy { it.subfolder to it.name }
            var computed = 0
            referenced.forEach { key ->
                ensureActive()
                val before = knownByKey[key]
                val hash = of(context, dao, key.first, key.second, before)
                if (hash != null && hash != before) computed++
            }
            computed
        }

    /**
     * A file of this device whose content has the fingerprint [sha256], among the attachments of
     * the notes: `null` if there is none (its fingerprint is checked again if the file changed).
     */
    suspend fun find(context: ContextWrapper, sha256: String): File? =
        withContext(Dispatchers.IO) {
            val dao =
                NotesDatabase.getDatabase(context).value?.getSyncDao() ?: return@withContext null
            dao.getAttachmentHashesBySha256(sha256.lowercase()).firstNotNullOfOrNull { known ->
                of(context, dao, known.subfolder, known.name, known)
                    ?.takeIf { it.sha256 == known.sha256 }
                    ?.let { context.resolveAttachmentFile(it.subfolder, it.name) }
            }
        }

    /** The attachments the notes have: folder and name of file. */
    private fun referenced(database: NotesDatabase): Set<Pair<String, String>> {
        val dao = database.getBaseNoteDao()
        val result = LinkedHashSet<Pair<String, String>>()
        dao.getAllImages().forEach { json ->
            Converters.jsonToFiles(json).mapTo(result) { SUBFOLDER_IMAGES to it.localName }
        }
        dao.getAllFiles().forEach { json ->
            Converters.jsonToFiles(json).mapTo(result) { SUBFOLDER_FILES to it.localName }
        }
        dao.getAllAudios().forEach { json ->
            Converters.jsonToAudios(json).mapTo(result) { SUBFOLDER_AUDIOS to it.name }
        }
        // The files of the pages of the documents are attachments like the others
        dao.getAllPages().forEach { json ->
            Converters.jsonToPages(json).attachmentKeys().mapTo(result) { (kind, name) ->
                kind.subfolder to name
            }
        }
        return result
    }

    /** SHA-256 of the content of this file, in hexadecimal (lower case). */
    fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
