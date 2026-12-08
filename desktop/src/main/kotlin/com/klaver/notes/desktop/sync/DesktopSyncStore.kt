package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.desktop.data.DeviceSync
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.StoredAttachment
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.shared.merge.LabelMerge
import com.klaver.notes.shared.merge.LabelSet
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.withLabelsRenamed
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentName
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.shared.sync.SyncNoteDeletion
import com.klaver.notes.shared.sync.engine.AttachmentSource
import com.klaver.notes.shared.sync.engine.IncomingAttachment
import com.klaver.notes.shared.sync.engine.IncomingPlan
import com.klaver.notes.shared.sync.engine.LocalChanges
import com.klaver.notes.shared.sync.engine.LocalNote
import com.klaver.notes.shared.sync.engine.NoteWrite
import com.klaver.notes.shared.sync.engine.SyncPeerState
import com.klaver.notes.shared.sync.engine.SyncStore
import com.klaver.notes.shared.sync.engine.isFingerprint
import java.io.IOException
import java.io.InputStream

/**
 * The data of the desktop app as the synchronisation reads and writes it ([SyncStore]): the notes
 * and the labels of the database (through `NotesWriter`, which tracks the changes), what is kept
 * for each paired device, and the encrypted files of the attachments.
 *
 * The files of a note deleted by another device are left in place: `AttachmentStore.deleteUnused`
 * removes them later, as for a note deleted on this computer ("Undo").
 */
class DesktopSyncStore(storage: NotesStorage) : SyncStore {
    private val database = storage.database
    private val attachments = storage.attachments
    private val pageTexts = storage.pageTexts

    override fun databaseId(): String = database.readBlocking { databaseId() }

    override fun revision(): Long = database.readBlocking { revision() }

    override fun peerState(peer: String): SyncPeerState? =
        database
            .readBlocking { device(peer) }
            ?.let {
                SyncPeerState(
                    it.databaseId,
                    it.receivedRevision,
                    it.acknowledgedRevision,
                    it.lastSyncTimestamp,
                    it.sentRevision,
                    it.seenRevision,
                )
            }

    override fun putPeerState(peer: String, state: SyncPeerState) {
        database.writeBlocking {
            putDevice(
                DeviceSync(
                    peer,
                    state.databaseId,
                    state.receivedRevision,
                    state.acknowledgedRevision,
                    state.lastSyncTimestamp,
                    state.sentRevision,
                    state.seenRevision,
                )
            )
        }
    }

    override fun resetPeer(peer: String) {
        database.writeBlocking { resetDevice(peer) }
    }

    // Labels

    override fun labels(): LabelSet = database.readBlocking {
        LabelSet(
            labels().map { it.toSyncLabel() },
            deletedLabelsSince(0).mapTo(HashSet()) { it.id },
        )
    }

    override fun labelsBase(peer: String): List<SyncLabel>? = database.readBlocking {
        labelsBase(peer)
    }

    override fun applyLabels(
        peer: String,
        expected: LabelSet,
        merge: LabelMerge,
        keepAsBase: Boolean,
    ): Boolean =
        database.writeBlocking(peer) {
            val current =
                LabelSet(
                    labels().map { it.toSyncLabel() },
                    deletedLabelsSince(0).mapTo(HashSet()) { it.id },
                )
            if (current != expected) return@writeBlocking false
            if (merge.localRenames.isNotEmpty()) {
                val acknowledged = device(peer)?.acknowledgedRevision ?: 0
                for (stored in allNotes()) {
                    val renamed = stored.note.withLabelsRenamed(merge.localRenames)
                    if (renamed == stored.note) continue
                    // A note with changes the other device doesn't have yet stays to send
                    val held = stored.origin == peer || stored.revision <= acknowledged
                    if (held) putNote(stored.id, renamed)
                    else asLocal { putNote(stored.id, renamed) }
                }
            }
            replaceLabels(merge.labels)
            if (keepAsBase) setLabelsBase(peer, merge.labels)
            true
        }

    // Notes

    override fun changesSince(peer: String, since: Long, limit: Int): LocalChanges {
        class Read(
            val notes: List<StoredNote>,
            val deleted: List<SyncNoteDeletion>,
            val revision: Long,
        )
        val read = database.readBlocking {
            Read(
                noteChangesSince(since, exceptOrigin = peer, limit = limit + 1),
                deletedNotesSince(since, exceptOrigin = peer).map {
                    SyncNoteDeletion(it.id, it.revision, it.deletedTimestamp)
                },
                revision(),
            )
        }
        return LocalChanges(
            notes = read.notes.take(limit).map(::local),
            deleted = read.deleted,
            revision = read.revision,
            moreNotes = read.notes.size > limit,
        )
    }

