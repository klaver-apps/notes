package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.merge.LabelSet
import com.klaver.notes.shared.merge.MergeAction
import com.klaver.notes.shared.merge.MergeOptions
import com.klaver.notes.shared.merge.NoteMerge
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.merge.hash128
import com.klaver.notes.shared.merge.mergeLabels
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.sync.SyncAck
import com.klaver.notes.shared.sync.SyncAttachmentData
import com.klaver.notes.shared.sync.SyncAttachmentFiles
import com.klaver.notes.shared.sync.SyncAttachmentName
import com.klaver.notes.shared.sync.SyncAttachmentQuery
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncAttachmentRequest
import com.klaver.notes.shared.sync.SyncChanges
import com.klaver.notes.shared.sync.SyncDecoded
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncHello
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.shared.sync.SyncLabels
import com.klaver.notes.shared.sync.SyncMessage
import com.klaver.notes.shared.sync.SyncNoteChange
import com.klaver.notes.shared.sync.SyncSettled

/** Why a session can't go on. */
enum class SyncFailure {
    /** The other device writes a format this app can't read without losing something. */
    UPDATE_THIS_APP,

    /** The other device can't read what this app writes. */
    UPDATE_OTHER_APP,

    /** The other device doesn't follow the protocol. */
    PROTOCOL,
}

/**
 * Sizes of what a session sends at once.
 *
 * @property notesPerBatch the most notes in one message
 * @property charsPerBatch a message of notes is cut once its notes weigh this many characters
 * @property batchesInFlight the most messages of notes sent and not acknowledged yet
 * @property fileChunkBytes the size of the pieces of a file (`SyncTransport.FILE_CHUNK_BYTES`)
 * @property applyAttempts how many times a merge is computed again when the notes keep changing
 */
data class SyncLimits(
    val notesPerBatch: Int = 50,
    val charsPerBatch: Int = 1_000_000,
    val batchesInFlight: Int = 4,
    val fileChunkBytes: Int = 256 * 1024,
    val applyAttempts: Int = 8,
)

/**
 * Something to send: a message ([text], `SyncFormat.encode`), followed by [bytes] on the channel
 * when it announces a piece of a file.
 */
class Outgoing(val text: String, val bytes: ByteArray? = null)

/**
 * A session of synchronisation with one paired device, on one channel: what this device says and
 * what it does of what the other one says. Both devices run the same code; nothing here knows the
 * network, the threads or the database: the caller sends what [nextOutgoing] gives, hands over what
 * it receives ([receive]), and says when something changed on this device ([localChanged]). The
 * session reads and writes the device through [store].
 *
 * The order of a session:
 * 1. **`SyncHello`** both ways. Each device says where it stands with the other one. If the two
 *    don't agree (a database made anew, revisions that went back, one that forgot the other), both
 *    forget their bases and everything is compared again, which loses nothing.
 * 2. **Labels**: each device sends all its labels (`SyncLabels`), and merges those it receives
 *    (`mergeLabels`) each time it receives some. A device sends its labels again whenever they are
 *    not those it last sent: after a merge that changed them, or a change of the user. The labels a
 *    device holds once it has merged those it received, when they are the same, are what both have
 *    in common: the base of the next merge, used when both devices kept the same one.
 * 3. **Notes**, once the labels of the other device are merged: `SyncChanges` with what changed
 *    since what the other device has, in the order of the revisions, cut in several messages when
 *    there is much (between two revisions, never between two notes of one). Each note received is
 *    merged (`mergeNote`) with the note of this device and the base kept for this pair of devices,
 *    then the message is acknowledged (`SyncAck`, one for each `SyncChanges`, in order). The
 *    version sent becomes the base when it is acknowledged.
 * 4. **Files**: a note received names files this device doesn't hold; it asks for them one at a
 *    time by their fingerprint (`SyncAttachmentRequest`, from where an earlier reception stopped)
 *    and gets them in pieces (`SyncAttachmentData`, each followed by its bytes). The files of the
 *    pages of a document (the photo, the page made from it, the PDF, the text read) are files like
 *    the others: `Note.attachmentKeys` names them.
 * 5. **`SyncSettled`** when a device has nothing left to send or to wait for. When both have said
 *    so and have read everything of each other, the session [isSettled]: the date is kept, and a
 *    caller that only wanted one synchronisation can close the channel. The session goes on as long
 *    as the channel is open: a change on either device restarts at step 2.
 *
 * A note open in an editor ([SyncStore.isEditing]) is not written: what is received for it waits,
 * with the acknowledgement of its message, until the editor is closed. A session cut at any point
 * is taken up by the next one: nothing is acknowledged before it is written, and applying twice
 * changes nothing.
 *
 * Not safe for several threads: the caller calls one function at a time.
 *
 * @param localDevice the identity of this device
 * @param peer the identity of the other device, as its channel proved it
 * @param clock milliseconds, for the date of the last synchronisation
 */
