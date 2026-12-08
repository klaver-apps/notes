package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.textFiles
import com.klaver.notes.shared.model.withLabelsRenamed
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import com.klaver.notes.shared.sync.SyncLabel
import java.sql.ResultSet
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer

/**
 * What can be read of the database, inside [NotesDatabase.read] or [NotesDatabase.write] (and their
 * blocking forms): everything read in one block is one consistent state.
 *
 * The functions block (they read the disk): never call them on the thread of the interface.
 */
open class NotesReader internal constructor(internal val sql: Sql) {

    // --- State of the tracking of the changes (same meaning as on Android, sous-étape 03) ---

    /**
     * The counter of the changes: each change of a note or of a label adds one to it and stamps it
     * on what changed. It only grows and has nothing to do with the clock. 0 if nothing ever
     * changed.
     */
    fun revision(): Long = sql.long("SELECT revision FROM SyncState WHERE id = 0")

    /**
     * The identity of this database, made with it. Another one than last time (data folder made
     * anew), or a [revision] lower than a revision another device kept for it (an older copy of the
     * file put back): the revisions kept for it mean nothing any more.
     */
    fun databaseId(): String =
        sql.queryOne("SELECT databaseId FROM SyncState WHERE id = 0") { it.getString(1) }
            ?: error("Database without state")

    // --- Notes ---

    fun note(id: String): StoredNote? =
        sql.query("$SELECT_NOTE WHERE id = ?", id, row = ::storedNote).firstOrNull()?.decoded()

    /** The notes of these identities that exist, in the order of [ids]. */
    fun notes(ids: Collection<String>): List<StoredNote> = ids.mapNotNull(::note)

    fun allNotes(): List<StoredNote> =
        sql.query("$SELECT_NOTE ORDER BY id", row = ::storedNote).decoded()

    fun noteCount(): Int = sql.long("SELECT count(*) FROM Note").toInt()

    /**
     * The notes a list shows: those of the folders of [query], hidden or not as it says, narrowed
     * to a label and to a keyword, folder after folder (NOTES, ARCHIVED, DELETED) and sorted in
     * each folder (pinned notes first). Same rules as the lists of the Android app.
     */
    fun notes(query: NoteQuery): List<StoredNote> {
        if (query.folders.isEmpty()) return emptyList()
        val folders = NoteFolder.entries.filter { it in query.folders }
        val marks = folders.joinToString(",") { "?" }
        val rows =
            sql.query(
                    "$SELECT_NOTE WHERE hidden = ? AND folder IN ($marks)",
                    query.hidden,
                    *folders.toTypedArray(),
                    row = ::storedNote,
                )
                .decoded()
        val keyword = query.keyword
        // A document is also found by the text read from its pages, up to date or to read again.
        // The notes are narrowed first: the text of the pages of a hidden document never brings
        // it out of the hidden notes
        val found: Set<String> by lazy { pageTextsWith(keyword) }
        return rows
            .filter { stored ->
                val note = stored.note
                when (val labels = query.labels) {
                    LabelFilter.Any -> true
                    LabelFilter.None -> note.labels.isEmpty()
                    is LabelFilter.Label -> labels.value in note.labels
                } &&
                    (keyword.isEmpty() ||
                        note.matches(keyword, searchLabels = query.labels == LabelFilter.Any) ||
                        note.pages.textFiles().any { it in found })
            }
            .sortedWith(
                compareBy<StoredNote> { FOLDER_ORDER.indexOf(it.note.folder) }
                    .then(query.sort.comparator)
            )
    }

    /** The folders that have hidden notes (the tabs of the hidden notes: archived, deleted). */
    fun foldersOfHiddenNotes(): Set<NoteFolder> =
        sql.query("SELECT DISTINCT folder FROM Note WHERE hidden = 1") { it.getString(1) }
            .mapNotNullTo(LinkedHashSet()) { name ->
                NoteFolder.entries.firstOrNull { it.name == name }
            }

    /** The notes with reminders, outside of the bin, the archive and the hidden notes. */
    fun notesWithReminders(): List<StoredNote> =
        notes(NoteQuery()).filter { it.note.reminders.isNotEmpty() }

    /**
     * The notes whose reminders notify (sous-étape 17), as on Android: those of the folder Notes
     * with reminders, the hidden ones included (their notification shows nothing of them).
     */
    fun notesWithAlarms(): List<StoredNote> =
        (notes(NoteQuery()) + notes(NoteQuery(hidden = true))).filter {
            it.note.reminders.isNotEmpty()
        }

