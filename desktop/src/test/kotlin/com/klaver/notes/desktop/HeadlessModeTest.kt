package com.klaver.notes.desktop

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Launches the app without a window in another process, then stops it with SIGTERM. */
class HeadlessModeTest {
    private val dataDir: File = Files.createTempDirectory("notes-headless-test").toFile()

    @After fun cleanUp() = check(dataDir.deleteRecursively())

    @Test
    fun startsAndStopsCleanlyOnSigterm() {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val process =
            ProcessBuilder(
                    java,
                    "-cp",
                    System.getProperty("java.class.path"),
                    "com.klaver.notes.desktop.MainKt",
                    "--headless",
                    "--data-dir",
                    dataDir.path,
                    // The synchronisation has its own tests (SyncHeadlessTest)
                    "--no-sync",
                )
                .redirectErrorStream(true)
                .redirectOutput(File(dataDir, "stdout.txt"))
                .start()
        val log = File(dataDir, LOG_FILE)
        try {
            waitUntil { log.exists() && "Démarré sans fenêtre" in log.readText() }
            process.destroy() // SIGTERM
            assertTrue("arrêt trop long", process.waitFor(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertEquals(0, process.exitValue())
            val text = log.readText()
            assertTrue(text, "Signal SIGTERM reçu" in text)
            assertTrue(text, "Arrêt de $APP_NAME" in text)
        } finally {
            process.destroyForcibly()
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT_SECONDS)
        while (!condition()) {
            check(System.nanoTime() < deadline) {
                "démarrage trop long : " + File(dataDir, "stdout.txt").readText()
            }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private companion object {
        const val START_TIMEOUT_SECONDS = 30L
        const val STOP_TIMEOUT_SECONDS = 10L
        const val POLL_MILLIS = 100L
    }
}
