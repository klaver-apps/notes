package com.klaver.notes.desktop.integration.tray

import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.dbus.DBusException
import com.klaver.notes.desktop.integration.dbus.DBusInterfaceObject
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.variantOf
import java.io.IOException

/** An entry of the menu of the system tray. */
sealed interface TrayMenuItem {
    /**
     * A line of text: an action when [enabled] (its [id] comes back to [DBusMenu.onClick]), else
     * information (the state of the synchronisation).
     */
    data class Entry(
        val id: Int,
        val label: String,
        val enabled: Boolean = true,
        val iconName: String? = null,
    ) : TrayMenuItem

    data class Separator(val id: Int) : TrayMenuItem

    val itemId: Int
        get() =
            when (this) {
                is Entry -> id
                is Separator -> id
            }
}

/**
 * The menu of the icon of the system tray, as the desktop draws it: the interface
 * `com.canonical.dbusmenu` (the one that Plasma and the other hosts of `StatusNotifierItem` read)
 * on [PATH]. A flat list of [TrayMenuItem]s, changed with [setItems]; a click on an entry calls
 * [onClick] with its id (on a thread of the connection).
 */
class DBusMenu(private val connection: DBusConnection, private val onClick: (Int) -> Unit) :
    DBusInterfaceObject(INTERFACE) {
    @Volatile private var items: List<TrayMenuItem> = emptyList()
    @Volatile private var revision = 1u

    /** Replaces the entries; the desktop reads them again. */
    fun setItems(newItems: List<TrayMenuItem>) {
        require(newItems.map { it.itemId }.toSet().size == newItems.size) { "Ids not unique" }
        require(newItems.none { it.itemId == ROOT_ID }) { "Id 0 is the root" }
        if (newItems == items) return
        synchronized(this) {
            items = newItems
            revision++
        }
        try {
            connection.emitSignal(PATH, INTERFACE, "LayoutUpdated", "ui", listOf(revision, ROOT_ID))
        } catch (_: IOException) {
            // Bus lost: the tray is gone with it
        }
    }

    override val methods: Map<String, Method> =
        mapOf(
            "GetLayout" to Method("iias", "u(ia{sv}av)") { args -> layout(args[0] as Int) },
            "GetGroupProperties" to
                Method("aias", "a(ia{sv})") { args ->
                    @Suppress("UNCHECKED_CAST") val ids = args[0] as List<Int>
                    val wanted = ids.toSet()
                    listOf(
                        items
                            .filter { it.itemId in wanted }
                            .map { DBusStruct(it.itemId, it.properties()) }
                    )
                },
            "GetProperty" to
                Method("is", "v") { args ->
                    val item = find(args[0] as Int)
                    val value =
                        item.properties()[args[1]]
                            ?: throw DBusException(UNKNOWN_PROPERTY, "No property ${args[1]}")
                    listOf(value)
                },
            "Event" to
                Method("isvu", "") { args ->
                    event(args[0] as Int, args[1] as String)
                    emptyList()
                },
            "EventGroup" to
                Method("a(isvu)", "ai") { args ->
                    @Suppress("UNCHECKED_CAST") val events = args[0] as List<DBusStruct>
                    val unknown = mutableListOf<Int>()
                    events.forEach { event ->
                        val id = event.values[0] as Int
                        if (items.any { it.itemId == id }) event(id, event.values[1] as String)
                        else unknown += id
                    }
                    listOf(unknown)
                },
            "AboutToShow" to Method("i", "b") { listOf(false) },
            "AboutToShowGroup" to
                Method("ai", "aiai") { listOf(emptyList<Int>(), emptyList<Int>()) },
        )

    override val signals =
        mapOf(
            "ItemsPropertiesUpdated" to "a(ia{sv})a(ias)",
            "LayoutUpdated" to "ui",
            "ItemActivationRequested" to "iu",
        )

    override fun properties(): Map<String, Variant> =
        mapOf(
            "Version" to Variant("u", PROTOCOL_VERSION),
            "TextDirection" to variantOf("ltr"),
            "Status" to variantOf("normal"),
            "IconThemePath" to Variant("as", emptyList<String>()),
        )

    private fun find(id: Int): TrayMenuItem =
        items.firstOrNull { it.itemId == id }
            ?: throw DBusException(INVALID_ARGS, "No menu entry $id")

    private fun event(id: Int, eventId: String) {
        if (eventId != "clicked") return
        val item = items.firstOrNull { it.itemId == id } as? TrayMenuItem.Entry ?: return
        if (item.enabled) onClick(id)
    }

    /** The tree of the menu under [parent]: the root and its entries, or an entry alone. */
    private fun layout(parent: Int): List<Any> {
        val (currentItems, currentRevision) = synchronized(this) { items to revision }
        val node =
            if (parent == ROOT_ID) {
                DBusStruct(
                    ROOT_ID,
                    mapOf("children-display" to variantOf("submenu")),
                    currentItems.map {
                        Variant(NODE, DBusStruct(it.itemId, it.properties(), emptyList<Any>()))
                    },
                )
            } else {
                DBusStruct(parent, find(parent).properties(), emptyList<Any>())
            }
        return listOf(currentRevision, node)
    }

    private fun TrayMenuItem.properties(): Map<String, Variant> =
        when (this) {
            is TrayMenuItem.Separator -> mapOf("type" to variantOf("separator"))
            is TrayMenuItem.Entry ->
                buildMap {
                    // An underscore marks the access key: a written one is doubled
                    put("label", variantOf(label.replace("_", "__")))
                    put("enabled", variantOf(enabled))
                    iconName?.let { put("icon-name", variantOf(it)) }
                }
        }

    companion object {
        const val PATH = "/MenuBar"
        const val INTERFACE = "com.canonical.dbusmenu"
        private const val ROOT_ID = 0
        private const val NODE = "(ia{sv}av)"
        private val PROTOCOL_VERSION = 3u
    }
}
