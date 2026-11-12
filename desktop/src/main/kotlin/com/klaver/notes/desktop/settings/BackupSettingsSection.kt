package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable

/**
 * Place of the section "Backups" (sous-étape 15): hidden until it has content. The 15 replaces this
 * object (same file, owned by the 15): rows, [SettingsSection.keys] of its settings, pages.
 */
object BackupSettingsSection : SettingsSection {
    override val slot = SettingsSlot.BACKUPS

    override fun isShown(context: SettingsContext) = false

    @Composable override fun Content(context: SettingsContext) = Unit
}
