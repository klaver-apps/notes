package com.klaver.notes.data.sync

import android.database.SQLException
import android.util.Log
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The tracking of the changes of the notes and of the labels, for the synchronisation between
 * devices: triggers of the database keep [NoteSync], [LabelSync], [DeletedNote] and [DeletedLabel]
 * up to date.
 *
 * Triggers, and not the code that writes the notes: every change is seen, whatever makes it (the
 * editor, a selection, a widget, a worker, an import, a restored backup, a query written later),
 * and none can be forgotten. The notes and the labels themselves are never changed by the tracking.
 *
 * What the triggers do:
 * - a note or a label inserted gets an identity ([NoteSync.syncId]) and a revision;
 * - a note or a label changed (any column, [BaseNote.modifiedTimestamp] changed or not) gets a new
 *   revision; one written again as it was keeps its revision;
 * - a note or a label deleted leaves a trace ([DeletedNote], [DeletedLabel]) with a revision;
 * - a note inserted again with the id of a deleted one ("Annuler" of a deletion, or a note replaced
 *   by `INSERT OR REPLACE`) gets its identity back, and the trace is removed;
 * - a label renamed keeps its identity.
 *
 * No statement of a trigger can fail (no constraint can be broken by what they write): a note is
 * always saved, tracked or not. The triggers are (re)installed each time the database is opened
 * ([install]), from the columns the tables have then: a column added later to the notes is tracked
 * without anything to change here.
 */
object SyncTracking {

    private const val TAG = "SyncTracking"

    /** A new identity: 128 random bits, 32 hexadecimal characters. */
    private const val NEW_ID = "lower(hex(randomblob(16)))"

    /** The time of the clock, in milliseconds. */
    private const val NOW = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"

    /** The single row of the state, made if missing (never replaced: its revision is kept). */
    private const val ENSURE_STATE =
        "INSERT INTO SyncState (id, revision, remoteOrigin, databaseId) " +
            "SELECT 0, 0, NULL, $NEW_ID WHERE NOT EXISTS (SELECT 1 FROM SyncState WHERE id = 0)"

    private const val BUMP = "UPDATE SyncState SET revision = revision + 1 WHERE id = 0"

    private const val REVISION = "COALESCE((SELECT revision FROM SyncState WHERE id = 0), 0)"

    private const val ORIGIN = "(SELECT remoteOrigin FROM SyncState WHERE id = 0)"

    /** The tables of the tracking, as Room makes them (schema 14). */
    internal val TABLES =
        listOf(
            "CREATE TABLE IF NOT EXISTS `NoteSync` (`noteId` INTEGER NOT NULL, `syncId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`noteId`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_NoteSync_syncId` ON `NoteSync` (`syncId`)",
            "CREATE INDEX IF NOT EXISTS `index_NoteSync_revision` ON `NoteSync` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `DeletedNote` (`syncId` TEXT NOT NULL, `noteId` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `deletedTimestamp` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`syncId`))",
            "CREATE INDEX IF NOT EXISTS `index_DeletedNote_revision` ON `DeletedNote` (`revision`)",
            "CREATE INDEX IF NOT EXISTS `index_DeletedNote_noteId` ON `DeletedNote` (`noteId`)",
            "CREATE TABLE IF NOT EXISTS `LabelSync` (`value` TEXT NOT NULL, `syncId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`value`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_LabelSync_syncId` ON `LabelSync` (`syncId`)",
            "CREATE INDEX IF NOT EXISTS `index_LabelSync_revision` ON `LabelSync` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `DeletedLabel` (`syncId` TEXT NOT NULL, `value` TEXT NOT NULL, `revision` INTEGER NOT NULL, `deletedTimestamp` INTEGER NOT NULL, `origin` TEXT, PRIMARY KEY(`syncId`))",
            "CREATE INDEX IF NOT EXISTS `index_DeletedLabel_revision` ON `DeletedLabel` (`revision`)",
            "CREATE TABLE IF NOT EXISTS `SyncState` (`id` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `remoteOrigin` TEXT, `databaseId` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `AttachmentHash` (`subfolder` TEXT NOT NULL, `name` TEXT NOT NULL, `sha256` TEXT NOT NULL, `size` INTEGER NOT NULL, `lastModified` INTEGER NOT NULL, PRIMARY KEY(`subfolder`, `name`))",
            "CREATE INDEX IF NOT EXISTS `index_AttachmentHash_sha256` ON `AttachmentHash` (`sha256`)",
        )

