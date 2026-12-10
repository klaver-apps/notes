package com.klaver.notes.desktop

import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** Environment variable that replaces the data folder (tests, trials of the agents). */
const val DATA_DIR_ENV = "NOTES_DATA_DIR"

/** Name of the app's folder under `$XDG_DATA_HOME`. */
const val DATA_DIR_NAME = "com.klaver.notes"

/**
 * Data folder of the app, in order of priority:
 * 1. the `--data-dir` option;
 * 2. the environment variable [DATA_DIR_ENV] (`NOTES_DATA_DIR`);
 * 3. `$XDG_DATA_HOME/com.klaver.notes`;
 * 4. `~/.local/share/com.klaver.notes` (default value of `XDG_DATA_HOME`).
 *
 * An empty value is ignored. Pure function: the environment and the home folder are passed as
 * parameters.
 */
fun resolveDataDirectory(
    option: File?,
    environment: Map<String, String> = System.getenv(),
    userHome: String = System.getProperty("user.home"),
): File {
    if (option != null && option.path.isNotEmpty()) return option.absoluteFile
    val fromEnvironment = environment[DATA_DIR_ENV]?.takeIf { it.isNotBlank() }
    if (fromEnvironment != null) return File(fromEnvironment).absoluteFile
    // The XDG specification requires an absolute path; a relative path is ignored
    val xdgDataHome =
        environment["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() && File(it).isAbsolute }?.let(::File)
            ?: File(userHome, ".local/share")
    return File(xdgDataHome, DATA_DIR_NAME)
}

/**
 * Whether [dataDir] is the folder where the app keeps the user's data when nothing else is asked
 * (`$XDG_DATA_HOME/com.klaver.notes`), as opposed to a folder given by `--data-dir` or
 * `NOTES_DATA_DIR`.
 */
fun isDefaultDataDirectory(
    dataDir: File,
    environment: Map<String, String> = System.getenv(),
    userHome: String = System.getProperty("user.home"),
): Boolean {
    val default =
        resolveDataDirectory(
            option = null,
            environment = environment.filterKeys { it != DATA_DIR_ENV },
            userHome = userHome,
        )
    return default.name == DATA_DIR_NAME && default.absoluteFile == dataDir.absoluteFile
}

/** The system property where Apache PDFBox keeps its cache of the fonts of the system. */
const val PDFBOX_FONT_CACHE = "pdfbox.fontcache"

/**
 * The cache folder of the app (A8 of the final review of `archive/document-scanning`: the fonts of
 * PDFBox), never in the home folder itself:
 * - for the default data folder of the user, `$XDG_CACHE_HOME/com.klaver.notes` (by default
 *   `~/.cache/com.klaver.notes`);
 * - for any other data folder (`--data-dir`, `NOTES_DATA_DIR`, a trial, the tests), its `cache`
 *   folder: a trial leaves nothing out of its folder.
 */
fun resolveCacheDirectory(
    dataDir: File,
    environment: Map<String, String> = System.getenv(),
    userHome: String = System.getProperty("user.home"),
): File {
    if (!isDefaultDataDirectory(dataDir, environment, userHome)) return File(dataDir, "cache")
    // The XDG specification asks for an absolute path; a relative one is ignored
    val xdgCacheHome =
        environment["XDG_CACHE_HOME"]
            ?.takeIf { it.isNotBlank() && File(it).isAbsolute }
            ?.let(::File) ?: File(userHome, ".cache")
    return File(xdgCacheHome, DATA_DIR_NAME)
}

/**
 * Tells Apache PDFBox to keep its cache of the fonts of the system (`.pdfbox.cache`, the paths of
 * the fonts) in [cacheDir], made `rwx------` if it is not there: without it, PDFBox writes it in
 * the home folder. Before anything reads a PDF (PDFBox reads the property once).
 */
fun usePdfBoxFontCache(cacheDir: File) {
    if (!cacheDir.isDirectory) {
        try {
            cacheDir.absoluteFile.parentFile?.mkdirs()
            Files.createDirectory(
                cacheDir.toPath(),
                PosixFilePermissions.asFileAttribute(OWNER_ONLY),
            )
        } catch (_: IOException) {
            // Made meanwhile, or can't be: PDFBox then keeps no cache
        } catch (_: UnsupportedOperationException) {
            cacheDir.mkdirs()
        }
    }
    System.setProperty(PDFBOX_FONT_CACHE, cacheDir.absolutePath)
}

/** The folders of the data folder that keep something of the user. */
private val PRIVATE_FOLDERS = listOf("attachments", "sync", "logs")

private val OWNER_ONLY = PosixFilePermissions.fromString("rwx------")

/**
 * The database of the app (`NotesDatabase.FILE`): a folder that contains it is a folder of the app.
 */
private const val DATABASE_FILE = "notes.db"

/**
 * Prepares the data folder [dataDir]: what it contains is readable only by the user, whatever the
 * mode of each file.
 * - The folder is created as `rwx------` if it does not exist; the default folder of the user is
 *   set back to `rwx------` if it was open to the group or to others (created with the umask by an
 *   earlier version).
 * - Its folders of attachments, sync and logs are created as `rwx------`; those that exist are set
 *   back to `rwx------` when the folder is the app's (it has just created it, it is the default
 *   folder, or it already contains its database).
 *
 * The app never changes the permissions of a folder it did not create (sous-étape 23): an existing
 * folder given by `--data-dir` (a folder also used for something else, "." in a shared folder)
 * keeps its own, only the app's folders it contains are closed.
 */
fun prepareDataDirectory(
    dataDir: File,
    environment: Map<String, String> = System.getenv(),
    userHome: String = System.getProperty("user.home"),
) {
    val path = dataDir.toPath()
    var created = false
    if (!Files.isDirectory(path)) {
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        try {
            Files.createDirectory(path, PosixFilePermissions.asFileAttribute(OWNER_ONLY))
            created = true
        } catch (_: FileAlreadyExistsException) {
            // Created meanwhile by someone else: treated as a folder that existed
        } catch (_: UnsupportedOperationException) {
            // File system without POSIX permissions
            Files.createDirectories(path)
            created = true
        }
    }
    val default = isDefaultDataDirectory(dataDir, environment, userHome)
    if (created || default) restrictToOwner(dataDir)
    val ofTheApp = created || default || File(dataDir, DATABASE_FILE).isFile
    for (folder in PRIVATE_FOLDERS.map { File(dataDir, it) }) {
        if (folder.isDirectory) {
            if (ofTheApp) restrictToOwner(folder)
            continue
        }
        try {
            Files.createDirectory(folder.toPath(), PosixFilePermissions.asFileAttribute(OWNER_ONLY))
        } catch (_: IOException) {
            // Created later by what uses it, or a file of that name: left alone
        } catch (_: UnsupportedOperationException) {
            // File system without POSIX permissions
        }
    }
}

private fun restrictToOwner(folder: File) {
    try {
        val current = Files.getPosixFilePermissions(folder.toPath())
        if (current != OWNER_ONLY) Files.setPosixFilePermissions(folder.toPath(), OWNER_ONLY)
    } catch (_: IOException) {
        // A folder of another owner: left as it is
    } catch (_: UnsupportedOperationException) {
        // File system without POSIX permissions
    }
}
