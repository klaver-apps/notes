package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.normalized
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat

/** What to do of a text that two devices rewrote at the same place, each in its own way. */
enum class TextConflictPolicy {
    /**
     * Both versions stay in the note: the lines of the two one after the other in a text, the two
     * items one after the other in a list, the two titles separated by " / ".
     */
    KEEP_BOTH,
    /**
     * The note keeps one version, the other one becomes a copy of the note ([NoteMerge.copies]).
     */
    CONFLICT_COPY,
}

/** @property textConflicts see [TextConflictPolicy] */
data class MergeOptions(val textConflicts: TextConflictPolicy = TextConflictPolicy.KEEP_BOTH)

/** What a device does of a note after [mergeNote]. */
enum class MergeAction {
    /** Nothing: it already holds the result. */
    NONE,
    /** It writes [NoteMerge.note]. */
    WRITE,
    /** It deletes the note for good. */
    DELETE,
}

/** What two devices changed in a note in ways that could not be put together. */
enum class NoteConflict {
    TITLE,
    BODY,
    ITEMS,
    /** One device made a list of the note (or a note of the list), the other one rewrote it. */
    TYPE,
}

/**
 * The result of [mergeNote].
 *
 * @property note the note after the merge, the same on both devices once they both hold it; `null`
 *   if it is deleted
 * @property local what this device does. A [MergeAction.WRITE] is written **as a change received**
 *   from the other device when [sendBack] is `false` (it holds this version already), and as a
 *   change of this device when it is `true`, so that it goes back to the other device
 * @property sendBack whether the other device doesn't hold the result: this device sends it [note]
 *   (or its deletion when [note] is `null`), even if it sent it before
 * @property base the last version of the note that both devices have had, to keep for the next
 *   merge of this note with this device; `null`: nothing to keep. It is the version received, not
 *   the result of the merge: the other device may never get the result as it is. When the other
 *   device acknowledges a version sent to it (taken as it was or merged with its own: what it holds
 *   comes from it), that version becomes the base
 * @property copies notes to create on this device, as its own changes, for what could not be
 *   merged. The same copies, with the same identities, are made by the other device if it merges
 *   too
 * @property conflicts what could not be merged and was kept in both versions (in the note or in
 *   [copies]), for information
 */
data class NoteMerge(
    val note: Note?,
    val local: MergeAction,
    val sendBack: Boolean,
    val base: Note?,
    val copies: List<NoteCopy> = emptyList(),
    val conflicts: Set<NoteConflict> = emptySet(),
)

/**
 * A copy to make of a note.
 *
 * @property id the identity of the copy, derived from the note and from the version copied
 * @property files the files of its attachments, to copy before the note is written: a file belongs
 *   to one note only
 */
data class NoteCopy(val id: String, val note: Note, val files: List<FileCopy>)

/** The file [from] of the attachments of kind [kind] is copied as [to]. */
data class FileCopy(val kind: AttachmentKind, val from: String, val to: String)

/**
 * Decides what becomes of the note [id] when the other device sends its version of it or says it
 * deleted it, without losing anything written on either device. The clocks of the devices are not
 * used to know what changed, only the three versions.
 *
 * - The other device **changed** the note, this one didn't: its version is taken, and the other way
 *   round.
 * - **Both changed** it: the versions are merged property by property, each change against [base].
 *   Texts are merged as [mergeText] does, lists as [mergeItems] does, labels, attachments and
 *   reminders as sets (what one added is added, what one removed is removed). A property that both
 *   set to different values takes the value of the version changed last ([Note.modifiedTimestamp],
 *   which only chooses between two values that are both right), except: a note put in the bin on
 *   one device and rewritten on the other leaves the bin; between two folders, the one furthest
 *   from the bin wins. See [options] for the texts that can't be merged.
 * - One device **deleted** it for good: it is deleted on the other one, unless that one changed it
 *   since [base]; then the note stays, and comes back on the device that deleted it.
 * - No [base] (first exchange about this note with this device): what is the same stays, the rest
 *   is added from both versions; a note deleted on one side and present on the other stays.
 *
 * The merge of two versions gives the same note whichever device computes it.
 *
 * @param base the last version of the note that both devices held ([NoteMerge.base] of the last
 *   merge), `null` if there is none. To keep for each paired device, and to keep for a note deleted
 *   on this device until the other one acknowledged the deletion
 * @param local the note on this device, `null` if it is not there
 * @param localDeleted with [local] `null`: whether this device deleted it (it has the trace of its
 *   deletion), as opposed to never having had it
 * @param remote the version of the other device, `null` if it says it deleted it
 */
