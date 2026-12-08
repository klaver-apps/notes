package com.klaver.notes.data.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Label
import kotlinx.coroutines.flow.Flow

/**
 * What the synchronisation between devices reads and writes of the tracking of the changes
 * ([SyncTracking]). The notes and the labels themselves are read and written with their own DAOs:
 * the triggers follow.
 *
 * A device that synchronises keeps, for each other device, the revision up to which this one has
 * got the changes ([getRevision], read in the same transaction as the changes). Next time, it asks
 * for what changed since ([getNoteChangesSince], [getDeletedNotesSince], [getLabelChangesSince],
 * [getDeletedLabelsSince]), without what it received from this very device (`exceptOrigin`), and
 * applies what it receives in [applyRemoteChanges].
 */
@Dao
abstract class SyncDao(private val database: NotesDatabase) {

    // State

    /** The counter of the changes: the highest revision given so far, 0 if nothing ever changed. */
    @Query("SELECT COALESCE((SELECT revision FROM SyncState WHERE id = 0), 0)")
    abstract suspend fun getRevision(): Long

    /**
     * [getRevision], each time it changes: something to send to the other devices (a note or a
     * label changed or deleted, by anything), or just received from one of them.
     */
    @Query("SELECT COALESCE((SELECT revision FROM SyncState WHERE id = 0), 0)")
    abstract fun observeRevision(): Flow<Long>

    /**
     * The identity of this database. Another one than last time (data of the app cleared), or a
     * [getRevision] lower than a revision kept for this database (a copy of the database put back):
     * the revisions kept for it mean nothing any more, everything must be compared again.
     */
    @Query("SELECT databaseId FROM SyncState WHERE id = 0")
    abstract suspend fun getDatabaseId(): String?

    @Query("SELECT * FROM SyncState WHERE id = 0") abstract suspend fun getState(): SyncState?

    @Query("UPDATE SyncState SET remoteOrigin = :origin WHERE id = 0")
    abstract suspend fun setRemoteOrigin(origin: String?)

    // Notes

    /**
     * The notes inserted or changed after the revision [since], the oldest change first, without
     * those whose last change was received from [exceptOrigin] (`null`: all of them).
     */
    @Query(
        "SELECT * FROM NoteSync WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin) ORDER BY revision LIMIT :limit"
    )
    abstract suspend fun getNoteChangesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<NoteSync>

    @Query("SELECT * FROM NoteSync WHERE noteId = :noteId")
    abstract suspend fun getNoteSync(noteId: Long): NoteSync?

    @Query("SELECT * FROM NoteSync WHERE syncId = :syncId")
    abstract suspend fun getNoteSyncBySyncId(syncId: String): NoteSync?

    @Query("SELECT * FROM NoteSync ORDER BY noteId")
    abstract suspend fun getAllNoteSync(): List<NoteSync>

    /** The note of this identity, `null` if this device doesn't have it. */
    @Query("SELECT * FROM BaseNote WHERE id = (SELECT noteId FROM NoteSync WHERE syncId = :syncId)")
    abstract suspend fun getNoteBySyncId(syncId: String): BaseNote?

    /** See [getNoteChangesSince]: the notes deleted for good after [since]. */
    @Query(
        "SELECT * FROM DeletedNote WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin) ORDER BY revision LIMIT :limit"
    )
    abstract suspend fun getDeletedNotesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<DeletedNote>

    /**
     * How many of [getNoteChangesSince] and [getDeletedNotesSince] there are: what is left to send,
     * for the progress shown on the screen "Devices".
     */
    @Query(
        "SELECT (SELECT COUNT(*) FROM NoteSync WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin)) + (SELECT COUNT(*) FROM DeletedNote WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin))"
    )
    abstract suspend fun countChangesSince(since: Long, exceptOrigin: String? = null): Int

    @Query("SELECT * FROM DeletedNote WHERE syncId = :syncId")
    abstract suspend fun getDeletedNote(syncId: String): DeletedNote?

    /**
     * Forgets the notes deleted up to the revision [upTo] included: once every device that
     * synchronises with this one has got them. Returns how many were forgotten.
     */
    @Query("DELETE FROM DeletedNote WHERE revision <= :upTo")
    abstract suspend fun purgeDeletedNotes(upTo: Long): Int

