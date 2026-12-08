package com.klaver.notes.data.sync

import android.content.ContextWrapper
import android.content.Intent
import androidx.room.withTransaction
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.data.model.getNoteLinkTarget
import com.klaver.notes.data.model.getNoteTypeFromUrl
import com.klaver.notes.data.model.isNoteUrl
import com.klaver.notes.data.sync.AttachmentHashes.sha256
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.shared.merge.LabelMerge
import com.klaver.notes.shared.merge.LabelSet
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.textFiles
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncAttachmentName
import com.klaver.notes.shared.sync.SyncAttachmentRef
import com.klaver.notes.shared.sync.SyncFormat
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
import com.klaver.notes.utils.PinnedNotificationManager
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.asAttachments
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.cancelReminder
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.isAttachmentFileName
import com.klaver.notes.utils.log
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.scheduleReminder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer

/**
 * The notes of the app as the synchronisation between devices reads and writes them ([SyncStore]),
 * over the Room database: the notes ([BaseNote], converted from and to the shared `Note`), the
 * labels, the tracking of their changes ([SyncDao], kept by the triggers of [SyncTracking]), what
 * is kept for each paired device ([SyncDevice], [SyncNoteBase]) and the files of the attachments.
 *
 * What is received is written in one transaction, stamped as received from the other device
 * ([applyRemoteChanges]) except what that device doesn't hold yet. Once it is written, what follows
 * a change made in the app follows here too: the alarms of the reminders, the widgets, the files of
 * a note deleted.
 *
 * Every function blocks (database, files): the synchronisation calls them on its own threads, never
 * on the main thread.
 *
 * A link from a note to another one (`note://<id>/<type>`) names the note by its id on this phone:
 * sent, it names it by its identity on every device, and it is kept so when it is received (the
 * editor opens both forms).
 */
