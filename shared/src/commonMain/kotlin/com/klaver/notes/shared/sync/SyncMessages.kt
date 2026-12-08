package com.klaver.notes.shared.sync

import com.klaver.notes.shared.model.Note
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What two paired devices tell each other to synchronise their notes. A message is written and read
 * by [SyncFormat] (JSON, with the version of the format); the transport carries it as it is. The
 * content of the attachments is not in the messages: it follows a [SyncAttachmentData], as raw
 * bytes.
 *
 * The messages say what a device has; the order in which they are sent is up to the engine of the
 * synchronisation. A usual session: each device sends [SyncHello], then [SyncLabels], then its
 * [SyncChanges] since what the other acknowledged, and answers those of the other with a [SyncAck];
 * the attachments are asked for with [SyncAttachmentRequest]; a device with nothing left to send
 * says so with [SyncSettled]. The order is the one of
 * [com.klaver.notes.shared.sync.engine.SyncSession].
 */
@Serializable sealed interface SyncMessage

/**
 * The first message of a session: who the device is and where it stands.
 *
 * @property device the stable identity of the sending device (the `origin` of the changes it sends)
 * @property database the identity of its database: another one than last time means its revisions
 *   started again, everything must be compared again with it
 * @property version the version of the format it writes and reads ([SyncFormat.VERSION])
 * @property readableSince the oldest version able to read what it writes
 *   ([SyncFormat.READABLE_SINCE]); see [SyncFormat.compatible]
 * @property revision its counter of changes now
 * @property received the last revision of the receiver whose changes the sender has got and
 *   applied: the receiver sends what changed since. 0: everything
 * @property receivedDatabase the [database] of the receiver that [received] is about, `null` if the
 *   sender never got anything from it
 * @property sent the last revision of the sender whose changes it sent to the receiver, kept before
 *   they were sent: a receiver that holds changes beyond it got them from this database before an
 *   older copy of it was put back, everything must be compared again. `null` when the sender
 *   doesn't keep it (format 1, or a device that doesn't track it)
 * @property seen the highest revision of the receiver of which the sender wrote something: at least
 *   [received], more when a message of notes was only applied in part. What the receiver compares
 *   with how far it sent. `null` when the sender doesn't keep it ([received] is compared)
 * @property acknowledged the last revision of the sender whose changes the receiver acknowledged: a
 *   receiver that has not got that far is an older copy of the database that did (format 2; 0 from
 *   a format 1, which tells nothing)
 */
@Serializable
@SerialName("hello")
data class SyncHello(
    val device: String,
    val database: String,
    val version: Int = SyncFormat.VERSION,
    val readableSince: Int = SyncFormat.READABLE_SINCE,
    val revision: Long = 0,
    val received: Long = 0,
    val receivedDatabase: String? = null,
    val sent: Long? = null,
    val seen: Long? = null,
    val acknowledged: Long = 0,
) : SyncMessage

/**
 * All the labels of the sending device, and those it deleted: the labels are few, they are always
 * sent whole and merged as a whole ([com.klaver.notes.shared.merge.mergeLabels]). To send before
 * the notes, whose labels are named by their text.
 *
 * @property deleted the identities of the labels deleted on the device (its traces of deletion)
 * @property base the fingerprint of the labels the sender keeps as the base of the merge with the
 *   receiver ([com.klaver.notes.shared.sync.engine.labelsFingerprint]), empty if it keeps none. The
 *   receiver only merges against its own base if it is the same one: two devices that don't agree
 *   on what they last had in common (a session cut short) merge without base, both alike
 */
@Serializable
@SerialName("labels")
data class SyncLabels(
    val labels: List<SyncLabel>,
    val deleted: List<String> = emptyList(),
    val base: String = "",
) : SyncMessage

/**
 * @property id the identity of the label on every device, kept when it is renamed
 * @property value its text
 * @property order its place among the labels
 */
@Serializable data class SyncLabel(val id: String, val value: String, val order: Int = 0)

/**
 * Notes changed and notes deleted for good on the sending device, in the order of their revisions.
 *
 * @property upTo the receiver has, once this message is applied, every change of the sender up to
 *   this revision (what it acknowledges with [SyncAck])
 * @property more whether other messages follow for the changes that are left
 * @property left with [more]: how many notes changed and notes deleted for good follow in other
 *   messages, as the sender counted them when it sent this one (format 4, information only: the
 *   receiver shows how far the synchronisation is,
 *   [com.klaver.notes.shared.sync.engine.SyncAmount]); `null` from an app of before, which doesn't
 *   tell it
 */
@Serializable
@SerialName("changes")
data class SyncChanges(
    val notes: List<SyncNoteChange> = emptyList(),
    val deleted: List<SyncNoteDeletion> = emptyList(),
    val upTo: Long,
    val more: Boolean = false,
    val left: Int? = null,
) : SyncMessage