    /** The colours the notes have, for the choice of a colour. */
    fun colors(): Set<String> = allNotes().mapTo(LinkedHashSet()) { it.note.color }

    /**
     * The notes inserted or changed after the revision [since], the oldest change first, without
     * those whose last change was received from [exceptOrigin] (`null`: all of them). `since = 0`:
     * every note.
     */
    fun noteChangesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<StoredNote> =
        sql.query(
                "$SELECT_NOTE WHERE revision > ? AND $NOT_FROM ORDER BY revision LIMIT ?",
                since,
                exceptOrigin,
                exceptOrigin,
                limit,
                row = ::storedNote,
            )
            .decoded()

    /** See [noteChangesSince]: the notes deleted for good after [since]. */
    fun deletedNotesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<DeletedNote> =
        sql.query(
            "SELECT id, revision, deletedTimestamp, origin FROM DeletedNote " +
                "WHERE revision > ? AND $NOT_FROM ORDER BY revision LIMIT ?",
            since,
            exceptOrigin,
            exceptOrigin,
            limit,
            row = ::deletedNote,
        )

    /**
     * How many notes [noteChangesSince] and [deletedNotesSince] give: what is left to send, for the
     * progress the screens show.
     */
    fun changesCountSince(since: Long, exceptOrigin: String? = null): Int =
        (sql.long(
                "SELECT COUNT(*) FROM Note WHERE revision > ? AND $NOT_FROM",
                since,
                exceptOrigin,
                exceptOrigin,
            ) +
                sql.long(
                    "SELECT COUNT(*) FROM DeletedNote WHERE revision > ? AND $NOT_FROM",
                    since,
                    exceptOrigin,
                    exceptOrigin,
                ))
            .toInt()

    /** The trace of the deletion of this note on this computer, `null` if there is none. */
    fun deletedNote(id: String): DeletedNote? =
        sql.queryOne(
            "SELECT id, revision, deletedTimestamp, origin FROM DeletedNote WHERE id = ?",
            id,
            row = ::deletedNote,
        )

    // --- Labels ---

    /** The labels in their order: the highest [StoredLabel.order] first, then by text. */
    fun labels(): List<StoredLabel> =
        sql.query("$SELECT_LABEL ORDER BY position DESC, value ASC", row = ::storedLabel)

    fun label(value: String): StoredLabel? =
        sql.queryOne("$SELECT_LABEL WHERE value = ?", value, row = ::storedLabel)

    fun labelById(id: String): StoredLabel? =
        sql.queryOne("$SELECT_LABEL WHERE id = ?", id, row = ::storedLabel)

    /** See [noteChangesSince]: the labels created, renamed or moved after [since]. */
    fun labelChangesSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<StoredLabel> =
        sql.query(
            "$SELECT_LABEL WHERE revision > ? AND $NOT_FROM ORDER BY revision LIMIT ?",
            since,
            exceptOrigin,
            exceptOrigin,
            limit,
            row = ::storedLabel,
        )

    /** See [noteChangesSince]: the labels deleted after [since]. */
    fun deletedLabelsSince(
        since: Long,
        exceptOrigin: String? = null,
        limit: Int = -1,
    ): List<DeletedLabel> =
        sql.query(
            "SELECT id, value, revision, deletedTimestamp, origin FROM DeletedLabel " +
                "WHERE revision > ? AND $NOT_FROM ORDER BY revision LIMIT ?",
            since,
            exceptOrigin,
            exceptOrigin,
            limit,
            row = ::deletedLabel,
        )

    fun deletedLabel(id: String): DeletedLabel? =
        sql.queryOne(
            "SELECT id, value, revision, deletedTimestamp, origin FROM DeletedLabel WHERE id = ?",
            id,
            row = ::deletedLabel,
        )

    // --- Paired devices: where the synchronisation stands, bases of the merge (sous-étape 04) ---

    fun device(device: String): DeviceSync? =
        sql.queryOne("$SELECT_DEVICE WHERE id = ?", device, row = ::deviceSync)

    /** The devices something is kept for. */
    fun devices(): List<DeviceSync> = sql.query("$SELECT_DEVICE ORDER BY id", row = ::deviceSync)

