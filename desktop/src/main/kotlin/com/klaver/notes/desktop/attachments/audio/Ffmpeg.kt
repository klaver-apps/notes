package com.klaver.notes.desktop.attachments.audio

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * The program `ffmpeg` of the system, which encodes the recordings in the format of the Android app
 * (AAC in an MPEG-4 file, `.m4a`) and decodes the recordings for playing: Java knows neither.
 * Without it, the app records in WAV (which Android plays too) and plays only WAV.
 */
class Ffmpeg(val executable: File) {

    /** Starts `ffmpeg` with [arguments]; what it says on its error output is kept ([Run]). */
    fun start(vararg arguments: String): Run {
        val process =
            ProcessBuilder(
                    listOf(executable.path, "-hide_banner", "-loglevel", "error") + arguments
                )
                .start()
        return Run(process)
    }

    /** A running `ffmpeg`. */
    class Run(val process: Process) {
        private val errors = StringBuilder()
        private val errorReader =
            Thread(
                    {
                        try {
                            process.errorStream.bufferedReader().forEachLine { line ->
                                synchronized(errors) {
                                    if (errors.length < MAX_ERROR_CHARS) errors.appendLine(line)
                                }
                            }
                        } catch (_: IOException) {
                            // Stopped
                        }
                    },
                    "notes-ffmpeg-errors",
                )
                .apply {
                    isDaemon = true
                    start()
                }

        val input
            get() = process.outputStream

        val output: InputStream
            get() = process.inputStream

        /** What `ffmpeg` said on its error output (never the content of a note). */
        val errorText: String
            get() = synchronized(errors) { errors.toString().trim() }

        /**
         * Waits for the end; throws if it failed.
         *
         * @throws IOException with what `ffmpeg` said
         */
        fun await(timeoutMillis: Long = FINISH_TIMEOUT_MILLIS) {
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                throw IOException("ffmpeg did not end")
            }
            errorReader.join(JOIN_MILLIS)
            if (process.exitValue() != 0) {
                throw IOException("ffmpeg failed (${process.exitValue()}): $errorText")
            }
        }

        fun kill() {
            process.destroyForcibly()
        }
    }

    companion object {
        private const val MAX_ERROR_CHARS = 4_000
        private const val FINISH_TIMEOUT_MILLIS = 60_000L
        private const val JOIN_MILLIS = 1_000L

        /**
         * The `ffmpeg` of the system: `NOTES_FFMPEG` if set (a path, or `none` to do without), else
         * the first one of the `PATH`; `null` if there is none.
         */
        fun find(environment: Map<String, String> = System.getenv()): Ffmpeg? {
            val forced = environment["NOTES_FFMPEG"]
            if (forced != null) {
                if (forced == "none") return null
                return File(forced).takeIf { it.canExecute() }?.let(::Ffmpeg)
            }
            val path = environment["PATH"] ?: return null
            return path
                .split(File.pathSeparatorChar)
                .filter { it.isNotEmpty() }
                .map { File(it, "ffmpeg") }
                .firstOrNull { it.isFile && it.canExecute() }
                ?.let(::Ffmpeg)
        }

        /** The one of the system, looked for once. */
        val system: Ffmpeg? by lazy { find() }
    }
}