/**
 * A note as it is now on the sending device.
 *
 * @property id the identity of the note on every device
 * @property revision the revision of its last change on the sending device
 * @property attachments the fingerprint of the file of each attachment of [note] (images, files,
 *   recordings): the receiver asks for those it doesn't have
 * @property labelIds the identity of each label of [note] ([Note.labels], same order; an empty text
 *   for a label that has none): the receiver gives the note the text its own label of this identity
 *   has now, whatever was renamed on either device while the note was on its way
 * @property after this version was made after the sender merged the version of this note that was
 *   in the [SyncChanges] number [after] of the receiver (counted from 1 in the session): it comes
 *   from that version, even if the acknowledgement of that message is not there yet. 0: none
 */
@Serializable
data class SyncNoteChange(
    val id: String,
    val revision: Long = 0,
    val note: Note,
    val attachments: List<SyncAttachmentRef> = emptyList(),
    val labelIds: List<String> = emptyList(),
    val after: Long = 0,
)

/**
 * A note deleted for good (not a note put in the bin, which is a change of its folder).
 *
 * @property timestamp the date of the deletion on the clock of the sending device, for information
 * @property after see [SyncNoteChange.after]: the note was deleted after the sender had merged that
 *   version of it
 */
@Serializable
data class SyncNoteDeletion(
    val id: String,
    val revision: Long = 0,
    val timestamp: Long = 0,
    val after: Long = 0,
)

@Serializable
enum class AttachmentKind {
    IMAGE,
    FILE,
    AUDIO,
}

/**
 * The content of an attachment, named by its fingerprint.
 *
 * @property name the name of its file (`NoteFile.localName`, `NoteAudio.name`)
 * @property sha256 SHA-256 of the content, 64 hexadecimal characters in lower case
 * @property size bytes
 */
@Serializable
data class SyncAttachmentRef(
    val kind: AttachmentKind,
    val name: String,
    val sha256: String,
    val size: Long = 0,
)

/**
 * The answer to [SyncChanges]: the receiver applied the changes up to the revision [upTo].
 *
 * For every note of these changes, the version sent is now the common base of the two devices
 * ([com.klaver.notes.shared.merge.NoteMerge.base]): the receiver holds it, or a version merged from
 * it.
 *
 * @property merged the identities of the notes it didn't take as they were sent (merged with its
 *   own changes, or kept though deleted): its version of them follows in its own changes
 */
@Serializable
@SerialName("ack")
data class SyncAck(val upTo: Long, val merged: List<String> = emptyList()) : SyncMessage

/**
 * Asks for the content of an attachment.
 *
 * The other properties are information only (format 4), for the device that sends the files to show
 * how far the synchronisation is ([com.klaver.notes.shared.sync.engine.SyncAmount]); `null` from an
 * app of before, which doesn't tell them.
 *
 * @property offset the bytes already received, to go on after an interruption
 * @property size the bytes of the whole content, as the notes of the asker give it
 * @property more how many other files the asker still wants after this one
 * @property moreBytes the bytes of these other files
 */
@Serializable
@SerialName("attachment-request")
data class SyncAttachmentRequest(
    val sha256: String,
    val offset: Long = 0,
    val size: Long? = null,
    val more: Int? = null,
    val moreBytes: Long? = null,
) : SyncMessage

/**
 * Announces [length] bytes of the content of an attachment, from [offset], that follow this message
 * on the channel.
 *
 * @property size the size of the whole content; -1 if the device doesn't have it (any more)
 */
@Serializable
@SerialName("attachment")
data class SyncAttachmentData(
    val sha256: String,
    val size: Long,
    val offset: Long = 0,
    val length: Long = 0,
) : SyncMessage

/**
 * The sending device has nothing more to send for now: its changes are sent and acknowledged, those
 * it received are applied, no attachment is on its way in either direction. Sent again each time it
 * comes back to rest. When both devices are at rest and each one has seen everything the other
 * sent, the synchronisation is done (until the next change).
 *
 * @property seen how many messages of the receiver the sender had read when it came to rest, these
 *   messages of rest not counted: the receiver knows whether the sender has read all it sent
 */
@Serializable @SerialName("settled") data class SyncSettled(val seen: Long = 0) : SyncMessage

/** The file [name] of the attachments of kind [kind]. */
@Serializable data class SyncAttachmentName(val kind: AttachmentKind, val name: String)

/**
 * Asks for the fingerprints of files that notes of the sender name and that it doesn't hold, when
 * they were not given with the notes (the device that sent the notes didn't hold the files then).
 * Answered by a [SyncAttachmentFiles] with those the receiver holds.
 */
@Serializable
@SerialName("attachment-query")
data class SyncAttachmentQuery(val files: List<SyncAttachmentName>) : SyncMessage

/**
 * The fingerprints of files the sender holds: the answer to a [SyncAttachmentQuery] ([answer] is
 * then set, the list has the files asked for that the sender holds), or the files of notes it sent
 * before it held them.
 */
@Serializable
@SerialName("attachment-files")
data class SyncAttachmentFiles(
    val files: List<SyncAttachmentRef> = emptyList(),
    val answer: Boolean = false,
) : SyncMessage
