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
 * the attachments are asked for with [SyncAttachmentRequest].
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
) : SyncMessage

/**
 * All the labels of the sending device, and those it deleted: the labels are few, they are always
 * sent whole and merged as a whole ([com.klaver.notes.shared.merge.mergeLabels]). To send before
 * the notes, whose labels are named by their text.
 *
 * @property deleted the identities of the labels deleted on the device (its traces of deletion)
 */
@Serializable
@SerialName("labels")
data class SyncLabels(val labels: List<SyncLabel>, val deleted: List<String> = emptyList()) :
    SyncMessage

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
 */
@Serializable
@SerialName("changes")
data class SyncChanges(
    val notes: List<SyncNoteChange> = emptyList(),
    val deleted: List<SyncNoteDeletion> = emptyList(),
    val upTo: Long,
    val more: Boolean = false,
) : SyncMessage

/**
 * A note as it is now on the sending device.
 *
 * @property id the identity of the note on every device
 * @property revision the revision of its last change on the sending device
 * @property attachments the fingerprint of the file of each attachment of [note] (images, files,
 *   recordings): the receiver asks for those it doesn't have
 */
@Serializable
data class SyncNoteChange(
    val id: String,
    val revision: Long = 0,
    val note: Note,
    val attachments: List<SyncAttachmentRef> = emptyList(),
)

/**
 * A note deleted for good (not a note put in the bin, which is a change of its folder).
 *
 * @property timestamp the date of the deletion on the clock of the sending device, for information
 */
@Serializable
data class SyncNoteDeletion(val id: String, val revision: Long = 0, val timestamp: Long = 0)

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
 * @property offset the bytes already received, to go on after an interruption
 */
@Serializable
@SerialName("attachment-request")
data class SyncAttachmentRequest(val sha256: String, val offset: Long = 0) : SyncMessage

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
