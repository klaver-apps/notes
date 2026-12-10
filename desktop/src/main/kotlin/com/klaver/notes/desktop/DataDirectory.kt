package com.klaver.notes.desktop

import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** Variable d'environnement qui remplace le dossier de données (tests, essais des agents). */
const val DATA_DIR_ENV = "NOTES_DATA_DIR"

/** Nom du dossier de l'app sous `$XDG_DATA_HOME`. */
const val DATA_DIR_NAME = "com.klaver.notes"

/**
 * Dossier de données de l'app, par ordre de priorité :
 * 1. l'option `--data-dir` ;
 * 2. la variable d'environnement [DATA_DIR_ENV] (`NOTES_DATA_DIR`) ;
 * 3. `$XDG_DATA_HOME/com.klaver.notes` ;
 * 4. `~/.local/share/com.klaver.notes` (valeur par défaut de `XDG_DATA_HOME`).
 *
 * Une valeur vide est ignorée. Fonction pure : l'environnement et le dossier personnel sont passés
 * en paramètres.
 */
fun resolveDataDirectory(
    option: File?,
    environment: Map<String, String> = System.getenv(),
    userHome: String = System.getProperty("user.home"),
): File {
    if (option != null && option.path.isNotEmpty()) return option.absoluteFile
    val fromEnvironment = environment[DATA_DIR_ENV]?.takeIf { it.isNotBlank() }
    if (fromEnvironment != null) return File(fromEnvironment).absoluteFile
    // La spécification XDG impose un chemin absolu ; un chemin relatif est ignoré
    val xdgDataHome =
        environment["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() && File(it).isAbsolute }?.let(::File)
            ?: File(userHome, ".local/share")
    return File(xdgDataHome, DATA_DIR_NAME)
}

/**
 * Si [dataDir] est le dossier où l'app garde les données de l'utilisateur quand rien d'autre n'est
 * demandé (`$XDG_DATA_HOME/com.klaver.notes`), par opposition à un dossier donné par `--data-dir`
 * ou `NOTES_DATA_DIR`.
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

/** Les dossiers du dossier de données qui gardent quelque chose de l'utilisateur. */
private val PRIVATE_FOLDERS = listOf("attachments", "sync", "logs")

private val OWNER_ONLY = PosixFilePermissions.fromString("rwx------")

/** La base de l'app (`NotesDatabase.FILE`) : un dossier qui la contient est un dossier de l'app. */
private const val DATABASE_FILE = "notes.db"

/**
 * Prépare le dossier de données [dataDir] : ce qu'il contient n'est lisible que par l'utilisateur,
 * quel que soit le mode de chaque fichier.
 * - Le dossier est créé en `rwx------` s'il n'existe pas ; le dossier par défaut de l'utilisateur
 *   est remis en `rwx------` s'il était ouvert au groupe ou aux autres (créé avec l'umask par une
 *   version d'avant).
 * - Ses dossiers de pièces jointes, de synchro et de journaux sont créés en `rwx------` ; ceux qui
 *   existent sont remis en `rwx------` quand le dossier est celui de l'app (elle vient de le créer,
 *   c'est le dossier par défaut, ou il contient déjà sa base).
 *
 * L'app ne change jamais les droits d'un dossier qu'elle n'a pas créé (sous-étape 23) : un dossier
 * existant donné par `--data-dir` (un dossier qui sert aussi à autre chose, « . » dans un dossier
 * partagé) garde les siens, seuls les dossiers de l'app qu'il contient sont fermés.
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
            // Créé entre-temps par un autre : traité comme un dossier qui existait
        } catch (_: UnsupportedOperationException) {
            // Système de fichiers sans permissions POSIX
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
            // Créé plus tard par ce qui s'en sert, ou un fichier de ce nom : laissé
        } catch (_: UnsupportedOperationException) {
            // Système de fichiers sans permissions POSIX
        }
    }
}

private fun restrictToOwner(folder: File) {
    try {
        val current = Files.getPosixFilePermissions(folder.toPath())
        if (current != OWNER_ONLY) Files.setPosixFilePermissions(folder.toPath(), OWNER_ONLY)
    } catch (_: IOException) {
        // Un dossier d'un autre propriétaire : laissé tel quel
    } catch (_: UnsupportedOperationException) {
        // Système de fichiers sans permissions POSIX
    }
}
