package com.klaver.notes.desktop.integration.tray

import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.dbus.DBusInterfaceObject
import com.klaver.notes.desktop.integration.dbus.DBusSignal
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.ObjectPath
import com.klaver.notes.desktop.integration.dbus.TestBus
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.eventually
import com.klaver.notes.desktop.integration.dbus.variantOf
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The icon of the system tray as a desktop sees it, on a bus of the test: a fake watcher (the
 * `StatusNotifierWatcher` of Plasma) and a fake host that reads the icon and its menu.
 */
class StatusNotifierItemTest {
    private val bus = TestBus()
    private val app = bus.connect()
    private val host = bus.connect()
    private var watcherConnection: DBusConnection? = null
    private val registered = CopyOnWriteArrayList<String>()
    private val activations = CopyOnWriteArrayList<String>()
    private val clicks = CopyOnWriteArrayList<Int>()

    @After
    fun cleanUp() {
        app.close()
        host.close()
        watcherConnection?.close()
        bus.close()
    }

    /** What Plasma provides: the watcher, with a host (the panel) or not. */
    private fun startWatcher(hostRegistered: Boolean = true): DBusConnection {
        val connection = bus.connect()
        connection.export(
            StatusNotifierItem.WATCHER_PATH,
            object : DBusInterfaceObject(StatusNotifierItem.WATCHER) {
                override val methods =
                    mapOf(
                        "RegisterStatusNotifierItem" to
                            Method("s", "") { args ->
                                registered += args[0] as String
                                emptyList()
                            }
                    )

                override fun properties() =
                    mapOf(
                        "IsStatusNotifierHostRegistered" to variantOf(hostRegistered),
                        "ProtocolVersion" to variantOf(0),
                    )
            },
        )
        check(connection.requestName(StatusNotifierItem.WATCHER))
        watcherConnection = connection
        return connection
    }

    private fun item(): StatusNotifierItem =
        StatusNotifierItem(
            app,
            id = "com.klaver.notes",
            actions =
                object : TrayActions {
                    override fun activate() {
                        activations += "activate"
                    }
                },
            icon = listOf(IconPixmap(1, 1, byteArrayOf(-1, 0x71, -124, -48))),
            title = "Notes",
            onMenuClick = { clicks += it },
        )

    private fun itemProperties(item: StatusNotifierItem): Map<*, *> =
        host
            .call(
                item.busName,
                StatusNotifierItem.PATH,
                DBusConnection.PROPERTIES_INTERFACE,
                "GetAll",
                "s",
                listOf(StatusNotifierItem.INTERFACE),
            )
            .single() as Map<*, *>

    @Test
    fun registersWithTheWatcherAndIsRead() {
        startWatcher()
        val item = item()
        item.start()
        assertEquals(listOf(item.busName), registered)
        assertTrue(item.shown.value)

        val properties = itemProperties(item)
        assertEquals(variantOf("com.klaver.notes"), properties["Id"])
        assertEquals(variantOf("Notes"), properties["Title"])
        assertEquals(variantOf("Active"), properties["Status"])
        assertEquals(variantOf(ObjectPath(DBusMenu.PATH)), properties["Menu"])
        val pixmaps = (properties["IconPixmap"] as Variant).value as List<*>
        val pixmap = pixmaps.single() as DBusStruct
        assertEquals(listOf<Any>(1, 1), pixmap.values.take(2))
        assertArrayEquals(byteArrayOf(-1, 0x71, -124, -48), pixmap.values[2] as ByteArray)
        // The tooltip without image: Plasma doesn't show it, and reads the whole item again at
        // each change of the tooltip (17b)
        val toolTip = (properties["ToolTip"] as Variant).value as DBusStruct
        assertEquals(emptyList<Any>(), toolTip.values[1])
        assertEquals("Notes", toolTip.values[2])
    }

    @Test
    fun aClickActivatesTheApp() {
        startWatcher()
        val item = item()
        item.start()
        host.call(
            item.busName,
            StatusNotifierItem.PATH,
            StatusNotifierItem.INTERFACE,
            "Activate",
            "ii",
            listOf(10, 20),
        )
        assertEquals(listOf("activate"), activations)
    }

    @Test
    fun theMenuIsReadAndClicked() {
        startWatcher()
        val item = item()
        item.start()
        val updates = CopyOnWriteArrayList<DBusSignal>()
        host.onSignal(
            "type='signal',interface='${DBusMenu.INTERFACE}'",
            DBusMenu.INTERFACE,
            "LayoutUpdated",
        ) {
            updates += it
        }
        item.menu.setItems(
            listOf(
                TrayMenuItem.Entry(1, "Ouvrir Notes"),
                TrayMenuItem.Separator(2),
                TrayMenuItem.Entry(3, "Pixel 7 — À jour", enabled = false),
                TrayMenuItem.Entry(4, "Quitter_Notes"),
            )
        )
        eventually { updates.isNotEmpty() }

        val layout =
            host.call(
                item.busName,
                DBusMenu.PATH,
                DBusMenu.INTERFACE,
                "GetLayout",
                "iias",
                listOf(0, -1, emptyList<String>()),
            )
        val root = layout[1] as DBusStruct
        val children = (root.values[2] as List<*>).map { ((it as Variant).value as DBusStruct) }
        assertEquals(listOf(1, 2, 3, 4), children.map { it.values[0] })
        assertEquals(variantOf("Ouvrir Notes"), (children[0].values[1] as Map<*, *>)["label"])
        assertEquals(variantOf("separator"), (children[1].values[1] as Map<*, *>)["type"])
        assertEquals(variantOf(false), (children[2].values[1] as Map<*, *>)["enabled"])
        // An underscore of the text is not an access key
        assertEquals(variantOf("Quitter__Notes"), (children[3].values[1] as Map<*, *>)["label"])

        fun click(id: Int) =
            host.call(
                item.busName,
                DBusMenu.PATH,
                DBusMenu.INTERFACE,
                "Event",
                "isvu",
                listOf(id, "clicked", variantOf(""), 0u),
            )
        click(1)
        click(3) // information, not an action
        click(4)
        assertEquals(listOf(1, 4), clicks)
    }

    @Test
    fun withoutPanelTheIconIsNotShown() {
        val item = item()
        item.start()
        assertFalse(item.shown.value)
        assertTrue(registered.isEmpty())
    }

    @Test
    fun registersAgainWhenThePanelComesBack() {
        val first = startWatcher(hostRegistered = false)
        val item = item()
        item.start()
        assertFalse("no host yet", item.shown.value)
        first.close()
        eventually { !item.shown.value }
        registered.clear()
        // Plasma restarted: a new watcher, with its panel
        startWatcher(hostRegistered = true)
        eventually { registered == listOf(item.busName) && item.shown.value }
    }
}
