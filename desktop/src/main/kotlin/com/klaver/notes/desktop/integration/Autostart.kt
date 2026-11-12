package com.klaver.notes.desktop.integration

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The start of the app with the session of the user: the file
 * `$XDG_CONFIG_HOME/autostart/com.klaver.notes.desktop` (XDG Autostart, which Plasma reads), a copy
 * of the one the package installs ([template]: `notes-desktop --background`, the app in the system
 * tray without its window). Only the user turns it on, from the settings or by copying the file.
 *
 * @param configHome `$XDG_CONFIG_HOME` (`~/.config`)
 * @param template the entry installed by the package; `null` when the app is not installed (run
 *   from the build): nothing to start then
 */
class Autostart(configHome: File, private val template: File?) {
    val file = File(File(configHome, "autostart"), FILE_NAME)

    /** The app is installed: its start can be turned on. */
    val isAvailable: Boolean
        get() = template?.isFile == true

    /** The session starts the app (an entry of the app, not disabled by `Hidden=true`). */
    val isEnabled: Boolean
        get() =
            try {
                file.isFile && file.readLines().none { it.trim() == "Hidden=true" }
            } catch (_: IOException) {
                false
            }

    /**
     * Turns the start with the session on (the entry of the package copied) or off (the entry
     * removed).
     *
     * @throws IOException if the folder can't be written, or the app is not installed
     */
    fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            Files.deleteIfExists(file.toPath())
            return
        }
        val source =
            template?.takeIf { it.isFile }
                ?: throw IOException("Notes is not installed: no entry to start it with")
        file.parentFile.mkdirs()
        val temporary = File(file.parentFile, ".$FILE_NAME.tmp")
        source.copyTo(temporary, overwrite = true)
        try {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        /** The name of the entry: the identity of the app, as its menu entry. */
        const val FILE_NAME = "com.klaver.notes.desktop"

        /** The property the launcher of the package gives: where its entry is. */
        const val TEMPLATE_PROPERTY = "notes.autostart.entry"

        /** The one of the session: `$XDG_CONFIG_HOME` (absolute), else `~/.config`. */
        fun fromEnvironment(
            environment: Map<String, String> = System.getenv(),
            template: String? = System.getProperty(TEMPLATE_PROPERTY),
        ): Autostart {
            val configHome =
                environment["XDG_CONFIG_HOME"]?.takeIf { it.startsWith("/") }?.let(::File)
                    ?: File(System.getProperty("user.home"), ".config")
            return Autostart(configHome, template?.takeIf { it.isNotBlank() }?.let(::File))
        }
    }
}