    /**
     * [purgeDeletedNotes], leaving the notes deleted after [before] (milliseconds): a note just
     * deleted can still be given back by "Annuler", and gets its identity back from its trace
     * ([SyncTracking], trigger `sync_note_insert`).
     */
    @Query("DELETE FROM DeletedNote WHERE revision <= :upTo AND deletedTimestamp <= :before")
    abstract suspend fun purgeDeletedNotes(upTo: Long, before: Long): Int

    /** Forgets the notes deleted before [timestamp] (a device gone for good is not waited for). */
    @Query("DELETE FROM DeletedNote WHERE deletedTimestamp < :timestamp")
    abstract suspend fun purgeDeletedNotesOlderThan(timestamp: Long): Int

    @Query("DELETE FROM DeletedNote WHERE syncId = :syncId")
    abstract suspend fun forgetDeletedNote(syncId: String)

    @Query("UPDATE NoteSync SET syncId = :syncId WHERE noteId = :noteId")
    abstract suspend fun setNoteSyncId(noteId: Long, syncId: String)

    /**
     * Gives the note [noteId], just inserted, the identity [syncId] it has elsewhere (a restored
     * backup): only if no note of this device has it and none deleted on this device had it, else
     * the note keeps the new identity it got. Returns whether it was given.
     */
    @Transaction
    open suspend fun adoptNoteSyncId(noteId: Long, syncId: String): Boolean {
        if (!syncId.isSyncId()) return false
        if (getNoteSyncBySyncId(syncId) != null || getDeletedNote(syncId) != null) return false
        if (getNoteSync(noteId) == null) return false
        setNoteSyncId(noteId, syncId)
        return true
    }

    /**
     * Writes [note], the note of identity [syncId] received from another device: over the note of
     * this identity if this device has it (whatever [BaseNote.id] says), else as a new note, which
     * gets this identity (the trace of its deletion on this device, if any, is forgotten). Returns
     * its id on this device.
     *
     * To call in [applyRemoteChanges], or the change counts as made on this device.
     */
    @Transaction
    open suspend fun upsertNoteBySyncId(syncId: String, note: BaseNote): Long {
        require(syncId.isSyncId()) { "Not an identity: '$syncId'" }
        val dao = database.getBaseNoteDao()
        val existing = getNoteSyncBySyncId(syncId)
        if (existing != null) {
            dao.insert(note.copy(id = existing.noteId))
            return existing.noteId
        }
        val noteId = dao.insert(note.copy(id = 0))
        forgetDeletedNote(syncId)
        setNoteSyncId(noteId, syncId)
        return noteId
    }

    /**
     * Deletes for good the note of identity [syncId], if this device has it. Returns the note
     * deleted (its attachments and its reminders are left to the caller), `null` if there was none.
     */
    @Transaction
    open suspend fun deleteNoteBySyncId(syncId: String): BaseNote? {
        val note = getNoteBySyncId(syncId) ?: return null
        database.getBaseNoteDao().delete(note.id)
        return note
    }

    // Labels

    /** See [getNoteChangesSince]: the labels created, renamed or moved after [since]. */
    @Query(
        "SELECT * FROM LabelSync WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin) ORDER BY revision LIMIT :limit"
    )
    abstract suspend fun getLabelChangesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<LabelSync>

    @Query("SELECT * FROM LabelSync WHERE value = :value")
    abstract suspend fun getLabelSync(value: String): LabelSync?

    @Query("SELECT * FROM LabelSync WHERE syncId = :syncId")
    abstract suspend fun getLabelSyncBySyncId(syncId: String): LabelSync?

    @Query("SELECT * FROM LabelSync ORDER BY value")
    abstract suspend fun getAllLabelSync(): List<LabelSync>

    /** See [getNoteChangesSince]: the labels deleted after [since]. */
    @Query(
        "SELECT * FROM DeletedLabel WHERE revision > :since AND (:exceptOrigin IS NULL OR origin IS NULL OR origin != :exceptOrigin) ORDER BY revision LIMIT :limit"
    )
    abstract suspend fun getDeletedLabelsSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<DeletedLabel>

