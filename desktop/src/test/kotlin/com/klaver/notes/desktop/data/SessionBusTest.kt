package com.klaver.notes.desktop.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.Base64
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The session bus and the wallet of the desktop, with a bus of the test (never the real wallet).
 */
class SessionBusTest {
    private val dir: File = Files.createTempDirectory("notes-bus-test").toFile()
    private val bus = FakeSessionBus(dir)
    private val secret = ByteArray(32) { (it + 1).toByte() }

    @After
    fun cleanUp() {
        bus.close()
        check(dir.deleteRecursively())
    }

    private fun store(entry: String = "master-key-1") =
        KWalletSecretStore(entry = entry, connect = bus::connect)

    @Test
    fun aCallIsWrittenAsTheSpecificationSays() {
        bus.connect().use { connection ->
            assertEquals("1234", bus.uidSeen)
            val handle =
                connection.call(
                    "org.kde.kwalletd6",
                    "/modules/kwalletd6",
                    "org.kde.KWallet",
                    "open",
                    "sxs",
                    listOf("kdewallet", 0L, "Notes"),
                )
            assertEquals(listOf<Any>(FakeSessionBus.HANDLE), handle)
        }

        // The second message of the connection (after Hello), byte for byte
        val expected = ByteArrayOutputStream()
        fun pad(alignment: Int) {
            while (expected.size() % alignment != 0) expected.write(0)
        }
        fun uint32(value: Int) {
            pad(4)
            expected.write(
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
            )
        }
        fun string(value: String) {
            uint32(value.length)
            expected.write(value.toByteArray())
            expected.write(0)
        }
        fun field(code: Int, type: Char, value: String) {
            pad(8)
            expected.write(byteArrayOf(code.toByte(), 1, type.code.toByte(), 0))
            string(value)
        }
        expected.write(byteArrayOf('l'.code.toByte(), 1, 0, 1))
        uint32(14 + 2 + 8 + 10) // body: a string of 9, padding, 8 bytes, a string of 5
        uint32(2) // serial
        // Each field: 4 bytes of code and type, then its value; padded to 8 before the next one
        val fieldsLength = (8 + 18 + 1) + 5 + (8 + 15 + 1) + (8 + 4 + 1) + 3 + (8 + 17 + 1) + 6 + 9
        uint32(fieldsLength)
        field(1, 'o', "/modules/kwalletd6")
        field(2, 's', "org.kde.KWallet")
        field(3, 's', "open")
        field(6, 's', "org.kde.kwalletd6")
        pad(8)
        expected.write(
            byteArrayOf(
                8,
                1,
                'g'.code.toByte(),
                0,
                3,
                's'.code.toByte(),
                'x'.code.toByte(),
                's'.code.toByte(),
                0,
            )
        )
        assertEquals(16 + fieldsLength, expected.size())
        pad(8)
        string("kdewallet")
        pad(8)
        expected.write(ByteArray(8))
        string("Notes")

        assertArrayEquals(expected.toByteArray(), bus.messages[1])
    }

    @Test
    fun errorsOfAServiceAndABusThatIsNotThere() {
        bus.connect().use { connection ->
            val failure =
                assertThrows(BusCallException::class.java) {
                    connection.call("org.example.Missing", "/", "org.example", "Anything")
                }
            assertEquals("org.freedesktop.DBus.Error.ServiceUnknown", failure.errorName)
            // The connection still works after an error
            assertEquals(
                listOf<Any>(true),
                connection.call(
                    "org.kde.kwalletd6",
                    "/modules/kwalletd6",
                    "org.kde.KWallet",
                    "isEnabled",
                ),
            )
        }
        assertThrows(IOException::class.java) {
            SessionBus.connect(File(dir, "missing").toPath(), uid = 1)
        }
        assertThrows(IOException::class.java) { SessionBus.connect(socket = null, uid = 1) }
    }

    @Test
    fun anAnswerThatDoesNotComeInTimeIsAFailure() {
        bus.openDelayMillis = 2_000
        bus.connect().use { connection ->
            assertThrows(IOException::class.java) {
                connection.call(
                    "org.kde.kwalletd6",
                    "/modules/kwalletd6",
                    "org.kde.KWallet",
                    "open",
                    "sxs",
                    listOf("kdewallet", 0L, "Notes"),
                    timeoutMillis = 100,
                )
            }
        }
    }

    @Test
    fun theSocketOfTheSessionIsFoundInTheEnvironment() {
        val socket = bus.socket.toString()
        assertEquals(
            bus.socket,
            SessionBus.socketPath(mapOf("DBUS_SESSION_BUS_ADDRESS" to "unix:path=$socket")),
        )
        assertEquals(
            bus.socket,
            SessionBus.socketPath(
                mapOf(
                    "DBUS_SESSION_BUS_ADDRESS" to
                        "tcp:host=localhost,port=1;unix:guid=1,path=$socket"
                )
            ),
        )
        assertEquals(bus.socket, SessionBus.socketPath(mapOf("XDG_RUNTIME_DIR" to dir.path)))
        // An escaped path, with a "+" that is a "+"
        val odd = File(dir, "a b+c").apply { mkdirs() }
        File(odd, "bus").writeText("")
        assertEquals(
            File(odd, "bus").toPath(),
            SessionBus.socketPath(
                mapOf("DBUS_SESSION_BUS_ADDRESS" to "unix:path=${dir.path}/a%20b+c/bus")
            ),
        )
        assertNull(SessionBus.socketPath(emptyMap()))
        assertNull(
            SessionBus.socketPath(mapOf("DBUS_SESSION_BUS_ADDRESS" to "unix:abstract=/tmp/dbus-x"))
        )
        assertNull(SessionBus.socketPath(mapOf("XDG_RUNTIME_DIR" to File(dir, "nowhere").path)))
    }

