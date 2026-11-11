package com.klaver.notes.desktop

import java.io.File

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
