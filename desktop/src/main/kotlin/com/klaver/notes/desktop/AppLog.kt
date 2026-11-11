package com.klaver.notes.desktop

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.logging.ConsoleHandler
import java.util.logging.FileHandler
import java.util.logging.Formatter
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger

/** Fichier du journal, relatif au dossier de données. */
const val LOG_FILE = "logs/notes-desktop.log"

/** Journal de l'app (java.util.logging) : sortie d'erreur et [LOG_FILE] du dossier de données. */
object AppLog {
    val logger: Logger = Logger.getLogger("com.klaver.notes.desktop")

    /** Branche le journal sur la sortie d'erreur et sur le fichier du dossier de données. */
    fun setup(dataDir: File) {
        logger.useParentHandlers = false
        logger.handlers.forEach {
            logger.removeHandler(it)
            it.close()
        }
        logger.level = Level.INFO
        val formatter = LineFormatter()
        logger.addHandler(ConsoleHandler().apply { this.formatter = formatter })
        val logFile = File(dataDir, LOG_FILE)
        logFile.parentFile.mkdirs()
        // Un seul fichier, ajout à la suite, repart de zéro au-delà de 5 Mo. Le chemin est un motif
        // de FileHandler : « % » y est échappé.
        val pattern = logFile.path.replace("%", "%%")
        logger.addHandler(
            FileHandler(pattern, MAX_LOG_BYTES, 1, true).apply { this.formatter = formatter }
        )
    }

    private const val MAX_LOG_BYTES = 5_000_000

    fun info(message: String) = logger.info(message)

    fun warning(message: String, error: Throwable? = null) =
        logger.log(Level.WARNING, message, error)

    fun error(message: String, error: Throwable? = null) = logger.log(Level.SEVERE, message, error)

    private class LineFormatter : Formatter() {
        private val time =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

        override fun format(record: LogRecord): String = buildString {
            append(time.format(Instant.ofEpochMilli(record.millis)))
            append(' ').append(record.level.name).append(' ').append(formatMessage(record))
            append('\n')
            record.thrown?.let { append(it.stackTraceToString()) }
        }
    }
}