    @Test
    fun aSecretIsKeptInTheWalletAndReadAgain() {
        assertTrue(KWalletSecretStore.isAvailable(bus::connect))
        assertNull(store().read())

        store().write(secret)

        assertEquals(
            mapOf("master-key-1" to Base64.getEncoder().encodeToString(secret)),
            bus.wallet["Notes"],
        )
        assertArrayEquals(secret, store().read())
        assertNull(store("master-key-2").read())
        // The wallet was asked to write itself to the disk
        assertTrue(bus.calls.any { it.member == "sync" })
        // Nothing of the secret ever was an argument of anything else than the writing
        val encoded = Base64.getEncoder().encodeToString(secret)
        assertEquals(
            listOf("writePassword"),
            bus.calls.filter { encoded in it.arguments }.map { it.member },
        )

        // Written over, then forgotten
        val other = ByteArray(32) { 9 }
        store().write(other)
        assertArrayEquals(other, store().read())
        store().delete()
        assertNull(store().read())
        store().delete()
    }

    @Test
    fun aWalletThatIsNotThereOrDoesNotOpenIsAFailureNotAnEmptyWallet() {
        store().write(secret)

        bus.walletOpens = false
        assertThrows(IOException::class.java) { store().read() }
        assertThrows(IOException::class.java) { store().write(secret) }
        // Asking whether there is a wallet opens nothing
        assertTrue(KWalletSecretStore.isAvailable(bus::connect))
        bus.walletOpens = true

        bus.walletEnabled = false
        assertFalse(KWalletSecretStore.isAvailable(bus::connect))
        assertThrows(IOException::class.java) { store().read() }
        bus.walletEnabled = true

        bus.writeResult = -1
        assertThrows(IOException::class.java) { store("master-key-3").write(secret) }
        bus.writeResult = 0

        bus.wallet["Notes"]!!["master-key-1"] = "not base64 !"
        assertThrows(IOException::class.java) { store().read() }

        bus.walletService = "org.example.nothing"
        assertFalse(KWalletSecretStore.isAvailable(bus::connect))
        assertThrows(IOException::class.java) { store().read() }
        assertFalse(KWalletSecretStore.isAvailable { throw IOException("no bus") })
    }

    @Test
    fun theWalletOfPlasma5IsUsedWhenItIsTheOneThere() {
        bus.walletService = "org.kde.kwalletd5"
        store().write(secret)
        assertArrayEquals(secret, store().read())
        assertTrue(
            bus.calls.any {
                it.destination == "org.kde.kwalletd5" && it.path == "/modules/kwalletd5"
            }
        )
    }

    @Test
    fun theOpeningOfTheWalletIsWaitedFor() {
        // The user takes a moment to type the password of the wallet
        bus.openDelayMillis = 1_500
        store().write(secret)
        assertArrayEquals(secret, store().read())
    }

    /**
     * The same code against the bus of the session, when there is one: only questions to the bus
     * itself (its identity, its own name), nothing of the user and never the wallet.
     */
    @Test
    fun theRealSessionBusUnderstandsTheMessages() {
        val socket = SessionBus.socketPath()
        assumeTrue("no session bus", socket != null)
        val connection =
            try {
                SessionBus.connect(socket)
            } catch (e: IOException) {
                assumeTrue("session bus not reachable: ${e.message}", false)
                return
            }
        connection.use {
            val bus = "org.freedesktop.DBus"
            val id = it.call(bus, "/org/freedesktop/DBus", bus, "GetId").single() as String
            assertTrue(id, id.matches(Regex("[0-9a-f]{32}")))
            assertEquals(
                listOf<Any>(true),
                it.call(bus, "/org/freedesktop/DBus", bus, "NameHasOwner", "s", listOf(bus)),
            )
            assertEquals(
                listOf<Any>(false),
                it.call(
                    bus,
                    "/org/freedesktop/DBus",
                    bus,
                    "NameHasOwner",
                    "s",
                    listOf("com.klaver.notes.Nobody"),
                ),
            )
            val failure =
                assertThrows(BusCallException::class.java) {
                    it.call(
                        bus,
                        "/org/freedesktop/DBus",
                        bus,
                        "GetNameOwner",
                        "s",
                        listOf("com.klaver.notes.Nobody"),
                    )
                }
            assertEquals("org.freedesktop.DBus.Error.NameHasNoOwner", failure.errorName)
            // An unsigned integer in the answer: the uid of the bus itself, ours
            val uid =
                it.call(
                        bus,
                        "/org/freedesktop/DBus",
                        bus,
                        "GetConnectionUnixUser",
                        "s",
                        listOf(bus),
                    )
                    .single()
            assertEquals(
                (Files.getAttribute(File("/proc/self").toPath(), "unix:uid") as Int).toLong(),
                uid,
            )
        }
    }
}