class AndroidSyncStore(
    private val context: ContextWrapper,
    private val database: NotesDatabase,
    private val preferences: NotesPreferences = NotesPreferences.getInstance(context),
) : SyncStore {

    private val dao = database.getSyncDao()
    private val notes = database.getBaseNoteDao()
    private val labelDao = database.getLabelDao()

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }

    override fun databaseId(): String = blocking {
        dao.getDatabaseId() ?: error("Database without the state of its tracking")
    }

    override fun revision(): Long = blocking { dao.getRevision() }

    override fun peerState(peer: String): SyncPeerState? = blocking {
        dao.getDevice(peer)?.let {
            SyncPeerState(
                it.databaseId,
                it.receivedRevision,
                it.acknowledgedRevision,
                it.lastSyncTimestamp,
                it.sentRevision,
                it.seenRevision,
            )
        }
    }

    private suspend fun device(peer: String): SyncDevice =
        dao.getDevice(peer) ?: SyncDevice(peer, null, 0, 0, null, null)

    override fun putPeerState(peer: String, state: SyncPeerState) = blocking {
        database.withTransaction {
            dao.putDevice(
                device(peer)
                    .copy(
                        databaseId = state.databaseId,
                        receivedRevision = state.receivedRevision,
                        acknowledgedRevision = state.acknowledgedRevision,
                        lastSyncTimestamp = state.lastSyncTimestamp,
                        sentRevision = state.sentRevision,
                        seenRevision = state.seenRevision,
                    )
            )
        }
    }

    override fun resetPeer(peer: String) = blocking { dao.forgetDevice(peer) }

    // --- Labels ---

    private suspend fun readLabels(): LabelSet {
        val identities = dao.getAllLabelSync().associate { it.value to it.syncId }
        return LabelSet(
            dao.getLabels().mapNotNull { label ->
                identities[label.value]?.let { label.toSyncLabel(it) }
            },
            dao.getDeletedLabelsSince(0).mapTo(HashSet()) { it.syncId },
        )
    }

    override fun labels(): LabelSet = blocking { readLabels() }

    override fun labelsBase(peer: String): List<SyncLabel>? = blocking {
        dao.getDevice(peer)?.labelsBase?.let { text ->
            try {
                SyncFormat.json.decodeFromString(LABELS, text)
            } catch (_: SerializationException) {
                null
            }
        }
    }

    override fun applyLabels(
        peer: String,
        expected: LabelSet,
        merge: LabelMerge,
        keepAsBase: Boolean,
    ): Boolean = blocking {
        val changed = ArrayList<Long>()
        val applied = database.withTransaction {
            if (readLabels() != expected) return@withTransaction false
            // The labels in the notes. A note with changes the other device doesn't have yet
            // is renamed as a change of this phone: it stays to send
            val acknowledged = dao.getDevice(peer)?.acknowledgedRevision ?: 0
            val received = ArrayList<Pair<Long, List<String>>>()
            if (merge.localRenames.isNotEmpty()) {
                for (note in notes.getAll()) {
                    if (note.labels.none { it in merge.localRenames }) continue
                    val labels =
                        note.labels
                            .mapNotNull {
                                if (it in merge.localRenames) merge.localRenames[it] else it
                            }
                            .distinct()
                    changed += note.id
                    val sync = dao.getNoteSync(note.id)
                    val held = sync == null || sync.origin == peer || sync.revision <= acknowledged
                    if (held) received += note.id to labels else notes.updateLabels(note.id, labels)
                }
            }
            database.applyRemoteChanges(peer) {
                received.forEach { (id, labels) -> notes.updateLabels(id, labels) }
                replaceLabels(merge.labels)
            }
            if (keepAsBase) {
                val text = SyncFormat.json.encodeToString(LABELS, merge.labels)
                dao.putDevice(device(peer).copy(labelsBase = text))
            }
            true
        }
        if (applied && changed.isNotEmpty()) {
            WidgetProvider.sendBroadcast(context, changed.toLongArray())
        }
        applied
    }

    /**
     * Makes the labels of this phone those of [wanted]: identity, text and order. A label whose
     * identity is not wanted is deleted (the notes are renamed before, not here).
     */
    private suspend fun replaceLabels(wanted: List<SyncLabel>) {
        val byId = wanted.associateBy { it.id }
        val identities = dao.getAllLabelSync()
        val current = dao.getLabels().associateBy { it.value }
        for (identity in identities) {
            if (identity.syncId !in byId) labelDao.delete(identity.value)
        }
        // Texts that move from one label to another: out of the way first, the text is the key
        val kept = identities.filter { it.syncId in byId }
        val renamed = kept.filter { byId.getValue(it.syncId).value != it.value }
        for (identity in renamed) labelDao.update(identity.value, RENAMING + identity.syncId)
        for (identity in renamed) {
            labelDao.update(RENAMING + identity.syncId, byId.getValue(identity.syncId).value)
        }
        val existing = kept.mapTo(HashSet()) { it.syncId }
        for (label in wanted) {
            if (label.id in existing) {
                val before = kept.first { it.syncId == label.id }
                if (current[before.value]?.order != label.order) {
                    labelDao.update(Label(label.value, label.order))
                }
            } else {
                labelDao.insert(Label(label.value, label.order))
                dao.setLabelIdentity(label.value, label.id)
            }
        }
    }

    // --- Notes ---

    override fun changesSince(peer: String, since: Long, limit: Int): LocalChanges = blocking {
        class Read(
            val notes: List<Pair<NoteSync, BaseNote>>,
            val deleted: List<SyncNoteDeletion>,
            val revision: Long,
            val more: Boolean,
        )
        val read = database.withTransaction {
            var from = since
            var found: List<Pair<NoteSync, BaseNote>>
            var more: Boolean
            while (true) {
                val changed = dao.getNoteChangesSince(from, exceptOrigin = peer, limit = limit + 1)
                val page = changed.take(limit)
                found = page.mapNotNull { sync -> notes.get(sync.noteId)?.let { sync to it } }
                more = changed.size > limit
                // "More notes changed" is never said with no note: the session reads the
                // revision to go on from in the last one. A whole page of rows without their
                // note (never expected: prepare() repairs the tracking) is passed over
                if (found.isNotEmpty() || !more) break
                from = page.last().revision
            }
            Read(
                found,
                dao.getDeletedNotesSince(since, exceptOrigin = peer).map {
                    SyncNoteDeletion(it.syncId, it.revision, it.deletedTimestamp)
                },
                dao.getRevision(),
                more,
            )
        }
        LocalChanges(
            notes = read.notes.map { (sync, note) -> local(sync, note) },
            deleted = read.deleted,
            revision = read.revision,
            moreNotes = read.more,
        )
    }

    override fun changesCount(peer: String, since: Long): Int = blocking {
        dao.countChangesSince(since, exceptOrigin = peer)
    }

    private suspend fun local(sync: NoteSync, baseNote: BaseNote): LocalNote {
        val note = baseNote.toNote().withSharedLinks()
        val attachments = note.attachmentKeys().mapNotNull { (kind, name) -> refOf(kind, name) }
        return LocalNote(sync.syncId, sync.revision, note, attachments)
    }

    override fun localNote(id: String): LocalNote? = blocking {
        val sync = dao.getNoteSyncBySyncId(id) ?: return@blocking null
        notes.get(sync.noteId)?.let { local(sync, it) }
    }

    override fun deletion(id: String): SyncNoteDeletion? = blocking {
        dao.getDeletedNote(id)?.let {
            SyncNoteDeletion(it.syncId, it.revision, it.deletedTimestamp)
        }
    }

    override fun noteBase(peer: String, id: String): Note? = blocking {
        dao.getNoteBase(peer, id)?.let { text ->
            try {
                SyncFormat.decodeNote(text)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    override fun isEditing(id: String): Boolean = blocking {
        dao.getNoteSyncBySyncId(id)?.noteId?.let { it in NotesBeingEdited } == true
    }

    /** What to do once the notes are written, as the app does after it changes them itself. */
    private class Written(val before: BaseNote?, val after: BaseNote?)

    override fun applyIncoming(peer: String, plan: IncomingPlan): Boolean = blocking {
        // The files of the copies first: a note never names a file that could be there and isn't
        for (copy in plan.steps.flatMap { it.copies }) {
            if (dao.getNoteSyncBySyncId(copy.id) != null || dao.getDeletedNote(copy.id) != null) {
                continue
            }
            for (file in copy.files) copyFile(file.kind, file.from, file.to)
        }
        val sorting = preferences.listItemSorting.value
        val written = ArrayList<Written>()
        val applied = database.withTransaction {
            // Changed on this phone since the merge was computed, or opened in an editor since
            // the session looked (the editor holds the note, then reads it in a transaction that
            // comes after this one or before it, BaseNoteDao.getForEditing): to compute again
            for (step in plan.steps) {
                val sync = dao.getNoteSyncBySyncId(step.id)
                if (sync?.revision != step.expectedRevision) return@withTransaction false
                if (sync != null && sync.noteId in NotesBeingEdited) return@withTransaction false
            }
            suspend fun put(id: String, note: Note) {
                val before = dao.getNoteBySyncId(id)
                val noteId = dao.upsertNoteBySyncId(id, note.toBaseNote(before, sorting))
                written += Written(before, notes.get(noteId))
            }
            // What the other device doesn't hold: changes of this phone
            for (step in plan.steps) {
                for (copy in step.copies) {
                    // Made already, and maybe changed or deleted since: left as it is
                    val known =
                        dao.getNoteSyncBySyncId(copy.id) != null ||
                            dao.getDeletedNote(copy.id) != null
                    if (!known) put(copy.id, copy.note)
                }
                val write = step.write
                if (write is NoteWrite.Put && write.asLocal) put(step.id, write.note)
                if (write == NoteWrite.Touch) dao.touchNote(step.id, System.currentTimeMillis())
            }
            // What it holds: changes received from it
            database.applyRemoteChanges(peer) {
                for (step in plan.steps) {
                    when (val write = step.write) {
                        is NoteWrite.Put -> if (!write.asLocal) put(step.id, write.note)
                        NoteWrite.Delete ->
                            dao.deleteNoteBySyncId(step.id)?.let { written += Written(it, null) }
                        NoteWrite.Touch,
                        null -> Unit
                    }
                }
            }
            for (step in plan.steps) {
                val base = step.base
                if (base == null) dao.deleteNoteBase(peer, step.id)
                else dao.putNoteBase(SyncNoteBase(peer, step.id, SyncFormat.encodeNote(base)))
                for (ref in step.wanted) if (ref.isUsable()) dao.putPendingAttachment(ref.pending())
            }
            plan.receivedUpTo?.let { upTo ->
                val state = device(peer)
                if (upTo > state.receivedRevision) {
                    dao.putDevice(state.copy(receivedRevision = upTo))
                }
            }
            // How far something of the other device was written here, a message applied in part
            // included: what tells an older copy of its data put back (SyncPeerState.seenRevision)
            val seen = maxOf(plan.seenUpTo ?: 0, plan.receivedUpTo ?: 0)
            if (seen > 0) {
                val state = device(peer)
                val before = state.seenRevision ?: state.receivedRevision
                if (state.seenRevision == null || seen > before) {
                    dao.putDevice(state.copy(seenRevision = maxOf(before, seen)))
                }
            }
            true
        }
        if (applied) {
            afterWrites(written)
            // The copy of a document has files of texts of its own, copied above: searched too
            if (plan.steps.any { step -> step.copies.any { it.note.pages.isNotEmpty() } }) {
                PageTexts.refresh(context)
            }
        }
        applied
    }

    /**
     * The alarms of the reminders, the notifications, the widgets and the files, as the screens of
     * the app do when they change or delete a note.
     */
    private fun afterWrites(written: List<Written>) {
        if (written.isEmpty()) return
        val deleted = written.filter { it.after == null }.mapNotNull { it.before }
        try {
            if (deleted.isNotEmpty()) {
                context.cancelPinAndReminders(deleted)
                // After the notes are gone from the database: a file another note names is kept
                context.deleteAttachments(deleted)
            }
            for (change in written) {
                val after = change.after ?: continue
                val before = change.before
                followReminders(before, after)
                if (before?.isPinnedToStatus == true) {
                    if (after.folder == Folder.NOTES)
                        PinnedNotificationManager.notify(context, after)
                    else PinnedNotificationManager.cancel(context, after.id)
                }
                if (before != null) {
                    // The notifications of its reminders show its content
                    context.sendBroadcast(
                        Intent(context, ReminderReceiver::class.java).apply {
                            action = ReminderReceiver.ACTION_UPDATE_NOTIFICATIONS
                            putExtra(ReminderReceiver.EXTRA_NOTE_ID, after.id)
                        }
                    )
                }
            }
            dropPageFiles(written)
            val ids = written.mapNotNull { (it.after ?: it.before)?.id }.toLongArray()
            WidgetProvider.sendBroadcast(context, ids)
        } catch (e: RuntimeException) {
            // The notes are written: what follows them must not undo the synchronisation
            context.log(TAG, "Following the notes received failed", throwable = e)
        }
    }

    /**
     * The files of the pages that a document names no more once a version received is written (a
     * page removed, or worked again, on the other device), as `DocumentPages` does for a change
     * made on this phone: a file is never changed, so each page worked again would leave one
     * behind. A file another page or another note still names is kept ([deleteAttachments] looks in
     * the database, after the notes are written), and the rows of the search follow the files of
     * the texts.
     */
    private fun dropPageFiles(written: List<Written>) {
        val gone = written.flatMap { change ->
            val after = change.after ?: return@flatMap emptyList()
            val named = after.pages.attachmentKeys().mapTo(HashSet()) { it.second }
            change.before?.pages.orEmpty().asAttachments().filter { it.localName !in named }
        }
        if (gone.isEmpty()) return
        context.deleteAttachments(gone)
        blocking { PageTexts.refresh(context) }
    }

    /** The alarms follow the reminders: a merge can add, remove or renumber them. */
    private fun followReminders(before: BaseNote?, after: BaseNote) {
        fun Reminder.same(other: Reminder) =
            id == other.id && dateTime == other.dateTime && repetition == other.repetition
        val active = after.folder == Folder.NOTES
        val wasActive = before?.folder == Folder.NOTES
        for (old in before?.reminders.orEmpty()) {
            if (!active || after.reminders.none { it.same(old) }) {
                context.cancelReminder(after.id, old.id)
            }
        }
        if (!active) return
        for (reminder in after.reminders) {
            if (!wasActive || before?.reminders.orEmpty().none { it.same(reminder) }) {
                context.scheduleReminder(after.id, reminder)
            }
        }
    }

    override fun acknowledged(peer: String, upTo: Long, bases: List<Pair<String, Note?>>) =
        blocking {
            database.withTransaction {
                for ((id, note) in bases) {
                    if (note == null) dao.deleteNoteBase(peer, id)
                    else dao.putNoteBase(SyncNoteBase(peer, id, SyncFormat.encodeNote(note)))
                }
                val state = device(peer)
                if (upTo > state.acknowledgedRevision) {
                    dao.putDevice(state.copy(acknowledgedRevision = upTo))
                }
            }
        }

    /**
     * Kept before the changes are sent ([SyncDevice.sentRevision], version 16 of the database), as
     * the computer does: the other device can't hold a revision of this database beyond it. If it
     * says it does, the file of this database was replaced by an older copy and written since: both
     * devices then compare everything again, nothing is written over (`SyncSession`,
     * `SyncKnownLimitsTest` of `:shared`, whose two cases were limits of the phone until then).
     */
    override fun sent(peer: String, upTo: Long) = blocking {
        database.withTransaction {
            val state = device(peer)
            if (upTo > (state.sentRevision ?: -1)) dao.putDevice(state.copy(sentRevision = upTo))
        }
    }

    override fun markSynced(peer: String, timestamp: Long) = blocking {
        database.withTransaction { dao.putDevice(device(peer).copy(lastSyncTimestamp = timestamp)) }
    }

    // --- Links between notes ---

    /** The links to other notes of this phone, written with the identities of the notes. */
    private suspend fun Note.withSharedLinks(): Note {
        if (spans.none { it.link && it.linkData.isNoteUrl() }) return this
        return copy(
            spans =
                spans.map { span ->
                    val url = span.linkData
                    if (!span.link || url == null || !url.isNoteUrl()) return@map span
                    val localId = url.getNoteLinkTarget().toLongOrNull() ?: return@map span
                    val identity = dao.getNoteSync(localId)?.syncId ?: return@map span
                    try {
                        span.copy(linkData = identity.createNoteUrl(url.getNoteTypeFromUrl()))
                    } catch (_: IllegalArgumentException) {
                        span
                    }
                }
        )
    }

    // --- Attachments ---

    private fun SyncAttachmentRef.isUsable() =
        name.isAttachmentFileName() && sha256.isFingerprint() && size >= 0

    private fun SyncAttachmentRef.pending() = PendingAttachment(kind.subfolder, name, sha256, size)

    private fun directory(kind: AttachmentKind): File =
        when (kind) {
            AttachmentKind.IMAGE -> context.getCurrentImagesDirectory()
            AttachmentKind.FILE -> context.getCurrentFilesDirectory()
            AttachmentKind.AUDIO -> context.getCurrentAudioDirectory()
        }

    private fun existing(kind: AttachmentKind, name: String): File? =
        context.resolveAttachmentFile(kind.subfolder, name)?.takeIf { it.isFile }

    /** A name that can't be a file of this phone is never asked for. */
    override fun hasAttachment(kind: AttachmentKind, name: String): Boolean =
        !name.isAttachmentFileName() || existing(kind, name) != null

    private suspend fun refOf(kind: AttachmentKind, name: String): SyncAttachmentRef? {
        if (!name.isAttachmentFileName()) return null
        return AttachmentHashes.of(context, kind.subfolder, name)?.let {
            SyncAttachmentRef(kind, name, it.sha256, it.size)
        }
    }

    override fun attachmentRef(kind: AttachmentKind, name: String): SyncAttachmentRef? = blocking {
        refOf(kind, name)
    }

    /** Copies the file [from] as [to], if this phone holds it and doesn't hold [to] yet. */
    private fun copyFile(kind: AttachmentKind, from: String, to: String): Boolean {
        if (!to.isAttachmentFileName()) return false
        if (existing(kind, to) != null) return true
        val source = existing(kind, from) ?: return false
        return try {
            put(source, kind, to, move = false)
            true
        } catch (e: IOException) {
            context.log(TAG, "Copying an attachment failed", throwable = e)
            false
        }
    }

    /** Puts the content of [source] in place as the file [name], written beside first. */
    private fun put(source: File, kind: AttachmentKind, name: String, move: Boolean) {
        val target = File(directory(kind), name)
        if (move && source.renameTo(target)) return
        val temporary = File(target.parentFile, "$name$TEMPORARY_SUFFIX")
        try {
            source.inputStream().use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            if (!temporary.renameTo(target)) throw IOException("Could not put '$name' in place")
        } finally {
            temporary.delete()
        }
        if (move) source.delete()
    }

    override fun adoptAttachment(ref: SyncAttachmentRef): Boolean = blocking {
        if (hasAttachment(ref.kind, ref.name)) return@blocking true
        val same = AttachmentHashes.find(context, ref.sha256) ?: return@blocking false
        try {
            put(same, ref.kind, ref.name, move = false)
        } catch (e: IOException) {
            context.log(TAG, "Copying an attachment failed", throwable = e)
            return@blocking false
        }
        dao.deletePendingAttachment(ref.kind.subfolder, ref.name)
        // The file of the text of a page (the one of a copy of a document): searched from now on
        if (ref.kind == AttachmentKind.FILE && ref.name in textFiles()) {
            PageTexts.index(context, ref.name)
        }
        true
    }

    /** The files of the texts the pages of the documents name. */
    private fun textFiles(): Set<String> =
        notes.getAllPages().flatMapTo(HashSet()) { Converters.jsonToPages(it).textFiles() }

    /** The files the notes name: kind and name. */
    private fun named(): Set<Pair<AttachmentKind, String>> {
        val result = LinkedHashSet<Pair<AttachmentKind, String>>()
        notes.getAllImages().forEach { json ->
            Converters.jsonToFiles(json).mapTo(result) { AttachmentKind.IMAGE to it.localName }
        }
        notes.getAllFiles().forEach { json ->
            Converters.jsonToFiles(json).mapTo(result) { AttachmentKind.FILE to it.localName }
        }
        notes.getAllAudios().forEach { json ->
            Converters.jsonToAudios(json).mapTo(result) { AttachmentKind.AUDIO to it.name }
        }
        notes.getAllPages().forEach { json ->
            result += Converters.jsonToPages(json).attachmentKeys()
        }
        return result
    }

    private fun PendingAttachment.kind(): AttachmentKind? =
        when (subfolder) {
            SUBFOLDER_IMAGES -> AttachmentKind.IMAGE
            SUBFOLDER_FILES -> AttachmentKind.FILE
            SUBFOLDER_AUDIOS -> AttachmentKind.AUDIO
            else -> null
        }

    override fun pendingAttachments(): List<SyncAttachmentRef> = blocking {
        val named = named()
        val kept = ArrayList<SyncAttachmentRef>()
        for (pending in dao.getPendingAttachments()) {
            val kind = pending.kind()
            val wanted =
                kind != null &&
                    (kind to pending.name) in named &&
                    pending.name.isAttachmentFileName() &&
                    existing(kind, pending.name) == null
            if (wanted)
                kept += SyncAttachmentRef(kind!!, pending.name, pending.sha256, pending.size)
            else dao.deletePendingAttachment(pending.subfolder, pending.name)
        }
        kept
    }

    override fun unknownAttachments(): List<SyncAttachmentName> = blocking {
        val known = dao.getPendingAttachments().mapTo(HashSet()) { it.subfolder to it.name }
        named()
            .filter { (kind, name) ->
                (kind.subfolder to name) !in known &&
                    name.isAttachmentFileName() &&
                    existing(kind, name) == null
            }
            .map { (kind, name) -> SyncAttachmentName(kind, name) }
    }

    override fun wantAttachments(refs: List<SyncAttachmentRef>) = blocking {
        refs.filter { it.isUsable() }.forEach { dao.putPendingAttachment(it.pending()) }
    }

    private fun partialDirectory(): File =
        File(File(context.filesDir, SYNC_DIR), PARTIAL_DIR).apply { mkdirs() }

    override fun receiveAttachment(sha256: String): IncomingAttachment {
        require(sha256.isFingerprint()) { "Not a fingerprint" }
        val partial = File(partialDirectory(), sha256)
        val output = FileOutputStream(partial, true)
        return object : IncomingAttachment {
            private var written = partial.length()

            override val length: Long
                get() = written

            override fun write(bytes: ByteArray) {
                output.write(bytes)
                written += bytes.size
            }

            override fun finish(targets: List<SyncAttachmentRef>): Boolean {
                output.fd.sync()
                output.close()
                if (partial.sha256() != sha256) {
                    // Not the content announced: dropped
                    partial.delete()
                    return false
                }
                val usable = targets.filter { it.isUsable() }
                try {
                    usable.forEachIndexed { index, target ->
                        put(partial, target.kind, target.name, move = index == usable.lastIndex)
                    }
                } finally {
                    partial.delete()
                }
                blocking {
                    for (target in usable) {
                        dao.deletePendingAttachment(target.kind.subfolder, target.name)
                        // Its fingerprint is known from now on
                        AttachmentHashes.of(context, target.kind.subfolder, target.name)
                    }
                    // The file of the text of a page: the search knows it from now on
                    if (usable.any { it.kind == AttachmentKind.FILE && it.name in textFiles() }) {
                        PageTexts.refresh(context)
                    }
                }
                return true
            }

            override fun close() = output.close()
        }
    }

    override fun openAttachment(sha256: String): AttachmentSource? = blocking {
        if (!sha256.isFingerprint()) return@blocking null
        val file = AttachmentHashes.find(context, sha256) ?: return@blocking null
        val stream =
            try {
                FileInputStream(file)
            } catch (_: IOException) {
                return@blocking null
            }
        object : AttachmentSource {
            override val size: Long = file.length()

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

    /**
     * Before a session: every note has its identity, and the pieces of files left by receptions
     * given up long ago are removed.
     */
    fun prepare() = blocking {
        database.repairSyncTracking()
        val limit = System.currentTimeMillis() - PARTIAL_KEPT_MILLIS
        partialDirectory().listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
    }

    companion object {
        private const val TAG = "NotesSync"
        private const val SYNC_DIR = "sync"
        private const val PARTIAL_DIR = "partial"
        private const val TEMPORARY_SUFFIX = ".sync-tmp"

        /** A week: a file whose reception stopped for longer starts again from the beginning. */
        private const val PARTIAL_KEPT_MILLIS = 7L * 24 * 60 * 60 * 1000

        /** Before the identity of a label, its text while several labels are renamed at once. */
        private const val RENAMING = "\u0001renaming "
        private val LABELS = ListSerializer(SyncLabel.serializer())
    }
}
