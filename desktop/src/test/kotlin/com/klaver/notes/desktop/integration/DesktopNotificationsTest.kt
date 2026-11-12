package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.integration.dbus.DBusConnection
import com.klaver.notes.desktop.integration.dbus.DBusInterfaceObject
import com.klaver.notes.desktop.integration.dbus.DBusMessage
import com.klaver.notes.desktop.integration.dbus.DBusMessageType
import com.klaver.notes.desktop.integration.dbus.DBusStruct
import com.klaver.notes.desktop.integration.dbus.TestBus
import com.klaver.notes.desktop.integration.dbus.Variant
import com.klaver.notes.desktop.integration.dbus.eventually
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The notifications of the desktop as a notification server sees them
 * (`org.freedesktop.Notifications` of Plasma), on a bus of the test: never the bus of the session,
 * never a real notification.
 */
class DesktopNotificationsTest {
    private val bus = TestBus()
    private var server: DBusConnection? = null
    private val notified = CopyOnWriteArrayList<List<Any>>()
    private val closedByApp = CopyOnWriteArrayList<UInt>()
    private val notifier = FreedesktopNotifier(connect = bus::connect)

    @After
    fun cleanUp() {
        notifier.close()
        server?.close()
        bus.close()
    }

    /** A notification server: numbers the notifications from 7, keeps what it is asked. */
    private fun startServer(): DBusConnection {
        val connection = bus.connect()
        connection.export(
            FreedesktopNotifier.PATH,
            object : DBusInterfaceObject(FreedesktopNotifier.INTERFACE) {
                override val methods =
                    mapOf(
                        "Notify" to
                            Method("susssasa{sv}i", "u") { args ->
                                notified += args
                                listOf((6 + notified.size).toUInt())
                            },
                        "CloseNotification" to
                            Method("u", "") { args ->
                                closedByApp += args[0] as UInt
                                emptyList()
                            },
                    )

                override fun properties() = emptyMap<String, Variant>()
            },
        )
        assertTrue(connection.requestName(FreedesktopNotifier.BUS_NAME))
        server = connection
        return connection
    }

    @Test
    fun aNotificationWithItsActionsAndTheAppIcon() {
        startServer()
        val id =
            notifier.show(
                DesktopNotification("Dentiste", "Cabinet", listOf("open" to "Ouvrir la note"))
            )
        assertEquals(7, id)
        val args = notified.single()
        assertEquals("Notes", args[0])
        assertEquals(0u, args[1])
        assertEquals("Dentiste", args[3])
        assertEquals("Cabinet", args[4])
        assertEquals(listOf("default", "Dentiste", "open", "Ouvrir la note"), args[5])
        @Suppress("UNCHECKED_CAST") val hints = args[6] as Map<String, Variant>
        assertEquals("com.klaver.notes", hints.getValue("desktop-entry").value)
        val image = hints.getValue("image-data").value as DBusStruct
        assertEquals(listOf(64, 64, 256, true, 8, 4), image.values.take(6))
        assertEquals(64 * 64 * 4, (image.values[6] as ByteArray).size)
        // Shown again in its place
        notifier.show(DesktopNotification("Dentiste", ""), replaces = 7)
        assertEquals(7u, notified[1][1])
    }

    @Test
    fun theActionsAndTheClosingOfTheServerAreTold() {
        val connection = startServer()
        val actions = CopyOnWriteArrayList<Pair<Int, String>>()
        val closed = CopyOnWriteArrayList<Int>()
        notifier.onAction = { id, action -> actions += id to action }
        notifier.onClosed = { closed += it }
        val id = notifier.show(DesktopNotification("A", ""))!!
        fun signal(member: String, signature: String, vararg args: Any) =
            connection.emitSignal(
                FreedesktopNotifier.PATH,
                FreedesktopNotifier.INTERFACE,
                member,
                signature,
                args.toList(),
            )
        // Another application's notification: not the app's
        signal(FreedesktopNotifier.ACTION_INVOKED, "us", 99u, "default")
        signal(FreedesktopNotifier.ACTION_INVOKED, "us", id.toUInt(), "open")
        signal(FreedesktopNotifier.NOTIFICATION_CLOSED, "uu", id.toUInt(), 2u)
        eventually { closed.isNotEmpty() }
        assertEquals(listOf(id to "open"), actions)
        assertEquals(listOf(id), closed)
        // Already gone: nothing asked of the server
        notifier.close(id)
        assertTrue(closedByApp.isEmpty())
    }

    @Test
    fun theAppTakesItsNotificationAway() {
        startServer()
        val id = notifier.show(DesktopNotification("A", ""))!!
        notifier.close(id)
        eventually { closedByApp.isNotEmpty() }
        assertEquals(listOf(id.toUInt()), closedByApp)
    }