    /**
     * The last version of the note [noteId] that this computer and [device] both held
     * (`NoteMerge.base`), `null` if there is none.
     */
    fun noteBase(device: String, noteId: String): Note? =
        sql.queryOne(
                "SELECT content FROM NoteBase WHERE device = ? AND noteId = ?",
                device,
                noteId,
            ) {
                it.getString(1)
            }
            ?.let { decodeNote(noteId, it) }

    /** The notes a base is kept for with [device]. */
    fun noteBaseIds(device: String): List<String> =
        sql.query("SELECT noteId FROM NoteBase WHERE device = ? ORDER BY noteId", device) {
            it.getString(1)
        }

    /** The labels after the last merge with [device] (`LabelMerge.labels`), `null` if never. */
    fun labelsBase(device: String): List<SyncLabel>? =
        sql.queryOne("SELECT labelsBase FROM Device WHERE id = ?", device) { it.getString(1) }
            ?.let { text ->
                try {
                    SyncFormat.json.decodeFromString(LABELS, text)
                } catch (e: SerializationException) {
                    // Never the error itself: its text quotes the labels
                    AppLog.warning(
                        "Base des étiquettes illisible pour l'appareil $device " +
                            "(${e::class.simpleName})"
                    )
                    null
                }
            }

    // --- Attachments ---

    fun attachment(kind: AttachmentKind, name: String): StoredAttachment? =
        sql.queryOne(
            "$SELECT_ATTACHMENT WHERE kind = ? AND name = ?",
            kind,
            name,
            row = ::storedAttachment,
        )

    fun attachments(): List<StoredAttachment> =
        sql.query("$SELECT_ATTACHMENT ORDER BY kind, name", row = ::storedAttachment)

    /** The files of this computer whose content has this fingerprint. */
    fun attachmentsBySha256(sha256: String): List<StoredAttachment> =
        sql.query(
            "$SELECT_ATTACHMENT WHERE sha256 = ? ORDER BY kind, name",
            sha256.lowercase(),
            row = ::storedAttachment,
        )

    /**
     * The files that notes received name and that this computer doesn't hold yet, as they were
     * announced by the device that sent the notes (sous-étape 07).
     */
    fun pendingAttachments(): List<StoredAttachment> =
        sql.query(
            "SELECT kind, name, sha256, size FROM PendingAttachment ORDER BY kind, name",
            row = ::storedAttachment,
        )

    /**
     * The attachments the notes name, whatever their folder: kind and name of file. The files of
     * the pages of the documents are among them (`Note.attachmentKeys`).
     */
    fun referencedAttachments(): Set<Pair<AttachmentKind, String>> {
        val referenced = LinkedHashSet<Pair<AttachmentKind, String>>()
        for (stored in allNotes()) referenced += stored.note.attachmentNames()
        return referenced
    }

    // --- Text of the pages of the documents, for the search (version 4) ---

    /** The files of texts in the index. */
    fun pageTextNames(): Set<String> =
        sql.query("SELECT DISTINCT name FROM PageTextIndex") { it.getString(1) }.toSet()

    /** The text of each page of the file of a text [name], in their order; empty if not indexed. */
    fun pageTexts(name: String): List<String> =
        sql.query("SELECT text FROM PageTextIndex WHERE name = ? ORDER BY page", name) {
            it.getString(1)
        }

    /** The files of texts whose text contains [keyword], whatever the case. */
    fun pageTextsWith(keyword: String): Set<String> =
        sql.query("SELECT name, text FROM PageTextIndex") { it.getString(1) to it.getString(2) }
            .filter { (_, text) -> text.contains(keyword, ignoreCase = true) }
            .mapTo(HashSet()) { it.first }

    /** The files of texts the pages of the documents name. */
    fun referencedPageTexts(): Set<String> =
        allNotes().flatMapTo(LinkedHashSet()) { it.note.pages.textFiles() }

    // --- Rows ---

    /** A row of `Note` before its content is read. */
    internal class NoteRow(
        val id: String,
        val content: String,
        val revision: Long,
        val origin: String?,
    )

    private fun storedNote(row: ResultSet) =
        NoteRow(row.getString(1), row.getString(2), row.getLong(3), row.getString(4))

    private fun NoteRow.decoded(): StoredNote? =
        decodeNote(id, content)?.let { StoredNote(id, it, revision, origin) }

