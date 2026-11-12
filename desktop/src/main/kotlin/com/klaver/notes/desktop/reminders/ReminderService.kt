package com.klaver.notes.desktop.reminders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.ardoise.ArdoiseListGroup
import com.klaver.notes.desktop.ardoise.ArdoiseSwitchRow
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.desktop.integration.DesktopNotifier
import com.klaver.notes.desktop.integration.FreedesktopNotifier
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_reminders_footer
import com.klaver.notes.desktop.resources.desktop_reminders_notify
import com.klaver.notes.desktop.resources.desktop_reminders_notify_summary
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.settings.SettingKey
import com.klaver.notes.desktop.settings.SettingsContext
import com.klaver.notes.desktop.settings.SettingsSection
import com.klaver.notes.desktop.settings.SettingsSlot
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.settings.booleanSetting
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource

/** The settings of the reminders of the PC (sous-étape 17), proper to it (keys `desktop…`). */
object ReminderSettings {
    /** The reminders notify on the desktop of this computer (the phone notifies its own). */
    val Notifications = booleanSetting("desktopReminderNotifications", true)
}

/**
 * The reminders of the app with a desktop (sous-étape 17): [ReminderAlarms] on the notes of the
 * database, the notifications of the desktop, with or without the window; a click on a notification
 * opens its note ([onOpen]).
 */
class ReminderService(
    private val database: NotesDatabase,
    private val settings: SettingsStore,
    dataDir: File,
    onOpen: (noteId: String) -> Unit,
    private val notifier: DesktopNotifier = FreedesktopNotifier(),
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val alarms =
        ReminderAlarms(
            notifier,
            FileReminderWatch.inDataDir(dataDir),
            texts = { due, late -> reminderNotification(due, late) },
            onOpen = onOpen,
        )

    fun start() {
        scope.launch {
            try {
                alarms.run(
                    database.observe { notesWithAlarms() },
                    settings.flow(ReminderSettings.Notifications),
                )
            } catch (e: IllegalStateException) {
                // The database closed: the app stops
                AppLog.info("Rappels arrêtés : ${e.message}")
            }
        }
    }

    /** For the commands of the trials (`reminders status`). */
    fun statusJson(): String = buildJsonObject {
        put("enabled", settings[ReminderSettings.Notifications])
        put("shown", alarms.shownCount)
        put("next", alarms.nextDue)
    }
        .toString()

    override fun close() {
        scope.cancel()
        alarms.stop()
        notifier.close()
    }
}

/** Tag for the tests. */
const val REMINDER_NOTIFICATIONS_TAG = "settings-reminder-notifications"

/**
 * "Reminders" (sous-étape 17; no equivalent on Android, whose reminders are always notified):
 * notify the reminders on this computer or not, and what the computer does with them.
 */
object ReminderSettingsSection : SettingsSection {
    override val slot = SettingsSlot.REMINDERS

    override val keys: List<SettingKey<*>> = listOf(ReminderSettings.Notifications)

    @Composable
    override fun Content(context: SettingsContext) {
        val settings = context.settings
        val enabled by
            settings
                .flow(ReminderSettings.Notifications)
                .collectAsState(settings[ReminderSettings.Notifications])
        ArdoiseListGroup(
            header = stringResource(Res.string.reminders),
            footer = stringResource(Res.string.desktop_reminders_footer),
        ) {
            ArdoiseSwitchRow(
                title = stringResource(Res.string.desktop_reminders_notify),
                subtitle = stringResource(Res.string.desktop_reminders_notify_summary),
                checked = enabled,
                onCheckedChange = { settings.set(ReminderSettings.Notifications, it) },
                leadingIcon = NotesIcons.Notifications,
                modifier = Modifier.testTag(REMINDER_NOTIFICATIONS_TAG),
            )
        }
    }
}
