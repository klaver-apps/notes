package com.klaver.notes.desktop.integration.dbus

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The wire format of D-Bus: types, values written then read, messages. */
class DBusWireTest {
    @Test
    fun splitsSignatures() {
        assertEquals(listOf("s", "a{sv}", "(ii)", "ay"), DBusTypes.split("sa{sv}(ii)ay"))
        assertEquals(listOf("u", "(ia{sv}av)"), DBusTypes.split("u(ia{sv}av)"))
        assertEquals(listOf("a(iiay)"), DBusTypes.split("a(iiay)"))
        assertEquals(emptyList<String>(), DBusTypes.split(""))
        listOf("(", "a", "{sv}", "a{vs}", "()", "z").forEach { invalid ->
            assertThrows(invalid, IllegalArgumentException::class.java) { DBusTypes.split(invalid) }
        }
    }

    private fun roundTrip(signature: String, values: List<Any>): List<Any> {
        val writer = DBusWriter()
        writer.writeAll(signature, values)
        val buffer = ByteBuffer.wrap(writer.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        val reader = DBusReader(buffer)
        val read = reader.readAll(signature)
        assertEquals("everything read", false, reader.hasRemaining)
        return read
    }

    @Test
    fun basicValuesComeBackTheSame() {
        val values =
            listOf(
                7.toByte(),
                true,
                (-3).toShort(),
                65_000.toUShort(),
                -42,
                4_000_000_000u,
                -1L shl 40,
                ULong.MAX_VALUE,
                3.25,
                "Notes · é",
                ObjectPath("/StatusNotifierItem"),
                Signature("a{sv}"),
            )
        assertEquals(values, roundTrip("ybnqiuxtdsog", values))
    }

    @Test
    fun containersComeBackTheSame() {
        val menuNode =
            DBusStruct(
                0,
                mapOf("children-display" to variantOf("submenu")),
                listOf(
                    Variant(
                        "(ia{sv}av)",
                        DBusStruct(1, mapOf("label" to variantOf("Ouvrir")), emptyList<Any>()),
                    )
                ),
            )
        val read = roundTrip("u(ia{sv}av)", listOf(3u, menuNode))
        assertEquals(3u, read[0])
        assertEquals(menuNode, read[1])

        val properties =
            linkedMapOf("Id" to variantOf("com.klaver.notes"), "WindowId" to variantOf(0))
        assertEquals(listOf(properties), roundTrip("a{sv}", listOf(properties)))
        assertEquals(listOf(emptyList<Any>()), roundTrip("a(ii)", listOf(emptyList<Any>())))
    }

    @Test
    fun byteArraysKeepTheirBytes() {
        val pixels = ByteArray(16 * 16 * 4) { it.toByte() }
        val read = roundTrip("a(iiay)", listOf(listOf(DBusStruct(16, 16, pixels))))
        @Suppress("UNCHECKED_CAST") val icon = (read[0] as List<DBusStruct>).single()
        assertEquals(16, icon.values[0])
        assertArrayEquals(pixels, icon.values[2] as ByteArray)
    }

    @Test
    fun valuesOfTheWrongTypeAreRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            DBusWriter().writeAll("i", listOf("pas un nombre"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DBusWriter().writeAll("ss", listOf("un seul"))
        }
        assertThrows(IllegalArgumentException::class.java) { ObjectPath("pas/un/chemin") }
    }

    @Test
    fun messagesComeBackTheSame() {
        val message =
            DBusMessage(
                DBusMessageType.METHOD_CALL,
                serial = 12,
                path = "/MenuBar",
                interfaceName = "com.canonical.dbusmenu",
                member = "Event",
                destination = ":1.42",
                signature = "isvu",
                body = listOf(3, "clicked", variantOf(""), 0u),
            )
        val bytes = message.encode()
        val preamble = ByteBuffer.wrap(bytes.copyOf(DBusMessage.PREAMBLE_BYTES))
        assertEquals(bytes.size - DBusMessage.PREAMBLE_BYTES, DBusMessage.remainingLength(preamble))
        val read = DBusMessage.decode(bytes)
        assertEquals(DBusMessageType.METHOD_CALL, read.type)
        assertEquals(12, read.serial)
        assertEquals("/MenuBar", read.path)
        assertEquals("com.canonical.dbusmenu", read.interfaceName)
        assertEquals("Event", read.member)
        assertEquals(":1.42", read.destination)
        assertEquals("isvu", read.signature)
        assertEquals(message.body, read.body)
    }
}
