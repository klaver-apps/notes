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
import com.klaver.notes.shared.sync.engine.SyncAmount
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
                DeviceRow(
                    "b",
                    "Tablette",
                    DeviceKind.PHONE,
                    connected = true,
                    amount = SyncAmount(12, 48, 3_200_000, 40_000_000),
                ),
                DeviceRow("c", "Vieux téléphone", DeviceKind.PHONE, connected = false),
            )
        val content = runBlocking { DesktopTray.trayContent(SyncState(devices = devices)) }
        val status = labels(content).filter { it.startsWith("(") }
        assertEquals(3, status.size)
        assertTrue(status[0], status[0].startsWith("(Pixel 7 — ") && "À jour" in status[0])
        // How far it is over all the two devices exchange (C1 of 21f)
        assertTrue(status[1], "Synchronisation… · 12 sur 48 · 3" in status[1])
        assertTrue(status[1], " Mo sur 40 Mo" in status[1])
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

    /**
     * A file on its way changes the state at each percent; each change makes Plasma read the menu
     * (`GetLayout`) and the whole icon (`GetAll`) again. The menu changes at most once a second,
     * and ends on the last state (sous-étape 17b).
     */
    @Test
    fun aFileOnItsWayChangesTheMenuAtMostOnceASecond() {
        TestBus().use { bus ->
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
            fun device(percent: Int?, upToDate: Boolean = false) =
                SyncState(
                    devices =
                        listOf(
                            DeviceRow(
                                "a",
                                "Pixel 7",
                                DeviceKind.PHONE,
                                connected = true,
                                upToDate = upToDate,
                                amount = percent?.let { SyncAmount(it, 100) },
                            )
                        )
                )
            val sync = MutableStateFlow(device(null))
            val tray =
                DesktopTray(
                    AppWindows(),
                    sync,
                    SettingsStore.inMemory(),
                    connect = { bus.connect() },
                )
            val host = bus.connect()
            val signals = java.util.concurrent.CopyOnWriteArrayList<String>()
            host.onSignal(
                "type='signal',interface='${DBusMenu.INTERFACE}'",
                DBusMenu.INTERFACE,
                null,
            ) {
                signals += it.member.orEmpty()
            }
            host.onSignal(
                "type='signal',interface='${StatusNotifierItem.INTERFACE}'",
                StatusNotifierItem.INTERFACE,
                null,
            ) {
                signals += it.member.orEmpty()
            }
            try {
                tray.start()
                eventually { tray.shown.value }
                val name = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"
                fun statusLine(): String {
                    val layout =
                        host.call(
                            name,
                            DBusMenu.PATH,
                            DBusMenu.INTERFACE,
                            "GetLayout",
                            "iias",
                            listOf(0, -1, emptyList<String>()),
                        )
                    return ((layout[1] as DBusStruct).values[2] as List<*>)
                        .map { ((it as Variant).value as DBusStruct).values[1] as Map<*, *> }
                        .mapNotNull { (it["label"] as? Variant)?.value as? String }
                        .first { it.startsWith("Pixel 7") }
                }
                eventually { signals.isNotEmpty() }
                Thread.sleep(1_200)
                signals.clear()
                // 0 to 100 % in about half a second, then up to date
                for (percent in 0..100) {
                    sync.value = device(percent)
                    Thread.sleep(5)
                }
                sync.value = device(null, upToDate = true)
                eventually(timeoutMillis = 3_000) { "À jour" in statusLine() }
                Thread.sleep(1_200)
                val layouts = signals.count { it == "LayoutUpdated" }
                assertTrue("$layouts LayoutUpdated", layouts in 1..4)
                assertTrue("$signals", signals.count { it == "NewToolTip" } <= 4)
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
