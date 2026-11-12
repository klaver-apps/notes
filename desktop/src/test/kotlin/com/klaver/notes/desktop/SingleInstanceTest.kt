package com.klaver.notes.desktop

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One app a data folder (sous-étape 16): a second launch hands over to the first one by its channel
 * of commands, and stops. With the app without window of the tests, a launch that asks for a window
 * is refused (code 4), one that asks for nothing (`--background`) stops at once (code 0). No window
 * is opened: the second launch never gets to the display.
 */
class SingleInstanceTest {
    private val dataDir: File = Files.createTempDirectory("notes-single-instance").toFile()
    private val java = File(System.getProperty("java.home"), "bin/java").path

    @After fun cleanUp() = check(dataDir.deleteRecursively())

    private fun launch(vararg args: String, output: String): Process =
        ProcessBuilder(
                listOf(java, "-cp", System.getProperty("java.class.path"), MAIN) +
                    listOf("--data-dir", dataDir.path) +
                    args
            )
            .redirectErrorStream(true)
            .redirectOutput(File(dataDir, output))
            .start()

    private fun Process.exitCode(): Int {
        assertTrue("trop long", waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        return exitValue()
    }

    @Test
    fun aSecondLaunchHandsOverToTheFirst() {
        val first = launch("--headless", "--no-sync", output = "first.txt")
        try {
            val log = File(dataDir, LOG_FILE)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
            while (!(log.exists() && "Démarré sans fenêtre" in log.readText())) {
                check(System.nanoTime() < deadline) { File(dataDir, "first.txt").readText() }
                Thread.sleep(POLL_MILLIS)
            }

            // Started with the session while the app runs: nothing to do
            val background = launch("--background", output = "background.txt")
            assertEquals(0, background.exitCode())
            assertTrue("déjà lancée" in File(dataDir, "background.txt").readText())

            // A window asked of an app without window
            val window = launch(output = "window.txt")
            assertEquals(EXIT_ALREADY_RUNNING, window.exitCode())
            val said = File(dataDir, "window.txt").readText()
            assertTrue(said, "sans fenêtre" in said)

            // The commands of the window
            val status = launch("--control", "window status", output = "status.txt")
            assertEquals(0, status.exitCode())
            assertTrue(
                File(dataDir, "status.txt").readText(),
                "\"headless\":true" in File(dataDir, "status.txt").readText(),
            )
            // Quit, as from the system tray
            assertEquals(0, launch("--control", "quit", output = "quit.txt").exitCode())
            assertEquals(0, first.exitCode())
            assertTrue("Arrêt de $APP_NAME" in log.readText())
        } finally {
            first.destroyForcibly()
        }
    }

    private companion object {
        const val MAIN = "com.klaver.notes.desktop.MainKt"
        const val TIMEOUT_SECONDS = 30L
        const val POLL_MILLIS = 100L
    }
}