    override fun changesCount(peer: String, since: Long): Int = database.readBlocking {
        changesCountSince(since, exceptOrigin = peer)
    }

    private fun local(stored: StoredNote) =
        LocalNote(
            stored.id,
            stored.revision,
            stored.note,
            stored.note.attachmentNames().mapNotNull { (kind, name) -> attachmentRef(kind, name) },
        )

    override fun localNote(id: String): LocalNote? =
        database.readBlocking { note(id) }?.let(::local)

    override fun deletion(id: String): SyncNoteDeletion? =
        database
            .readBlocking { deletedNote(id) }
            ?.let { SyncNoteDeletion(it.id, it.revision, it.deletedTimestamp) }

    override fun noteBase(peer: String, id: String): Note? = database.readBlocking {
        noteBase(peer, id)
    }

    override fun isEditing(id: String): Boolean = id in database.editing

    override fun applyIncoming(peer: String, plan: IncomingPlan): Boolean {
        // The files of the copies first: a note never names a file that could be there and isn't
        for (copy in plan.steps.flatMap { it.copies }) {
            val known = database.readBlocking {
                note(copy.id) != null || deletedNote(copy.id) != null
            }
            if (known) continue
            for (file in copy.files) {
                if (
                    !AttachmentStore.isSafeName(file.from) || !AttachmentStore.isSafeName(file.to)
                ) {
                    continue
                }
                if (
                    attachments.exists(file.kind, file.from) &&
                        !attachments.exists(file.kind, file.to)
                ) {
                    attachments.copy(file.kind, file.from, file.to)
                }
            }
        }
        val applied = write(peer, plan)
        // The copy of a document has files of texts of its own, copied above: searched too
        if (applied && plan.steps.any { step -> step.copies.any { it.note.pages.isNotEmpty() } }) {
            pageTexts.refresh()
        }
        return applied
    }

    private fun write(peer: String, plan: IncomingPlan): Boolean =
        database.writeBlocking(peer) {
            // Changed on this computer since the merge was computed: to compute again
            if (plan.steps.any { note(it.id)?.revision != it.expectedRevision }) {
                return@writeBlocking false
            }
            // Opened in an editor since the session looked
            if (plan.steps.any { it.id in database.editing }) return@writeBlocking false
            for (step in plan.steps) {
                for (copy in step.copies) {
                    // Made already, and maybe changed or deleted since: left as it is
                    if (note(copy.id) != null || deletedNote(copy.id) != null) continue
                    asLocal { putNote(copy.id, copy.note) }
                }
                when (val write = step.write) {
                    is NoteWrite.Put ->
                        if (write.asLocal) asLocal { putNote(step.id, write.note) }
                        else putNote(step.id, write.note)
                    NoteWrite.Delete -> deleteNote(step.id)
                    NoteWrite.Touch -> asLocal { touchNote(step.id) }
                    null -> Unit
                }
                setNoteBase(peer, step.id, step.base)
                for (ref in step.wanted) if (ref.isUsable()) putPendingAttachment(ref.stored())
            }
            plan.receivedUpTo?.let { upTo ->
                val state = device(peer) ?: DeviceSync(peer)
                if (upTo > state.receivedRevision) putDevice(state.copy(receivedRevision = upTo))
            }
            val seen = maxOf(plan.seenUpTo ?: 0, plan.receivedUpTo ?: 0)
            if (seen > 0) {
                val state = device(peer) ?: DeviceSync(peer)
                val before = state.seenRevision ?: state.receivedRevision
                if (state.seenRevision == null || seen > before) {
                    putDevice(state.copy(seenRevision = maxOf(before, seen)))
                }
            }
            true
        }

    override fun acknowledged(peer: String, upTo: Long, bases: List<Pair<String, Note?>>) {
        database.writeBlocking {
            for ((id, note) in bases) setNoteBase(peer, id, note)
            val state = device(peer) ?: DeviceSync(peer)
            if (upTo > state.acknowledgedRevision) {
                putDevice(state.copy(acknowledgedRevision = upTo))
            }
        }
    }

    override fun sent(peer: String, upTo: Long) {
        database.writeBlocking {
            val state = device(peer) ?: DeviceSync(peer)
            if (upTo > (state.sentRevision ?: -1)) putDevice(state.copy(sentRevision = upTo))
        }
    }

