package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable

/**
 * Place of the section of the desktop (sous-étape 16: start with the session, system tray): hidden
 * until it has content. The 16 replaces this object (owned by the 16).
 */
object DesktopIntegrationSettingsSection : SettingsSection {
    override val slot = SettingsSlot.DESKTOP

    override fun isShown(context: SettingsContext) = false

    @Composable override fun Content(context: SettingsContext) = Unit
}