fun mergeNote(
    id: String,
    base: Note?,
    local: Note?,
    localDeleted: Boolean,
    remote: Note?,
    options: MergeOptions = MergeOptions(),
): NoteMerge {
    val mine = local?.canonical()
    val theirs = remote?.canonical()
    val common = base?.canonical()
    return when {
        theirs == null && mine == null -> NoteMerge(null, MergeAction.NONE, false, null)
        theirs == null ->
            if (common != null && mine == common) {
                NoteMerge(null, MergeAction.DELETE, false, null)
            } else {
                // Changed here since: it stays, and goes back to the device that deleted it
                NoteMerge(mine, MergeAction.NONE, true, null)
            }
        mine == null && !localDeleted -> NoteMerge(theirs, MergeAction.WRITE, false, theirs)
        mine == null ->
            if (common != null && theirs == common) {
                // The other device has not got the deletion yet
                NoteMerge(null, MergeAction.NONE, true, common)
            } else {
                NoteMerge(theirs, MergeAction.WRITE, false, theirs)
            }
        else -> {
            val merged = NoteMerger(id, common, mine, theirs, options).merge()
            NoteMerge(
                note = merged.note,
                local = if (merged.note == mine) MergeAction.NONE else MergeAction.WRITE,
                sendBack = merged.note != theirs,
                base = theirs,
                copies = merged.copies,
                conflicts = merged.conflicts,
            )
        }
    }
}

/**
 * This note as the merge compares it: a list is a valid one (see [normalized]).
 *
 * Two notes that are the same for the user on two devices are then equal.
 */
fun Note.canonical(): Note {
    val normalized = items.normalized()
    return if (normalized === items) this else copy(items = normalized)
}

private class MergedNote(
    val note: Note,
    val copies: List<NoteCopy>,
    val conflicts: Set<NoteConflict>,
)