    override fun markSynced(peer: String, timestamp: Long) {
        database.writeBlocking {
            putDevice((device(peer) ?: DeviceSync(peer)).copy(lastSyncTimestamp = timestamp))
        }
    }

    // Attachments

    private fun SyncAttachmentRef.isUsable() =
        AttachmentStore.isSafeName(name) && sha256.isFingerprint() && size >= 0

    private fun SyncAttachmentRef.stored() = StoredAttachment(kind, name, sha256, size)

    /** A name that can't be a file of this computer is never asked for. */
    override fun hasAttachment(kind: AttachmentKind, name: String): Boolean =
        !AttachmentStore.isSafeName(name) || attachments.exists(kind, name)

    override fun adoptAttachment(ref: SyncAttachmentRef): Boolean {
        if (hasAttachment(ref.kind, ref.name)) return true
        val same = attachments.find(ref.sha256) ?: return false
        if (same.kind == ref.kind) {
            attachments.copy(same.kind, same.name, ref.name) ?: return false
        } else {
            attachments.open(same.kind, same.name).use { attachments.add(ref.kind, ref.name, it) }
        }
        database.writeBlocking { removePendingAttachment(ref.kind, ref.name) }
        // The file of the text of a page: the search knows it from now on
        if (ref.kind == AttachmentKind.FILE) pageTexts.refresh()
        return true
    }

    override fun pendingAttachments(): List<SyncAttachmentRef> {
        val (named, pending) =
            database.readBlocking { referencedAttachments() to pendingAttachments() }
        val (kept, done) =
            pending.partition {
                (it.kind to it.name) in named &&
                    AttachmentStore.isSafeName(it.name) &&
                    !attachments.exists(it.kind, it.name)
            }
        if (done.isNotEmpty()) {
            database.writeBlocking { done.forEach { removePendingAttachment(it.kind, it.name) } }
        }
        return kept.map { it.toRef() }
    }

    override fun unknownAttachments(): List<SyncAttachmentName> {
        val (named, pending) =
            database.readBlocking { referencedAttachments() to pendingAttachments() }
        val known = pending.mapTo(HashSet()) { it.kind to it.name }
        return named
            .filter { (kind, name) ->
                (kind to name) !in known &&
                    AttachmentStore.isSafeName(name) &&
                    !attachments.exists(kind, name)
            }
            .map { (kind, name) -> SyncAttachmentName(kind, name) }
    }

    override fun wantAttachments(refs: List<SyncAttachmentRef>) {
        val usable = refs.filter { it.isUsable() }
        if (usable.isEmpty()) return
        database.writeBlocking { usable.forEach { putPendingAttachment(it.stored()) } }
    }

    override fun attachmentRef(kind: AttachmentKind, name: String): SyncAttachmentRef? {
        if (!AttachmentStore.isSafeName(name)) return null
        return try {
            attachments.info(kind, name)?.toRef()
        } catch (_: IOException) {
            // A file that can't be read is not offered
            null
        }
    }

    override fun receiveAttachment(sha256: String): IncomingAttachment {
        val incoming = attachments.receive(sha256)
        return object : IncomingAttachment {
            override val length: Long
                get() = incoming.length

            override fun write(bytes: ByteArray) = incoming.write(bytes)

            override fun finish(targets: List<SyncAttachmentRef>): Boolean {
                val usable = targets.filter { it.isUsable() }
                val first = usable.firstOrNull()
                if (first == null) {
                    incoming.close()
                    return true
                }
                try {
                    incoming.finish(first.kind, first.name)
                } catch (_: IOException) {
                    // Not the content announced: dropped
                    return false
                }
                for (other in usable.drop(1)) adoptAttachment(other)
                database.writeBlocking {
                    usable.forEach { removePendingAttachment(it.kind, it.name) }
                }
                // The file of the text of a page: the search knows it from now on
                if (usable.any { it.kind == AttachmentKind.FILE }) pageTexts.refresh()
                return true
            }

            override fun close() = incoming.close()
        }
    }

    override fun openAttachment(sha256: String): AttachmentSource? {
        if (!sha256.isFingerprint()) return null
        val stored = attachments.find(sha256) ?: return null
        val stream: InputStream =
            try {
                attachments.open(stored.kind, stored.name)
            } catch (_: IOException) {
                return null
            }
        return object : AttachmentSource {
            override val size: Long = stored.size

            override fun skip(bytes: Long) {
                var left = bytes
                while (left > 0) {
                    val skipped = stream.skip(left)
                    if (skipped <= 0) break
                    left -= skipped
                }
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                stream.read(buffer, offset, length)

            override fun close() = stream.close()
        }
    }
}
