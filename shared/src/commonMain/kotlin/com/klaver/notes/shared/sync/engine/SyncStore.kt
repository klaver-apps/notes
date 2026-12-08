package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.merge.LabelMerge
import com.klaver.notes.shared.merge.LabelSet
import com.klaver.notes.shared.merge.NoteCopy
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentName
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.shared.sync.SyncNoteDeletion

/**
 * Where the synchronisation stands with a paired device, kept by each device for each other one.
 *
 * @property databaseId the identity of the database of the other device that [receivedRevision] is
 *   about; `null` while nothing was ever exchanged with it
 * @property receivedRevision the revision of the other device up to which its changes are applied
 *   here (the `received` of `SyncHello`)
 * @property acknowledgedRevision the revision of this device up to which the other one acknowledged
 *   the changes: the traces of deletion up to it are not needed for this device any more
 * @property sentRevision the revision of this device up to which its changes were sent to the other
 *   one, kept before they are sent ([SyncStore.sent]): the other device can't have got changes
 *   beyond it from this database. If it says it did, an older copy of this database was put back
 *   and written since: its revisions are not those the other device got. `null` when the device
 *   doesn't keep it (nothing is told from it then)
 * @property seenRevision the highest revision of the other device of which something was written
 *   here ([IncomingPlan.seenUpTo]): at least [receivedRevision], more while a message of notes is
 *   only applied in part (a note of it waits for its editor). What is compared with the
 *   [sentRevision] of the other device; `null` when the device doesn't keep it ([receivedRevision]
 *   is compared then)
 * @property lastSyncTimestamp when both devices last had everything of each other (milliseconds,
 *   clock of this device), `null` if never
 */
data class SyncPeerState(
    val databaseId: String? = null,
    val receivedRevision: Long = 0,
    val acknowledgedRevision: Long = 0,
    val lastSyncTimestamp: Long? = null,
    val sentRevision: Long? = null,
    val seenRevision: Long? = null,
)

/**
 * A note of this device as it is sent.
 *
 * @property id its identity on every device
 * @property revision the revision of its last change on this device
 * @property attachments the fingerprint of each of its files that this device holds
 */
data class LocalNote(
    val id: String,
    val revision: Long,
    val note: Note,
    val attachments: List<SyncAttachmentRef> = emptyList(),
)

/**
 * What changed on this device after a revision, read in one consistent state.
 *
 * @property notes the notes changed, the oldest change first, at most the number asked for. Notes
 *   may share a revision (a store should give each its own, a database of Android migrated before
 *   the sous-étape 26 doesn't): the session asks for more until it holds all those of the last
 *   revision it sends, and never goes on from a revision it sent in part
 * @property deleted the notes deleted for good, the oldest first, all of them
 * @property revision the counter of changes of this device when this was read
 * @property moreNotes whether other notes changed after the last one of [notes]; never `true` with
 *   no note in [notes] (the session goes on from the revision of the last one)
 */
data class LocalChanges(
    val notes: List<LocalNote>,
    val deleted: List<SyncNoteDeletion>,
    val revision: Long,
    val moreNotes: Boolean,
)

/** What a device writes of a note after the merge of a version received. */
sealed interface NoteWrite {
    /**
     * Writes [note].
     *
     * @property asLocal `false`: written as a change received from the other device, which holds
     *   this version already (never sent back to it); `true`: written as a change of this device,
     *   which the other one doesn't have yet
     */
    data class Put(val note: Note, val asLocal: Boolean) : NoteWrite

    /** Deletes the note for good, as a deletion received from the other device. */
    data object Delete : NoteWrite

    /**
     * Nothing changes, but the other device must be sent what this one holds: the note, or the
     * trace of its deletion if this device doesn't have the note (made if it holds none), takes a
     * new revision as a change of this device. It is then sent like any change, and sent again
     * until it is acknowledged, whatever happens to the channel.
     */
    data object Touch : NoteWrite
}

/**
 * What to do of one note received.
 *
 * @property expectedRevision the revision the note of this device had when the merge was computed,
 *   `null` if this device didn't have the note: the step is only applied if it is still so
 * @property write what to write, `null` to leave the note as it is
 * @property base the version to keep as the base of the next merge with this device, `null` to
 *   forget the one kept
 * @property copies notes to create as changes of this device (versions that could not be merged),
 *   their files copied first (those this device holds). A copy this device has already, or had and
 *   deleted (the same versions were merged before), is left as it is
 * @property wanted the files of the note that this device doesn't have, to ask for
 */
