package com.klaver.notes.desktop.integration.dbus

import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two connections to a bus of the test: methods, properties, errors, signals. */
class DBusConnectionTest {
    private val bus = TestBus()
    private val app = bus.connect()
    private val other = bus.connect()

    @After
    fun cleanUp() {
        app.close()
        other.close()
        bus.close()
    }

    /** An object with a method, two properties and a signal. */
    private class Counter : DBusInterfaceObject("com.klaver.notes.Test") {
        @Volatile var count = 0

        override val methods =
            mapOf(
                "Add" to
                    Method("i", "i") { args ->
                        count += args[0] as Int
                        listOf(count)
                    },
                "Fail" to Method("", "") { throw DBusException("com.klaver.Error", "refused") },
            )

        override val signals = mapOf("Changed" to "i")

        override fun properties() =
            mapOf("Count" to variantOf(count), "Name" to variantOf("counter"))
    }

    @Test
    fun callsTheMethodsOfAnExportedObject() {
        val counter = Counter()
        app.export("/counter", counter)
        assertTrue(app.requestName("com.klaver.notes.TestApp"))
        assertTrue(other.nameHasOwner("com.klaver.notes.TestApp"))

        val result =
            other.call(
                "com.klaver.notes.TestApp",
                "/counter",
                "com.klaver.notes.Test",
                "Add",
                "i",
                listOf(5),
            )
        assertEquals(listOf(5), result)
        // By the unique name too
        other.call(app.uniqueName, "/counter", "com.klaver.notes.Test", "Add", "i", listOf(2))
        assertEquals(7, counter.count)
    }

    @Test
    fun answersPropertiesAndIntrospection() {
        app.export("/counter", Counter())
        val all =
            other.call(
                app.uniqueName,
                "/counter",
                DBusConnection.PROPERTIES_INTERFACE,
                "GetAll",
                "s",
                listOf("com.klaver.notes.Test"),
            )
        assertEquals(mapOf("Count" to variantOf(0), "Name" to variantOf("counter")), all.single())
        val one =
            other.call(
                app.uniqueName,
                "/counter",
                DBusConnection.PROPERTIES_INTERFACE,
                "Get",
                "ss",
                listOf("com.klaver.notes.Test", "Name"),
            )
        assertEquals(variantOf("counter"), one.single())
        val xml =
            other
                .call(
                    app.uniqueName,
                    "/counter",
                    DBusConnection.INTROSPECTABLE_INTERFACE,
                    "Introspect",
                )
                .single() as String
        assertTrue(xml, "<method name=\"Add\">" in xml)
        assertTrue(xml, "<property name=\"Count\" type=\"i\" access=\"read\"/>" in xml)
        assertTrue(xml, "<signal name=\"Changed\">" in xml)
    }

    @Test
    fun errorsComeBackAsErrors() {
        app.export("/counter", Counter())
        val refused =
            assertThrows(DBusException::class.java) {
                other.call(app.uniqueName, "/counter", "com.klaver.notes.Test", "Fail")
            }
        assertEquals("com.klaver.Error", refused.errorName)
        val unknownMethod =
            assertThrows(DBusException::class.java) {
                other.call(app.uniqueName, "/counter", "com.klaver.notes.Test", "Nope")
            }
        assertEquals(DBusInterfaceObject.UNKNOWN_METHOD, unknownMethod.errorName)
        val wrongArguments =
            assertThrows(DBusException::class.java) {
                other.call(
                    app.uniqueName,
                    "/counter",
                    "com.klaver.notes.Test",
                    "Add",
                    "s",
                    listOf("x"),
                )
            }
        assertEquals(DBusInterfaceObject.INVALID_ARGS, wrongArguments.errorName)
        val noObject =
            assertThrows(DBusException::class.java) {
                other.call(
                    app.uniqueName,
                    "/nothing",
                    "com.klaver.notes.Test",
                    "Add",
                    "i",
                    listOf(1),
                )
            }
        assertEquals("org.freedesktop.DBus.Error.UnknownObject", noObject.errorName)
    }

    @Test
    fun deliversTheSignalsAskedFor() {
        val received = CopyOnWriteArrayList<Any>()
        other.onSignal(
            "type='signal',interface='com.klaver.notes.Test'",
            "com.klaver.notes.Test",
            "Changed",
        ) {
            received += it.arguments.single()
        }
        app.emitSignal("/counter", "com.klaver.notes.Test", "Other", "i", listOf(0))
        app.emitSignal("/counter", "com.klaver.notes.Test", "Changed", "i", listOf(3))
        eventually { received.isNotEmpty() }
        assertEquals(listOf<Any>(3), received)
    }

    @Test
    fun aHandlerMayCallTheBusItself() {
        // The object asks the bus who owns a name while it answers: no deadlock
        app.export(
            "/asker",
            object : DBusInterfaceObject("com.klaver.notes.Test") {
                override val methods =
                    mapOf(
                        "Ask" to
                            Method("", "b") { listOf(app.nameHasOwner("org.freedesktop.DBus")) }
                    )

                override fun properties() = emptyMap<String, Variant>()
            },
        )
        assertEquals(
            listOf(true),
            other.call(app.uniqueName, "/asker", "com.klaver.notes.Test", "Ask"),
        )
    }

    @Test
    fun aClosedConnectionSaysSo() {
        var closed = false
        app.onClosed = { closed = true }
        app.close()
        assertTrue(closed)
        assertFalse(app.isOpen)
        assertThrows(java.io.IOException::class.java) { app.nameHasOwner("org.freedesktop.DBus") }
    }
}