    @Test
    fun withoutANotificationServerNothingIsShown() {
        assertNull(notifier.show(DesktopNotification("A", "")))
        // Once a server is there, the next one is shown
        startServer()
        assertEquals(7, notifier.show(DesktopNotification("B", "")))
    }

    /**
     * Plasma frozen (sous-étape 17b): its D-Bus connection stays, but it no longer reads. The bus
     * keeps for it everything sent, so each try of a notification would be shown once it reads
     * again: after a call without answer, the next ones wait until it answers a `Ping`.
     */
    @Test
    fun aServerThatStoppedReadingGetsTheNotificationOnce() {
        val notifier = FreedesktopNotifier(connect = bus::connect, timeoutMillis = 300)
        FrozenPeer(bus.socket, FreedesktopNotifier.BUS_NAME).use { frozen ->
            repeat(3) { assertNull(notifier.show(DesktopNotification("Dentiste", ""))) }
            val waiting = frozen.readWaiting()
            assertEquals(1, waiting.count { it == "Notify" })
            assertEquals(listOf("Notify", "Ping", "Ping"), waiting)
        }
        notifier.close()
    }
}

/**
 * A program on the bus that owns [name] then stops reading, as a frozen Plasma: what is sent to it
 * waits in the bus. [readWaiting] reads it at last (the members of the calls, in order).
 */
private class FrozenPeer(socket: java.nio.file.Path, name: String) : AutoCloseable {
    private val channel =
        java.nio.channels.SocketChannel.open(java.net.StandardProtocolFamily.UNIX).apply {
            connect(java.net.UnixDomainSocketAddress.of(socket))
        }
    private var serial = 0

    init {
        val uid = java.nio.file.Files.getAttribute(java.nio.file.Path.of("/proc/self"), "unix:uid")
        val hexUid = uid.toString().toByteArray().joinToString("") { "%02x".format(it) }
        write(byteArrayOf(0) + "AUTH EXTERNAL $hexUid\r\n".toByteArray())
        val ok = ByteArray(256)
        val read = channel.read(java.nio.ByteBuffer.wrap(ok))
        check(String(ok, 0, read).startsWith("OK"))
        write("BEGIN\r\n".toByteArray())
        call("Hello", "", emptyList())
        call("RequestName", "su", listOf(name, 4u))
    }

    private fun write(bytes: ByteArray) {
        val buffer = java.nio.ByteBuffer.wrap(bytes)
        while (buffer.hasRemaining()) channel.write(buffer)
    }

    private fun call(member: String, signature: String, body: List<Any>) {
        val sent = ++serial
        write(
            DBusMessage(
                    DBusMessageType.METHOD_CALL,
                    sent,
                    path = DBusConnection.BUS_PATH,
                    interfaceName = DBusConnection.BUS_NAME,
                    member = member,
                    destination = DBusConnection.BUS_NAME,
                    signature = signature,
                    body = body,
                )
                .encode()
        )
        while (read()?.replySerial != sent) Unit
    }

    private fun read(): DBusMessage? {
        val preamble = java.nio.ByteBuffer.allocate(DBusMessage.PREAMBLE_BYTES)
        if (!readFully(preamble)) return null
        val rest = java.nio.ByteBuffer.allocate(DBusMessage.remainingLength(preamble))
        check(readFully(rest))
        return DBusMessage.decode(preamble.array() + rest.array())
    }

    private fun readFully(buffer: java.nio.ByteBuffer): Boolean {
        while (buffer.hasRemaining()) if (channel.read(buffer) < 0) return false
        return true
    }

    fun readWaiting(): List<String> {
        val members = mutableListOf<String>()
        channel.configureBlocking(false)
        val first = java.nio.ByteBuffer.allocate(1)
        val deadline = System.nanoTime() + 500_000_000L
        while (System.nanoTime() < deadline) {
            first.clear()
            if (channel.read(first) <= 0) {
                Thread.sleep(20)
                continue
            }
            channel.configureBlocking(true)
            val preamble = java.nio.ByteBuffer.allocate(DBusMessage.PREAMBLE_BYTES)
            preamble.put(first.array())
            check(readFully(preamble))
            val rest = java.nio.ByteBuffer.allocate(DBusMessage.remainingLength(preamble))
            check(readFully(rest))
            val message = DBusMessage.decode(preamble.array() + rest.array())
            if (message.type == DBusMessageType.METHOD_CALL) members += message.member.orEmpty()
            channel.configureBlocking(false)
        }
        return members
    }

    override fun close() = channel.close()
}