class SyncSession(
    private val store: SyncStore,
    private val localDevice: String,
    private val peer: String,
    private val clock: () -> Long,
    private val options: MergeOptions = MergeOptions(),
    private val limits: SyncLimits = SyncLimits(),
) {
    /**
     * Set when the session can't go on; nothing is applied any more, and nothing is sent but the
     * hello of this device when the versions of the two apps are why ([partingHello]).
     */
    var failure: SyncFailure? = null
        private set

    private var closed = false
    private var helloSent = false
    private var peerHello: SyncHello? = null

    /** The revision of this device up to which the other one was sent the changes. */
    private var sendSince = 0L

    /** The labels last sent in this session, and those last received. */
    private var labelsSent: Set<SyncLabel>? = null
    private var labelsGot: Set<SyncLabel>? = null
    private var labelsReceived = false

    /**
     * The two devices don't keep the same base for their labels (a session was cut between the
     * merge of one and the merge of the other): until they hold the same labels again, both merge
     * without base, which gives the same labels on both.
     */
    private var labelsBaseless = false
    private var labelsResend = false

    /** Something may have changed on this device since the labels and the notes were last read. */
    private var dirty = true

    /**
     * A message of notes sent and not acknowledged yet.
     *
     * @property serial its number among those of this session, from 1
     * @property entries each note sent, as it is kept as a base; `null` for a deletion
     */
    private class SentBatch(
        val serial: Long,
        val upTo: Long,
        val entries: List<Pair<String, Note?>>,
    )

    private val sentBatches = ArrayDeque<SentBatch>()
    private var sentSerial = 0L

    /**
     * For the notes merged in this session: the number of the message of the other device whose
     * version was merged last (what this device then sends of the note comes after it,
     * [SyncNoteChange.after]), and the number of the last message this device had sent then.
     */
    private val mergedFrom = HashMap<String, Long>()
    private val mergedSince = HashMap<String, Long>()

    /**
     * The notes of which the other device acknowledged a version while a version it made before
     * still waits here: it merged the two, and doesn't hold the one that waits any more.
     */
    private val crossedAcknowledged = HashSet<String>()

    private class Item(
        val id: String,
        val note: Note?,
        val refs: List<SyncAttachmentRef>,
        val labelIds: List<String> = emptyList(),
        val after: Long = 0,
    )

    private class ReceivedBatch(
        val number: Long,
        val upTo: Long,
        val items: MutableList<Item>,
        val merged: MutableList<String> = ArrayList(),
    )

    /** Messages of notes received and not acknowledged yet, the oldest first. */
    private val received = ArrayDeque<ReceivedBatch>()
    private var receivedNumber = 0L
    private val acks = ArrayDeque<SyncAck>()
    private val answers = ArrayDeque<SyncAttachmentFiles>()

    /** Files to ask for, by fingerprint: the files of the notes that will have this content. */
    private val wanted = LinkedHashMap<String, MutableList<SyncAttachmentRef>>()

    /** Contents the other device doesn't have, or that came wrong: not asked again here. */
    private val unavailable = HashSet<String>()

    /**
     * Files that notes of this device name, that it doesn't hold and whose fingerprint it doesn't
     * know (the notes came without it): to ask the other device about, once.
     */
    private val unknown = LinkedHashSet<SyncAttachmentName>()
    private val asked = HashSet<SyncAttachmentName>()
    private var askPending = false

    /**
     * Files the other device may miss and that this one didn't hold when it sent their notes, or
     * when it was asked: told as soon as it holds them.
     */
    private val owed = LinkedHashSet<SyncAttachmentName>()
    private var filesChanged = false

    /** @property size the bytes of the whole content, 0 as long as it is not known */
    private class Download(val sha256: String, val incoming: IncomingAttachment, var size: Long)

    private var download: Download? = null
    private var expectedBytes: SyncAttachmentData? = null

    private class Upload(val sha256: String, val source: AttachmentSource, var offset: Long)

    private val uploads = ArrayDeque<SyncAttachmentRequest>()
    private var upload: Upload? = null

    /** Messages sent and read, those of rest not counted. */
    private var sentCount = 0L
    private var receivedCount = 0L

    /** What the other device had read when it last said it was at rest, if it still is. */
    private var peerSeen: Long? = null

    /** [receivedCount] when this device last said it was at rest, if nothing was sent since. */
    private var restToldAt: Long? = null
    private var syncedRecorded = false

    // How far the synchronisation is ([amount]), counted since both devices were last up to date

    /** Notes (and deletions) sent and acknowledged, and those left to send after the last sent. */
    private var notesSent = 0
    private var notesToSend = 0

    /**
     * Notes applied, and those the other device said follow its last message ([SyncChanges.left]).
     */
    private var notesReceived = 0
    private var notesToReceive = 0

    /** Files and bytes received, those of the file on its way included. */
    private var filesReceived = 0
    private var bytesReceived = 0L

    /** Files and bytes sent. */
    private var filesSent = 0
    private var bytesSent = 0L

    /**
     * What the other device said it will ask for after its last request
     * ([SyncAttachmentRequest.more]).
     */
    private var filesToSend = 0
    private var bytesToSend = 0L

    /** Whether the other device said hello: who it is and where it stands is known. */
    val isStarted: Boolean
        get() = peerHello != null

    /**
     * Whether both devices have everything of each other, and said so: nothing is on its way in
     * either direction. `false` again as soon as something changes on either device.
     */
    val isSettled: Boolean
        get() =
            failure == null &&
                !closed &&
                isAtRest() &&
                restToldAt == receivedCount &&
                peerSeen == sentCount &&
                labelsGot == labelsSent

    /** Whether what was received waits for a note to be closed in its editor. */
    val isWaitingForEditor: Boolean
        get() = received.any { it.items.isNotEmpty() }

    /** Whether a file is being received or sent. */
    val isTransferringFiles: Boolean
        get() = download != null || upload != null || uploads.isNotEmpty()

    /**
     * How far the file on its way is, from 0 to 100: for a screen to show that a long
     * synchronisation moves forward. `null` when no file is on its way, or as long as its size is
     * not known. The file being received, when another one is sent meanwhile.
     */
    val filePercent: Int?
        get() {
            download?.let { if (it.size > 0) return percent(it.incoming.length, it.size) }
            upload?.let { if (it.source.size > 0) return percent(it.offset, it.source.size) }
            return null
        }

    /**
     * How far the synchronisation is, over everything the two devices exchange both ways since they
     * were last up to date ([SyncAmount]): for the screens of both devices, which count the same
     * things. Empty once they are up to date.
     */
    val amount: SyncAmount
        get() {
            // Notes, both ways: on their way, and those told to follow
            val notes =
                sentBatches.sumOf { it.entries.size } +
                    notesToSend +
                    received.sumOf { it.items.size } +
                    notesToReceive
            // Files received: the one on its way, then those still wanted
            val current = download
            val wantedNext = wanted.filter { (sha256, _) ->
                sha256 != current?.sha256 && sha256 !in unavailable
            }
            var files = wantedNext.size
            var bytes = wantedNext.values.sumOf { refs -> refs.maxOfOrNull { it.size } ?: 0 }
            if (current != null) {
                files++
                bytes += (current.size - current.incoming.length).coerceAtLeast(0)
            }
            // Files sent: the one on its way, those asked for, those the other device will ask for
            upload?.let {
                files++
                bytes += (it.source.size - it.offset).coerceAtLeast(0)
            }
            for (request in uploads) {
                files++
                bytes += ((request.size ?: 0) - request.offset).coerceAtLeast(0)
            }
            files += filesToSend
            bytes += bytesToSend
            val done = notesSent + notesReceived + filesReceived + filesSent
            val bytesDone = bytesReceived + bytesSent
            return SyncAmount(done, done + notes + files, bytesDone, bytesDone + bytes)
        }

    /** Both devices are up to date: what comes next is counted from zero. */
    private fun resetAmount() {
        notesSent = 0
        notesToSend = 0
        notesReceived = 0
        notesToReceive = 0
        filesReceived = 0
        bytesReceived = 0
        filesSent = 0
        bytesSent = 0
        filesToSend = 0
        bytesToSend = 0
    }

    private fun percent(done: Long, size: Long): Int =
        (done * PERCENT / size).toInt().coerceIn(0, PERCENT)

    /**
     * The next thing to send, `null` when there is nothing to send now: until something is received
     * or changes on this device.
     */
    fun nextOutgoing(): Outgoing? {
        if (failure != null) return partingHello()
        if (closed) return null
        val outgoing = nextMessage()
        recordSettled()
        return outgoing
    }

    /**
     * The hello of this device, if it was not sent yet when the session failed because the two apps
     * are not of versions that can talk: the other device learns from it which app is to update,
     * and says so on its screen too. Whatever message came first, each device tells the other.
     */
    private fun partingHello(): Outgoing? {
        val versions =
            failure == SyncFailure.UPDATE_THIS_APP || failure == SyncFailure.UPDATE_OTHER_APP
        if (!versions || helloSent) return null
        helloSent = true
        return Outgoing(SyncFormat.encode(hello()))
    }

    /** A message received. */
    fun receive(text: String) {
        if (failure != null || closed) return
        if (expectedBytes != null) return fail(SyncFailure.PROTOCOL)
        when (val decoded = SyncFormat.decode(text)) {
            is SyncDecoded.Message -> handle(decoded.message)
            is SyncDecoded.TooNew -> fail(SyncFailure.UPDATE_THIS_APP)
            is SyncDecoded.TooOld -> fail(SyncFailure.UPDATE_OTHER_APP)
            // A kind of message of a newer version, that this one can leave out
            is SyncDecoded.Unknown -> Unit
            is SyncDecoded.Malformed -> fail(SyncFailure.PROTOCOL)
        }
        recordSettled()
    }

    /** Bytes received: the piece of a file that the last message announced. */
    fun receive(bytes: ByteArray) {
        if (failure != null || closed) return
        val header = expectedBytes ?: return fail(SyncFailure.PROTOCOL)
        expectedBytes = null
        if (bytes.size.toLong() != header.length) return fail(SyncFailure.PROTOCOL)
        val current = download
        // Not asked for, or given up meanwhile: left out
        if (current == null || current.sha256 != header.sha256) return
        if (header.offset != current.incoming.length) {
            giveUp(current)
        } else {
            current.incoming.write(bytes)
            bytesReceived += bytes.size
            if (current.incoming.length >= header.size) finish(current)
        }
        recordSettled()
    }

    /**
     * Something may have changed on this device (a note, a label, a note closed in its editor): the
     * session looks at it the next time [nextOutgoing] is called.
     */
    fun localChanged() {
        if (failure != null || closed) return
        dirty = true
        filesChanged = true
        if (labelsReceived) processReceived()
        recordSettled()
    }

    /** The channel is over: releases the files being read and written. */
    fun close() {
        if (closed) return
        closed = true
        download?.incoming?.close()
        download = null
        upload?.source?.close()
        upload = null
    }

    // --- Sending ---

    private fun nextMessage(): Outgoing? {
        if (!helloSent) {
            helloSent = true
            return send(hello())
        }
        if (peerHello == null) return null
        acks.removeFirstOrNull()?.let {
            return send(it)
        }
        answers.removeFirstOrNull()?.let {
            return send(it)
        }
        if (dirty || labelsResend) {
            // The labels before the notes, which name them by their text
            val labels = store.labels()
            val current = labels.labels.toSet()
            if (labelsResend || current != labelsSent) {
                labelsResend = false
                labelsSent = current
                val base =
                    store.labelsBase(peer)?.takeUnless { labelsBaseless }?.let(::labelsFingerprint)
                return send(SyncLabels(labels.labels, labels.deleted.sorted(), base.orEmpty()))
            }
        }
        if (!labelsReceived) return null
        nextQuery()?.let {
            return send(it)
        }
        nextRequest()?.let {
            return send(it)
        }
        nextOwed()?.let {
            return send(it)
        }
        if (dirty && sentBatches.size < limits.batchesInFlight) {
            nextChanges()?.let {
                return send(it)
            }
            dirty = false
        }
        nextChunk()?.let {
            return it
        }
        if (isAtRest() && peerSeen == sentCount && labelsGot != labelsSent) {
            // Both devices are done and don't hold the same labels: each merged those of the
            // other against another base. Merged again without base, they come out the same
            labelsBaseless = true
            labelsResend = true
            return nextMessage()
        }
        if (isAtRest() && restToldAt != receivedCount) {
            restToldAt = receivedCount
            return Outgoing(SyncFormat.encode(SyncSettled(receivedCount)))
        }
        return null
    }

    private fun send(message: SyncMessage, bytes: ByteArray? = null): Outgoing {
        sentCount++
        restToldAt = null
        return Outgoing(SyncFormat.encode(message), bytes)
    }

    /**
     * The revision of this device as its hello tells it, read once: the other device judges from
     * that number whether this database went back, and this device must judge from the same one. A
     * device that writes between its hello and the hello it reads would else conclude alone that
     * nothing happened (sous-étape 25).
     */
    private val toldRevision: Long by lazy(LazyThreadSafetyMode.NONE) { store.revision() }

    private fun hello(): SyncHello {
        val state = store.peerState(peer)
        return SyncHello(
            device = localDevice,
            database = store.databaseId(),
            revision = toldRevision,
            received = state?.receivedRevision ?: 0,
            receivedDatabase = state?.databaseId,
            sent = state?.sentRevision,
            seen = state?.seenRevision,
            acknowledged = state?.acknowledgedRevision ?: 0,
        )
    }

    /**
     * The notes changed after [since] that one message takes: at most `limits.notesPerBatch`, cut
     * once they weigh `limits.charsPerBatch` when they are [weighed], but never some of the notes
     * of a revision without the others. What follows a message is read after the revision of its
     * last note: the notes that share that revision and didn't fit would never be sent, while both
     * devices would say they are up to date (sous-étape 26: the notes of an Android database of
     * before the tracking were all given the same revision, and fifty only were sent). A revision
     * that doesn't fit goes whole, in a longer message.
     *
     * [LocalChanges.moreNotes] of what is returned: whether notes changed after the last one.
     */
    private fun wholeRevisions(since: Long, weighed: Boolean): LocalChanges {
        var read = limits.notesPerBatch
        while (true) {
            // One note more than a message takes: is it of the revision of the last one?
            val local = store.changesSince(peer, since, read + 1)
            val notes = local.notes
            // (a store never says "more" without a note: LocalChanges.moreNotes)
            check(!local.moreNotes || notes.isNotEmpty()) {
                "More notes changed, and none was given"
            }
            var fit = 0
            var chars = 0
            while (fit < notes.size && fit < limits.notesPerBatch) {
                if (weighed) chars += SyncFormat.encodeNote(notes[fit].note).length
                fit++
                if (weighed && chars >= limits.charsPerBatch) break
            }
            if (fit == notes.size && !local.moreNotes) return local
            // Whether the note that follows the first [count] is of another revision
            fun cutAfter(count: Int): Boolean =
                if (count < notes.size) notes[count - 1].revision != notes[count].revision
                else !local.moreNotes
            val cut =
                (fit downTo 1).firstOrNull { cutAfter(it) }
                    ?: (fit + 1..notes.size).firstOrNull { cutAfter(it) }
            if (cut != null) {
                return local.copy(
                    notes = notes.take(cut),
                    moreNotes = cut < notes.size || local.moreNotes,
                )
            }
            // The notes of one revision are more than those read: all of them are needed
            check(read <= Int.MAX_VALUE / 4) { "Too many notes share a revision" }
            read *= 2
        }
    }

    private fun nextChanges(): SyncChanges? {
        val local = wholeRevisions(sendSince, weighed = true)
        val more = local.moreNotes
        val upTo = if (more) local.notes.last().revision else local.revision
        val deleted = local.deleted.filter { it.revision <= upTo }
        if (upTo > sendSince) sendSince = upTo
        // What follows this message, for the progress of both devices
        notesToSend = if (more) store.changesCount(peer, upTo) else 0
        if (local.notes.isEmpty() && deleted.isEmpty()) return null
        val notes = local.notes
        // Kept before it is sent: the other device never holds a revision beyond it
        store.sent(peer, upTo)
        for (note in notes) {
            val held = note.attachments.mapTo(HashSet()) { it.kind to it.name }
            for ((kind, name) in note.note.attachmentKeys()) {
                if ((kind to name) !in held) owed += SyncAttachmentName(kind, name)
            }
        }
        val names = LabelNames(store.labels().labels)
        val changes =
            SyncChanges(
                notes =
                    notes.map {
                        SyncNoteChange(
                            it.id,
                            it.revision,
                            it.note,
                            it.attachments,
                            it.note.labels.map { text -> names.idOf(text).orEmpty() },
                            mergedFrom[it.id] ?: 0,
                        )
                    },
                deleted = deleted.map { it.copy(after = mergedFrom[it.id] ?: 0) },
                upTo = upTo,
                more = more,
                left = notesToSend.takeIf { more },
            )
        sentBatches.addLast(
            SentBatch(
                ++sentSerial,
                upTo,
                changes.notes.map { it.id to names.tagged(it.note) } +
                    changes.deleted.map { it.id to null },
            )
        )
        if (!more) dirty = false
        return changes
    }

    private fun nextQuery(): SyncAttachmentQuery? {
        if (askPending || unknown.isEmpty()) return null
        val files = unknown.filter { asked.add(it) }
        unknown.clear()
        if (files.isEmpty()) return null
        askPending = true
        return SyncAttachmentQuery(files)
    }

    /** The files owed to the other device that this one holds now. */
    private fun nextOwed(): SyncAttachmentFiles? {
        if (!filesChanged) return null
        filesChanged = false
        val held = owed.mapNotNull { store.attachmentRef(it.kind, it.name) }
        if (held.isEmpty()) return null
        owed.removeAll { name -> held.any { it.kind == name.kind && it.name == name.name } }
        return SyncAttachmentFiles(held)
    }

    private fun nextRequest(): SyncAttachmentRequest? {
        if (download != null) return null
        val entries = wanted.entries.iterator()
        while (entries.hasNext()) {
            val (sha256, refs) = entries.next()
            if (sha256 in unavailable) continue
            // Came meanwhile, or the same content is here under another name
            val missing = refs.filterNot {
                store.hasAttachment(it.kind, it.name) || store.adoptAttachment(it)
            }
            if (missing.size < refs.size) filesChanged = true
            if (missing.isEmpty()) {
                entries.remove()
                continue
            }
            refs.clear()
            refs += missing
            val incoming = store.receiveAttachment(sha256)
            val size = refs.maxOf { it.size }
            download = Download(sha256, incoming, size)
            // What else this device wants: the other one shows how far it is too
            val others = wanted.filter { (other, _) -> other != sha256 && other !in unavailable }
            return SyncAttachmentRequest(
                sha256,
                incoming.length,
                size = size.takeIf { it > 0 },
                more = others.size,
                moreBytes = others.values.sumOf { list -> list.maxOfOrNull { it.size } ?: 0 },
            )
        }
        return null
    }

    private fun nextChunk(): Outgoing? {
        var current = upload
        if (current == null) {
            val request = uploads.removeFirstOrNull() ?: return null
            val source =
                store.openAttachment(request.sha256)
                    ?: return send(SyncAttachmentData(request.sha256, size = -1))
            val offset = request.offset.coerceIn(0, source.size)
            if (offset > 0) source.skip(offset)
            current = Upload(request.sha256, source, offset)
            upload = current
        }
        val size = current.source.size
        val length = minOf(limits.fileChunkBytes.toLong(), size - current.offset).toInt()
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = current.source.read(bytes, read, length - read)
            if (count <= 0) break
            read += count
        }
        if (read < length) {
            // Shorter than it said: the other device is told it can't be had
            current.source.close()
            upload = null
            return send(SyncAttachmentData(current.sha256, size = -1))
        }
        val header = SyncAttachmentData(current.sha256, size, current.offset, length.toLong())
        current.offset += length
        bytesSent += length
        if (current.offset >= size) {
            current.source.close()
            upload = null
            filesSent++
        }
        return send(header, bytes.takeIf { length > 0 })
    }

    private fun isAtRest(): Boolean =
        peerHello != null &&
            labelsReceived &&
            !dirty &&
            sentBatches.isEmpty() &&
            received.isEmpty() &&
            acks.isEmpty() &&
            answers.isEmpty() &&
            download == null &&
            !askPending &&
            unknown.isEmpty() &&
            wanted.keys.all { it in unavailable } &&
            uploads.isEmpty() &&
            upload == null

    private fun recordSettled() {
        if (!isSettled) {
            syncedRecorded = false
        } else if (!syncedRecorded) {
            syncedRecorded = true
            store.markSynced(peer, clock())
            resetAmount()
        }
    }

    // --- Receiving ---

    private fun fail(reason: SyncFailure) {
        failure = reason
        close()
    }

    private fun handle(message: SyncMessage) {
        if (message is SyncSettled) {
            peerSeen = message.seen
            return
        }
        receivedCount++
        peerSeen = null
        if (message is SyncHello) return onHello(message)
        if (peerHello == null) return fail(SyncFailure.PROTOCOL)
        when (message) {
            is SyncLabels -> onLabels(message)
            is SyncChanges -> onChanges(message)
            is SyncAck -> onAck()
            is SyncAttachmentRequest -> {
                uploads.addLast(message)
                filesToSend = message.more ?: 0
                bytesToSend = message.moreBytes ?: 0
            }
            is SyncAttachmentData -> onAttachmentData(message)
            is SyncAttachmentQuery -> onQuery(message)
            is SyncAttachmentFiles -> onFiles(message)
            else -> Unit
        }
    }

    private fun onHello(hello: SyncHello) {
        if (peerHello != null || hello.device != peer) return fail(SyncFailure.PROTOCOL)
        if (!SyncFormat.compatible(hello.version, hello.readableSince)) {
            val tooNew = hello.readableSince > SyncFormat.VERSION
            return fail(if (tooNew) SyncFailure.UPDATE_THIS_APP else SyncFailure.UPDATE_OTHER_APP)
        }
        var state = store.peerState(peer) ?: SyncPeerState()
        // What each device keeps of the other tells an older copy of a database put back, even
        // once written so much that its revisions passed those of before. The two devices look
        // at the same numbers, each from its side (a device of the format 1 doesn't)
        val tells = hello.version >= FORMAT_OF_COPIES
        // Its database was made anew, or an older copy of it was put back: its revisions are
        // below those received; or it never sent that far; or it has not got what it
        // acknowledged
        val seen = state.seenRevision ?: state.receivedRevision
        val peerStartedAgain =
            (state.databaseId != null && state.databaseId != hello.database) ||
                hello.revision < state.receivedRevision ||
                (tells && hello.sent != null && hello.sent < seen) ||
                (tells && hello.received < state.acknowledgedRevision)
        // What it knows of this device is about another database, or about revisions to come;
        // or about revisions this database never sent it; or it acknowledged what this database
        // doesn't hold of it
        val peerSeen = hello.seen ?: hello.received
        val neverSent = state.sentRevision?.let { peerSeen > it } ?: false
        val startedAgain =
            (hello.receivedDatabase != null && hello.receivedDatabase != store.databaseId()) ||
                hello.received > toldRevision ||
                (tells && neverSent) ||
                (tells && hello.acknowledged > state.receivedRevision)
        // One of the two devices kept nothing of the other (forgotten, then paired again)
        val forgotten = (hello.receivedDatabase == null) != (state.databaseId == null)
        val again = peerStartedAgain || startedAgain || forgotten
        if (again) {
            // Both devices come to the same conclusion from the two hellos: both start again
            store.resetPeer(peer)
            state = SyncPeerState(sentRevision = 0, seenRevision = 0)
            sendSince = 0
        } else {
            sendSince = hello.received
        }
        store.putPeerState(peer, state.copy(databaseId = hello.database))
        if (!again) {
            // Kept by a version that didn't keep it: the other device holds nothing beyond
            if (state.sentRevision == null) store.sent(peer, peerSeen)
            // Never after starting again: what the other device says it received is then about
            // another life of this database, and the notes of this one are not what it holds
            if (hello.received > state.acknowledgedRevision) acknowledgeLost(state, hello.received)
        }
        for (ref in store.pendingAttachments()) want(ref)
        unknown += store.unknownAttachments()
        peerHello = hello
    }

    /**
     * The other device applied the changes of this one up to [received], but its acknowledgements
     * never came (the channel was cut): the notes sent then and not changed since are what it
     * holds, they become the bases as its acknowledgements would have made them.
     */
    private fun acknowledgeLost(state: SyncPeerState, received: Long) {
        // Never beyond what this device ever wrote
        val upTo = minOf(received, store.revision())
        var since = state.acknowledgedRevision
        while (true) {
            val local = wholeRevisions(since, weighed = false)
            val notes = local.notes.filter { it.revision <= upTo }
            val reached =
                if (local.moreNotes && notes.size == local.notes.size) notes.last().revision
                else upTo
            val names = LabelNames(store.labels().labels)
            val bases = ArrayList<Pair<String, Note?>>()
            notes.mapTo(bases) { it.id to names.tagged(it.note) }
            local.deleted.filter { it.revision <= reached }.mapTo(bases) { it.id to null }
            store.acknowledged(peer, reached, bases)
            if (reached >= upTo) return
            since = reached
        }
    }

    private fun onLabels(message: SyncLabels) {
        val remote = LabelSet(message.labels, message.deleted.toSet())
        repeat(limits.applyAttempts) {
            val local = store.labels()
            // The base of this device is only an ancestor of the labels received if the other
            // device has the same one
            val own = store.labelsBase(peer)
            val agreed = !labelsBaseless && own != null && labelsFingerprint(own) == message.base
            if (!agreed && (own != null || message.base.isNotEmpty())) labelsBaseless = true
            val merge = mergeLabels(own.takeIf { agreed }, local, remote)
            // What this device holds now is what the other one sent: what both have in common
            val same = !merge.changesRemote
            if (store.applyLabels(peer, local, merge, keepAsBase = same)) {
                if (same) labelsBaseless = false
                labelsGot = message.labels.toSet()
                labelsReceived = true
                // The labels of this device may not be those it sent any more
                dirty = true
                processReceived()
                return
            }
        }
        error("The labels of this device keep changing")
    }

    private fun onChanges(message: SyncChanges) {
        if (!labelsReceived) return fail(SyncFailure.PROTOCOL)
        val items = ArrayList<Item>(message.notes.size + message.deleted.size)
        message.notes.mapTo(items) { Item(it.id, it.note, it.attachments, it.labelIds, it.after) }
        message.deleted.mapTo(items) { Item(it.id, null, emptyList(), after = it.after) }
        received.addLast(ReceivedBatch(++receivedNumber, message.upTo, items))
        // An app of before doesn't tell what follows: only what came is counted
        notesToReceive = if (message.more) message.left ?: 0 else 0
        processReceived()
    }

    /**
     * Applies what can be of the messages of notes received, and acknowledges those done.
     *
     * The versions received for a note are merged in the order they were sent: one waits as long as
     * an older one of the same note waits. An editor gives its note back on its own thread, at any
     * moment of this pass: without that, a version looked at after the note was given back was
     * merged before an older one looked at just before; the older one, merged afterwards against
     * the newer one as its base, was taken for a change of the other device and written over the
     * note, as received. One device then lost its own change, and both said they were up to date
     * (sous-étape 28).
     */
    private fun processReceived() {
        val waitingBefore = HashSet<String>()
        for (batch in received) {
            apply(batch, waitingBefore)
            batch.items.mapTo(waitingBefore) { it.id }
        }
        while (true) {
            val first = received.firstOrNull() ?: break
            if (first.items.isNotEmpty()) break
            received.removeFirst()
            store.applyIncoming(peer, IncomingPlan(emptyList(), receivedUpTo = first.upTo))
            acks.addLast(SyncAck(first.upTo, first.merged.toList()))
        }
    }

    /**
     * Applies the notes of [batch] that are not open in an editor; those stay in it, and those of
     * which an older version still waits: in a message of before ([waitingBefore]) or earlier in
     * this one.
     */
    private fun apply(batch: ReceivedBatch, waitingBefore: Set<String>) {
        var attempts = 0
        while (batch.items.isNotEmpty()) {
            val waiting = ArrayList<Item>()
            val waitingHere = HashSet<String>()
            val applied = ArrayList<Item>()
            val steps = ArrayList<NoteStep>()
            val merged = ArrayList<String>()
            val planned = HashSet<String>()
            val nameless = ArrayList<SyncAttachmentName>()
            val names = LabelNames(store.labels().labels)
            var rest: List<Item> = emptyList()
            for ((index, item) in batch.items.withIndex()) {
                val older = item.id in waitingBefore || item.id in waitingHere
                if (older || store.isEditing(item.id)) {
                    waiting += item
                    waitingHere += item.id
                } else if (!planned.add(item.id)) {
                    // The same note twice: the second one is merged once the first is written
                    rest = batch.items.subList(index, batch.items.size).toList()
                    break
                } else {
                    steps += plan(item, names, merged, nameless)
                    applied += item
                }
            }
            if (steps.isEmpty()) return
            if (!store.applyIncoming(peer, IncomingPlan(steps, seenUpTo = batch.upTo))) {
                // A note changed on this device meanwhile: merged again
                check(++attempts < limits.applyAttempts) {
                    "The notes of this device keep changing"
                }
                continue
            }
            batch.merged += merged
            unknown += nameless
            notesReceived += applied.size
            for (item in applied) {
                crossedAcknowledged -= item.id
                mergedFrom[item.id] = batch.number
                mergedSince[item.id] = sentSerial
            }
            for (step in steps) step.wanted.forEach(::want)
            // What was written as a change of this device is to send
            dirty = true
            batch.items.clear()
            batch.items += waiting
            batch.items += rest
            if (rest.isEmpty()) return
        }
    }

    /**
     * What to do of a version received.
     *
     * The base of the merge is the one kept for the note, unless the version was made after the
     * other device merged a version sent to it and not acknowledged yet ([Item.after]): that one is
     * the base, as its acknowledgement will say.
     */
    private fun plan(
        item: Item,
        names: LabelNames,
        merged: MutableList<String>,
        nameless: MutableList<SyncAttachmentName>,
    ): NoteStep {
        val local = store.localNote(item.id)
        fun SentBatch.has() = entries.any { it.first == item.id }
        val sentBefore = sentBatches.lastOrNull { it.serial <= item.after && it.has() }
        val ancestor =
            if (sentBefore != null) sentBefore.entries.last { it.first == item.id }.second
            else store.noteBase(peer, item.id)
        val common = ancestor?.let(names::untagged)
        val remote = item.note?.let { names.received(it, item.labelIds) }
        // A version sent that the other device had not read when it made this one: it merges the
        // two when it reads it, and doesn't hold what it sent any more
        val unacknowledged =
            item.id in crossedAcknowledged || sentBatches.any { it.serial > item.after && it.has() }
        // A base without its note: the note was here and was deleted here, trace kept or not
        val localDeleted = local == null && (common != null || store.deletion(item.id) != null)
        var merge = mergeNote(item.id, common, local?.note, localDeleted, remote, options)
        if (remote == null && local != null && merge.local == MergeAction.DELETE) {
            // Deleted there before versions sent from here were read. When it reads them, the
            // other device brings the note back from them if they are not the note it knew, and
            // takes them for what this device holds: the note is not deleted here on the word of
            // that deletion, even though it is now the note both held (changed, then changed
            // back). It stays and is sent again, the base too: if the other device still says
            // "deleted" once it has read everything, the note is deleted then.
            // Versions that are the note both held (sent again unchanged) bring nothing back
            // there: the note is deleted at once (kept, the two devices would answer each other
            // for ever, one "here it is", the other one "deleted")
            val crossed =
                sentBatches
                    .filter { it.serial > item.after && it.has() }
                    .mapNotNull { batch -> batch.entries.last { it.first == item.id }.second }
                    .map { names.untagged(it).canonical() }
            val broughtBack =
                item.id in crossedAcknowledged || crossed.any { it != common?.canonical() }
            if (broughtBack) {
                merge = NoteMerge(local.note, MergeAction.NONE, sendBack = true, base = common)
            }
        }
        // What is written then stays a change of this device: the other one must get it
        val write =
            when (merge.local) {
                MergeAction.WRITE ->
                    NoteWrite.Put(
                        checkNotNull(merge.note),
                        asLocal = merge.sendBack || unacknowledged,
                    )
                MergeAction.DELETE -> NoteWrite.Delete
                // Nothing to write, so nothing would be sent: the other device still needs what
                // this one holds (or to be told again that it deleted the note)
                MergeAction.NONE -> if (merge.sendBack) NoteWrite.Touch else null
            }
        if (merge.sendBack) merged += item.id
        val kept = if (merge.local == MergeAction.DELETE) null else merge.note
        val refs = item.refs.associateBy { it.kind to it.name }
        val wanted = ArrayList<SyncAttachmentRef>()
        for (key in kept?.attachmentKeys().orEmpty()) {
            if (store.hasAttachment(key.first, key.second)) continue
            val ref = refs[key]
            // Sent without its fingerprint: the other device didn't hold the file then
            if (ref != null) wanted += ref
            else nameless += SyncAttachmentName(key.first, key.second)
        }
        // The files of a copy are copies of files of the note: those not here yet are asked for
        val copied = ArrayList<SyncAttachmentRef>()
        for (file in merge.copies.flatMap { it.files }) {
            if (store.hasAttachment(file.kind, file.from)) continue
            val ref = refs[file.kind to file.from]
            if (ref != null) copied += ref.copy(name = file.to)
            else nameless += SyncAttachmentName(file.kind, file.to)
        }
        return NoteStep(
            item.id,
            local?.revision,
            write,
            merge.base?.let(names::tagged),
            merge.copies,
            wanted + copied,
        )
    }

    private fun onAck() {
        val batch = sentBatches.removeFirstOrNull() ?: return fail(SyncFailure.PROTOCOL)
        notesSent += batch.entries.size
        // The version sent becomes the base, unless a version of the other device is to merge, or
        // was merged, against the base as it is:
        // - one made before the other device read this message still waits here (a note open in
        //   an editor): the base stays, it is merged against it as the other device did;
        // - one was merged here since this message was sent: it is the base.
        val waiting = HashMap<String, Long>()
        for (waited in received) {
            // The first one that waits is the first one merged
            for (item in waited.items) if (item.id !in waiting) waiting[item.id] = item.after
        }
        val bases =
            batch.entries.filter { (id, _) ->
                val after = waiting[id]
                when {
                    after == null -> (mergedSince[id] ?: 0) < batch.serial
                    after >= batch.serial -> true
                    else -> {
                        crossedAcknowledged += id
                        false
                    }
                }
            }
        store.acknowledged(peer, batch.upTo, bases)
    }

    private fun onQuery(message: SyncAttachmentQuery) {
        val held = ArrayList<SyncAttachmentRef>()
        for (file in message.files) {
            val ref = store.attachmentRef(file.kind, file.name)
            if (ref != null) held += ref else owed += file
        }
        answers.addLast(SyncAttachmentFiles(held, answer = true))
    }

    private fun onFiles(message: SyncAttachmentFiles) {
        if (message.answer) askPending = false
        // Only what notes of this device name and it doesn't hold
        val missing =
            message.files.filter { ref ->
                SyncAttachmentName(ref.kind, ref.name) in asked &&
                    !store.hasAttachment(ref.kind, ref.name)
            }
        if (missing.isEmpty()) return
        store.wantAttachments(missing)
        missing.forEach(::want)
    }

    private fun want(ref: SyncAttachmentRef) {
        // Not a fingerprint: nothing to ask for
        if (!ref.sha256.isFingerprint()) return
        val refs = wanted.getOrPut(ref.sha256) { ArrayList() }
        if (refs.none { it.kind == ref.kind && it.name == ref.name }) refs += ref
    }

    private fun onAttachmentData(message: SyncAttachmentData) {
        // The bytes that follow are read even if nobody waits for them any more
        if (message.size >= 0 && message.length > 0) expectedBytes = message
        val current = download
        if (current == null || current.sha256 != message.sha256) return
        if (message.size > 0) current.size = message.size
        when {
            message.size < 0 -> giveUp(current)
            message.length > 0 -> Unit
            message.offset == current.incoming.length && message.offset >= message.size ->
                finish(current)
            else -> giveUp(current)
        }
    }

    /** The file can't be had from this device now: tried again in another session. */
    private fun giveUp(current: Download) {
        current.incoming.close()
        unavailable += current.sha256
        download = null
    }

    private fun finish(current: Download) {
        download = null
        val refs = wanted[current.sha256].orEmpty()
        if (current.incoming.finish(refs)) {
            wanted.remove(current.sha256)
            filesChanged = true
            filesReceived++
        } else {
            unavailable += current.sha256
        }
    }

    private companion object {
        const val PERCENT = 100

        /** The format since which a hello tells an older copy put back ([SyncHello.sent]). */
        const val FORMAT_OF_COPIES = 2
    }
}

