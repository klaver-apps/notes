package com.klaver.notes.desktop.data

import java.io.File
import java.io.IOException
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import org.sqlite.SQLiteConfig
import org.sqlite.mc.SQLiteMCSqlCipherConfig

/**
 * The file is not a database that this key opens: wrong key, or a file damaged or of another app.
 */
class DatabaseUnreadableException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

/**
 * One connection to an SQLite file encrypted as a whole (every page, the schema included), in the
 * format of SQLCipher 4 (AES-256, each page authenticated), by SQLite3 Multiple Ciphers through the
 * JDBC driver `io.github.willena:sqlite-jdbc`. The key is given raw (256 bits): nothing is derived
 * from a password, opening is immediate.
 *
 * Not thread-safe: [NotesDatabase] serialises what it does with it.
 */
internal class Sql private constructor(private val connection: Connection) : AutoCloseable {

    fun execute(sql: String, vararg arguments: Any?): Int =
        connection.prepareStatement(sql).use { statement ->
            statement.bind(arguments)
            statement.execute()
            statement.updateCount.coerceAtLeast(0)
        }

    fun <T> query(sql: String, vararg arguments: Any?, row: (ResultSet) -> T): List<T> =
        connection.prepareStatement(sql).use { statement ->
            statement.bind(arguments)
            statement.executeQuery().use { results ->
                val rows = ArrayList<T>()
                while (results.next()) rows.add(row(results))
                rows
            }
        }

    fun <T> queryOne(sql: String, vararg arguments: Any?, row: (ResultSet) -> T): T? =
        query(sql, *arguments, row = row).firstOrNull()

    fun long(sql: String, vararg arguments: Any?): Long =
        queryOne(sql, *arguments) { it.getLong(1) } ?: 0L

    private fun PreparedStatement.bind(arguments: Array<out Any?>) {
        arguments.forEachIndexed { index, value ->
            when (value) {
                null -> setNull(index + 1, java.sql.Types.NULL)
                is String -> setString(index + 1, value)
                is Long -> setLong(index + 1, value)
                is Int -> setInt(index + 1, value)
                is Boolean -> setInt(index + 1, if (value) 1 else 0)
                is Enum<*> -> setString(index + 1, value.name)
                else -> throw IllegalArgumentException("Not an SQL value: ${value::class}")
            }
        }
    }

    /** Runs [block] in one transaction: all of it is written, or nothing if it throws. */
    fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            return result
        } catch (e: Throwable) {
            try {
                connection.rollback()
            } catch (rollback: SQLException) {
                e.addSuppressed(rollback)
            }
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    override fun close() = connection.close()

    companion object {
        /**
         * Opens [file] with [key] (32 bytes), making it if it doesn't exist.
         *
         * @throws DatabaseUnreadableException if the file exists and this key doesn't open it; the
         *   file is left as it is
         */
        fun open(file: File, key: ByteArray): Sql {
            val existed = file.isFile && file.length() > 0
            val config = SQLiteMCSqlCipherConfig.getV4Defaults().withRawUnsaltedKey(key).build()
            configure(config)
            val connection =
                try {
                    config.createConnection("jdbc:sqlite:${file.absolutePath}")
                } catch (e: SQLException) {
                    throw unreadable(file, e)
                }
            try {
                // The key is only tried when the first page is read
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT count(*) FROM sqlite_master").use { it.next() }
                }
            } catch (e: SQLException) {
                connection.close()
                if (existed) throw unreadable(file, e)
                throw IOException("Database not made: ${file.path}", e)
            }
            return Sql(connection)
        }

        /**
         * A plain SQLite file, not encrypted: the database of a backup of Notes Android, read or
         * written in the private temporary folder (sous-étape 15), and what the tests check the
         * encryption against. Never a file of the data folder.
         */
        fun openPlain(file: File): Sql {
            val config = SQLiteConfig()
            return Sql(config.createConnection("jdbc:sqlite:${file.absolutePath}"))
        }

        private fun configure(config: SQLiteConfig) {
            // Write-ahead log: a crash in the middle of a write leaves the database as it was
            // before; the log is encrypted like the file
            config.setJournalMode(SQLiteConfig.JournalMode.WAL)
            config.setSynchronous(SQLiteConfig.SynchronousMode.FULL)
            config.enforceForeignKeys(true)
            // Temporary tables and indexes are never written to the disk, where they would not
            // be encrypted
            config.setTempStore(SQLiteConfig.TempStore.MEMORY)
            config.setBusyTimeout(BUSY_TIMEOUT_MILLIS)
            config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE)
        }

        private fun unreadable(file: File, cause: SQLException) =
            DatabaseUnreadableException(
                "The database can't be read with this key: ${file.path}",
                cause,
            )

        private const val BUSY_TIMEOUT_MILLIS = 5_000
    }
}
