package com.klaver.notes.desktop.attachments

import com.klaver.notes.desktop.AppLog
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.PosixFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID

/**
 * A folder for the attachments in clear while they are used: a recording being made, a recording
 * being played, a file opened with another application. Readable by the user alone, in the memory
 * of the session when possible (`$XDG_RUNTIME_DIR`, never written to the disk), one per running app
 * (its process), emptied when the app stops ([clear]) and, if it was killed, at the next start
 * ([sweep]).
 *
 * Without `$XDG_RUNTIME_DIR` (a session without systemd-logind), still in memory: a folder of the
 * user alone in `/dev/shm` (sous-étape 21), checked to be the user's (`rwx------`, not a link, made
 * by nobody else). Only without both, the data folder (`tmp/`, `rwx------`, emptied the same way):
 * the copies in clear would then touch the disk, the log says so.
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

        /**
         * The memory of the system shared by every user (tmpfs), when the session has no folder.
         */
        private val SHARED_MEMORY = File("/dev/shm")
        private val PRIVATE = PosixFilePermissions.fromString("rwx------")

        /**
         * The folder of this app: in `$XDG_RUNTIME_DIR` (memory of the session, user only), else in
         * [dataDir].
         */
        fun forThisProcess(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
            sharedMemory: File = SHARED_MEMORY,
        ): PrivateTemp =
            PrivateTemp(File(root(dataDir, environment, sharedMemory), pid().toString()))

        private fun root(
            dataDir: File,
            environment: Map<String, String>,
            sharedMemory: File,
        ): File {
            val runtime = environment["XDG_RUNTIME_DIR"]?.let(::File)
            if (runtime != null && runtime.isDirectory && runtime.canWrite()) {
                return File(runtime, APP_FOLDER)
            }
            userFolderIn(sharedMemory)?.let {
                return it
            }
            AppLog.warning(
                "Ni XDG_RUNTIME_DIR ni /dev/shm : fichiers en clair dans le dossier de données"
            )
            return File(dataDir, "tmp")
        }

        /**
         * The folder of the user in [sharedMemory] (`/dev/shm`, open to every user): made
         * `rwx------`, or found so and the user's; `null` if it can't be had safely (a link, a
         * folder of someone else, other rights).
         */
        private fun userFolderIn(sharedMemory: File): File? {
            if (!sharedMemory.isDirectory) return null
            val user = System.getProperty("user.name")
            val folder = File(sharedMemory, "$APP_FOLDER-$user")
            val path = folder.toPath()
            return try {
                if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                    try {
                        Files.createDirectory(path, PosixFilePermissions.asFileAttribute(PRIVATE))
                    } catch (_: FileAlreadyExistsException) {
                        // Made meanwhile: checked below
                    }
                }
                val attributes =
                    Files.readAttributes(
                        path,
                        PosixFileAttributes::class.java,
                        LinkOption.NOFOLLOW_LINKS,
                    )
                folder.takeIf {
                    attributes.isDirectory &&
                        attributes.owner().name == user &&
                        attributes.permissions() == PRIVATE
                }
            } catch (_: IOException) {
                null
            } catch (_: UnsupportedOperationException) {
                null
            }
        }

        /** Deletes the folders left by apps that are not running any more (killed). */
        fun sweep(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
            sharedMemory: File = SHARED_MEMORY,
        ) {
            val folders = root(dataDir, environment, sharedMemory).listFiles() ?: return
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
