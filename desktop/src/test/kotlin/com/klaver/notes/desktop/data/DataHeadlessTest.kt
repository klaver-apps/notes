package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.EXIT_ALREADY_RUNNING
import com.klaver.notes.desktop.EXIT_DATA_UNAVAILABLE
import com.klaver.notes.desktop.LOG_FILE
import com.klaver.notes.desktop.sync.ControlSocket
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app itself, without a window and in another process, with its data: the database is made at
 * the first launch, found again at the next one, and never opened nor replaced without its key.
 */
class DataHeadlessTest {
    private val root: File = Files.createTempDirectory("notes-data-headless").toFile()
    private val dataDir = File(root, "data")
    private val processes = ArrayList<Process>()
    private var bus: FakeSessionBus? = null

    @After
    fun cleanUp() {
        processes.forEach { it.destroyForcibly().waitFor() }
        bus?.close()
        check(root.deleteRecursively())
    }

    /** The app is never given the session bus of the user: the one of the test, or none. */
    private fun launch(vararg args: String): Process {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val builder =
            ProcessBuilder(
                    java,
                    "-cp",
                    System.getProperty("java.class.path"),
                    "com.klaver.notes.desktop.MainKt",
                    "--headless",
                    "--data-dir",
                    dataDir.path,
                    "--sync-port",
                    "0",
                    "--no-discovery",
                    // A folder of a trial: --sample-data and "data dump" are taken there
                    "--trial",
                    *args,
                )
                .redirectErrorStream(true)
                .redirectOutput(File(root, "stdout.txt"))
        val socket = bus?.socket ?: File(root, "no-bus").toPath()
        builder.environment()["DBUS_SESSION_BUS_ADDRESS"] = "unix:path=$socket"
        builder.environment()["XDG_RUNTIME_DIR"] = File(root, "runtime").apply { mkdirs() }.path
        builder.environment().remove("NOTES_KEY_STORE")
        return builder.start().also { processes += it }
    }