private class NoteMerger(
    val id: String,
    val base: Note?,
    local: Note,
    remote: Note,
    val options: MergeOptions,
) {
    // The version changed last is the first one, on both devices: the result is the same
    // whichever device merges
    val localFirst =
        compareValuesBy(local, remote, { it.modifiedTimestamp }, { SyncFormat.encodeNote(it) }) >= 0
    val first = if (localFirst) local else remote
    val second = if (localFirst) remote else local
    val hasBase = base != null
    val conflicts = LinkedHashSet<NoteConflict>()
    val keepBoth = options.textConflicts == TextConflictPolicy.KEEP_BOTH
    val onConflict = if (keepBoth) OnConflict.KEEP_BOTH else OnConflict.TAKE_FIRST

    /** Whether a conflict leaves the second version out of the note: it is kept as a copy. */
    var copySecond = false

    fun <T> scalar(property: (Note) -> T, conflict: (T, T) -> T = { x, _ -> x }): T =
        threeWay(base?.let(property), property(first), property(second), hasBase, conflict)

    fun merge(): MergedNote {
        if (first == second) return MergedNote(first, emptyList(), emptySet())
        if (base != null && first == base) return MergedNote(second, emptyList(), emptySet())
        if (base != null && second == base) return MergedNote(first, emptyList(), emptySet())

        var note =
            first.copy(
                folder = folder(),
                color = scalar({ it.color }),
                title = title(),
                pinned = scalar({ it.pinned }),
                timestamp = scalar({ it.timestamp }) { x, y -> minOf(x, y) },
                modifiedTimestamp = maxOf(first.modifiedTimestamp, second.modifiedTimestamp),
                labels = set({ it.labels }) { it },
                images = set({ it.images }) { it.localName },
                files = set({ it.files }) { it.localName },
                audios = set({ it.audios }) { it.name },
                reminders = reminders(),
                viewMode = scalar({ it.viewMode }),
                // Without a base, a note hidden on one device is hidden
                hidden = scalar({ it.hidden }) { x, y -> x || y },
                pages = pages(),
            )
        note = content(note)
        val copies = if (copySecond) listOf(copyOf(second)) else emptyList()
        return MergedNote(note, copies, conflicts)
    }

    private fun title(): String {
        if (first.title == second.title) return first.title
        val merged = mergeText(base?.title, first.title, second.title, OnConflict.TAKE_FIRST)
        if (merged.conflicts == 0) return merged.text
        // A title that holds the other one is the result of an earlier merge of the two
        if (second.title in first.title) return first.title
        if (first.title in second.title) return second.title
        conflicts.add(NoteConflict.TITLE)
        return when {
            !keepBoth -> first.title.also { copySecond = true }
            first.title.isBlank() -> second.title
            second.title.isBlank() -> first.title
            else -> "${first.title} / ${second.title}"
        }
    }

    private fun folder(): NoteFolder {
        if (base != null) {
            // In the bin on one device, rewritten on the other: it leaves the bin
            fun binned(note: Note) =
                note.folder == NoteFolder.DELETED && base.folder != NoteFolder.DELETED
            if (binned(first) && !binned(second) && rewritten(second)) return second.folder
            if (binned(second) && !binned(first) && rewritten(first)) return first.folder
        }
        return scalar({ it.folder }) { x, y ->
            if (x.distanceToBin() >= y.distanceToBin()) x else y
        }
    }

    private fun NoteFolder.distanceToBin() =
        when (this) {
            NoteFolder.NOTES -> 2
            NoteFolder.ARCHIVED -> 1
            NoteFolder.DELETED -> 0
        }

    private fun rewritten(note: Note): Boolean = base != null && note.rewrittenSince(base)

    /** The type of a note and what goes with it: the text of a note, the items of a list. */
    private fun Note.contentBlock() = listOf(type, body, spans, items)

    private fun content(note: Note): Note {
        if (first.type != second.type) {
            val kept =
                when {
                    base != null && first.contentBlock() == base.contentBlock() -> second
                    base != null && second.contentBlock() == base.contentBlock() -> first
                    else -> {
                        conflicts.add(NoteConflict.TYPE)
                        copySecond = true
                        first
                    }
                }
            return note.copy(
                type = kept.type,
                body = kept.body,
                spans = kept.spans,
                items = kept.items,
            )
        }
        var body = scalar({ it.body })
        var spans = scalar({ it.spans })
        var items = scalar({ it.items })
        // (a document has a text as a note has, and no items)
        if (first.type != NoteType.LIST) {
            val firstUnchanged = hasBase && first.body == base!!.body && first.spans == base.spans
            val secondUnchanged =
                hasBase && second.body == base!!.body && second.spans == base.spans
            when {
                first.body == second.body && first.spans == second.spans -> {}
                firstUnchanged -> {
                    body = second.body
                    spans = second.spans
                }
                secondUnchanged -> {
                    body = first.body
                    spans = first.spans
                }
                else -> {
                    val text = mergeText(base?.body, first.body, second.body, onConflict)
                    if (text.conflicts > 0) {
                        conflicts.add(NoteConflict.BODY)
                        if (!keepBoth) copySecond = true
                    }
                    body = text.text
                    spans =
                        mergeSpans(
                            text,
                            base?.spans,
                            base?.body?.length ?: 0,
                            first.spans,
                            first.body.length,
                            second.spans,
                            second.body.length,
                        )
                }
            }
        } else if (first.items != second.items) {
            val firstUnchanged = hasBase && first.items == base!!.items
            val secondUnchanged = hasBase && second.items == base!!.items
            if (!firstUnchanged && !secondUnchanged) {
                val merged = mergeItems(base?.items, first.items, second.items, onConflict)
                if (merged.conflicts > 0) {
                    conflicts.add(NoteConflict.ITEMS)
                    if (!keepBoth) copySecond = true
                }
                items = merged.items
            }
        }
        return note.copy(type = first.type, body = body, spans = spans, items = items)
    }

    /**
     * A list merged as a set of things named by [key], in the order of the first version: what the
     * second version removed is removed, what it added is added at the end.
     */
    private fun <T, K> set(property: (Note) -> List<T>, key: (T) -> K): List<T> {
        val inFirst = property(first)
        val inSecond = property(second)
        if (inFirst == inSecond) return inFirst
        val inBase = base?.let(property).orEmpty()
        if (hasBase && inFirst == inBase) return inSecond
        if (hasBase && inSecond == inBase) return inFirst
        val baseKeys = inBase.mapTo(HashSet(), key)
        val firstKeys = inFirst.mapTo(HashSet(), key)
        val secondKeys = inSecond.mapTo(HashSet(), key)
        val kept = inFirst.filter { key(it) !in baseKeys || key(it) in secondKeys }
        val added = inSecond.filter { key(it) !in baseKeys && key(it) !in firstKeys }
        return (kept + added).distinctBy(key)
    }

    /** The pages of a document: see [mergePages]. */
    private fun pages(): List<NotePage> {
        if (first.pages == second.pages) return first.pages
        if (base != null && first.pages == base.pages) return second.pages
        if (base != null && second.pages == base.pages) return first.pages
        return mergePages(
            base?.pages,
            first.pages,
            second.pages,
            firstIsLater = first.modifiedTimestamp > second.modifiedTimestamp,
        )
    }

    /** The reminders, each one named by its date and its repetition, with a number of its own. */
    private fun reminders(): List<NoteReminder> {
        val merged = set({ it.reminders }) { it.dateTime to it.repetition }
        val ids = HashSet<Long>()
        var next = (merged.maxOfOrNull { it.id } ?: 0L) + 1
        return merged.map { reminder ->
            if (ids.add(reminder.id)) reminder else reminder.copy(id = next++)
        }
    }

    /**
     * The copy that keeps [note], one of the two versions, when the note itself can't: a note of
     * its own, without its reminders (they stay with the note), with its own files.
     */
    private fun copyOf(note: Note): NoteCopy {
        val copyId = hash128("copy\n$id\n${SyncFormat.encodeNote(note)}")
        val files = ArrayList<FileCopy>()
        fun name(kind: AttachmentKind, name: String): String {
            val extension = name.substringAfterLast('.', "").take(16)
            val copy = hash128("$copyId\n$name") + if (extension.isEmpty()) "" else ".$extension"
            files.add(FileCopy(kind, name, copy))
            return copy
        }
        fun NoteFile.copied(kind: AttachmentKind) = copy(localName = name(kind, localName))
        fun NoteAudio.copied() = copy(name = name(AttachmentKind.AUDIO, name))
        // The pages of the copy are entries of its own, with their own files; a text stays the
        // text of its page (its source is the new name of the file it was read from)
        fun NotePage.copied(): NotePage {
            val before = fingerprint
            val originalKind =
                if (kind == NotePageKind.PDF) AttachmentKind.FILE else AttachmentKind.IMAGE
            val page =
                copy(
                    id = hash128("$copyId\n$id"),
                    original = original?.copied(originalKind),
                    processed = processed?.let { name(AttachmentKind.IMAGE, it) },
                )
            val text = text ?: return page
            return page.copy(
                text =
                    text.copy(
                        file =
                            if (text.file.isEmpty()) "" else name(AttachmentKind.FILE, text.file),
                        source = if (text.source == before) page.fingerprint else "",
                    )
            )
        }
        val copy =
            note.copy(
                images = note.images.map { it.copied(AttachmentKind.IMAGE) },
                files = note.files.map { it.copied(AttachmentKind.FILE) },
                audios = note.audios.map { it.copied() },
                reminders = emptyList(),
                pages = note.pages.map { it.copied() },
            )
        return NoteCopy(copyId, copy, files)
    }
}

