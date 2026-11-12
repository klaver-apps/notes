package com.klaver.notes.desktop.attachments

import com.klaver.notes.desktop.AppLog
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID

/**
 * A folder for the attachments in clear while they are used: a recording being made, a recording
 * being played, a file opened with another application. Readable by the user alone, in the memory
 * of the session when possible (`$XDG_RUNTIME_DIR`, never written to the disk), one per running app
 * (its process), emptied when the app stops ([clear]) and, if it was killed, at the next start
 * ([sweep]).
 */
class PrivateTemp(val directory: File) {

    /** A new file of the folder (not created), with [suffix] (`.m4a`…). */
    fun newFile(suffix: String = ""): File {
        ensure()
        return File(directory, UUID.randomUUID().toString() + suffix)
    }

    /** A new folder of the folder, created: a file opened elsewhere keeps its name in it. */
    fun newDirectory(): File {
        ensure()
        return File(directory, UUID.randomUUID().toString()).also { create(it) }
    }

    /** Deletes the folder and everything in it. */
    fun clear() {
        if (directory.exists() && !directory.deleteRecursively()) {
            AppLog.warning("Fichiers temporaires non supprimés : ${directory.path}")
        }
    }

    private fun ensure() {
        if (!directory.isDirectory) {
            directory.parentFile?.let(::create)
            create(directory)
        }
    }

    companion object {
        private const val APP_FOLDER = "com.klaver.notes"
        private val PRIVATE = PosixFilePermissions.fromString("rwx------")

        /**
         * The folder of this app: in `$XDG_RUNTIME_DIR` (memory of the session, user only), else in
         * [dataDir].
         */
        fun forThisProcess(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
        ): PrivateTemp = PrivateTemp(File(root(dataDir, environment), pid().toString()))

        private fun root(dataDir: File, environment: Map<String, String>): File {
            val runtime = environment["XDG_RUNTIME_DIR"]?.let(::File)
            return if (runtime != null && runtime.isDirectory && runtime.canWrite()) {
                File(runtime, APP_FOLDER)
            } else File(dataDir, "tmp")
        }

        /** Deletes the folders left by apps that are not running any more (killed). */
        fun sweep(dataDir: File, environment: Map<String, String> = System.getenv()) {
            val folders = root(dataDir, environment).listFiles() ?: return
            for (folder in folders) {
                val pid = folder.name.toLongOrNull() ?: continue
                if (pid == pid()) continue
                val alive = ProcessHandle.of(pid).map { it.isAlive }.orElse(false)
                if (!alive) folder.deleteRecursively()
            }
        }

        private fun pid(): Long = ProcessHandle.current().pid()

        private fun create(folder: File) {
            if (folder.isDirectory) return
            try {
                Files.createDirectories(
                    folder.toPath(),
                    PosixFilePermissions.asFileAttribute(PRIVATE),
                )
                Files.setPosixFilePermissions(folder.toPath(), PRIVATE)
            } catch (e: UnsupportedOperationException) {
                throw IOException("No private folder", e)
            }
        }
    }
}
