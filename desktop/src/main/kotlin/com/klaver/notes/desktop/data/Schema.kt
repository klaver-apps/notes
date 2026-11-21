package com.klaver.notes.desktop.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The database was written by a newer version of the app: this one must not touch it. */
class DatabaseTooNewException(val version: Int, val known: Int) :
    IOException("Database of version $version, this app knows version $known: update the app")

/**
 * A step of the schema: what brings a database of the version before to [version].
 *
 * Rules, as for the Android app: a migration never drops what the user wrote, and a version that is
 * released is never rewritten (a change is a new migration). The schema of each version is kept in
 * `desktop/schemas/<version>.sql` and checked by the tests (`SchemaTest`).
 */
internal class Migration(val version: Int, val migrate: (Sql) -> Unit)

/**
 * The schema of the database of the desktop app and its versions (`PRAGMA user_version`).
 *
 * The tables keep what the Android app keeps in its own database plus its tracking tables
 * (sous-étape 03), in a form made for the computer:
 * - `Note`: one row per note, its content as the JSON of the shared model
 *   (`SyncFormat.encodeNote`), its identity on every device as key, and the revision and the origin
 *   of its last change. `folder` and `hidden` repeat what the content says, to narrow the queries
 * - `DeletedNote`, `Label`, `DeletedLabel`, `SyncState`: as on Android (`NoteSync` and `LabelSync`
 *   are columns of `Note` and `Label` here)
 * - `Attachment`: the fingerprint of the file of each attachment (`AttachmentHash` on Android)
 * - `Device`, `NoteBase`: per paired device, where the synchronisation stands and the bases of the
 *   three-way merge (sous-étape 04)
 * - `PendingAttachment` (version 2): the files that notes received name and that this computer
 *   doesn't hold yet, with the fingerprint they were announced with (sous-étape 07)
 * - `Device.sentRevision`, `Device.seenRevision` (version 3): up to which revision the changes of
 *   this computer were sent to the device, and the highest revision of the device of which
 *   something was written here: they tell an older copy of a database put back and written since
 *   (sous-étape 23); `NULL` in a row made by an older version, until the next synchronisation
 * - `PageTextIndex` (version 4): the text of the pages of the documents, for the search: a row per
 *   page of each file of a text that a page names (`PageTextFile`, an attachment among the files),
 *   as on Android. Derived from the files ([PageTexts]), never exchanged. The pages themselves are
 *   in the content of their note (`Note.pages`): nothing to migrate for them
 */
internal object Schema {
    const val VERSION = 4

    private val V1 =
        listOf(
            """
            CREATE TABLE SyncState (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 0),
                revision INTEGER NOT NULL,
                databaseId TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE Note (
                id TEXT NOT NULL PRIMARY KEY,
                folder TEXT NOT NULL,
                hidden INTEGER NOT NULL,
                content TEXT NOT NULL,
                revision INTEGER NOT NULL,
                origin TEXT
            )
            """,
            "CREATE INDEX Note_folder ON Note (folder, hidden)",
            "CREATE INDEX Note_revision ON Note (revision)",
            """
            CREATE TABLE DeletedNote (
                id TEXT NOT NULL PRIMARY KEY,
                revision INTEGER NOT NULL,
                deletedTimestamp INTEGER NOT NULL,
                origin TEXT
            )
            """,
            "CREATE INDEX DeletedNote_revision ON DeletedNote (revision)",
            """
            CREATE TABLE Label (
                id TEXT NOT NULL PRIMARY KEY,
                value TEXT NOT NULL UNIQUE,
                position INTEGER NOT NULL,
                revision INTEGER NOT NULL,
                origin TEXT
            )
            """,
            "CREATE INDEX Label_revision ON Label (revision)",
            """
            CREATE TABLE DeletedLabel (
                id TEXT NOT NULL PRIMARY KEY,
                value TEXT NOT NULL,
                revision INTEGER NOT NULL,
                deletedTimestamp INTEGER NOT NULL,
                origin TEXT
            )
            """,
            "CREATE INDEX DeletedLabel_revision ON DeletedLabel (revision)",
            """
            CREATE TABLE Attachment (
                kind TEXT NOT NULL,
                name TEXT NOT NULL,
                sha256 TEXT NOT NULL,
                size INTEGER NOT NULL,
                PRIMARY KEY (kind, name)
            )
            """,
            "CREATE INDEX Attachment_sha256 ON Attachment (sha256)",
            """
            CREATE TABLE Device (
                id TEXT NOT NULL PRIMARY KEY,
                databaseId TEXT,
                receivedRevision INTEGER NOT NULL DEFAULT 0,
                acknowledgedRevision INTEGER NOT NULL DEFAULT 0,
                lastSyncTimestamp INTEGER,
                labelsBase TEXT
            )
            """,
            """
            CREATE TABLE NoteBase (
                device TEXT NOT NULL REFERENCES Device (id) ON DELETE CASCADE,
                noteId TEXT NOT NULL,
                content TEXT NOT NULL,
                PRIMARY KEY (device, noteId)
            )
            """,
        )

