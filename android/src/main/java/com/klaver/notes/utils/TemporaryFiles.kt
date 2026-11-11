package com.klaver.notes.utils

import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The temporary files of the operations that can run at the same time in one folder: imports of
 * attachments (editors, sharing to Notes, imports of notes from other apps) and exports to PDF.
 *
 * Each operation gets its own file ([create]): two imports that shared one file, "Temp", mixed
 * their bytes and lost one of the files (BUG-8-01). The name, ".tmp-<uuid><suffix>", can't be taken
 * for an attachment (named "<uuid>.<extension>", see [isAttachmentFileName]), and its leading dot
 * hides it from the media scanner in the public folder.
 *
 * A file is in use from [create] to [release]: [deleteOrphans] never deletes it.
 */
object TemporaryFiles {

    const val PREFIX = ".tmp-"

    private const val TAG = "TemporaryFiles"

    /** Names of the files in use in this process (unique: a random UUID each). */
    private val inUse: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * A new empty file in [directory], used by nothing else, in use until [release]. Registered as
     * in use before it exists, so that [deleteOrphans] can never see it unregistered.
     *
     * @throws IOException if it can't be created (missing folder, storage removed)
     */
    fun create(directory: File, suffix: String = ".tmp"): File {
        while (true) {
            val file = File(directory, "$PREFIX${UUID.randomUUID()}$suffix")
            if (!inUse.add(file.name)) continue
            val created =
                try {
                    file.createNewFile()
                } catch (e: IOException) {
                    inUse.remove(file.name)
                    throw e
                }
            if (created) return file
            inUse.remove(file.name)
        }
    }

    /**
     * End of the use of [file]: deleted if it is still there (an operation that failed, or whose
     * result was copied elsewhere), else it was renamed to its final name.
     */
    fun release(file: File) {
        try {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Deleting the temporary file '${file.name}' failed")
            }
        } finally {
            inUse.remove(file.name)
        }
    }

    fun isTemporary(name: String) = name.startsWith(PREFIX)

    /**
     * Deletes the temporary files of [directory] left by operations cut short (app killed, device
     * turned off, storage full): those not in use and last written before [startedBefore], the
     * start of this process ([processStartTime]), as no operation of this process can have written
     * them earlier. Also, with the same conditions, the files named [legacyNames]: the temporary
     * files of the versions before, shared by all operations.
     *
     * @return the number of files deleted
     */
    fun deleteOrphans(
        directory: File,
        startedBefore: Long,
        legacyNames: Set<String> = emptySet(),
    ): Int {
        var deleted = 0
        directory
            .listFiles { file ->
                file.isFile && (isTemporary(file.name) || file.name in legacyNames)
            }
            ?.forEach { file ->
                // Checked last: a file in use is registered before it exists
                if (file.lastModified() < startedBefore && file.name !in inUse) {
                    if (file.delete()) {
                        deleted++
                    } else {
                        Log.w(TAG, "Deleting the temporary file left '${file.name}' failed")
                    }
                }
            }
        return deleted
    }

    /** When this process started, in the time of [System.currentTimeMillis]. */
    fun processStartTime(): Long =
        System.currentTimeMillis() -
            (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())
}