data class NoteStep(
    val id: String,
    val expectedRevision: Long?,
    val write: NoteWrite?,
    val base: Note?,
    val copies: List<NoteCopy> = emptyList(),
    val wanted: List<SyncAttachmentRef> = emptyList(),
)

/**
 * What to apply of the changes received from a device, in one transaction.
 *
 * @property receivedUpTo when not `null`: every change of the other device up to this revision is
 *   now applied ([SyncPeerState.receivedRevision])
 * @property seenUpTo when not `null`: the steps come from a message of the other device that went
 *   up to this revision ([SyncPeerState.seenRevision], which never goes back and is never below
 *   [receivedUpTo]); a device that doesn't keep it leaves it out
 */
data class IncomingPlan(
    val steps: List<NoteStep>,
    val receivedUpTo: Long? = null,
    val seenUpTo: Long? = null,
)

/** A file being received. What is written is kept if the reception is cut short. */
interface IncomingAttachment {
    /** The bytes of the content held so far. */
    val length: Long

    fun write(bytes: ByteArray)

    /**
     * The content is whole: checks its fingerprint and makes it the file of each of [targets].
     *
     * @return `false` if the content doesn't have the fingerprint announced (it is dropped)
     */
    fun finish(targets: List<SyncAttachmentRef>): Boolean

    /** Without [finish]: what was received is kept for the next time. */
    fun close()
}

/** The content of a file being sent. */
interface AttachmentSource {
    /** The bytes of the whole content. */
    val size: Long

    /** Jumps [bytes] forward. */
    fun skip(bytes: Long)

    /** Reads up to [length] bytes into [buffer] from [offset]; returns how many, -1 at the end. */
    fun read(buffer: ByteArray, offset: Int, length: Int): Int

    fun close()
}

/**
 * What the synchronisation ([SyncSession]) reads and writes on a device: its notes, its labels, the
 * tracking of their changes, what it keeps for each paired device, the files of the attachments.
 * Implemented over the Room database on Android and over the database of the desktop app;
 * [MemorySyncStore] is the reference.
 *
 * Every function blocks, and is called by one thread at a time for one session. Every write is one
 * transaction: done whole, or not at all if it throws.
 *
 * `peer` is the identity of the other device (`PeerDevice.id`), the origin of the changes it sends.
 */
interface SyncStore {
    /** The identity of the database of this device, made with it. */
    fun databaseId(): String

    /** The counter of changes of this device now. */
    fun revision(): Long

    fun peerState(peer: String): SyncPeerState?

    /** Keeps [state]; the bases kept for [peer] are not touched. */
    fun putPeerState(peer: String, state: SyncPeerState)

    /**
     * Forgets the bases and the state kept for [peer], and that the notes and the labels received
     * from it came from it (they are sent to it like the others): everything is compared again.
     */
    fun resetPeer(peer: String)

    // Labels

    /** The labels of this device and the identities of those it deleted. */
    fun labels(): LabelSet

    /** The labels after the last merge with [peer] (`LabelMerge.labels`), `null` if never. */
    fun labelsBase(peer: String): List<SyncLabel>?

    /**
     * Applies the merge of the labels, as changes received from [peer]: renames the labels in the
     * notes (`localRenames`) and makes the labels of this device those of `merge.labels` (identity,
     * text, order). The bases of the notes are not touched: they are kept with the identities of
     * their labels (see [noteBase]).
     *
     * A note that holds changes [peer] doesn't have yet (changed here after the revision it
     * acknowledged, and not by a change received from it) is renamed as a change of this device: it
     * stays to send.
     *
     * @param expected the labels the merge was computed from
     * @param keepAsBase whether `merge.labels` become the base of the next merge with [peer] (the
     *   other device holds the same labels); else the base kept is left as it is
     * @return `false`, nothing done, if the labels of this device are not [expected] any more
     */
    fun applyLabels(
        peer: String,
        expected: LabelSet,
        merge: LabelMerge,
        keepAsBase: Boolean,
    ): Boolean

    // Notes

