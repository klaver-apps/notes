package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.sync.SyncService
import java.io.File

/**
 * The place of a section in the screen of the settings, in the order of Notes Android (Look & feel,
 * Synchronisation, Backups, Privacy, Advanced, Settings; the synchronisation before the backups
 * since 21f), with the places of the PC.
 */
enum class SettingsSlot {
    /** Look & feel: appearance (theme, accent), language. */
    APPEARANCE,

    /**
     * Documents: the default quality of their exports (sous-étape 18 of
     * `archive/document-scanning`; after the appearance, as the section Documents of Android).
     */
    DOCUMENTS,

    /** Synchronisation: the paired devices. */
    SYNC,

    /** Backups and restore (sous-étape 15). */
    BACKUPS,

    /** Security: lock of the app with the password of the session (sous-étape 13). */
    SECURITY,

    /** Reminders: notify them on this computer (sous-étape 17). */
    REMINDERS,

    /** The desktop: start with the session, system tray (sous-étape 16). */
    DESKTOP,

    /** Advanced: where the data are. */
    ADVANCED,

    /** Settings: export, import, reset. */
    SETTINGS,

    /** Credits and licenses, at the end (sous-étape 20b of `archive/document-scanning`). */
    CREDITS,
}

/**
 * What a section of the settings can use: the settings, the window (its model, its screens and its
 * messages), the synchronisation when it runs, the data folder.
 */
class SettingsContext(
    val settings: SettingsStore,
    val model: MainModel,
    val sync: SyncService? = null,
    val dataDir: File? = null,
    /** Every section of the screen (for the keys that export, import and reset handle). */
    val sections: List<SettingsSection> = SettingsSections.all,
) {
    /** Opens the page [id] of a section ([SettingsSection.pages]) above the settings. */
    fun openPage(id: String) = model.open(Screen.SettingsPage(id))

    /** Every setting that export, import and reset handle. */
    val keys: List<SettingKey<*>>
        get() = (AppSettings.all + sections.flatMap { it.keys }).distinctBy { it.name }
}

/**
 * A section of the screen of the settings: a group of rows under a header, at its [slot].
 *
 * **Extension point**: a sous-étape adds its section in a file of its own (an `object` that
 * implements this interface) and puts it in [SettingsSections.all]; the places of the backups (15)
 * and of the desktop (16) are already there ([BackupSettingsSection],
 * [DesktopIntegrationSettingsSection]), hidden until they have content. Its settings are
 * [SettingKey]s declared in its own file, stored in the same [SettingsStore], listed in [keys].
 */
interface SettingsSection {
    val slot: SettingsSlot

    /** The settings of the section that "Export / Import / Reset settings…" handle. */
    val keys: List<SettingKey<*>>
        get() = emptyList()

    /** Whether the section is shown (a place kept for a later sous-étape is not). */
    fun isShown(context: SettingsContext): Boolean = true

    /** The group(s) of the section ([com.klaver.notes.desktop.ardoise.ArdoiseListGroup]). */
    @Composable fun Content(context: SettingsContext)

    /**
     * The screens the section opens ([SettingsContext.openPage]), by identity: title and content
     * (the rows, under the bar with "Back").
     */
    val pages: Map<String, SettingsPage>
        get() = emptyMap()
}

/** A screen opened from a section of the settings (Android: "Appearance" of Commons). */
interface SettingsPage {
    @Composable fun title(): String

    @Composable fun Content(context: SettingsContext)
}