    private val log: String
        get() = File(dataDir, LOG_FILE).takeIf { it.isFile }?.readText().orEmpty()

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "$what: " + File(root, "stdout.txt").readText() }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun started(vararg args: String): Process {
        val before = log.length
        val process = launch(*args)
        waitUntil("start") { "Démarré sans fenêtre" in log.drop(before) || !process.isAlive }
        assertTrue(File(root, "stdout.txt").readText(), process.isAlive)
        return process
    }

    private fun stop(process: Process) {
        process.destroy()
        assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        assertEquals(0, process.exitValue())
    }

    private fun exitCode(vararg args: String): Int {
        val process = launch(*args)
        assertTrue(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        return process.exitValue()
    }

    private fun control(command: String): JsonObject {
        val answer = ControlSocket.send(dataDir, command)
        assertTrue(answer, answer.startsWith("ok\n"))
        return Json.parseToJsonElement(answer.removePrefix("ok\n")).jsonObject
    }

    @Test
    fun theDatabaseIsMadeFilledFoundAgainAndNeverReadWithoutItsKey() {
        // First launch: key in a file (a data folder of a trial), empty database, set of trial
        var app = started("--sample-data")
        var status = control("data status")
        assertEquals(23, status.getValue("notes").jsonPrimitive.int)
        assertEquals(6, status.getValue("labels").jsonPrimitive.int)
        assertEquals(19, status.getValue("attachments").jsonPrimitive.int)
        assertEquals("FILE", status.getValue("key").jsonPrimitive.content)
        val databaseId = status.getValue("databaseId").jsonPrimitive.content
        val revision = status.getValue("revision").jsonPrimitive.long
        val dump = control("data dump")
        val titles =
            dump.getValue("notes").jsonArray.map {
                it.jsonObject.getValue("note").jsonObject["title"]?.jsonPrimitive?.content.orEmpty()
            }
        assertTrue("Codes de la maison" in titles)
        // The trace of the note deleted in the set of trial is gone: no device is paired, nobody
        // needs it (sous-étape 07)
        assertEquals(0, dump.getValue("deletedNotes").jsonArray.size)
        assertTrue("clé créée, gardée dans : fichier master.key" in log)
        assertTrue("Jeu de notes d'essai écrit : 23 notes" in log)

        // A second app on the same data folder is refused
        assertEquals(EXIT_ALREADY_RUNNING, exitCode())
        stop(app)

        // Nothing of the notes in clear in the data folder, the log included
        for (text in listOf("Codes de la maison", "Réunion d'équipe", "Lentilles", "Travail")) {
            assertFalse(text, containsPlainText(dataDir, text))
        }
        // The key of this computer for the synchronisation is closed by the key of the data
        val identity = File(dataDir, "sync/identity.p12")
        assertTrue(identity.isFile)
        assertTrue(
            runCatching {
                com.klaver.notes.shared.transport.Pkcs12IdentityStore(identity).loadOrCreate()
            }
                .exceptionOrNull() is IOException
        )

        // Second launch: the same database, nothing made again
        app = started("--sample-data")
        status = control("data status")
        assertEquals(23, status.getValue("notes").jsonPrimitive.int)
        assertEquals(databaseId, status.getValue("databaseId").jsonPrimitive.content)
        assertEquals(revision, status.getValue("revision").jsonPrimitive.long)
        assertTrue("--sample-data ignoré" in log)
        stop(app)
        assertFalse(File(dataDir, "notes.db-wal").exists())

        // The key is gone: the app says so, stops, and leaves the database as it is
        val database = File(dataDir, "notes.db").readBytes()
        val key = File(dataDir, "master.key")
        val savedKey = key.readBytes()
        key.delete()
        assertEquals(EXIT_DATA_UNAVAILABLE, exitCode())
        assertTrue("données inaccessibles" in log)
        assertFalse(key.exists())
        assertArrayEquals(database, File(dataDir, "notes.db").readBytes())

        key.writeBytes(savedKey)
        app = started()
        assertEquals(23, control("data status").getValue("notes").jsonPrimitive.int)
        stop(app)
    }

    @Test
    fun theKeyIsKeptInTheWalletOfTheDesktopWhenAsked() {
        val wallet = FakeSessionBus(root).also { bus = it }

        var app = started("--key-store", "wallet")
        assertEquals("WALLET", control("data status").getValue("key").jsonPrimitive.content)
        stop(app)

        assertTrue("gardée dans : portefeuille du bureau" in log)
        val entry = wallet.wallet.getValue("Notes").entries.single()
        assertTrue(entry.key.startsWith("master-key-"))
        assertFalse(File(dataDir, "master.key").exists())
        // The key is nowhere in the data folder
        assertFalse(containsPlainText(dataDir, entry.value))
        assertTrue(entry.key in File(dataDir, "key.json").readText())

        // Found again in the wallet, whatever is asked at the next launches
        app = started()
        assertEquals("WALLET", control("data status").getValue("key").jsonPrimitive.content)
        stop(app)

        // The wallet doesn't open (the user refuses, or it is gone): no data, and no other key
        val database = File(dataDir, "notes.db").readBytes()
        wallet.walletOpens = false
        assertEquals(EXIT_DATA_UNAVAILABLE, exitCode())
        wallet.walletOpens = true
        wallet.wallet.getValue("Notes").clear()
        assertEquals(EXIT_DATA_UNAVAILABLE, exitCode("--key-store", "file"))
        assertFalse(File(dataDir, "master.key").exists())
        assertArrayEquals(database, File(dataDir, "notes.db").readBytes())
    }

    @Test
    fun withoutAWalletTheWalletAskedForIsARefusalAndNothingIsMade() {
        // No session bus at all
        assertEquals(EXIT_DATA_UNAVAILABLE, exitCode("--key-store", "wallet"))
        assertFalse(File(dataDir, "notes.db").exists())
        assertFalse(File(dataDir, "master.key").exists())
        assertFalse(File(dataDir, "key.json").exists())
        // And by default the key goes to a file
        val app = started()
        assertEquals("FILE", control("data status").getValue("key").jsonPrimitive.content)
        stop(app)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 30L
        const val POLL_MILLIS = 100L
    }
}
