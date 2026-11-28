package com.klaver.notes.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.ardoise.ArdoiseIcons
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseListRow
import com.klaver.notes.desktop.ardoise.ArdoiseRowTrailing
import com.klaver.notes.desktop.data.KeyPlace
import com.klaver.notes.desktop.data.KeyStatus
import com.klaver.notes.desktop.data.KeyVault
import com.klaver.notes.desktop.lock.LockSettingsSection
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.reminders.ReminderSettingsSection
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.advanced
import com.klaver.notes.desktop.resources.desktop_data_folder
import com.klaver.notes.desktop.resources.desktop_data_folder_footer
import com.klaver.notes.desktop.resources.desktop_data_key
import com.klaver.notes.desktop.resources.desktop_data_key_file
import com.klaver.notes.desktop.resources.desktop_data_key_moved
import com.klaver.notes.desktop.resources.desktop_data_key_wallet
import com.klaver.notes.desktop.resources.sync_devices
import com.klaver.notes.desktop.resources.sync_last_sync
import com.klaver.notes.desktop.resources.sync_no_paired_device
import com.klaver.notes.desktop.resources.sync_section
import com.klaver.notes.desktop.sync.formatSyncTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The sections of the screen of the settings, shown in the order of their [SettingsSection.slot]
 * (then of this list). A sous-étape adds its section here, in a file of its own (see
 * [SettingsSection]).
 */
object SettingsSections {
    val all: List<SettingsSection> =
        listOf(
            AppearanceSettingsSection,
            DocumentSettingsSection,
            BackupSettingsSection,
            SyncSettingsSection,
            SecuritySettingsSection,
            ReminderSettingsSection,
            DesktopIntegrationSettingsSection,
            AdvancedSettingsSection,
            ManageSettingsSection,
            CreditsSettingsSection,
        )
}

/** Tags for the tests. */
const val DEVICES_ROW_TAG = "settings-devices"
const val DATA_FOLDER_ROW_TAG = "settings-data-folder"
const val DATA_KEY_ROW_TAG = "settings-data-key"

/**
 * "Synchronisation" (Android: the row "Devices", with the names of the paired devices), and when
 * they last had; only while the synchronisation runs (not with `--no-sync`).
 */
object SyncSettingsSection : SettingsSection {
    override val slot = SettingsSlot.SYNC

    override fun isShown(context: SettingsContext) = context.sync != null

    @Composable
    override fun Content(context: SettingsContext) {
        val sync = context.sync ?: return
        val state by sync.state.collectAsState()
        val names = state.devices.map { it.name }
        val lastSync = state.devices.mapNotNull { it.lastSync }.maxOrNull()
        ArdoiseListGroup(
            header = stringResource(Res.string.sync_section),
            footer =
                lastSync?.let { stringResource(Res.string.sync_last_sync, formatSyncTime(it)) },
        ) {
            ArdoiseListRow(
                title = stringResource(Res.string.sync_devices),
                subtitle =
                    if (names.isEmpty()) stringResource(Res.string.sync_no_paired_device)
                    else names.joinToString(", "),
                leadingIcon = ArdoiseIcons.Mobile,
                trailing = ArdoiseRowTrailing.Chevron,
                onClick = { context.model.open(Screen.Devices) },
                modifier = Modifier.testTag(DEVICES_ROW_TAG),
            )
        }
    }
}

/**
 * "Security" (Android: "Privacy", the lock with the biometrics or the PIN): the lock of the app
 * with the password of the session, of the sous-étape 13 ([LockSettingsSection]). Its options stay
 * in `lock.properties` (not exported, as Android keeps its lock out of the exported settings).
 */
object SecuritySettingsSection : SettingsSection {
    override val slot = SettingsSlot.SECURITY

    @Composable
    override fun Content(context: SettingsContext) = LockSettingsSection(context.model.lock)
}

/**
 * "Advanced": where the data of the app are (Android: "Store data in public folder", which has no
 * sense on the PC: the folder is chosen when the app starts, `--data-dir`).
 */
object AdvancedSettingsSection : SettingsSection {
    override val slot = SettingsSlot.ADVANCED

    override fun isShown(context: SettingsContext) = context.dataDir != null

    @Composable
    override fun Content(context: SettingsContext) {
        val dataDir = context.dataDir ?: return
        ArdoiseListGroup(
            header = stringResource(Res.string.advanced),
            footer = stringResource(Res.string.desktop_data_folder_footer),
        ) {
            ArdoiseListRow(
                title = stringResource(Res.string.desktop_data_folder),
                subtitle = dataDir.absolutePath,
                leadingIcon = ArdoiseIcons.Folder,
                modifier = Modifier.testTag(DATA_FOLDER_ROW_TAG),
            )
            // Where the key of the data is: in the wallet of the desktop, the data can't be read
            // without it, above all once the key was moved there from its file (sous-étape 23)
            val key by
                produceState<KeyStatus?>(null, dataDir) {
                    value = withContext(Dispatchers.IO) { KeyVault.status(dataDir) }
                }
            key?.let { status ->
                ArdoiseListRow(
                    title = stringResource(Res.string.desktop_data_key),
                    subtitle =
                        stringResource(
                            when {
                                status.place == KeyPlace.FILE -> Res.string.desktop_data_key_file
                                status.movedFromFile -> Res.string.desktop_data_key_moved
                                else -> Res.string.desktop_data_key_wallet
                            }
                        ),
                    leadingIcon = ArdoiseIcons.Lock,
                    modifier = Modifier.testTag(DATA_KEY_ROW_TAG),
                )
            }
        }
    }
}
