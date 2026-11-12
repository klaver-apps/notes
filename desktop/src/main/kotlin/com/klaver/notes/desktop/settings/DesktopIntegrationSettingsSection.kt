package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListDivider
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseSwitchRow
import com.klaver.notes.desktop.integration.Autostart
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_autostart
import com.klaver.notes.desktop.resources.desktop_autostart_failed
import com.klaver.notes.desktop.resources.desktop_autostart_summary
import com.klaver.notes.desktop.resources.desktop_autostart_unavailable
import com.klaver.notes.desktop.resources.desktop_no_system_tray
import com.klaver.notes.desktop.resources.desktop_run_in_background
import com.klaver.notes.desktop.resources.desktop_run_in_background_summary
import com.klaver.notes.desktop.resources.desktop_section
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The settings of the desktop (sous-étape 16), proper to the PC (keys starting with `desktop`). */
object DesktopSettings {
    /**
     * Closing the window leaves the app running in the system tray (the synchronisation goes on);
     * off: closing the window quits the app.
     */
    val RunInBackground = booleanSetting("desktopRunInBackground", true)
}

/**
 * What the section of the desktop needs of the running app: the start with the session, and whether
 * the icon of the system tray is shown (without it, the window closed would leave nothing to open
 * it again from: the app quits).
 */
class DesktopIntegration(val autostart: Autostart, val trayShown: StateFlow<Boolean>) {
    companion object {
        /** Without the app around it (tests, captures): no tray, the start of the session. */
        fun detached() = DesktopIntegration(Autostart.fromEnvironment(), MutableStateFlow(false))
    }
}

/** Given by `Main.kt` around the window. */
val LocalDesktopIntegration = staticCompositionLocalOf { DesktopIntegration.detached() }

/** Tags for the tests. */
const val RUN_IN_BACKGROUND_TAG = "settings-run-in-background"
const val AUTOSTART_TAG = "settings-autostart"

/**
 * "Desktop" (sous-étape 16; no equivalent on Android): keep the app running in the system tray
 * after its window is closed, and start it with the session (the entry of XDG Autostart, written
 * only when the user turns it on here, and only for the installed app).
 */
object DesktopIntegrationSettingsSection : SettingsSection {
    override val slot = SettingsSlot.DESKTOP

    override val keys: List<SettingKey<*>> = listOf(DesktopSettings.RunInBackground)

    @Composable
    override fun Content(context: SettingsContext) {
        val integration = LocalDesktopIntegration.current
        val scope = rememberCoroutineScope()
        val settings = context.settings
        val trayShown by integration.trayShown.collectAsState()
        val runInBackground by
            settings
                .flow(DesktopSettings.RunInBackground)
                .collectAsState(settings[DesktopSettings.RunInBackground])
        val autostart = integration.autostart
        var autostartEnabled by remember(autostart) { mutableStateOf(false) }
        LaunchedEffect(autostart) {
            autostartEnabled = withContext(Dispatchers.IO) { autostart.isEnabled }
        }
        var changing by remember { mutableStateOf(false) }
        ArdoiseListGroup(header = stringResource(Res.string.desktop_section)) {
            ArdoiseSwitchRow(
                title = stringResource(Res.string.desktop_run_in_background),
                subtitle =
                    stringResource(
                        if (trayShown) Res.string.desktop_run_in_background_summary
                        else Res.string.desktop_no_system_tray
                    ),
                checked = runInBackground && trayShown,
                onCheckedChange = { settings.set(DesktopSettings.RunInBackground, it) },
                leadingIcon = ArdoiseIcons.VisibilityOff,
                enabled = trayShown,
                modifier = Modifier.testTag(RUN_IN_BACKGROUND_TAG),
            )
            ArdoiseListDivider(hasLeadingIcon = true)
            ArdoiseSwitchRow(
                title = stringResource(Res.string.desktop_autostart),
                subtitle =
                    stringResource(
                        if (autostart.isAvailable) Res.string.desktop_autostart_summary
                        else Res.string.desktop_autostart_unavailable
                    ),
                checked = autostartEnabled,
                onCheckedChange = { enabled ->
                    changing = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { autostart.setEnabled(enabled) }
                            AppLog.info(
                                "Lancement avec la session " +
                                    (if (enabled) "activé" else "désactivé") +
                                    " : ${autostart.file.path}"
                            )
                        } catch (e: IOException) {
                            AppLog.warning("Lancement avec la session non modifié", e)
                            context.model.showMessage(
                                FeedbackKind.TEXT,
                                getString(Res.string.desktop_autostart_failed),
                            )
                        } finally {
                            autostartEnabled = withContext(Dispatchers.IO) { autostart.isEnabled }
                            changing = false
                        }
                    }
                },
                leadingIcon = ArdoiseIcons.PlayCircle,
                enabled = !changing && (autostart.isAvailable || autostartEnabled),
                modifier = Modifier.testTag(AUTOSTART_TAG),
            )
        }
    }
}