    private val V2 =
        listOf(
            """
            CREATE TABLE PendingAttachment (
                kind TEXT NOT NULL,
                name TEXT NOT NULL,
                sha256 TEXT NOT NULL,
                size INTEGER NOT NULL,
                PRIMARY KEY (kind, name)
            )
            """
        )

    private val V3 =
        listOf(
            "ALTER TABLE Device ADD COLUMN sentRevision INTEGER",
            "ALTER TABLE Device ADD COLUMN seenRevision INTEGER",
        )

    private val V4 =
        listOf(
            """
            CREATE TABLE PageTextIndex (
                name TEXT NOT NULL,
                page INTEGER NOT NULL,
                text TEXT NOT NULL,
                PRIMARY KEY (name, page)
            )
            """
        )

    val MIGRATIONS: List<Migration> =
        listOf(
            Migration(1) { sql -> V1.forEach { sql.execute(it.trimIndent()) } },
            Migration(2) { sql -> V2.forEach { sql.execute(it.trimIndent()) } },
            Migration(3) { sql -> V3.forEach { sql.execute(it.trimIndent()) } },
            Migration(4) { sql -> V4.forEach { sql.execute(it.trimIndent()) } },
        )

    fun version(sql: Sql): Int = sql.long("PRAGMA user_version").toInt()

    /**
     * Brings the database to the last version of [migrations], each step in a transaction of its
     * own. Before the first step of a database that already holds data, a copy of the file is kept
     * beside it (`<name>.v<version>.bak`, encrypted the same).
     *
     * @return the version the database had (0: it was new)
     * @throws DatabaseTooNewException if it is of a version after the last one known
     */
    fun migrate(sql: Sql, file: File, migrations: List<Migration> = MIGRATIONS): Int {
        val target = migrations.last().version
        val from = version(sql)
        if (from > target) throw DatabaseTooNewException(from, target)
        if (from == target) return from
        if (from > 0) backUp(sql, file, from)
        for (migration in migrations) {
            if (migration.version <= from) continue
            sql.transaction {
                migration.migrate(sql)
                // Part of the transaction, like the rest of the file
                sql.execute("PRAGMA user_version = ${migration.version}")
            }
        }
        return from
    }

    private fun backUp(sql: Sql, file: File, version: Int) {
        // Everything is in the main file once the log is emptied; nothing else writes meanwhile
        sql.query("PRAGMA wal_checkpoint(TRUNCATE)") {}
        val backup = File(file.absoluteFile.parentFile, "${file.name}.v$version.bak")
        Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    /** The schema as SQLite keeps it, one statement per object, in a stable order. */
    fun describe(sql: Sql): String =
        sql.query(
                "SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite!_%' ESCAPE '!' ORDER BY type DESC, name"
            ) {
                it.getString(1)
            }
            .joinToString("\n\n", postfix = "\n") { statement ->
                statement.lines().joinToString("\n") { it.trimEnd() } + ";"
            }
}