    private fun List<NoteRow>.decoded(): List<StoredNote> = mapNotNull { it.decoded() }

    /** A note that can't be read is left in the database and left out of what is read. */
    private fun decodeNote(id: String, content: String): Note? =
        try {
            SyncFormat.decodeNote(content)
        } catch (e: IllegalArgumentException) {
            // Never the error itself: its text quotes the content of the note
            AppLog.warning("Note illisible dans la base : $id (${e::class.simpleName})")
            null
        }

    private fun deletedNote(row: ResultSet) =
        DeletedNote(row.getString(1), row.getLong(2), row.getLong(3), row.getString(4))

    private fun storedLabel(row: ResultSet) =
        StoredLabel(
            row.getString(1),
            row.getString(2),
            row.getInt(3),
            row.getLong(4),
            row.getString(5),
        )

    private fun deletedLabel(row: ResultSet) =
        DeletedLabel(
            row.getString(1),
            row.getString(2),
            row.getLong(3),
            row.getLong(4),
            row.getString(5),
        )

    private fun deviceSync(row: ResultSet) =
        DeviceSync(
            device = row.getString(1),
            databaseId = row.getString(2),
            receivedRevision = row.getLong(3),
            acknowledgedRevision = row.getLong(4),
            lastSyncTimestamp = row.getLong(5).takeUnless { row.wasNull() },
            sentRevision = row.getLong(6).takeUnless { row.wasNull() },
            seenRevision = row.getLong(7).takeUnless { row.wasNull() },
        )

    private fun storedAttachment(row: ResultSet) =
        StoredAttachment(
            AttachmentKind.valueOf(row.getString(1)),
            row.getString(2),
            row.getString(3),
            row.getLong(4),
        )

    internal companion object {
        const val SELECT_NOTE = "SELECT id, content, revision, origin FROM Note"
        const val SELECT_LABEL = "SELECT id, value, position, revision, origin FROM Label"
        const val SELECT_DEVICE =
            "SELECT id, databaseId, receivedRevision, acknowledgedRevision, lastSyncTimestamp, sentRevision, seenRevision FROM Device"
        const val SELECT_ATTACHMENT = "SELECT kind, name, sha256, size FROM Attachment"

        /** Not received from the device given twice as argument (`null`: nothing left out). */
        const val NOT_FROM = "(? IS NULL OR origin IS NULL OR origin != ?)"
        val FOLDER_ORDER = listOf(NoteFolder.NOTES, NoteFolder.ARCHIVED, NoteFolder.DELETED)
        val LABELS = ListSerializer(SyncLabel.serializer())
    }
}

/** Whether the title, the text or an item of this note contains [keyword], whatever the case. */
internal fun Note.matches(keyword: String, searchLabels: Boolean): Boolean =
    title.contains(keyword, ignoreCase = true) ||
        body.contains(keyword, ignoreCase = true) ||
        (searchLabels && labels.any { it.contains(keyword, ignoreCase = true) }) ||
        items.any { it.body.contains(keyword, ignoreCase = true) }

/** The files this note names, those of its pages included: kind and name. */
fun Note.attachmentNames(): List<Pair<AttachmentKind, String>> = attachmentKeys()

/**
 * What can be written, inside [NotesDatabase.write] (or its blocking form): the whole block is one
 * transaction, written entirely or, if it throws, not at all.
 *
 * Every change of a note or of a label is tracked here, as the triggers of the Android app do
 * (sous-étape 03): it takes a new revision and the [origin] of the block; what is written again as
 * it was is not a change; a note or a label deleted for good leaves a trace.
 *
 * @property origin the device the changes of this block were received from (the `origin` of
 *   `applyRemoteChanges` on Android), `null` for changes made on this computer. Changes with an
 *   origin still take a revision (a third device gets them) but are left out of what is sent back
 *   to this device ([noteChangesSince] with `exceptOrigin`)
 */
