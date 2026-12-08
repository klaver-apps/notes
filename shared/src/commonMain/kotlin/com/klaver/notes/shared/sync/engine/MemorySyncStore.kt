package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.merge.LabelMerge
import com.klaver.notes.shared.merge.LabelSet
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.withLabelsRenamed
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentName
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.shared.sync.SyncNoteDeletion

/**
 * A device kept in memory: the reference of what a [SyncStore] does, with the tracking of the
 * changes of the two apps (a counter of changes, the revision and the origin of the last change of
 * each note, the traces of deletion). The tests of the synchronisation use it as a device, alone or
 * in front of a real one.
 *
 * The functions outside of [SyncStore] are what the user does on the device ([put], [delete],
 * [addLabel]…).
 *
 * @param fingerprint the fingerprint of a content, 64 hexadecimal characters; SHA-256 in front of a
 *   real device
 */
class MemorySyncStore(
    private val databaseId: String,
    private val fingerprint: (ByteArray) -> String,
    /**
     * Whether the device keeps how far it sent and how far it saw (`SyncPeerState.sentRevision`,
     * `seenRevision`); `false` stands for a device that doesn't (Notes Android before its database
     * 16).
     */
    private val keepsSent: Boolean = true,
) : SyncStore {

    class StoredNote(val note: Note, val revision: Long, var origin: String?)

    private class Deleted(val revision: Long, var origin: String?)

    private class StoredLabel(val label: SyncLabel, val revision: Long, var origin: String?)

    private var revision = 0L
    private val stored = LinkedHashMap<String, StoredNote>()
    private val deletedNotes = LinkedHashMap<String, Deleted>()
    private val storedLabels = LinkedHashMap<String, StoredLabel>()
    private val deletedLabels = LinkedHashSet<String>()
    private val peers = HashMap<String, SyncPeerState>()
    private val bases = HashMap<String, MutableMap<String, Note>>()
    private val labelBases = HashMap<String, List<SyncLabel>>()
    private val files = LinkedHashMap<Pair<AttachmentKind, String>, ByteArray>()
    private val pending = LinkedHashMap<Pair<AttachmentKind, String>, SyncAttachmentRef>()
    private val partial = HashMap<String, ByteArray>()

    /** The notes open in an editor ([SyncStore.isEditing]). */
    val editing = HashSet<String>()

    /**
     * How many times [applyIncoming] refuses a plan before taking one (a note changed meanwhile).
     */
    var refusals = 0

    // --- What the user does ---

    val notes: Map<String, Note>
        get() = stored.mapValues { it.value.note }

    val labelTexts: List<String>
        get() = sortedLabels().map { it.value }

    fun note(id: String): Note? = stored[id]?.note

    fun storedNote(id: String): StoredNote? = stored[id]

    fun isDeleted(id: String): Boolean = id in deletedNotes

    fun put(id: String, note: Note): Boolean = write(id, note, origin = null)

    /**
     * Writes [notes] that then share one revision. A store may hold such notes: those of an Android
     * database of before the tracking of the changes were all given the same revision when it was
     * migrated (sous-étape 26). A session must send them all, however many a message takes.
     */
    fun putTogether(notes: Map<String, Note>) {
        val shared = ++revision
        for ((id, note) in notes) {
            stored[id] = StoredNote(note.canonical(), shared, null)
            deletedNotes -= id
        }
    }

    fun delete(id: String): Boolean = remove(id, origin = null)

    fun addLabel(id: String, value: String) {
        val order = (storedLabels.values.maxOfOrNull { it.label.order } ?: -1) + 1
        storedLabels[id] = StoredLabel(SyncLabel(id, value, order), ++revision, null)
        deletedLabels -= id
    }

    fun renameLabel(oldValue: String, newValue: String) {
        val label = storedLabels.values.first { it.label.value == oldValue }.label
        renameInNotes(mapOf(oldValue to newValue), origin = null)
        storedLabels[label.id] = StoredLabel(label.copy(value = newValue), ++revision, null)
    }

    fun deleteLabel(value: String) {
        val label = storedLabels.values.first { it.label.value == value }.label
        renameInNotes(mapOf(value to null), origin = null)
        storedLabels -= label.id
        deletedLabels += label.id
        revision++
    }

    fun addAttachment(kind: AttachmentKind, name: String, content: ByteArray): SyncAttachmentRef {
        files[kind to name] = content
        return SyncAttachmentRef(kind, name, fingerprint(content), content.size.toLong())
    }

    fun removeAttachment(kind: AttachmentKind, name: String) {
        files -= kind to name
    }

    fun attachment(kind: AttachmentKind, name: String): ByteArray? = files[kind to name]

    fun base(peer: String, id: String): Note? = bases[peer]?.get(id)

    /** Forgets everything kept for [peer]: it is not paired any more. */
    fun forgetPeer(peer: String) = resetPeer(peer)

    /**
     * This device as it is now, to put back later: the copy of a database (a backup of the system,
     * a snapshot), with the same identity, the same revisions and what it keeps for each device.
     */
    fun copy(): MemorySyncStore {
        val copy = MemorySyncStore(databaseId, fingerprint, keepsSent)
        copy.revision = revision
        for ((id, note) in stored) copy.stored[id] =
            StoredNote(note.note, note.revision, note.origin)
        for ((id, it) in deletedNotes) copy.deletedNotes[id] = Deleted(it.revision, it.origin)
        for ((id, it) in storedLabels) {
            copy.storedLabels[id] = StoredLabel(it.label, it.revision, it.origin)
        }
        copy.deletedLabels += deletedLabels
        copy.peers += peers
        for ((peer, kept) in bases) copy.bases[peer] = HashMap(kept)
        copy.labelBases += labelBases
        copy.files += files
        copy.pending += pending
        copy.partial += partial
        return copy
    }

    private fun write(id: String, note: Note, origin: String?): Boolean {
        val canonical = note.canonical()
        if (stored[id]?.note == canonical) return false
        stored[id] = StoredNote(canonical, ++revision, origin)
        deletedNotes -= id
        return true
    }

    private fun remove(id: String, origin: String?): Boolean {
        if (stored.remove(id) == null) return false
        deletedNotes[id] = Deleted(++revision, origin)
        return true
    }

    private fun renameInNotes(renames: Map<String, String?>, origin: String?) {
        if (renames.isEmpty()) return
        for ((id, note) in stored.toList()) {
            write(id, note.note.withLabelsRenamed(renames), origin)
        }
    }

    private fun sortedLabels(): List<SyncLabel> =
        storedLabels.values
            .map { it.label }
            .sortedWith(compareByDescending<SyncLabel> { it.order }.thenBy { it.value })

    private fun refsOf(note: Note): List<SyncAttachmentRef> =
        note.attachmentKeys().mapNotNull { (kind, name) ->
            files[kind to name]?.let {
                SyncAttachmentRef(kind, name, fingerprint(it), it.size.toLong())
            }
        }

    // --- SyncStore ---

    override fun databaseId(): String = databaseId

    override fun revision(): Long = revision

    override fun peerState(peer: String): SyncPeerState? = peers[peer]

    override fun putPeerState(peer: String, state: SyncPeerState) {
        peers[peer] = if (keepsSent) state else state.copy(sentRevision = null, seenRevision = null)
    }

    override fun resetPeer(peer: String) {
        peers -= peer
        bases -= peer
        labelBases -= peer
        // What came from it is not known to be on it any more
        for (note in stored.values) if (note.origin == peer) note.origin = null
        for (deleted in deletedNotes.values) if (deleted.origin == peer) deleted.origin = null
        for (label in storedLabels.values) if (label.origin == peer) label.origin = null
    }

    override fun labels(): LabelSet = LabelSet(sortedLabels(), deletedLabels.toSet())

    override fun labelsBase(peer: String): List<SyncLabel>? = labelBases[peer]

    override fun applyLabels(
        peer: String,
        expected: LabelSet,
        merge: LabelMerge,
        keepAsBase: Boolean,
    ): Boolean {
        if (labels() != expected) return false
        if (merge.localRenames.isNotEmpty()) {
            val acknowledged = peers[peer]?.acknowledgedRevision ?: 0
            for ((id, note) in stored.toList()) {
                // A note with changes the other device doesn't have yet stays to send
                val held = note.origin == peer || note.revision <= acknowledged
                val origin = if (held) peer else note.origin
                write(id, note.note.withLabelsRenamed(merge.localRenames), origin)
            }
        }
        val wanted = merge.labels.associateBy { it.id }
        for (id in storedLabels.keys.toList()) {
            if (id !in wanted) {
                storedLabels -= id
                deletedLabels += id
                revision++
            }
        }
        for (label in merge.labels) {
            if (storedLabels[label.id]?.label != label) {
                storedLabels[label.id] = StoredLabel(label, ++revision, peer)
                deletedLabels -= label.id
            }
        }
        if (keepAsBase) labelBases[peer] = merge.labels
        return true
    }

    override fun changesSince(peer: String, since: Long, limit: Int): LocalChanges {
        val changed =
            stored.entries
                .filter { it.value.revision > since && it.value.origin != peer }
                .sortedBy { it.value.revision }
        val deleted =
            deletedNotes.entries
                .filter { it.value.revision > since && it.value.origin != peer }
                .sortedBy { it.value.revision }
                .map { SyncNoteDeletion(it.key, it.value.revision) }
        return LocalChanges(
            notes =
                changed.take(limit).map {
                    LocalNote(it.key, it.value.revision, it.value.note, refsOf(it.value.note))
                },
            deleted = deleted,
            revision = revision,
            moreNotes = changed.size > limit,
        )
    }

    override fun changesCount(peer: String, since: Long): Int =
        stored.values.count { it.revision > since && it.origin != peer } +
            deletedNotes.values.count { it.revision > since && it.origin != peer }

    override fun localNote(id: String): LocalNote? =
        stored[id]?.let { LocalNote(id, it.revision, it.note, refsOf(it.note)) }

    override fun deletion(id: String): SyncNoteDeletion? =
        deletedNotes[id]?.let { SyncNoteDeletion(id, it.revision) }

    override fun noteBase(peer: String, id: String): Note? = bases[peer]?.get(id)

    override fun isEditing(id: String): Boolean = id in editing

    override fun applyIncoming(peer: String, plan: IncomingPlan): Boolean {
        if (plan.steps.isNotEmpty() && refusals > 0) {
            refusals--
            return false
        }
        if (plan.steps.any { stored[it.id]?.revision != it.expectedRevision }) return false
        // Opened in an editor since the session looked: it holds the note it read before
        if (plan.steps.any { it.id in editing }) return false
        for (step in plan.steps) {
            for (copy in step.copies) {
                // Made already (by an earlier merge of the same versions), and maybe changed or
                // deleted since: left as it is
                if (copy.id in stored || copy.id in deletedNotes) continue
                for (file in copy.files) {
                    files[file.kind to file.from]?.let { files[file.kind to file.to] = it }
                }
                write(copy.id, copy.note, origin = null)
            }
            when (val write = step.write) {
                is NoteWrite.Put ->
                    write(step.id, write.note, origin = if (write.asLocal) null else peer)
                NoteWrite.Delete -> remove(step.id, origin = peer)
                NoteWrite.Touch -> {
                    val note = stored[step.id]
                    if (note != null) stored[step.id] = StoredNote(note.note, ++revision, null)
                    else deletedNotes[step.id] = Deleted(++revision, null)
                }
                null -> Unit
            }
            val kept = bases.getOrPut(peer) { HashMap() }
            if (step.base == null) kept -= step.id else kept[step.id] = step.base.canonical()
            for (ref in step.wanted) pending[ref.kind to ref.name] = ref
        }
        plan.receivedUpTo?.let { upTo ->
            val state = peers[peer] ?: SyncPeerState()
            peers[peer] = state.copy(receivedRevision = maxOf(state.receivedRevision, upTo))
        }
        val seen = maxOf(plan.seenUpTo ?: 0, plan.receivedUpTo ?: 0)
        if (keepsSent && seen > 0) {
            val state = peers[peer] ?: SyncPeerState()
            val before = state.seenRevision ?: state.receivedRevision
            peers[peer] = state.copy(seenRevision = maxOf(before, seen, state.receivedRevision))
        }
        return true
    }

    override fun acknowledged(peer: String, upTo: Long, bases: List<Pair<String, Note?>>) {
        val kept = this.bases.getOrPut(peer) { HashMap() }
        for ((id, note) in bases) {
            if (note == null) kept -= id else kept[id] = note.canonical()
        }
        val state = peers[peer] ?: SyncPeerState()
        peers[peer] = state.copy(acknowledgedRevision = maxOf(state.acknowledgedRevision, upTo))
    }

    override fun sent(peer: String, upTo: Long) {
        if (!keepsSent) return
        val state = peers[peer] ?: SyncPeerState()
        peers[peer] = state.copy(sentRevision = maxOf(state.sentRevision ?: 0, upTo))
    }

    override fun markSynced(peer: String, timestamp: Long) {
        peers[peer] = (peers[peer] ?: SyncPeerState()).copy(lastSyncTimestamp = timestamp)
    }

    override fun hasAttachment(kind: AttachmentKind, name: String): Boolean =
        (kind to name) in files

    override fun adoptAttachment(ref: SyncAttachmentRef): Boolean {
        if (hasAttachment(ref.kind, ref.name)) return true
        val same = files.values.firstOrNull { fingerprint(it) == ref.sha256 } ?: return false
        files[ref.kind to ref.name] = same
        return true
    }

    override fun pendingAttachments(): List<SyncAttachmentRef> {
        val named = stored.values.flatMapTo(HashSet()) { it.note.attachmentKeys() }
        pending.keys.retainAll { it in named && it !in files }
        return pending.values.toList()
    }

    override fun unknownAttachments(): List<SyncAttachmentName> =
        stored.values
            .flatMap { it.note.attachmentKeys() }
            .distinct()
            .filter { it !in files && it !in pending }
            .map { SyncAttachmentName(it.first, it.second) }

    override fun wantAttachments(refs: List<SyncAttachmentRef>) {
        for (ref in refs) pending[ref.kind to ref.name] = ref
    }

    override fun attachmentRef(kind: AttachmentKind, name: String): SyncAttachmentRef? =
        files[kind to name]?.let {
            SyncAttachmentRef(kind, name, fingerprint(it), it.size.toLong())
        }

    override fun receiveAttachment(sha256: String): IncomingAttachment =
        object : IncomingAttachment {
            private var content = partial.remove(sha256) ?: ByteArray(0)

            override val length: Long
                get() = content.size.toLong()

            override fun write(bytes: ByteArray) {
                content += bytes
            }

            override fun finish(targets: List<SyncAttachmentRef>): Boolean {
                if (fingerprint(content) != sha256) return false
                for (target in targets) {
                    files[target.kind to target.name] = content
                    pending -= target.kind to target.name
                }
                return true
            }

            override fun close() {
                partial[sha256] = content
            }
        }

    override fun openAttachment(sha256: String): AttachmentSource? {
        val content = files.values.firstOrNull { fingerprint(it) == sha256 } ?: return null
        return object : AttachmentSource {
            private var position = 0

            override val size: Long = content.size.toLong()

            override fun skip(bytes: Long) {
                position = (position + bytes).coerceAtMost(size).toInt()
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (position >= content.size) return -1
                val count = minOf(length, content.size - position)
                content.copyInto(buffer, offset, position, position + count)
                position += count
                return count
            }

            override fun close() = Unit
        }
    }
}
