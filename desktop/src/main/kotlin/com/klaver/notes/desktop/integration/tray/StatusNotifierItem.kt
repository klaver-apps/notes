package com.klaver.notes.desktop.integration.tray

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.dbus.DBusInterfaceObject
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.ObjectPath
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.variantOf
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An image of an icon at one size, as `StatusNotifierItem` carries it: ARGB32, big-endian. */
class IconPixmap(val width: Int, val height: Int, val argb: ByteArray) {
    init {
        require(argb.size == width * height * 4) { "ARGB32: 4 bytes a pixel" }
    }

    internal fun toStruct() = DBusStruct(width, height, argb)
}

/** What the icon of the system tray says, and what happens when it is used. */
interface TrayActions {
    /** A click on the icon (Plasma: left click): show the window. */
    fun activate()

    /** A click with the middle button. */
    fun secondaryActivate() = Unit
}

/**
 * The icon of the app in the system tray, by the standard of KDE and of the other desktops of
 * Linux: a `StatusNotifierItem`
 * (https://www.freedesktop.org/wiki/Specifications/StatusNotifierItem/) on the session bus,
 * registered with the `StatusNotifierWatcher` of the desktop, and its menu ([DBusMenu]). The
 * desktop draws the icon and the menu itself (its style, its scale), on Wayland as on X11; the
 * window toolkit of the app is not involved (AWT `SystemTray` would go through the proxy of the old
 * X11 tray, `xembedsniproxy`).
 *
 * [shown] says whether a host shows it now (Plasma restarted, or no tray in this session: `false`).
 * The watcher coming back (the panel restarted) registers the icon again.
 */
class StatusNotifierItem(
    private val connection: DBusConnection,
    private val id: String,
    private val actions: TrayActions,
    icon: List<IconPixmap>,
    title: String,
    /** The name of the icon in the icon theme (`com.klaver.notes` once installed), or none. */
    private val iconName: String = "",
    onMenuClick: (Int) -> Unit,
) : DBusInterfaceObject(INTERFACE) {
    val menu = DBusMenu(connection, onMenuClick)
    val busName = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"

    @Volatile private var pixmaps = icon
    @Volatile private var title = title
    @Volatile private var toolTip = ""

    private val _shown = MutableStateFlow(false)

    /** A host of the desktop shows the icon. */
    val shown: StateFlow<Boolean> = _shown.asStateFlow()

    /**
     * Puts the icon and its menu on the bus, and asks the watcher of the desktop to show them.
     *
     * @throws IOException if the bus refuses (the name is taken)
     */
    fun start() {
        connection.export(PATH, this)
        connection.export(DBusMenu.PATH, menu)
        if (!connection.requestName(busName)) throw IOException("Name taken: $busName")
        // The panel restarted: the new watcher doesn't know the icon
        connection.onSignal(
            "type='signal',sender='${DBusConnection.BUS_NAME}',interface='${DBusConnection.BUS_NAME}'," +
                "member='NameOwnerChanged',arg0='$WATCHER'",
            DBusConnection.BUS_NAME,
            "NameOwnerChanged",
        ) { signal ->
            val newOwner = signal.arguments.getOrNull(2) as? String
            if (newOwner.isNullOrEmpty()) _shown.value = false else register()
        }
        connection.onSignal(
            "type='signal',interface='$WATCHER',member='StatusNotifierHostRegistered'",
            WATCHER,
            "StatusNotifierHostRegistered",
        ) {
            _shown.value = true
        }
        register()
    }

    /** Registers with the watcher of the desktop, if there is one now. */
    private fun register() {
        try {
            if (!connection.nameHasOwner(WATCHER)) {
                AppLog.info("Pas de barre système (StatusNotifierWatcher absent)")
                _shown.value = false
                return
            }
            connection.call(
                WATCHER,
                WATCHER_PATH,
                WATCHER,
                "RegisterStatusNotifierItem",
                "s",
                listOf(busName),
            )
            val hostRegistered =
                (connection
                        .call(
                            WATCHER,
                            WATCHER_PATH,
                            DBusConnection.PROPERTIES_INTERFACE,
                            "Get",
                            "ss",
                            listOf(WATCHER, "IsStatusNotifierHostRegistered"),
                        )
                        .single() as Variant)
                    .value == true
            _shown.value = hostRegistered
            AppLog.info(
                "Icône de la barre système enregistrée" +
                    if (hostRegistered) "" else " (aucun hôte pour l'afficher)"
            )
        } catch (e: IOException) {
            AppLog.warning("Icône de la barre système non enregistrée", e)
            _shown.value = false
        }
    }

    /** Changes the text shown on hover (Plasma: under the name of the app). */
    fun setToolTip(text: String) {
        if (text == toolTip) return
        toolTip = text
        signal("NewToolTip")
    }

    fun setTitle(text: String) {
        if (text == title) return
        title = text
        signal("NewTitle")
        signal("NewToolTip")
    }

    private fun signal(member: String) {
        try {
            connection.emitSignal(PATH, INTERFACE, member)
        } catch (_: IOException) {
            // Bus lost: the tray is gone with it
        }
    }

    override val methods: Map<String, Method> =
        mapOf(
            "Activate" to
                Method("ii", "") {
                    actions.activate()
                    emptyList()
                },
            "SecondaryActivate" to
                Method("ii", "") {
                    actions.secondaryActivate()
                    emptyList()
                },
            // The menu is shown by the host itself (property Menu)
            "ContextMenu" to Method("ii", "") { emptyList() },
            "Scroll" to Method("is", "") { emptyList() },
            // Plasma on Wayland, before Activate: the token that lets a window of the app take
            // the focus. A window of XWayland can't use it; the click itself raises the window.
            "ProvideXdgActivationToken" to Method("s", "") { emptyList() },
        )

    override val signals =
        mapOf(
            "NewTitle" to "",
            "NewIcon" to "",
            "NewAttentionIcon" to "",
            "NewOverlayIcon" to "",
            "NewToolTip" to "",
            "NewStatus" to "s",
        )

    override fun properties(): Map<String, Variant> {
        val icons = pixmaps.map { it.toStruct() }
        return linkedMapOf(
            "Category" to variantOf("ApplicationStatus"),
            "Id" to variantOf(id),
            "Title" to variantOf(title),
            "Status" to variantOf("Active"),
            "WindowId" to variantOf(0),
            "IconThemePath" to variantOf(""),
            "IconName" to variantOf(iconName),
            "IconPixmap" to Variant(PIXMAPS, icons),
            "OverlayIconName" to variantOf(""),
            "OverlayIconPixmap" to Variant(PIXMAPS, emptyList<Any>()),
            "AttentionIconName" to variantOf(""),
            "AttentionIconPixmap" to Variant(PIXMAPS, emptyList<Any>()),
            "AttentionMovieName" to variantOf(""),
            "ToolTip" to
                Variant(
                    "(sa(iiay)ss)",
                    DBusStruct(
                        iconName,
                        if (iconName.isEmpty()) icons else emptyList(),
                        title,
                        toolTip,
                    ),
                ),
            "ItemIsMenu" to variantOf(false),
            "Menu" to variantOf(ObjectPath(DBusMenu.PATH)),
        )
    }

    companion object {
        const val PATH = "/StatusNotifierItem"
        const val INTERFACE = "org.kde.StatusNotifierItem"
        const val WATCHER = "org.kde.StatusNotifierWatcher"
        const val WATCHER_PATH = "/StatusNotifierWatcher"
        private const val PIXMAPS = "a(iiay)"
    }
}