    /**
     * What changed after the revision [since], without what was received from [peer].
     *
     * @param limit the most notes to return
     */
    fun changesSince(peer: String, since: Long, limit: Int): LocalChanges

    /**
     * How many notes changed and notes deleted for good after the revision [since], without what
     * was received from [peer]: what is left to send, for the progress the screens show
     * ([SyncSession.amount]). A store counts them in its database; this reads them, page by page.
     */
    fun changesCount(peer: String, since: Long): Int {
        var page = changesSince(peer, since, COUNT_PAGE)
        var count = page.deleted.size + page.notes.size
        while (page.moreNotes) {
            page = changesSince(peer, page.notes.last().revision, COUNT_PAGE)
            count += page.notes.size
        }
        return count
    }

    /** The note [id] as it is now, `null` if this device doesn't have it. */
    fun localNote(id: String): LocalNote?

    /** The trace of the deletion of the note [id] on this device, `null` if it holds none. */
    fun deletion(id: String): SyncNoteDeletion?

    /**
     * The last version of the note [id] that this device and [peer] both held, if kept: as it was
     * given to [applyIncoming] or [acknowledged], which is not a note to show (its labels are
     * written with their identities, the session reads them back).
     */
    fun noteBase(peer: String, id: String): Note?

    /**
     * Whether the note [id] is open in an editor on this device, which will save it over anything
     * written meanwhile: what is received for it waits until it is closed.
     */
    fun isEditing(id: String): Boolean

    /**
     * Applies [plan].
     *
     * A note of the plan open in an editor is looked for again here, in the transaction that
     * writes: an editor that opened it since [isEditing] was asked has read the version of before,
     * and would save it over what is written now. (On its side the editor declares the note held
     * before it reads it.)
     *
     * @return `false`, nothing done, if a note is not at the revision its step expects (changed on
     *   this device meanwhile) or is open in an editor now: the merge is to be computed again
     */
    fun applyIncoming(peer: String, plan: IncomingPlan): Boolean

    /**
     * [peer] acknowledged the changes sent up to the revision [upTo]
     * ([SyncPeerState.acknowledgedRevision], which never goes back: a lower [upTo] leaves it as it
     * is): each version sent becomes the base of its note ([bases]: identity and version, `null`
     * for a deletion sent, which forgets the base).
     */
    fun acknowledged(peer: String, upTo: Long, bases: List<Pair<String, Note?>>)

    /**
     * The changes of this device up to the revision [upTo] are about to be sent to [peer]
     * ([SyncPeerState.sentRevision], which never goes back: a lower [upTo] leaves it as it is).
     * Kept before anything is sent. A device that doesn't keep it does nothing.
     */
    fun sent(peer: String, upTo: Long)

    /** Both devices have everything of each other: keeps the date. */
    fun markSynced(peer: String, timestamp: Long)

    // Attachments

    /** Whether this device holds the file [name] of the attachments of this kind. */
    fun hasAttachment(kind: AttachmentKind, name: String): Boolean

    /**
     * If this device holds a file of the content [ref].sha256 under another name, makes a copy of
     * it the file [ref].name. Returns whether the file is there now.
     */
    fun adoptAttachment(ref: SyncAttachmentRef): Boolean

    /**
     * The files that notes of this device name and that it doesn't hold yet, as they were announced
     * (kept by [applyIncoming]); those no note names any more are forgotten.
     */
    fun pendingAttachments(): List<SyncAttachmentRef>

    /**
     * The files that notes of this device name, that it doesn't hold and whose fingerprint it
     * doesn't know (not among [pendingAttachments]): to ask the other device about.
     */
    fun unknownAttachments(): List<SyncAttachmentName>

    /** Keeps [refs] among [pendingAttachments]: files to get, with their fingerprints. */
    fun wantAttachments(refs: List<SyncAttachmentRef>)

    /** The fingerprint of the file [name] of this device, `null` if it doesn't hold it. */
    fun attachmentRef(kind: AttachmentKind, name: String): SyncAttachmentRef?

    /** Starts or goes on receiving the content [sha256]. */
    fun receiveAttachment(sha256: String): IncomingAttachment

    /** The content [sha256] to send, `null` if this device doesn't hold it. */
    fun openAttachment(sha256: String): AttachmentSource?
}

private const val COUNT_PAGE = 200
