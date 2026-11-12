package com.klaver.notes.desktop.integration.dbus

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue

/**
 * A D-Bus bus of its own for a test (`dbus-daemon` on a socket of a temporary folder): never the
 * session bus of the user, whose desktop would show the icons of the tests. It starts no service by
 * D-Bus activation (unlike a session bus, whose services of the system would be launched for a name
 * no one owns: the notifications of Plasma, sous-étape 17).
 */
class TestBus : AutoCloseable {
    private val dir: Path = Files.createTempDirectory("notes-dbus-test")
    val socket: Path = dir.resolve("bus")
    private val process: Process

    init {
        assumeTrue("dbus-daemon absent", File(DAEMON).canExecute())
        val config = dir.resolve("bus.conf")
        Files.writeString(config, CONFIG)
        process =
            ProcessBuilder(
                    DAEMON,
                    "--config-file=$config",
                    "--nofork",
                    "--nopidfile",
                    "--address=unix:path=$socket",
                    "--print-address",
                )
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        // The address is printed once the bus listens
        val address = process.inputStream.bufferedReader().readLine()
        check(address != null && Files.exists(socket)) { "dbus-daemon didn't start" }
    }

    fun connect(): DBusConnection = DBusConnection.connect(socket)

    override fun close() {
        process.destroy()
        process.waitFor(STOP_SECONDS, TimeUnit.SECONDS)
        dir.toFile().deleteRecursively()
    }

    private companion object {
        const val DAEMON = "/usr/bin/dbus-daemon"

        /** A session bus without the service folders of the system (no activation). */
        val CONFIG =
            """
            <!DOCTYPE busconfig PUBLIC "-//freedesktop//DTD D-Bus Bus Configuration 1.0//EN"
             "http://www.freedesktop.org/standards/dbus/1.0/busconfig.dtd">
            <busconfig>
              <type>session</type>
              <listen>unix:tmpdir=/tmp</listen>
              <policy context="default">
                <allow send_destination="*" eavesdrop="true"/>
                <allow eavesdrop="true"/>
                <allow own="*"/>
              </policy>
            </busconfig>
            """
                .trimIndent()
        const val STOP_SECONDS = 5L
    }
}

/** Waits until [condition] holds (at most [timeoutMillis]). */
fun eventually(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
    while (!condition()) {
        check(System.nanoTime() < deadline) { "condition never met" }
        Thread.sleep(20)
    }
}
