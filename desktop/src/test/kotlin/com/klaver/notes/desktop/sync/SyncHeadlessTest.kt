package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.EXIT_ALREADY_RUNNING
import com.klaver.notes.desktop.EXIT_NOT_RUNNING
import com.klaver.notes.desktop.LOG_FILE
import com.klaver.notes.shared.transport.DeviceIdentity
import com.klaver.notes.shared.transport.DeviceKind
import com.klaver.notes.shared.transport.Frame
import com.klaver.notes.shared.transport.LocalDevice
import com.klaver.notes.shared.transport.MemoryPairedDeviceStore
import com.klaver.notes.shared.transport.PairingSession
import com.klaver.notes.shared.transport.Refusal
import com.klaver.notes.shared.transport.RefusedException
import com.klaver.notes.shared.transport.SelfSignedCertificate
import com.klaver.notes.shared.transport.SyncClient
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app without a window, in another process, as a script drives it: a phone (played by
 * [SyncClient]) is paired with it, exchanges a message, and is forgotten; everything on the app is
 * done with `--control` commands.
 */
class SyncHeadlessTest {
    private val dataDir: File = Files.createTempDirectory("notes-sync-headless").toFile()
    private val processes = ArrayList<Process>()

    @After
    fun cleanUp() {
        processes.forEach { it.destroyForcibly().waitFor() }
        check(dataDir.deleteRecursively())
    }

    private fun launch(vararg args: String, output: String = "stdout.txt"): Process {
        val java = File(System.getProperty("java.home"), "bin/java").path
        return ProcessBuilder(
                java,
                "-cp",
                System.getProperty("java.class.path"),
                "com.klaver.notes.desktop.MainKt",
                "--data-dir",
                dataDir.path,
                *args,
            )
            .redirectErrorStream(true)
            .redirectOutput(File(dataDir, output))
            .start()
            .also { processes += it }
    }

    /** Runs a `--control` command as a script would: its output and its exit code. */
    private fun control(command: String): Pair<Int, String> {
        val process = launch("--control", command, output = "control.txt")
        assertTrue("command too long", process.waitFor(30, TimeUnit.SECONDS))
        return process.exitValue() to File(dataDir, "control.txt").readText().trim()
    }

    private fun ok(command: String): String {
        val (code, output) = control(command)
        assertEquals(output, 0, code)
        assertTrue(output, output.startsWith("ok"))
        return output.removePrefix("ok").trim()
    }

    @Test
    fun phoneIsPairedExchangesAMessageAndIsForgotten() {
        assertEquals(EXIT_NOT_RUNNING, control("status").first)

        val app = launch("--headless", "--sync-port", "0", "--no-discovery")
        val log = File(dataDir, LOG_FILE)
        waitUntil(30_000) { log.exists() && "Démarré sans fenêtre" in log.readText() }
        val status = Json.parseToJsonElement(ok("status")).jsonObject
        val port = status.getValue("port").jsonPrimitive.int
        assertTrue(port > 0)
        val address = InetSocketAddress(InetAddress.getLoopbackAddress(), port)

        // The same data folder can't be used by two apps
        val second =
            launch("--headless", "--sync-port", "0", "--no-discovery", output = "second.txt")
        assertTrue(second.waitFor(30, TimeUnit.SECONDS))
        assertEquals(EXIT_ALREADY_RUNNING, second.exitValue())

        val phoneDevices = MemoryPairedDeviceStore()
        val phone = SyncClient(newPhone("Pixel 7"), phoneDevices)
        assertEquals(
            Refusal.PAIRING_CLOSED,
            assertThrows(RefusedException::class.java) { phone.pair(address) }.refusal,
        )
        ok("pairing open")
        val session = phone.pair(address)
        session.accept()
        assertEquals(1, control("pairing accept 1234567").first)
        ok("pairing accept ${session.code}")
        assertEquals(PairingSession.Result.PAIRED, session.await())
        ok("pairing close")
        val computer = phoneDevices.all().single()
        assertEquals(status.getValue("id").jsonPrimitive.content, computer.id)

        val connection = phone.connect(computer)
        connection.sendText("bonjour du téléphone")
        assertEquals(Frame.Text("echo:bonjour du téléphone"), connection.receive())
        val devices = Json.parseToJsonElement(ok("status")).jsonObject.getValue("devices").jsonArray
        val paired = devices.single().jsonObject
        assertEquals("Pixel 7", paired.getValue("name").jsonPrimitive.content)
        assertEquals("true", paired.getValue("connected").jsonPrimitive.content)
        val phoneId = paired.getValue("id").jsonPrimitive.content
        ok("send $phoneId bonjour du PC")
        assertEquals(Frame.Text("bonjour du PC"), connection.receive())
        assertEquals("[\"bonjour du téléphone\"]", ok("received"))

        // An unknown device is refused
        val stranger = SyncClient(newPhone("Stranger"), MemoryPairedDeviceStore())
        assertEquals(
            Refusal.UNPAIRED,
            assertThrows(RefusedException::class.java) { stranger.connect(computer) }.refusal,
        )

        // A forgotten device loses its channel and can't open another one
        ok("forget $phoneId")
        assertNull(connection.receive())
        assertEquals(
            Refusal.UNPAIRED,
            assertThrows(RefusedException::class.java) { phone.connect(computer) }.refusal,
        )

        app.destroy() // SIGTERM
        assertTrue("arrêt trop long", app.waitFor(10, TimeUnit.SECONDS))
        assertEquals(0, app.exitValue())
        val text = log.readText()
        for (line in
            listOf(
                "Synchro : écoute sur le port $port",
                "Demande d'appairage de « Pixel 7 »",
                "Canal ouvert avec « Pixel 7 »",
                "Trame de texte reçue de « Pixel 7 » : 20 caractères",
                "Appareil refusé (UNPAIRED) : « Stranger »",
                "Appareil oublié : « Pixel 7 »",
            )) {
            assertTrue("$line\n$text", line in text)
        }
        // What the devices say to each other is never in the log
        assertTrue("bonjour" !in text)
        assertEquals(EXIT_NOT_RUNNING, control("status").first)
    }

    private fun newPhone(name: String): LocalDevice {
        val keyPair = SelfSignedCertificate.generateKeyPair()
        val identity =
            DeviceIdentity(keyPair.private, SelfSignedCertificate.generate(keyPair, "Notes test"))
        return LocalDevice(identity, name, DeviceKind.PHONE)
    }
}
