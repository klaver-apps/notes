package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.APP_NAME
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.dbus.DBusException
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.variantOf
import java.io.IOException

/**
 * A notification of the desktop: [title], [body] and its buttons ([actions], key to text); a click
 * on the notification itself is the action [DesktopNotifier.DEFAULT_ACTION].
 */
data class DesktopNotification(
    val title: String,
    val body: String,
    val actions: List<Pair<String, String>> = emptyList(),
)

/** Shows notifications on the desktop and says what the user did with them. */
interface DesktopNotifier : AutoCloseable {
    /**
     * Shows [notification] (in place of the notification [replaces], if it is still shown); returns
     * its number, `null` if the desktop can't show it.
     */
    fun show(notification: DesktopNotification, replaces: Int = 0): Int?

    /** Takes the notification [id] away, if it is still shown. */
    fun close(id: Int)

    /**
     * Called (on any thread) with the number of a notification and the key of an action clicked.
     */
    var onAction: (id: Int, action: String) -> Unit

    /** Called (on any thread) when a notification went away (closed by the user, expired…). */
    var onClosed: (id: Int) -> Unit

    companion object {
        /** The action of a click on the notification itself. */
        const val DEFAULT_ACTION = "default"
    }
}

/**
 * The notifications of the desktop by the standard of freedesktop.org
 * (`org.freedesktop.Notifications` on the session bus, which Plasma, GNOME and the others
 * implement), through the D-Bus of the app (sous-étape 16). Connected at the first notification,
 * again after the bus was lost; without a bus or a notification server, nothing is shown (and the
 * log says why).
 */
class FreedesktopNotifier(
    private val connect: () -> DBusConnection = { DBusConnection.session() },
    /** How long a call waits for the server. */
    private val timeoutMillis: Long = DBusConnection.DEFAULT_TIMEOUT_MILLIS,
) : DesktopNotifier {
    @Volatile private var connection: DBusConnection? = null
    @Volatile private var closed = false

    /**
     * The last notification got no answer in time: the server may have stopped reading the bus
     * (Plasma frozen, sous-étape 17b). The bus keeps what is sent to it until it reads again, so a
     * notification sent at each try would all be shown then: the next ones wait until it answers a
     * `Ping`.
     */
    @Volatile private var unanswered = false

    /** The notifications of the app still shown: the signals of the others are not for it. */
    private val shown = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    override var onAction: (Int, String) -> Unit = { _, _ -> }
    override var onClosed: (Int) -> Unit = {}

    @Synchronized
    private fun connection(): DBusConnection {
        check(!closed) { "Notifications closed" }
        connection
            ?.takeIf { it.isOpen }
            ?.let {
                return it
            }
        val opened = connect()
        try {
            opened.onSignal(SIGNALS_RULE, INTERFACE, ACTION_INVOKED) { signal ->
                val id = (signal.arguments.getOrNull(0) as? UInt)?.toInt() ?: return@onSignal
                val action = signal.arguments.getOrNull(1) as? String ?: return@onSignal
                if (id in shown) onAction(id, action)
            }
            opened.onSignal(SIGNALS_RULE, INTERFACE, NOTIFICATION_CLOSED) { signal ->
                val id = (signal.arguments.getOrNull(0) as? UInt)?.toInt() ?: return@onSignal
                if (shown.remove(id)) onClosed(id)
            }
        } catch (e: IOException) {
            opened.close()
            throw e
        }
        // The notifications shown on a bus that was lost are no longer the app's to follow
        shown.clear()
        connection = opened
        return opened
    }

    override fun show(notification: DesktopNotification, replaces: Int): Int? =
        try {
            val actions =
                (listOf(DesktopNotifier.DEFAULT_ACTION to notification.title) +
                        notification.actions)
                    .flatMap { (key, text) -> listOf(key, text) }
            val connection = connection()
            if (unanswered && !answers(connection)) {
                throw IOException("The notification server still doesn't answer")
            }
            val id =
                try {
                    connection
                        .call(
                            BUS_NAME,
                            PATH,
                            INTERFACE,
                            "Notify",
                            "susssasa{sv}i",
                            listOf(
                                APP_NAME,
                                replaces.toUInt(),
                                AppIcon.NAME,
                                notification.title,
                                notification.body,
                                actions,
                                hints(),
                                DEFAULT_TIMEOUT,
                            ),
                            timeoutMillis,
                        )
                        .single() as UInt
                } catch (e: DBusException) {
                    unanswered = false
                    throw e
                } catch (e: IOException) {
                    // No answer in time on a bus still there: the server is busy or frozen
                    unanswered = connection.isOpen
                    throw e
                }
            unanswered = false
            shown += id.toInt()
            id.toInt()
        } catch (e: IOException) {
            AppLog.warning("Notification du bureau impossible", e)
            null
        } catch (e: IllegalStateException) {
            AppLog.warning("Notification du bureau impossible : ${e.message}")
            null
        }

    /**
     * Whether the notification server answers a `Ping` (an error is an answer: it reads the bus).
     */
    private fun answers(connection: DBusConnection): Boolean =
        try {
            connection.call(
                BUS_NAME,
                PATH,
                DBusConnection.PEER_INTERFACE,
                "Ping",
                timeoutMillis = timeoutMillis,
            )
            true
        } catch (_: DBusException) {
            true
        } catch (_: IOException) {
            false
        }

    override fun close(id: Int) {
        if (!shown.remove(id)) return
        try {
            connection
                ?.takeIf { it.isOpen }
                ?.call(BUS_NAME, PATH, INTERFACE, "CloseNotification", "u", listOf(id.toUInt()))
        } catch (e: IOException) {
            // Already gone: the server answers with an error for an unknown number
            AppLog.info("Notification $id déjà retirée (${e.message})")
        }
    }

    /**
     * The hints of a notification: the entry of the menu of the applications (its name and icon,
     * once installed by the package), the icon itself (for the app not installed), the urgency.
     */
    private fun hints(): Map<String, Variant> =
        mapOf(
            "desktop-entry" to variantOf(AppIcon.NAME),
            "urgency" to Variant("y", URGENCY_NORMAL),
            "image-data" to Variant("(iiibiiay)", imageData),
        )

    private val imageData: DBusStruct by lazy {
        val pixels = AppIcon.pixels(ICON_SIZE)
        val bytes = ByteArray(pixels.size * 4)
        pixels.forEachIndexed { index, argb ->
            bytes[index * 4] = (argb ushr 16).toByte()
            bytes[index * 4 + 1] = (argb ushr 8).toByte()
            bytes[index * 4 + 2] = argb.toByte()
            bytes[index * 4 + 3] = (argb ushr 24).toByte()
        }
        // Width, height, bytes a row, alpha, bits a sample, samples a pixel, RGBA bytes
        DBusStruct(listOf(ICON_SIZE, ICON_SIZE, ICON_SIZE * 4, true, 8, 4, bytes))
    }

    override fun close() {
        closed = true
        connection?.close()
        connection = null
        shown.clear()
    }

    companion object {
        const val BUS_NAME = "org.freedesktop.Notifications"
        const val PATH = "/org/freedesktop/Notifications"
        const val INTERFACE = "org.freedesktop.Notifications"
        const val ACTION_INVOKED = "ActionInvoked"
        const val NOTIFICATION_CLOSED = "NotificationClosed"
        private const val SIGNALS_RULE = "type='signal',interface='$INTERFACE'"
        /** The duration of the server (Plasma keeps the notification in its history after). */
        private const val DEFAULT_TIMEOUT = -1
        private const val URGENCY_NORMAL = 1
        private const val ICON_SIZE = 64
    }
}