/**
 * 32 hexadecimal characters that depend only on [text] (two FNV-1a hashes of 64 bits): an identity
 * that two devices derive alike from the same thing. Not a cryptographic hash.
 */
internal fun hash128(text: String): String {
    var low = -0x340d631b7bdddcdbL // FNV offset basis
    var high = 0x6c62272e07bb0142L
    for (char in text) {
        low = (low xor char.code.toLong()) * 0x100000001b3L
        high = (high xor (char.code.toLong() + 0x9e37L)) * 0x100000001b3L
        high = high xor (high ushr 29)
    }
    return low.toULong().toString(16).padStart(16, '0') +
        high.toULong().toString(16).padStart(16, '0')
}

/**
 * Whether the user rewrote this note since [before]: its title, its text or its items, its type,
 * its attachments or its pages. Its labels, color, pin, reminders and folder are not a rewriting,
 * nor the text read from a page by the phone in the background (the OCR).
 */
fun Note.rewrittenSince(before: Note): Boolean =
    type != before.type ||
        body != before.body ||
        spans != before.spans ||
        items != before.items ||
        title != before.title ||
        images != before.images ||
        files != before.files ||
        audios != before.audios ||
        pages.withoutTexts() != before.pages.withoutTexts()

/**
 * This note, saved by an editor over [before], the version it showed: a note of the bin that the
 * user rewrites there ([rewrittenSince]) leaves the bin, as it does when it is rewritten on another
 * device ([mergeNote]; B3 of 21f, "written in, it is restored"). A note put in the bin by this save
 * stays there.
 */
fun Note.outOfTheBinIfRewritten(before: Note): Note =
    if (
        folder == NoteFolder.DELETED &&
            before.folder == NoteFolder.DELETED &&
            rewrittenSince(before)
    ) {
        copy(folder = NoteFolder.NOTES)
    } else this

/**
 * The pages as the user made them: the text read from a page is written by the phone in the
 * background (the OCR), which rewrites nothing of the document.
 */
private fun List<NotePage>.withoutTexts() = map { it.copy(text = null) }
