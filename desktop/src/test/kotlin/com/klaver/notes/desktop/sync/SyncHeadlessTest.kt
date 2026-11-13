package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.EXIT_ALREADY_RUNNING
import com.klaver.notes.desktop.EXIT_NOT_RUNNING
import com.klaver.notes.desktop.LOG_FILE
import com.klaver.notes.desktop.data.containsPlainText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.SyncEnd
import com.klaver.notes.shared.sync.engine.SyncRunner
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.shared.transport.DeviceIdentity
import com.klaver.notes.shared.transport.DeviceKind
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
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app without a window, in another process, as a script drives it: a phone (played by
 * [SyncClient] and a device in memory) is paired with it, synchronises its notes with it, and is
 * forgotten; everything on the app is done with `--control` commands.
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
    fun phoneIsPairedSynchronisesAndIsForgotten() {
        assertEquals(EXIT_NOT_RUNNING, control("status").first)

        val app = launch("--headless", "--sync-port", "0", "--no-discovery", "--trial")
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
        val phoneDevice = newPhone("Pixel 7")
        val phone = SyncClient(phoneDevice, phoneDevices)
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

        // The phone synchronises: its note goes to the app, the one made on the app comes back
        val phoneStore = MemorySyncStore("phone-database", ::sha256)
        phoneStore.put("phonenote0000000000000000000001", Note(title = "Écrit sur le téléphone"))
        val computerNote = ok("""note create {"title":"Écrit sur le PC","body":"bonjour du PC"}""")
        val connection = phone.connect(computer)
        val runner =
            SyncRunner(
                connection,
                SyncSession(phoneStore, phoneDevice.id, computer.id, System::currentTimeMillis),
            )
        val ended = LinkedBlockingQueue<SyncEnd>()
        thread(isDaemon = true) { ended += runner.run() }
        assertTrue(runner.awaitSettled(30_000))
        ok("sync wait 30000")
        assertEquals("bonjour du PC", phoneStore.note(computerNote)?.body)
        assertTrue("Écrit sur le téléphone" in ok("note get phonenote0000000000000000000001"))
        // A change made on the app while the phone is connected reaches it at once
        ok("""note update $computerNote {"title":"Écrit sur le PC","body":"modifié sur le PC"}""")
        waitUntil { phoneStore.note(computerNote)?.body == "modifié sur le PC" }
        val devices = Json.parseToJsonElement(ok("status")).jsonObject.getValue("devices").jsonArray
        val paired = devices.single().jsonObject
        assertEquals("Pixel 7", paired.getValue("name").jsonPrimitive.content)
        assertEquals("true", paired.getValue("connected").jsonPrimitive.content)
        assertTrue(paired.getValue("lastSync").jsonPrimitive.long > 0)
        val phoneId = paired.getValue("id").jsonPrimitive.content

        // An unknown device is refused
        val stranger = SyncClient(newPhone("Stranger"), MemoryPairedDeviceStore())
        assertEquals(
            Refusal.UNPAIRED,
            assertThrows(RefusedException::class.java) { stranger.connect(computer) }.refusal,
        )

        // A forgotten device loses its channel and can't open another one
        ok("forget $phoneId")
        ended.poll(10, TimeUnit.SECONDS) ?: error("The session of the phone goes on")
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
                "Synchronisation à jour avec l'appareil $phoneId",
                "Appareil refusé (UNPAIRED) : « Stranger »",
                "Appareil oublié : « Pixel 7 »",
            )) {
            assertTrue("$line\n$text", line in text)
        }
        // What the devices say to each other is never in the log, nor anywhere in clear
        assertTrue("bonjour" !in text)
        assertTrue("téléphone" !in text)
        assertFalse(containsPlainText(dataDir, "Écrit sur le"))
        assertEquals(EXIT_NOT_RUNNING, control("status").first)
    }

    private fun newPhone(name: String): LocalDevice {
        val keyPair = SelfSignedCertificate.generateKeyPair()
        val identity =
            DeviceIdentity(keyPair.private, SelfSignedCertificate.generate(keyPair, "Notes test"))
        return LocalDevice(identity, name, DeviceKind.PHONE)
    }
}

internal fun sha256(content: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