    @Query("SELECT * FROM DeletedLabel WHERE syncId = :syncId")
    abstract suspend fun getDeletedLabel(syncId: String): DeletedLabel?

    /** See [purgeDeletedNotes]. */
    @Query("DELETE FROM DeletedLabel WHERE revision <= :upTo")
    abstract suspend fun purgeDeletedLabels(upTo: Long): Int

    /** See [purgeDeletedNotesOlderThan]. */
    @Query("DELETE FROM DeletedLabel WHERE deletedTimestamp < :timestamp")
    abstract suspend fun purgeDeletedLabelsOlderThan(timestamp: Long): Int

    @Query("DELETE FROM DeletedLabel WHERE syncId = :syncId")
    abstract suspend fun forgetDeletedLabel(syncId: String)

    @Query("UPDATE LabelSync SET syncId = :syncId WHERE value = :value")
    abstract suspend fun setLabelSyncId(value: String, syncId: String)

    /** See [adoptNoteSyncId]: for the label [value], just created. */
    @Transaction
    open suspend fun adoptLabelSyncId(value: String, syncId: String): Boolean {
        if (!syncId.isSyncId()) return false
        if (getLabelSyncBySyncId(syncId) != null || getDeletedLabel(syncId) != null) return false
        if (getLabelSync(value) == null) return false
        setLabelSyncId(value, syncId)
        return true
    }

    /**
     * Gives the label [value] of this device the identity [syncId] it has on another device: two
     * devices that made the same label each on its side agree on one identity. The trace of a
     * deletion of [syncId] on this device is forgotten. Nothing is done if another label of this
     * device has this identity already (returns `false`).
     *
     * To call in [applyRemoteChanges].
     */
    @Transaction
    open suspend fun setLabelIdentity(value: String, syncId: String): Boolean {
        require(syncId.isSyncId()) { "Not an identity: '$syncId'" }
        val current = getLabelSync(value) ?: return false
        if (current.syncId == syncId) return true
        if (getLabelSyncBySyncId(syncId) != null) return false
        forgetDeletedLabel(syncId)
        setLabelSyncId(value, syncId)
        return true
    }

    /** The labels with their order, the highest first, then by text (as the lists show them). */
    @Query("SELECT * FROM Label ORDER BY `order` DESC, value ASC")
    abstract suspend fun getLabels(): List<Label>

    // Sending again

    /** Adds one to the counter of the changes. */
    @Query("UPDATE SyncState SET revision = revision + 1 WHERE id = 0")
    abstract suspend fun bumpRevision()

    @Query(
        "UPDATE NoteSync SET revision = (SELECT revision FROM SyncState WHERE id = 0), origin = NULL WHERE syncId = :syncId"
    )
    abstract suspend fun stampNote(syncId: String): Int

    @Query(
        "INSERT OR REPLACE INTO DeletedNote (syncId, noteId, revision, deletedTimestamp, origin) VALUES (:syncId, COALESCE((SELECT noteId FROM DeletedNote WHERE syncId = :syncId), 0), (SELECT revision FROM SyncState WHERE id = 0), COALESCE((SELECT deletedTimestamp FROM DeletedNote WHERE syncId = :syncId), :timestamp), NULL)"
    )
    abstract suspend fun stampDeletedNote(syncId: String, timestamp: Long)

    /**
     * Marks the note of identity [syncId] as changed on this device without changing it, or the
     * trace of its deletion if this device doesn't have the note (made if there is none): it takes
     * a new revision and is sent to the other devices like any change (`NoteWrite.Touch`).
     */
    @Transaction
    open suspend fun touchNote(syncId: String, timestamp: Long) {
        require(syncId.isSyncId()) { "Not an identity: '$syncId'" }
        bumpRevision()
        if (stampNote(syncId) == 0) stampDeletedNote(syncId, timestamp)
    }

    // Paired devices: where the synchronisation stands, bases of the merges (version 15)

    @Query("SELECT * FROM SyncDevice WHERE device = :device")
    abstract suspend fun getDevice(device: String): SyncDevice?

    @Query("SELECT * FROM SyncDevice ORDER BY device")
    abstract suspend fun getDevices(): List<SyncDevice>

