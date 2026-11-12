package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.integration.dbus.DBusInterfaceObject
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.TestBus
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.eventually
import com.klaver.notes.desktop.integration.dbus.variantOf
import com.klaver.notes.desktop.integration.tray.DBusMenu
import com.klaver.notes.desktop.integration.tray.StatusNotifierItem
import com.klaver.notes.desktop.integration.tray.TrayMenuItem
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.DeviceRow
import com.klaver.notes.desktop.sync.SyncState
import com.klaver.notes.shared.transport.DeviceKind
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The menu of the system tray (texts, state of the synchronisation) and its actions. */
class DesktopTrayTest {
    private lateinit var locale: Locale

    @Before
    fun french() {
        locale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After fun restore() = Locale.setDefault(locale)

    private fun labels(content: TrayContent) =
        content.items.map {
            when (it) {
                is TrayMenuItem.Entry -> if (it.enabled) it.label else "(${it.label})"
                is TrayMenuItem.Separator -> "—"
            }
        }

    @Test
    fun menuWithoutPairedDevice() {
        val content = runBlocking { DesktopTray.trayContent(SyncState()) }
        assertEquals(
            listOf(
                "Ouvrir Notes",
                "Nouvelle note",
                "—",
                "(Aucun appareil appairé)",
                "—",
                "Quitter Notes",
            ),
            labels(content),
        )
        assertEquals("Aucun appareil appairé", content.toolTip)
    }

    @Test
    fun menuWithTheStateOfEachDevice() {
        val devices =
            listOf(
                DeviceRow("a", "Pixel 7", DeviceKind.PHONE, connected = true, upToDate = true),
                DeviceRow("b", "Tablette", DeviceKind.PHONE, connected = true, filePercent = 40),
                DeviceRow("c", "Vieux téléphone", DeviceKind.PHONE, connected = false),
            )
        val content = runBlocking { DesktopTray.trayContent(SyncState(devices = devices)) }
        val status = labels(content).filter { it.startsWith("(") }
        assertEquals(3, status.size)
        assertTrue(status[0], status[0].startsWith("(Pixel 7 — ") && "À jour" in status[0])
        assertTrue(status[1], "40" in status[1])
        assertTrue(status[2], status[2].startsWith("(Vieux téléphone — "))
        assertEquals(3, content.toolTip.lines().size)
    }

    @Test
    fun menuWithoutSynchronisation() {
        val content = runBlocking { DesktopTray.trayContent(null) }
        assertTrue(labels(content).contains("(Synchronisation désactivée)"))
    }

    @Test
    fun theIconOpensTheWindowAndTheMenuQuits() {
        TestBus().use { bus ->
            // The watcher of the desktop, with its panel
            val watcher = bus.connect()
            watcher.export(
                StatusNotifierItem.WATCHER_PATH,
                object : DBusInterfaceObject(StatusNotifierItem.WATCHER) {
                    override val methods =
                        mapOf("RegisterStatusNotifierItem" to Method("s", "") { emptyList() })

                    override fun properties() =
                        mapOf("IsStatusNotifierHostRegistered" to variantOf(true))
                },
            )
            check(watcher.requestName(StatusNotifierItem.WATCHER))
            val windows = AppWindows()
            val sync = MutableStateFlow(SyncState())
            val tray =
                DesktopTray(windows, sync, SettingsStore.inMemory(), connect = { bus.connect() })
            val host = bus.connect()
            try {
                tray.start()
                eventually { tray.shown.value }
                val name = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"

                fun menu(): List<DBusStruct> {
                    val layout =
                        host.call(
                            name,
                            DBusMenu.PATH,
                            DBusMenu.INTERFACE,
                            "GetLayout",
                            "iias",
                            listOf(0, -1, emptyList<String>()),
                        )
                    return ((layout[1] as DBusStruct).values[2] as List<*>).map {
                        (it as Variant).value as DBusStruct
                    }
                }
                eventually { menu().isNotEmpty() }

                host.call(
                    name,
                    StatusNotifierItem.PATH,
                    StatusNotifierItem.INTERFACE,
                    "Activate",
                    "ii",
                    listOf(0, 0),
                )
                assertEquals(AppRequest.SHOW, windows.next())

                // A device paired meanwhile: the menu says so
                sync.value =
                    SyncState(
                        devices =
                            listOf(DeviceRow("a", "Pixel 7", DeviceKind.PHONE, connected = false))
                    )
                eventually {
                    menu().any {
                        (it.values[1] as Map<*, *>)["label"].toString().contains("Pixel 7")
                    }
                }

                fun click(id: Int) =
                    host.call(
                        name,
                        DBusMenu.PATH,
                        DBusMenu.INTERFACE,
                        "Event",
                        "isvu",
                        listOf(id, "clicked", variantOf(""), 0u),
                    )
                click(DesktopTray.ID_NEW_NOTE)
                assertEquals(AppRequest.NEW_NOTE, windows.next())
                click(DesktopTray.ID_QUIT)
                assertEquals(AppRequest.QUIT, windows.next())
                assertTrue(windows.quitting)
            } finally {
                tray.close()
                host.close()
                watcher.close()
            }
        }
    }

    @Test
    fun withoutSessionBusTheAppRunsWithoutIcon() {
        val tray =
            DesktopTray(
                AppWindows(),
                null,
                SettingsStore.inMemory(),
                connect = { throw java.io.IOException("no bus") },
            )
        tray.start()
        Thread.sleep(200)
        assertEquals(false, tray.shown.value)
        tray.close()
    }
}