/**
 * The labels of this device, to give the notes that come and go the texts they have here.
 *
 * The notes name their labels by their text, and a text changes: on this device, on the other one,
 * while a note is on its way or waits for an editor to be closed. So a note is sent with the
 * identity of each of its labels ([com.klaver.notes.shared.sync.SyncNoteChange.labelIds]), and a
 * base is kept with them ([tagged]): read again, each label has the text it has now.
 */
internal class LabelNames(labels: List<SyncLabel>) {
    private val textById = labels.associate { it.id to it.value }
    private val idByText = labels.associate { it.value to it.id }

    fun idOf(text: String): String? = idByText[text]

    /**
     * The text now of the label of identity [id] that had the text [text], `null` if it is gone.
     */
    private fun textOf(id: String, text: String): String? =
        when {
            // A label without identity (none of the labels of the device that named it)
            id.isEmpty() -> text
            else -> textById[id] ?: text.takeIf { it in idByText }
        }

    /** A note received, its labels named as this device names them now. */
    fun received(note: Note, labelIds: List<String>): Note {
        if (note.labels.isEmpty()) return note
        val labels =
            note.labels.mapIndexedNotNull { index, text ->
                textOf(labelIds.getOrNull(index).orEmpty(), text)
            }
        return if (labels == note.labels) note else note.copy(labels = labels.distinct())
    }