class NotesWriter internal constructor(sql: Sql, origin: String?, private val now: () -> Long) :
    NotesReader(sql) {

    var origin: String? = origin
        private set

    /**
     * Runs [block] as changes made on this computer, inside a block of changes received from a
     * device: what the synchronisation writes that the other device doesn't hold (the result of a
     * merge, the copy of a version that could not be merged), in the same transaction as the rest.
     */
    fun <T> asLocal(block: () -> T): T {
        val received = origin
        origin = null
        try {
            return block()
        } finally {
            origin = received
        }
    }

    /** The time of the clock of the database, milliseconds: what dates a change made here. */
    internal fun currentTime(): Long = now()

    /** Whether this block wrote anything: those who observe the database are then told. */
    internal var changed = false
        private set

    /** The images of the hidden notes this block wrote ([NotesDatabase.hiddenImages]). */
    internal val hiddenImages = ArrayList<String>()

    private fun nextRevision(): Long {
        sql.execute("UPDATE SyncState SET revision = revision + 1 WHERE id = 0")
        changed = true
        return revision()
    }

    // --- Notes ---

    /**
     * Adds a note and gives it an identity. [id] is only given for a note that has one already
     * (received from another device, restored from a backup).
     */
    fun createNote(note: Note, id: String = newSyncId()): StoredNote {
        require(note(id) == null) { "A note has this identity already: $id" }
        putNote(id, note)
        return checkNotNull(note(id))
    }

    /**
     * Writes the note of identity [id]: over the one this computer has, else as a new note (the
     * trace of its deletion on this computer, if any, is forgotten: the note is back).
     *
     * @return whether something changed; a note written as it was keeps its revision
     */
    fun putNote(id: String, note: Note): Boolean {
        require(id.isSyncId()) { "Not an identity: '$id'" }
        val canonical = note.canonical()
        val content = SyncFormat.encodeNote(canonical)
        val before = sql.queryOne("SELECT content FROM Note WHERE id = ?", id) { it.getString(1) }
        if (before == content) return false
        val revision = nextRevision()
        if (before == null) {
            sql.execute(
                "INSERT INTO Note (id, folder, hidden, content, revision, origin) VALUES (?, ?, ?, ?, ?, ?)",
                id,
                canonical.folder,
                canonical.hidden,
                content,
                revision,
                origin,
            )
            sql.execute("DELETE FROM DeletedNote WHERE id = ?", id)
        } else {
            sql.execute(
                "UPDATE Note SET folder = ?, hidden = ?, content = ?, revision = ?, origin = ? WHERE id = ?",
                canonical.folder,
                canonical.hidden,
                content,
                revision,
                origin,
                id,
            )
        }
        if (canonical.hidden) {
            canonical.images.mapTo(hiddenImages) { it.localName }
            // The pages of a hidden document are hidden images too
            canonical.pages
                .attachmentKeys()
                .filter { it.first == AttachmentKind.IMAGE }
                .mapTo(hiddenImages) { it.second }
        }
        return true
    }

    /**
     * Changes the note [id] with [transform], if it exists.
     *
     * @return the note after the change, `null` if this computer doesn't have it
     */
    fun updateNote(id: String, transform: (Note) -> Note): StoredNote? {
        val stored = note(id) ?: return null
        putNote(id, transform(stored.note))
        return note(id)
    }

    /** [updateNote] for several notes; returns how many exist. */
    fun updateNotes(ids: Collection<String>, transform: (Note) -> Note): Int = ids.count {
        updateNote(it, transform) != null
    }

    /**
     * Deletes the note [id] for good and leaves a trace of it for the other devices (a note put in
     * the bin is only moved: [updateNote]). The files of its attachments are left to the caller
     * ([AttachmentStore.delete]).
     *
     * @return the note deleted, `null` if this computer doesn't have it. Written again with
     *   [putNote] ("Undo"), it is the same note for the other devices
     */
    fun deleteNote(id: String): StoredNote? {
        val stored = note(id)
        if (stored == null) {
            // A row that can't be read is deleted all the same
            if (sql.long("SELECT count(*) FROM Note WHERE id = ?", id) == 0L) return null
        }
        val revision = nextRevision()
        sql.execute("DELETE FROM Note WHERE id = ?", id)
        sql.execute(
            "INSERT OR REPLACE INTO DeletedNote (id, revision, deletedTimestamp, origin) VALUES (?, ?, ?, ?)",
            id,
            revision,
            now(),
            origin,
        )
        return stored
    }

    fun deleteNotes(ids: Collection<String>): List<StoredNote> = ids.mapNotNull(::deleteNote)

    /**
     * Marks the note [id] as changed by this block without changing it, or the trace of its
     * deletion if this computer doesn't have the note (made if there is none): it takes a new
     * revision, and is sent to the other devices like any change (`NoteWrite.Touch` of the
     * synchronisation).
     */
    fun touchNote(id: String) {
        require(id.isSyncId()) { "Not an identity: '$id'" }
        val revision = nextRevision()
        val touched =
            sql.execute(
                "UPDATE Note SET revision = ?, origin = ? WHERE id = ?",
                revision,
                origin,
                id,
            )
        if (touched == 0) {
            sql.execute(
                "INSERT OR REPLACE INTO DeletedNote (id, revision, deletedTimestamp, origin) " +
                    "VALUES (?, ?, COALESCE((SELECT deletedTimestamp FROM DeletedNote WHERE id = ?), ?), ?)",
                id,
                revision,
                id,
                now(),
                origin,
            )
        }
    }

    /**
     * Forgets the notes deleted up to the revision [upTo] included: once every device that
     * synchronises with this computer has got them. Returns how many were forgotten.
     */
    fun purgeDeletedNotes(upTo: Long): Int =
        sql.execute("DELETE FROM DeletedNote WHERE revision <= ?", upTo).also(::wrote)

    /** Forgets the notes deleted before [timestamp] (a device gone for good is not waited for). */
    fun purgeDeletedNotesOlderThan(timestamp: Long): Int =
        sql.execute("DELETE FROM DeletedNote WHERE deletedTimestamp < ?", timestamp).also(::wrote)

    // --- Labels ---

    /**
     * Adds the label [value], after the others ([StoredLabel.order]).
     *
     * @return `false` if a label has this text already (nothing is changed)
     */
    fun addLabel(value: String, id: String = newSyncId()): Boolean {
        require(id.isSyncId()) { "Not an identity: '$id'" }
        if (label(value) != null || labelById(id) != null) return false
        val position = sql.long("SELECT COALESCE(MAX(position), -1) + 1 FROM Label").toInt()
        insertLabel(SyncLabel(id, value, position))
        return true
    }

    private fun insertLabel(label: SyncLabel) {
        sql.execute(
            "INSERT INTO Label (id, value, position, revision, origin) VALUES (?, ?, ?, ?, ?)",
            label.id,
            label.value,
            label.order,
            nextRevision(),
            origin,
        )
        sql.execute("DELETE FROM DeletedLabel WHERE id = ?", label.id)
    }

    /**
     * Renames a label, in the notes too (they take a new revision). The label keeps its identity.
     *
     * @return `false` if there is no label [oldValue], or if a label [newValue] exists already
     */
    fun renameLabel(oldValue: String, newValue: String): Boolean {
        if (oldValue == newValue) return label(oldValue) != null
        if (label(oldValue) == null || label(newValue) != null) return false
        renameLabelsInNotes(mapOf(oldValue to newValue))
        sql.execute(
            "UPDATE Label SET value = ?, revision = ?, origin = ? WHERE value = ?",
            newValue,
            nextRevision(),
            origin,
            oldValue,
        )
        return true
    }

    /**
     * Deletes a label, removes it from the notes and leaves a trace of it for the other devices.
     *
     * @return `false` if there is no such label
     */
    fun deleteLabel(value: String): Boolean {
        val label = label(value) ?: return false
        renameLabelsInNotes(mapOf(value to null))
        removeLabel(label)
        return true
    }

    private fun removeLabel(label: StoredLabel) {
        val revision = nextRevision()
        sql.execute("DELETE FROM Label WHERE id = ?", label.id)
        sql.execute(
            "INSERT OR REPLACE INTO DeletedLabel (id, value, revision, deletedTimestamp, origin) VALUES (?, ?, ?, ?, ?)",
            label.id,
            label.value,
            revision,
            now(),
            origin,
        )
    }

    /** Puts the labels in the order of [values], the first one first; the others follow. */
    fun reorderLabels(values: List<String>) {
        val current = labels()
        val ordered =
            values.mapNotNull { value -> current.firstOrNull { it.value == value } } +
                current.filter { it.value !in values }
        ordered.forEachIndexed { index, label -> setLabelOrder(label, ordered.size - 1 - index) }
    }

    private fun setLabelOrder(label: StoredLabel, order: Int) {
        if (label.order == order) return
        sql.execute(
            "UPDATE Label SET position = ?, revision = ?, origin = ? WHERE id = ?",
            order,
            nextRevision(),
            origin,
            label.id,
        )
    }

    /**
     * Renames or removes labels in every note that has them, all at once (two labels can swap their
     * texts): [renames] gives, for a text, the new text or `null` if the label is gone
     * (`LabelMerge.localRenames`). The table of the labels is not touched. Returns how many notes
     * changed.
     */
    fun renameLabelsInNotes(renames: Map<String, String?>): Int {
        if (renames.isEmpty()) return 0
        return allNotes().count { stored ->
            putNote(stored.id, stored.note.withLabelsRenamed(renames))
        }
    }

    /**
     * Makes the labels of this computer those of [labels] (identity, text and order), as the merge
     * of the labels wants it (`LabelMerge.labels`): a label whose identity is not in [labels] is
     * deleted (with a trace), the others are created, renamed or moved. The notes are not touched
     * ([renameLabelsInNotes] before).
     */
    fun replaceLabels(labels: List<SyncLabel>) {
        require(labels.all { it.id.isSyncId() }) { "Not an identity" }
        require(labels.map { it.value }.toSet().size == labels.size) { "Two labels of one text" }
        require(labels.map { it.id }.toSet().size == labels.size) { "Two labels of one identity" }
        val wanted = labels.associateBy { it.id }
        val current = labels().associateBy { it.id }
        for (label in current.values) if (label.id !in wanted) removeLabel(label)
        // Texts that move from one label to another: out of the way first, the text is unique
        val renamed =
            wanted.values.filter { current[it.id]?.value?.let { old -> old != it.value } == true }
        for (label in renamed) {
            sql.execute("UPDATE Label SET value = ? WHERE id = ?", RENAMING + label.id, label.id)
        }
        for (label in wanted.values) {
            val before = current[label.id]
            when {
                before == null -> insertLabel(label)
                before.value != label.value || before.order != label.order ->
                    sql.execute(
                        "UPDATE Label SET value = ?, position = ?, revision = ?, origin = ? WHERE id = ?",
                        label.value,
                        label.order,
                        nextRevision(),
                        origin,
                        label.id,
                    )
            }
        }
    }

    /**
     * Gives the label [value] of this computer the identity [id] it has on another device (two
     * devices that made the same label each on its side agree on one identity). The trace of a
     * deletion of [id] on this computer is forgotten.
     *
     * @return `false` if there is no label [value], or if another label has this identity already
     */
    fun setLabelIdentity(value: String, id: String): Boolean {
        require(id.isSyncId()) { "Not an identity: '$id'" }
        val current = label(value) ?: return false
        if (current.id == id) return true
        if (labelById(id) != null) return false
        sql.execute("DELETE FROM DeletedLabel WHERE id = ?", id)
        sql.execute(
            "UPDATE Label SET id = ?, revision = ?, origin = ? WHERE value = ?",
            id,
            nextRevision(),
            origin,
            value,
        )
        return true
    }

    /** See [purgeDeletedNotes]. */
    fun purgeDeletedLabels(upTo: Long): Int =
        sql.execute("DELETE FROM DeletedLabel WHERE revision <= ?", upTo).also(::wrote)

    /** See [purgeDeletedNotesOlderThan]. */
    fun purgeDeletedLabelsOlderThan(timestamp: Long): Int =
        sql.execute("DELETE FROM DeletedLabel WHERE deletedTimestamp < ?", timestamp).also(::wrote)

    // --- Paired devices ---

    /** Keeps where the synchronisation stands with [state].device (its bases are not touched). */
    fun putDevice(state: DeviceSync) {
        ensureDevice(state.device)
        sql.execute(
            "UPDATE Device SET databaseId = ?, receivedRevision = ?, acknowledgedRevision = ?, lastSyncTimestamp = ?, sentRevision = ?, seenRevision = ? WHERE id = ?",
            state.databaseId,
            state.receivedRevision,
            state.acknowledgedRevision,
            state.lastSyncTimestamp,
            state.sentRevision,
            state.seenRevision,
            state.device,
        )
        changed = true
    }

    private fun ensureDevice(device: String) {
        require(device.isNotEmpty())
        sql.execute("INSERT OR IGNORE INTO Device (id) VALUES (?)", device)
    }

    /**
     * Keeps [note] as the base of the merge of the note [noteId] with [device]; `null` forgets it.
     */
    fun setNoteBase(device: String, noteId: String, note: Note?) {
        if (note == null) {
            sql.execute("DELETE FROM NoteBase WHERE device = ? AND noteId = ?", device, noteId)
        } else {
            ensureDevice(device)
            sql.execute(
                "INSERT OR REPLACE INTO NoteBase (device, noteId, content) VALUES (?, ?, ?)",
                device,
                noteId,
                SyncFormat.encodeNote(note.canonical()),
            )
        }
        changed = true
    }

    /** [renameLabelsInNotes] for the bases kept for [device] (`LabelMerge.baseRenames`). */
    fun renameLabelsInBases(device: String, renames: Map<String, String?>) {
        if (renames.isEmpty()) return
        for (noteId in noteBaseIds(device)) {
            val base = noteBase(device, noteId) ?: continue
            val renamed = base.withLabelsRenamed(renames)
            if (renamed != base) setNoteBase(device, noteId, renamed)
        }
    }

    /** Keeps the labels after a merge with [device] as the base of the next one; `null` forgets. */
    fun setLabelsBase(device: String, labels: List<SyncLabel>?) {
        ensureDevice(device)
        sql.execute(
            "UPDATE Device SET labelsBase = ? WHERE id = ?",
            labels?.let { SyncFormat.json.encodeToString(LABELS, it) },
            device,
        )
        changed = true
    }

    /**
     * Forgets the bases of [device] and where the synchronisation stood with it: everything is
     * compared again next time (nothing is lost, the merge without base keeps both sides). For a
     * device whose database was made anew, or whose revisions went back.
     */
    fun resetDevice(device: String) {
        sql.execute("DELETE FROM Device WHERE id = ?", device)
        // What was received from it is not known to be on it any more: sent like the rest
        for (table in listOf("Note", "DeletedNote", "Label", "DeletedLabel")) {
            sql.execute("UPDATE $table SET origin = NULL WHERE origin = ?", device)
        }
        changed = true
    }

    /** Forgets everything kept for [device]: it is not paired any more. */
    fun forgetDevice(device: String) = resetDevice(device)

    /**
     * Forgets every device that is not in [paired] (to call with the paired devices at startup).
     */
    fun retainDevices(paired: Set<String>) {
        for (state in devices()) if (state.device !in paired) forgetDevice(state.device)
    }

    // --- Attachments ---

    /** Written by [AttachmentStore] when it puts a file in place. */
    internal fun putAttachment(attachment: StoredAttachment) {
        sql.execute(
            "INSERT OR REPLACE INTO Attachment (kind, name, sha256, size) VALUES (?, ?, ?, ?)",
            attachment.kind,
            attachment.name,
            attachment.sha256.lowercase(),
            attachment.size,
        )
        changed = true
    }

    internal fun removeAttachment(kind: AttachmentKind, name: String) {
        sql.execute("DELETE FROM Attachment WHERE kind = ? AND name = ?", kind, name).also(::wrote)
    }

    /**
     * Keeps the text of each page of the file of a text [name] for the search (at least one row, so
     * that an empty text is known as read). Written by [PageTexts] only.
     */
    internal fun putPageTexts(name: String, texts: List<String>) {
        sql.execute("DELETE FROM PageTextIndex WHERE name = ?", name)
        texts
            .ifEmpty { listOf("") }
            .forEachIndexed { page, text ->
                sql.execute(
                    "INSERT INTO PageTextIndex (name, page, text) VALUES (?, ?, ?)",
                    name,
                    page,
                    text,
                )
            }
        changed = true
    }

    internal fun removePageTexts(name: String) {
        sql.execute("DELETE FROM PageTextIndex WHERE name = ?", name).also(::wrote)
    }

    /** Keeps a file to get from another device, with the fingerprint it was announced with. */
    fun putPendingAttachment(attachment: StoredAttachment) {
        sql.execute(
            "INSERT OR REPLACE INTO PendingAttachment (kind, name, sha256, size) VALUES (?, ?, ?, ?)",
            attachment.kind,
            attachment.name,
            attachment.sha256.lowercase(),
            attachment.size,
        )
        changed = true
    }

    fun removePendingAttachment(kind: AttachmentKind, name: String) {
        sql.execute("DELETE FROM PendingAttachment WHERE kind = ? AND name = ?", kind, name)
            .also(::wrote)
    }

    private fun wrote(rows: Int) {
        if (rows > 0) changed = true
    }

    private companion object {
        /** Before the identity of a label, its text while several labels are renamed at once. */
        const val RENAMING = "\u0001renaming "
    }
}
