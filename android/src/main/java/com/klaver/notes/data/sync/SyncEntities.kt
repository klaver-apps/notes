package com.klaver.notes.data.sync

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What the synchronisation between devices knows of a note, kept next to it: the [BaseNote] itself
 * is not changed. Written by the triggers of [SyncTracking] only, whatever changes the note (the
 * editor, a selection, an import, a worker).
 *
 * @property noteId [com.klaver.notes.data.model.BaseNote.id], local to this device
 * @property syncId the identity of the note on every device: 32 hexadecimal characters, random
 * @property revision the value of [SyncState.revision] when the note was last changed
 * @property origin the device this last change was received from ([applyRemoteChanges]), `null` for
 *   a change made on this device
 */
@Entity(indices = [Index(value = ["syncId"], unique = true), Index(value = ["revision"])])
data class NoteSync(
    @PrimaryKey val noteId: Long,
    val syncId: String,
    val revision: Long,
    val origin: String?,
)

/**
 * The trace of a note deleted for good (never of a note put in the bin, which is only moved): what
 * tells the other devices to delete it too. Kept until [SyncDao.purgeDeletedNotes].
 *
 * @property noteId the id the note had on this device: inserted again with it ("Annuler"), the note
 *   gets its [syncId] back
 * @property revision the value of [SyncState.revision] when the note was deleted
 * @property deletedTimestamp the date of the deletion (milliseconds, clock of this device)
 * @property origin the device the deletion was received from, `null` if deleted on this device
 */
@Entity(indices = [Index(value = ["revision"]), Index(value = ["noteId"])])
data class DeletedNote(
    @PrimaryKey val syncId: String,
    val noteId: Long,
    val revision: Long,
    val deletedTimestamp: Long,
    val origin: String?,
)

/**
 * What the synchronisation knows of a label ([com.klaver.notes.data.model.Label], whose key is its
 * text): its [syncId] stays the same when the label is renamed. See [NoteSync].
 */
@Entity(indices = [Index(value = ["syncId"], unique = true), Index(value = ["revision"])])
data class LabelSync(
    @PrimaryKey val value: String,
    val syncId: String,
    val revision: Long,
    val origin: String?,
)

/** The trace of a deleted label, with the text it had. See [DeletedNote]. */
@Entity(indices = [Index(value = ["revision"])])
data class DeletedLabel(
    @PrimaryKey val syncId: String,
    val value: String,
    val revision: Long,
    val deletedTimestamp: Long,
    val origin: String?,
)

/**
 * The state of the tracking of the changes, a single row ([id] 0).
 *
 * @property revision a counter of the changes of this database: each change of a note or of a label
 *   adds one to it, and stamps it on what changed. It only grows, and has nothing to do with the
 *   clock.
 * @property remoteOrigin the device whose changes are being applied ([applyRemoteChanges]), `null`
 *   the rest of the time
 * @property databaseId the identity of this database, random, made with it: a database made anew
 *   (data of the app cleared, app installed again) has another one, and its revisions start again
 */
@Entity
data class SyncState(
    @PrimaryKey val id: Int,
    val revision: Long,
    val remoteOrigin: String?,
    val databaseId: String,
)

/**
 * The fingerprint of the file of an attachment, computed by [AttachmentHashes] (never on the main
 * thread) and kept while the file has this [size] and this date ([lastModified]).
 *
 * @property subfolder the folder of the attachment ([com.klaver.notes.utils.SUBFOLDER_IMAGES],
 *   SUBFOLDER_FILES or SUBFOLDER_AUDIOS)
 * @property name the name of its file (FileAttachment.localName, Audio.name)
 * @property sha256 SHA-256 of the content of the file, 64 hexadecimal characters in lower case
 */
@Entity(primaryKeys = ["subfolder", "name"], indices = [Index(value = ["sha256"])])
data class AttachmentHash(
    val subfolder: String,
    val name: String,
    val sha256: String,
    val size: Long,
    val lastModified: Long,
)