    /** [note] to keep as a base: each label with its identity. */
    fun tagged(note: Note): Note {
        if (note.labels.isEmpty()) return note
        return note.copy(
            labels =
                note.labels.map { text -> idOf(text)?.let { "$TAG$it$SEPARATOR$text" } ?: text }
        )
    }

    /** A base kept by [tagged], its labels named as this device names them now. */
    fun untagged(note: Note): Note {
        if (note.labels.none { it.startsWith(TAG) }) return note
        val labels =
            note.labels.mapNotNull { label ->
                if (!label.startsWith(TAG)) return@mapNotNull label
                val id = label.substring(TAG.length).substringBefore(SEPARATOR)
                textOf(id, label.substringAfter(SEPARATOR, ""))
            }
        return note.copy(labels = labels.distinct())
    }

    private companion object {
        /** Before the identity of a label in a base; no text of a label starts like this. */
        const val TAG = "\u001Flabel:"
        const val SEPARATOR = "\u001F="
    }
}

/**
 * A fingerprint of these labels, the same for the same labels whatever their order: two devices
 * know from it whether they keep the same base for the merge of their labels
 * ([com.klaver.notes.shared.sync.SyncLabels.base]).
 */
fun labelsFingerprint(labels: List<SyncLabel>): String =
    hash128(
        labels
            .sortedBy { it.id }
            .joinToString("\n") { "${it.id}\u0000${it.value}\u0000${it.order}" }
    )

/** Whether this can be the fingerprint of a content: SHA-256 as 64 hexadecimal characters. */
fun String.isFingerprint(): Boolean =
    length == FINGERPRINT_LENGTH && all { it in '0'..'9' || it in 'a'..'f' }

private const val FINGERPRINT_LENGTH = 64
