package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.APP_NAME
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.tray.StatusNotifierItem
import com.klaver.notes.desktop.integration.tray.TrayActions
import com.klaver.notes.desktop.integration.tray.TrayMenuItem
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_sync_off
import com.klaver.notes.desktop.resources.desktop_tray_open
import com.klaver.notes.desktop.resources.desktop_tray_quit
import com.klaver.notes.desktop.resources.new_note
import com.klaver.notes.desktop.resources.sync_no_paired_device
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.SyncState
import com.klaver.notes.desktop.sync.deviceStatusParts
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** What the menu of the system tray shows: its entries, and the text shown on hover. */
data class TrayContent(val items: List<TrayMenuItem>, val toolTip: String)

/**
 * The icon of Notes in the system tray (sous-étape 16), with or without the window: open the
 * window, a new note, the state of the synchronisation with each paired device, quit. Its texts
 * follow the language of the app.
 *
 * Started on a thread of its own ([start]): without a desktop bus or a tray (another desktop, a
 * session without panel), the app runs without it ([shown] stays `false`).
 */
class DesktopTray(
    private val windows: AppWindows,
    /** The state of the synchronisation; `null` when it is off. */
    private val syncState: StateFlow<SyncState>?,
    private val settings: SettingsStore,
    private val connect: () -> DBusConnection = { DBusConnection.session() },
    /** The shortest time between two changes of the menu shown by the desktop. */
    private val updateIntervalMillis: Long = UPDATE_INTERVAL_MILLIS,
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _shown = MutableStateFlow(false)
    @Volatile private var connection: DBusConnection? = null
    @Volatile private var item: StatusNotifierItem? = null

    /** A host of the desktop shows the icon. */
    val shown: StateFlow<Boolean> = _shown

    fun start() {
        scope.launch {
            val connection =
                try {
                    connect()
                } catch (e: IOException) {
                    AppLog.warning("Pas d'icône dans la barre système : bus de session absent", e)
                    return@launch
                }
            this@DesktopTray.connection = connection
            val item =
                StatusNotifierItem(
                    connection,
                    id = AppIcon.NAME,
                    actions =
                        object : TrayActions {
                            override fun activate() = windows.request(AppRequest.SHOW)
                        },
                    icon = AppIcon.TRAY_SIZES.map(AppIcon::pixmap),
                    title = APP_NAME,
                    onMenuClick = ::onMenuClick,
                )
            this@DesktopTray.item = item
            try {
                item.start()
            } catch (e: IOException) {
                AppLog.warning("Pas d'icône dans la barre système", e)
                connection.close()
                return@launch
            }
            launch { item.shown.collect { _shown.value = it } }
            connection.onClosed = { _shown.value = false }
            // At most one change a second, the last state always shown: a file on its way changes
            // the state at each percent, and each change makes the desktop read the menu and the
            // icon again (sous-étape 17b)
            content().conflate().collect { content ->
                item.menu.setItems(content.items)
                item.setToolTip(content.toolTip)
                delay(updateIntervalMillis)
            }
        }
    }

    private fun onMenuClick(id: Int) {
        when (id) {
            ID_OPEN -> windows.request(AppRequest.SHOW)
            ID_NEW_NOTE -> windows.request(AppRequest.NEW_NOTE)
            ID_QUIT -> windows.request(AppRequest.QUIT)
        }
    }

    /** The menu and the hover text, again each time the synchronisation or the language changes. */
    private fun content(): Flow<TrayContent> {
        val language = settings.flow(AppSettings.Language)
        val sync = syncState?.map { it.devices } ?: flowOf(null)
        return combine(language, sync.distinctUntilChanged()) { _, devices -> devices }
            .map { devices -> trayContent(devices?.let { SyncState(devices = it) }) }
    }

    override fun close() {
        scope.cancel()
        connection?.close()
        _shown.value = false
    }

    companion object {
        /** See [updateIntervalMillis]. */
        const val UPDATE_INTERVAL_MILLIS = 1_000L
        const val ID_OPEN = 1
        const val ID_NEW_NOTE = 2
        const val ID_QUIT = 3
        private const val ID_SEPARATOR_1 = 4
        private const val ID_SEPARATOR_2 = 5
        private const val ID_STATUS = 100

        /**
         * The menu and the hover text for the state [sync] of the synchronisation (`null`: off), in
         * the language of the app.
         */
        suspend fun trayContent(sync: SyncState?): TrayContent {
            val status =
                when {
                    sync == null -> listOf(getString(Res.string.desktop_sync_off))
                    sync.devices.isEmpty() -> listOf(getString(Res.string.sync_no_paired_device))
                    else ->
                        sync.devices.map { device ->
                            val parts =
                                deviceStatusParts(device).map { getString(it.text, *it.arguments) }
                            "${device.name} — ${parts.joinToString(" · ")}"
                        }
                }
            val items = buildList {
                add(TrayMenuItem.Entry(ID_OPEN, getString(Res.string.desktop_tray_open)))
                add(
                    TrayMenuItem.Entry(
                        ID_NEW_NOTE,
                        getString(Res.string.new_note),
                        iconName = "document-new",
                    )
                )
                add(TrayMenuItem.Separator(ID_SEPARATOR_1))
                status.forEachIndexed { index, text ->
                    add(TrayMenuItem.Entry(ID_STATUS + index, text, enabled = false))
                }
                add(TrayMenuItem.Separator(ID_SEPARATOR_2))
                add(
                    TrayMenuItem.Entry(
                        ID_QUIT,
                        getString(Res.string.desktop_tray_quit),
                        iconName = "application-exit",
                    )
                )
            }
            return TrayContent(items, status.joinToString("\n"))
        }
    }
}
