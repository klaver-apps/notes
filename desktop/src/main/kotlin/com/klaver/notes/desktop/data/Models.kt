package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteLabel
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncLabel
import java.security.SecureRandom

/**
 * A note as the computer keeps it.
 *
 * @property id the identity of the note on every device (the `syncId` of the Android app). On the
 *   computer it is also the key of the note: there is no other id
 * @property revision the value of the counter of changes of this database when the note was last
 *   changed (see [NotesReader.revision])
 * @property origin the device this last change was received from, `null` for a change made on this
 *   computer
 */
data class StoredNote(val id: String, val note: Note, val revision: Long, val origin: String?)

/** The trace of a note deleted for good (never of a note put in the bin, which is only moved). */
data class DeletedNote(
    val id: String,
    val revision: Long,
    val deletedTimestamp: Long,
    val origin: String?,
)

/**
 * A label as the computer keeps it.
 *
 * @property id its identity on every device, kept when it is renamed
 * @property value its text, the key the notes name it by ([Note.labels])
 * @property order its place among the labels: the highest first, then by text
 */
data class StoredLabel(
    val id: String,
    val value: String,
    val order: Int,
    val revision: Long,
    val origin: String?,
) {
    fun toNoteLabel() = NoteLabel(value, order)

    fun toSyncLabel() = SyncLabel(id, value, order)
}

/** The trace of a deleted label, with the text it had. */
data class DeletedLabel(
    val id: String,
    val value: String,
    val revision: Long,
    val deletedTimestamp: Long,
    val origin: String?,
)

/**
 * What the computer knows of the file of an attachment (kept encrypted in the folder of the
 * attachments, see [AttachmentStore]).
 *
 * @property name the name of its file, the same on every device (`NoteFile.localName`,
 *   `NoteAudio.name`)
 * @property sha256 SHA-256 of its content, 64 hexadecimal characters in lower case
 * @property size bytes of its content
 */
data class StoredAttachment(
    val kind: AttachmentKind,
    val name: String,
    val sha256: String,
    val size: Long,
) {
    fun toRef() = SyncAttachmentRef(kind, name, sha256, size)
}

/**
 * Where the synchronisation stands with a paired device. The bases of the merge are kept next to it
 * ([NotesReader.noteBase], [NotesReader.labelsBase]).
 *
 * @property device the identity of the device (`PairedDevice.id`, the `origin` of its changes)
 * @property databaseId the identity of its database the last time ([receivedRevision] is about this
 *   one): another one means its revisions started again
 * @property receivedRevision the revision of the device up to which this computer has applied its
 *   changes
 * @property acknowledgedRevision the revision of this computer up to which the device has
 *   acknowledged the changes
 * @property lastSyncTimestamp when the last synchronisation with it ended well (milliseconds, clock
 *   of this computer), `null` if never
 * @property sentRevision the revision of this computer up to which its changes were sent to the
 *   device (`SyncPeerState.sentRevision`), `null` if not kept yet (a row of the schema 2)
 * @property seenRevision the highest revision of the device of which something was written here
 *   (`SyncPeerState.seenRevision`), `null` if not kept yet
 */
data class DeviceSync(
    val device: String,
    val databaseId: String? = null,
    val receivedRevision: Long = 0,
    val acknowledgedRevision: Long = 0,
    val lastSyncTimestamp: Long? = null,
    val sentRevision: Long? = null,
    val seenRevision: Long? = null,
)

/** Which notes a list shows. See [NotesReader.notes]. */
data class NoteQuery(
    /** The notes of these folders, in the order NOTES, ARCHIVED, DELETED. */
    val folders: Set<NoteFolder> = setOf(NoteFolder.NOTES),
    val labels: LabelFilter = LabelFilter.Any,
    /**
     * `false`: the notes that are not hidden; `true`: the hidden notes only (to ask for only once
     * the user has unlocked them).
     */
    val hidden: Boolean = false,
    /**
     * Kept if not empty: the notes whose title, text or items contain it, whatever the case; and,
     * when the notes are not narrowed to a label ([LabelFilter.Any]), those with a label that
     * contains it.
     */
    val keyword: String = "",
    val sort: NoteSort = NoteSort(),
) {
    companion object {
        /** The view of a label of the Android app: its notes and its archived notes. */
        fun ofLabel(label: String, sort: NoteSort = NoteSort()) =
            NoteQuery(
                folders = setOf(NoteFolder.NOTES, NoteFolder.ARCHIVED),
                labels = LabelFilter.Label(label),
                sort = sort,
            )
    }
}

sealed interface LabelFilter {
    /** Whatever their labels. */
    data object Any : LabelFilter

    /** The notes without label. */
    data object None : LabelFilter

    /** The notes that have this label. */
    data class Label(val value: String) : LabelFilter
}

enum class NoteSortBy {
    TITLE,
    CREATION_DATE,
    MODIFIED_DATE,
    COLOR,
}

enum class SortDirection {
    ASC,
    DESC,
}

/**
 * The order of the notes of a list, as in the Android app: the pinned notes first, then by [by];
 * the default is the one of the Android app (the last created first).
 */
data class NoteSort(
    val by: NoteSortBy = NoteSortBy.CREATION_DATE,
    val direction: SortDirection = SortDirection.DESC,
) {
    /** The order inside a folder, pinned notes first. */
    val comparator: Comparator<StoredNote>
        get() {
            val byCriterion: Comparator<StoredNote> =
                when (by) {
                    NoteSortBy.TITLE -> compareBy { it.note.title }
                    NoteSortBy.CREATION_DATE -> compareBy { it.note.timestamp }
                    NoteSortBy.MODIFIED_DATE -> compareBy { it.note.modifiedTimestamp }
                    NoteSortBy.COLOR -> compareBy { it.note.color }
                }
            val directed =
                if (direction == SortDirection.ASC) byCriterion else byCriterion.reversed()
            // Always the same order for the same notes: the last changed first, then the id
            return compareByDescending<StoredNote> { it.note.pinned }
                .then(directed)
                .thenByDescending { it.note.modifiedTimestamp }
                .thenBy { it.id }
        }
}

private val idRandom = SecureRandom()

/**
 * A new identity for a note or a label: 128 random bits, 32 hexadecimal characters, the form the
 * Android app gives.
 */
fun newSyncId(): String =
    ByteArray(SYNC_ID_BYTES).also(idRandom::nextBytes).joinToString("") { "%02x".format(it) }

/**
 * Whether this can be the identity of a note or of a label (same rule as the Android app): a short
 * plain text, never empty.
 */
fun String.isSyncId(): Boolean =
    length in SYNC_ID_MIN_LENGTH..SYNC_ID_MAX_LENGTH &&
        all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it == '-' }

private const val SYNC_ID_BYTES = 16
private const val SYNC_ID_MIN_LENGTH = 16
private const val SYNC_ID_MAX_LENGTH = 64
