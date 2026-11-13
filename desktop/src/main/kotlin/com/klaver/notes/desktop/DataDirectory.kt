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

/** Les dossiers du dossier de données qui gardent quelque chose de l'utilisateur. */
private val PRIVATE_FOLDERS = listOf("attachments", "sync", "logs")

private val OWNER_ONLY = PosixFilePermissions.fromString("rwx------")

/**
 * Prépare le dossier de données [dataDir] : créé en `rwx------`, ou remis en `rwx------` s'il était
 * ouvert au groupe ou aux autres (créé avec l'umask par une version d'avant), avec ses dossiers de
 * pièces jointes, de synchro et de journaux. Ce qu'il contient n'est alors lisible que par
 * l'utilisateur, quel que soit le mode de chaque fichier.
 */
fun prepareDataDirectory(dataDir: File) {
    val path = dataDir.toPath()
    if (!Files.isDirectory(path)) {
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        try {
            Files.createDirectory(path, PosixFilePermissions.asFileAttribute(OWNER_ONLY))
        } catch (_: FileAlreadyExistsException) {
            // Créé entre-temps : ses permissions sont corrigées ci-dessous
        }
    }
    for (folder in listOf(dataDir) + PRIVATE_FOLDERS.map { File(dataDir, it) }) {
        if (!folder.isDirectory) continue
        try {
            val current = Files.getPosixFilePermissions(folder.toPath())
            if (current != OWNER_ONLY) Files.setPosixFilePermissions(folder.toPath(), OWNER_ONLY)
        } catch (_: IOException) {
            // Un dossier d'un autre propriétaire : laissé tel quel
        } catch (_: UnsupportedOperationException) {
            // Système de fichiers sans permissions POSIX
        }
    }
}
