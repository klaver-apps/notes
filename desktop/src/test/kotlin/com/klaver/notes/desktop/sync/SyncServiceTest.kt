package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.shared.transport.DeviceIdentity
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.MemoryPairedDeviceStore
import com.klaver.notes.shared.transport.PairedDevice
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.RefusedException
import com.klaver.notes.shared.transport.SelfSignedCertificate
import com.klaver.notes.shared.transport.SyncClient
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The synchronisation of the app in this process, a phone played by [SyncClient]. */
class SyncServiceTest {
    /** A folder of a trial: the commands of the trials are taken there. */
    private val dataDir: File =
        Files.createTempDirectory("notes-sync-test").toFile().also {
            check(NotesStorage.markTrialDirectory(it))
        }
    private var service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
    private val control = ControlSocket(dataDir, service)
    private val phoneDevices = MemoryPairedDeviceStore()
    private val phone = SyncClient(newPhone("Pixel"), phoneDevices)

    @After
    fun cleanUp() {
        control.close()
        service.close()
        check(dataDir.deleteRecursively())
    }

    private val address: InetSocketAddress
        get() = InetSocketAddress(InetAddress.getLoopbackAddress(), service.state.value.port!!)

    private fun status(): JsonObject {
        val answer = control.execute("status")
        assertTrue(answer, answer.startsWith("ok\n"))
        return Json.parseToJsonElement(answer.removePrefix("ok\n")).jsonObject
    }

    private fun pair(): PairedDevice {
        assertEquals("ok", control.execute("pairing open"))
        val session = phone.pair(address)
        session.accept()
        // (the phone has its code a moment before the computer shows the request)
        waitUntil { service.state.value.pairing != null }
        assertEquals("ok", control.execute("pairing accept ${session.code}"))
        assertEquals(PairingSession.Result.PAIRED, session.await())
        waitUntil {
            service.state.value.devices.isNotEmpty() && service.state.value.pairing == null
        }
        assertEquals("ok", control.execute("pairing close"))
        return phoneDevices.all().single()
    }

    @Test
    fun startsListeningWithAnIdentityKeptInTheDataFolder() {
        service.start()
        val state = service.state.value
        assertNull(state.error)
        assertTrue(state.port!! > 0)
        assertFalse(state.discoverable)
        assertFalse(state.pairingOpen)
        assertTrue(state.deviceId.matches(Regex("[0-9a-f]{32}")))
        assertEquals(SyncService.localDeviceName(), state.deviceName)
        assertTrue(File(dataDir, "sync/identity.p12").isFile)

        // The same computer after a restart
        service.close()
        assertNull(service.state.value.port)
        service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
        service.start()
        assertEquals(state.deviceId, service.state.value.deviceId)
    }

    @Test
    fun pairingIsAnsweredByCommandsAndShownInTheState() {
        service.start()
        // Closed until the screen (or a command) opens it
        assertEquals(
            Refusal.PAIRING_CLOSED,
            assertThrows(RefusedException::class.java) { phone.pair(address) }.refusal,
        )
        assertEquals("ok", control.execute("pairing open"))
        assertTrue(status().getValue("pairingOpen").jsonPrimitive.boolean)
        assertEquals("error: no pairing", control.execute("pairing reject"))

        val session = phone.pair(address)
        waitUntil { service.state.value.pairing != null }
        val shown = service.state.value.pairing!!
        assertEquals("Pixel", shown.deviceName)
        assertEquals(session.code, shown.code)
        assertFalse(shown.waitingForPeer)
        assertEquals(
            session.code,
            status().getValue("pairing").jsonObject.getValue("code").jsonPrimitive.content,
        )

        // A wrong code accepts nothing
        val wrong = if (session.code == "000000") "000001" else "000000"
        assertEquals("error: no pairing with this code", control.execute("pairing accept $wrong"))
        assertEquals("ok", control.execute("pairing accept ${session.code}"))
        assertTrue(service.state.value.pairing!!.waitingForPeer)
        assertTrue(service.state.value.devices.isEmpty())
        session.accept()
        assertEquals(PairingSession.Result.PAIRED, session.await())
        waitUntil { service.state.value.lastPairing == PairingSession.Result.PAIRED }

        val state = service.state.value
        assertNull(state.pairing)
        val row = state.devices.single()
        assertEquals("Pixel", row.name)
        assertEquals(DeviceKind.PHONE, row.kind)
        assertFalse(row.connected)
        assertEquals(JsonNull, status().getValue("pairing"))
        assertEquals("PAIRED", status().getValue("lastPairing").jsonPrimitive.content)
        assertTrue(File(dataDir, "sync/devices.json").readText().contains(row.id))
    }

    @Test
    fun pairingRefusedByCommand() {
        service.start()
        control.execute("pairing open")
        val session = phone.pair(address)
        session.accept()
        waitUntil { service.state.value.pairing != null }
        assertEquals("ok", control.execute("pairing reject"))
        assertEquals(PairingSession.Result.REJECTED_THERE, session.await())
        waitUntil { service.state.value.lastPairing == PairingSession.Result.REJECTED_HERE }
        assertTrue(service.state.value.devices.isEmpty())
        assertTrue(phoneDevices.all().isEmpty())
    }

    @Test
    fun pairedPhoneIsShownConnected() {
        service.start()
        val computer = pair()
        val connection = phone.connect(computer)
        waitUntil { service.state.value.devices.single().connected }
        assertTrue(
            status()
                .getValue("devices")
                .jsonArray
                .single()
                .jsonObject
                .getValue("connected")
                .jsonPrimitive
                .boolean
        )

        connection.close()
        waitUntil { !service.state.value.devices.single().connected }
    }