    /**
     * The tables of what the synchronisation keeps for the paired devices, as Room makes them
     * (schema 15).
     */
    internal val DEVICE_TABLES =
        listOf(
            "CREATE TABLE IF NOT EXISTS `SyncDevice` (`device` TEXT NOT NULL, `databaseId` TEXT, `receivedRevision` INTEGER NOT NULL, `acknowledgedRevision` INTEGER NOT NULL, `lastSyncTimestamp` INTEGER, `labelsBase` TEXT, PRIMARY KEY(`device`))",
            "CREATE TABLE IF NOT EXISTS `SyncNoteBase` (`device` TEXT NOT NULL, `syncId` TEXT NOT NULL, `content` TEXT NOT NULL, PRIMARY KEY(`device`, `syncId`))",
            "CREATE TABLE IF NOT EXISTS `PendingAttachment` (`subfolder` TEXT NOT NULL, `name` TEXT NOT NULL, `sha256` TEXT NOT NULL, `size` INTEGER NOT NULL, PRIMARY KEY(`subfolder`, `name`))",
        )

    /** Installs the tracking each time a database is opened, a new one included. */
    val callback =
        object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) = install(db)
        }

    /**
     * Makes the tracking complete: the state, the triggers (made again only when they differ from
     * what they should be), and, when triggers were missing, an identity for every note and label
     * that has none and a revision of its own for every note ([heal]: the notes of before the
     * tracking, at the migration). Changes nothing when everything is in place.
     *
     * Reads the schema and the state only, never the notes, unless triggers were missing: a
     * database whose notes are corrupted is opened, and reported when the notes are read, as before
     * (see [com.klaver.notes.data.BackupOpenHelperFactory]).
     *
     * Never prevents the database from opening: the notes come first, a failure is only logged. And
     * never throws an SQLiteException when a database is opened: the open helper of the framework
     * deletes a database whose opening fails twice with one.
     */
    fun install(db: SupportSQLiteDatabase) {
        try {
            // In a migration, the transaction of the migration: a transaction of its own, failed,
            // would make the whole migration fail
            if (db.inTransaction()) {
                installAll(db)
                return
            }
            db.beginTransaction()
            try {
                installAll(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (e: SQLException) {
            Log.e(TAG, "Installing the tracking of the changes failed", e)
        }
    }

    private fun installAll(db: SupportSQLiteDatabase) {
        db.execSQL(ENSURE_STATE)
        // Left by a process killed while it applied changes received (never expected: the
        // transaction that sets it is rolled back)
        db.execSQL("UPDATE SyncState SET remoteOrigin = NULL WHERE remoteOrigin IS NOT NULL")
        if (installTriggers(db)) heal(db)
    }

    /** Returns whether a trigger was missing or not as it should be. */
    private fun installTriggers(db: SupportSQLiteDatabase): Boolean {
        val wanted = triggers(db)
        val existing = HashMap<String, String?>()
        db.query(
                "SELECT name, sql FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync!_%' ESCAPE '!'"
            )
            .use { cursor ->
                while (cursor.moveToNext()) existing[cursor.getString(0)] = cursor.getString(1)
            }
        var changed = false
        (existing.keys - wanted.keys).forEach { name ->
            db.execSQL("DROP TRIGGER IF EXISTS `$name`")
            changed = true
        }
        wanted.forEach { (name, sql) ->
            if (existing[name] != sql) {
                db.execSQL("DROP TRIGGER IF EXISTS `$name`")
                db.execSQL(sql)
                changed = true
            }
        }
        return changed
    }

    /** The triggers by name, written as SQLite keeps them (`sqlite_master.sql`). */
    internal fun triggers(db: SupportSQLiteDatabase): Map<String, String> {
        val noteChanged = changed(db, "BaseNote", except = "id")
        val labelChanged = changed(db, "Label")
        return linkedMapOf(
                "sync_note_insert" to
                    """
                CREATE TRIGGER sync_note_insert AFTER INSERT ON BaseNote
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    INSERT INTO NoteSync (noteId, syncId, revision, origin)
                        SELECT NEW.id,
                            COALESCE(
                                (SELECT d.syncId FROM DeletedNote d
                                    WHERE d.noteId = NEW.id
                                        AND NOT EXISTS (SELECT 1 FROM NoteSync s WHERE s.syncId = d.syncId)
                                    ORDER BY d.revision DESC LIMIT 1),
                                $NEW_ID),
                            0, NULL
                        WHERE NOT EXISTS (SELECT 1 FROM NoteSync WHERE noteId = NEW.id);
                    UPDATE NoteSync SET revision = $REVISION, origin = $ORIGIN WHERE noteId = NEW.id;
                    DELETE FROM DeletedNote WHERE noteId = NEW.id;
                END
                """,
                "sync_note_update" to
                    """
                CREATE TRIGGER sync_note_update AFTER UPDATE ON BaseNote
                WHEN $noteChanged
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    INSERT INTO NoteSync (noteId, syncId, revision, origin)
                        SELECT NEW.id, $NEW_ID, 0, NULL
                        WHERE NOT EXISTS (SELECT 1 FROM NoteSync WHERE noteId = NEW.id);
                    UPDATE NoteSync SET revision = $REVISION, origin = $ORIGIN WHERE noteId = NEW.id;
                END
                """,
                "sync_note_delete" to
                    """
                CREATE TRIGGER sync_note_delete AFTER DELETE ON BaseNote
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    DELETE FROM DeletedNote
                        WHERE syncId IN (SELECT syncId FROM NoteSync WHERE noteId = OLD.id);
                    INSERT INTO DeletedNote (syncId, noteId, revision, deletedTimestamp, origin)
                        SELECT syncId, noteId, $REVISION, $NOW, $ORIGIN
                        FROM NoteSync WHERE noteId = OLD.id;
                    DELETE FROM NoteSync WHERE noteId = OLD.id;
                END
                """,
                "sync_label_insert" to
                    """
                CREATE TRIGGER sync_label_insert AFTER INSERT ON Label
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    INSERT INTO LabelSync (value, syncId, revision, origin)
                        SELECT NEW.value, $NEW_ID, 0, NULL
                        WHERE NOT EXISTS (SELECT 1 FROM LabelSync WHERE value = NEW.value);
                    UPDATE LabelSync SET revision = $REVISION, origin = $ORIGIN
                        WHERE value = NEW.value;
                END
                """,
                "sync_label_update" to
                    """
                CREATE TRIGGER sync_label_update AFTER UPDATE ON Label
                WHEN $labelChanged
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    DELETE FROM LabelSync
                        WHERE value = NEW.value AND NEW.value IS NOT OLD.value
                            AND EXISTS (SELECT 1 FROM LabelSync WHERE value = OLD.value);
                    UPDATE LabelSync SET value = NEW.value
                        WHERE value = OLD.value AND NEW.value IS NOT OLD.value;
                    INSERT INTO LabelSync (value, syncId, revision, origin)
                        SELECT NEW.value, $NEW_ID, 0, NULL
                        WHERE NOT EXISTS (SELECT 1 FROM LabelSync WHERE value = NEW.value);
                    UPDATE LabelSync SET revision = $REVISION, origin = $ORIGIN
                        WHERE value = NEW.value;
                END
                """,
                "sync_label_delete" to
                    """
                CREATE TRIGGER sync_label_delete AFTER DELETE ON Label
                BEGIN
                    $ENSURE_STATE;
                    $BUMP;
                    DELETE FROM DeletedLabel
                        WHERE syncId IN (SELECT syncId FROM LabelSync WHERE value = OLD.value);
                    INSERT INTO DeletedLabel (syncId, value, revision, deletedTimestamp, origin)
                        SELECT syncId, value, $REVISION, $NOW, $ORIGIN
                        FROM LabelSync WHERE value = OLD.value;
                    DELETE FROM LabelSync WHERE value = OLD.value;
                END
                """,
            )
            .mapValues { (_, sql) -> sql.trimIndent().trim() }
    }

    /** The condition "a column of the row changed", from the columns [table] has now. */
    private fun changed(db: SupportSQLiteDatabase, table: String, except: String? = null): String {
        val columns = ArrayList<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val name = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) columns.add(cursor.getString(name))
        }
        return columns
            .filter { it != except }
            .joinToString(" OR ") { "OLD.`$it` IS NOT NEW.`$it`" }
            .ifEmpty { "1" }
    }

    /**
     * An identity for the notes and the labels that have none, with a new revision (they are seen
     * as changed), and a trace for those deleted without one; then a revision of its own for each
     * note ([spread]). Nothing to do once the triggers are there: only at the migration, for a
     * database changed while they were missing, or for one migrated by a version that gave one
     * revision to all the notes. Reads the ids of all the notes.
     */
    internal fun heal(db: SupportSQLiteDatabase) {
        val missingNotes = "SELECT id FROM BaseNote WHERE id NOT IN (SELECT noteId FROM NoteSync)"
        val missingLabels =
            "SELECT value FROM Label WHERE value NOT IN (SELECT value FROM LabelSync)"
        val goneNotes = "SELECT noteId FROM NoteSync WHERE noteId NOT IN (SELECT id FROM BaseNote)"
        val goneLabels = "SELECT value FROM LabelSync WHERE value NOT IN (SELECT value FROM Label)"
        val nothing =
            db.query(
                    "SELECT NOT EXISTS ($missingNotes) AND NOT EXISTS ($missingLabels) " +
                        "AND NOT EXISTS ($goneNotes) AND NOT EXISTS ($goneLabels)"
                )
                .use { cursor -> cursor.moveToFirst() && cursor.getInt(0) == 1 }
        if (!nothing) track(db, missingNotes, missingLabels, goneNotes, goneLabels)
        spread(db)
    }

    /**
     * A revision of its own for each note that shares its revision with others, in the order they
     * had. The triggers never give one revision to two notes, but [track] does, to the notes of
     * before the tracking: all those of a database of version 13. The synchronisation sends the
     * notes by revision, a message after the other, each one read "after the revision of the last
     * note sent": the notes that shared the revision of the last note of a message were never sent,
     * and both devices said they were up to date (sous-étape 26).
     *
     * The notes given a new revision are seen as changed, and sent: all those of a database just
     * migrated, and, in a database migrated by a version of before, those that were never sent. The
     * device that already holds one merges it with what both held: nothing changes there.
     */
    private fun spread(db: SupportSQLiteDatabase) {
        val shared = "SELECT revision FROM NoteSync GROUP BY revision HAVING count(*) > 1"
        val notes = ArrayList<Long>()
        db.query(
                "SELECT noteId FROM NoteSync WHERE revision IN ($shared) ORDER BY revision, noteId"
            )
            .use { cursor -> while (cursor.moveToNext()) notes.add(cursor.getLong(0)) }
        for (note in notes) {
            db.execSQL(BUMP)
            db.execSQL(
                "UPDATE NoteSync SET revision = $REVISION, origin = NULL WHERE noteId = ?",
                arrayOf<Any>(note),
            )
        }
    }

    /** What [heal] does for the notes and the labels without tracking. */
    private fun track(
        db: SupportSQLiteDatabase,
        missingNotes: String,
        missingLabels: String,
        goneNotes: String,
        goneLabels: String,
    ) {
        db.execSQL(BUMP)
        db.execSQL(
            "INSERT INTO NoteSync (noteId, syncId, revision, origin) " +
                "SELECT id, $NEW_ID, $REVISION, NULL FROM BaseNote WHERE id IN ($missingNotes)"
        )
        db.execSQL(
            "INSERT INTO LabelSync (value, syncId, revision, origin) " +
                "SELECT value, $NEW_ID, $REVISION, NULL FROM Label WHERE value IN ($missingLabels)"
        )
        db.execSQL(
            "INSERT INTO DeletedNote (syncId, noteId, revision, deletedTimestamp, origin) " +
                "SELECT syncId, noteId, $REVISION, $NOW, NULL FROM NoteSync " +
                "WHERE noteId IN ($goneNotes) AND syncId NOT IN (SELECT syncId FROM DeletedNote)"
        )
        db.execSQL("DELETE FROM NoteSync WHERE noteId IN ($goneNotes)")
        db.execSQL(
            "INSERT INTO DeletedLabel (syncId, value, revision, deletedTimestamp, origin) " +
                "SELECT syncId, value, $REVISION, $NOW, NULL FROM LabelSync " +
                "WHERE value IN ($goneLabels) AND syncId NOT IN (SELECT syncId FROM DeletedLabel)"
        )
        db.execSQL("DELETE FROM LabelSync WHERE value IN ($goneLabels)")
    }
}