    /** [getDevices], each time something kept for a device changes. */
    @Query("SELECT * FROM SyncDevice ORDER BY device")
    abstract fun observeDevices(): Flow<List<SyncDevice>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putDevice(device: SyncDevice)

    @Query("DELETE FROM SyncDevice WHERE device = :device")
    abstract suspend fun deleteDevice(device: String)

    @Query("SELECT content FROM SyncNoteBase WHERE device = :device AND syncId = :syncId")
    abstract suspend fun getNoteBase(device: String, syncId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putNoteBase(base: SyncNoteBase)

    @Query("DELETE FROM SyncNoteBase WHERE device = :device AND syncId = :syncId")
    abstract suspend fun deleteNoteBase(device: String, syncId: String)

    @Query("DELETE FROM SyncNoteBase WHERE device = :device")
    abstract suspend fun deleteNoteBases(device: String)

    @Query("SELECT COUNT(*) FROM SyncNoteBase WHERE device = :device")
    abstract suspend fun countNoteBases(device: String): Int

    @Query("UPDATE NoteSync SET origin = NULL WHERE origin = :origin")
    abstract suspend fun clearNoteOrigin(origin: String)

    @Query("UPDATE DeletedNote SET origin = NULL WHERE origin = :origin")
    abstract suspend fun clearDeletedNoteOrigin(origin: String)

    @Query("UPDATE LabelSync SET origin = NULL WHERE origin = :origin")
    abstract suspend fun clearLabelOrigin(origin: String)

    @Query("UPDATE DeletedLabel SET origin = NULL WHERE origin = :origin")
    abstract suspend fun clearDeletedLabelOrigin(origin: String)

    /**
     * Forgets everything kept for [device] (where the synchronisation stood, the bases), and that
     * the notes and the labels received from it came from it: they are sent to it like the others
     * if it comes back. For a device that is not paired any more, or whose database was made anew:
     * everything is compared again, which loses nothing.
     */
    @Transaction
    open suspend fun forgetDevice(device: String) {
        deleteDevice(device)
        deleteNoteBases(device)
        clearNoteOrigin(device)
        clearDeletedNoteOrigin(device)
        clearLabelOrigin(device)
        clearDeletedLabelOrigin(device)
    }

    /** [forgetDevice] for every device something is kept for that is not in [paired]. */
    @Transaction
    open suspend fun retainDevices(paired: Set<String>) {
        getDevices().filter { it.device !in paired }.forEach { forgetDevice(it.device) }
    }

    // Attachments

    @Query("SELECT * FROM PendingAttachment ORDER BY subfolder, name")
    abstract suspend fun getPendingAttachments(): List<PendingAttachment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putPendingAttachment(attachment: PendingAttachment)

    @Query("DELETE FROM PendingAttachment WHERE subfolder = :subfolder AND name = :name")
    abstract suspend fun deletePendingAttachment(subfolder: String, name: String)

    @Query("SELECT * FROM AttachmentHash WHERE subfolder = :subfolder AND name = :name")
    abstract suspend fun getAttachmentHash(subfolder: String, name: String): AttachmentHash?

    @Query("SELECT * FROM AttachmentHash")
    abstract suspend fun getAttachmentHashes(): List<AttachmentHash>

    /**
     * How many attachments have their fingerprint: changes when a file is put in place (received
     * from another device, written by the app), for what waits for a file (`PageTextReader`).
     */
    @Query("SELECT COUNT(*) FROM AttachmentHash") abstract fun observeAttachmentCount(): Flow<Int>

    @Query("SELECT * FROM AttachmentHash WHERE sha256 = :sha256")
    abstract suspend fun getAttachmentHashesBySha256(sha256: String): List<AttachmentHash>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAttachmentHash(hash: AttachmentHash)

    @Query("DELETE FROM AttachmentHash WHERE subfolder = :subfolder AND name = :name")
    abstract suspend fun deleteAttachmentHash(subfolder: String, name: String)
}

/** Whether this can be the identity of a note or of a label: a short plain text, never empty. */
fun String.isSyncId(): Boolean =
    length in 16..64 && all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it == '-' }