    @Test
    fun unknownPhoneIsRefusedAndForgottenPhoneCannotComeBack() {
        service.start()
        val computer = pair()
        val stranger = SyncClient(newPhone("Stranger"), MemoryPairedDeviceStore())
        assertEquals(
            Refusal.UNPAIRED,
            assertThrows(RefusedException::class.java) { stranger.connect(computer) }.refusal,
        )

        val connection = phone.connect(computer)
        waitUntil { service.state.value.devices.single().connected }
        val id = service.state.value.devices.single().id
        assertEquals("error: unknown device", control.execute("forget ${"0".repeat(32)}"))
        assertEquals("ok", control.execute("forget $id"))
        assertNull(connection.receive())
        assertTrue(service.state.value.devices.isEmpty())
        assertEquals(
            Refusal.UNPAIRED,
            assertThrows(RefusedException::class.java) { phone.connect(computer) }.refusal,
        )
        // Still forgotten after a restart
        service.close()
        service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
        service.start()
        assertTrue(service.state.value.devices.isEmpty())
    }

    @Test
    fun pairedDevicesAreStillThereAfterARestart() {
        service.start()
        val computer = pair()
        service.close()
        service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
        service.start()
        assertEquals("Pixel", service.state.value.devices.single().name)
        phone.connect(computer, address).close()
    }

    /**
     * Review 24, anomaly 2 (corrected by the sous-étape 25): `sync/devices.json` can't be read when
     * the app starts. The computer used to take its paired phone for a stranger ("not paired": the
     * phone then removed the computer), and its screen said "No paired device".
     */
    @Test
    fun aListOfDevicesThatCanNotBeReadIsSaidAndNoPhoneIsToldItWasForgotten() {
        service.start()
        val computer = pair()
        service.close()
        val file = File(dataDir, "sync/devices.json")
        val rights = Files.getPosixFilePermissions(file.toPath())
        Files.setPosixFilePermissions(file.toPath(), emptySet())
        try {
            service = SyncService(dataDir, SyncOptions(port = 0, discovery = false))
            service.start()
            assertTrue(service.state.value.devicesUnreadable)
            assertEquals(
                Refusal.UNAVAILABLE,
                assertThrows(RefusedException::class.java) { phone.connect(computer, address) }
                    .refusal,
            )
        } finally {
            Files.setPosixFilePermissions(file.toPath(), rights)
        }
        // Readable again: the phone is known as before, and the screen shows it
        phone.connect(computer, address).use {
            waitUntil { service.state.value.devices.singleOrNull()?.connected == true }
        }
        assertFalse(service.state.value.devicesUnreadable)
    }

    @Test
    fun aPortAlreadyTakenIsToldNotThrown() {
        service.start()
        val port = service.state.value.port!!
        val secondDataDir = Files.createTempDirectory("notes-sync-test2").toFile()
        val second = SyncService(secondDataDir, SyncOptions(port, false))
        try {
            second.start()
            assertEquals(SyncError.PORT_UNAVAILABLE, second.state.value.error)
            assertNull(second.state.value.port)
            assertFalse(second.acceptPairing())
        } finally {
            second.close()
            check(secondDataDir.deleteRecursively())
        }
    }

    @Test
    fun commandsAreSentThroughTheSocketOfTheDataFolder() {
        service.start()
        assertThrows(java.io.IOException::class.java) { ControlSocket.send(dataDir, "status") }
        control.start()
        val answer = ControlSocket.send(dataDir, "status")
        assertTrue(answer, answer.startsWith("ok\n{"))
        assertEquals(
            service.state.value.port,
            Json.parseToJsonElement(answer.removePrefix("ok\n"))
                .jsonObject
                .getValue("port")
                .jsonPrimitive
                .int,
        )
        assertEquals("ok", ControlSocket.send(dataDir, "pairing open"))
        assertTrue(service.state.value.pairingOpen)
        assertTrue(ControlSocket.send(dataDir, "dance").startsWith("error: unknown command"))
        assertTrue(ControlSocket.send(dataDir, "pairing").startsWith("error: "))
        assertTrue(ControlSocket.send(dataDir, "forget").startsWith("error: "))
        // A second app on the same data folder is turned away
        val other = ControlSocket(dataDir, service)
        assertThrows(java.io.IOException::class.java) { other.start() }
        control.close()
        assertFalse(File(dataDir, "control.sock").exists())
    }

    @Test
    fun socketOfALongDataFolderGoesToTheRuntimeFolder() {
        val short = ControlSocket.socketPath(File("/tmp/notes"), emptyMap())
        assertEquals("/tmp/notes/control.sock", short.toString())
        val long = File("/tmp/" + "a".repeat(120))
        val path = ControlSocket.socketPath(long, mapOf("XDG_RUNTIME_DIR" to "/run/user/1000"))
        assertTrue(
            path.toString(),
            path.toString().matches(Regex("/run/user/1000/notes-desktop-[0-9a-f]{16}\\.sock")),
        )
        assertEquals(
            path,
            ControlSocket.socketPath(long, mapOf("XDG_RUNTIME_DIR" to "/run/user/1000")),
        )
        assertNotNull(ControlSocket.socketPath(long, emptyMap()))
    }

    private fun newPhone(name: String): LocalDevice {
        val keyPair = SelfSignedCertificate.generateKeyPair()
        val identity =
            DeviceIdentity(keyPair.private, SelfSignedCertificate.generate(keyPair, "Notes test"))
        return LocalDevice(identity, name, DeviceKind.PHONE)
    }
}

internal fun waitUntil(timeoutMillis: Long = 10_000, condition: () -> Boolean) {
    val deadline = System.nanoTime() + timeoutMillis * 1_000_000
    while (!condition()) {
        check(System.nanoTime() < deadline) { "Nothing happened in $timeoutMillis ms" }
        Thread.sleep(20)
    }
}
