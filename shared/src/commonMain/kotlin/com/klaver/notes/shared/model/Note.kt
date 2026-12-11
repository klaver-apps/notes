package com.klaver.notes.shared.model

import kotlinx.serialization.Serializable

/**
 * A note or a list as both apps understand it: what is exchanged between the devices, merged
 * ([com.klaver.notes.shared.merge.mergeNote]) and kept on the PC. On Android, the note stays a
 * `BaseNote` in the Room database; `toNote()` and `toBaseNote()` (module android, `data/sync`)
 * convert from and to this class.
 *
 * It holds everything of a note that is the same on every device, and nothing else: no id (the
 * identity of a note for the synchronisation is kept next to it, see
 * [com.klaver.notes.shared.sync.SyncNoteChange.id]), no state of one device (note pinned to the
 * status bar of the phone, reminder notification shown).
 *
 * Every property has a default value and unknown properties are ignored when reading: a property
 * can be added later without breaking the devices that don't know it yet (see
 * [com.klaver.notes.shared.sync.SyncFormat]).
 *
 * @property color `#RRGGBB`, `#AARRGGBB` or [COLOR_DEFAULT] (the predefined ones: [NoteColor])
 * @property timestamp date of creation, milliseconds
 * @property modifiedTimestamp date of the last change of the content, milliseconds. A note that is
 *   only moved (archived, deleted, restored), pinned or coloured keeps it: never used to know
 *   whether a note changed
 * @property labels the texts of its labels ([NoteLabel.value])
 * @property body the text of a [NoteType.NOTE] or of a [NoteType.DOCUMENT]
 * @property spans the formatting of [body]
 * @property items the items of a [NoteType.LIST], in the order the user gave them (see [NoteItem])
 * @property hidden hidden note: only shown among the hidden notes, once unlocked
 * @property pages the pages of a [NoteType.DOCUMENT], in their order (see [NotePage]); a document
 *   also has a [body] and its [spans], as a [NoteType.NOTE]
 */
@Serializable
data class Note(
    val type: NoteType = NoteType.NOTE,
    val folder: NoteFolder = NoteFolder.NOTES,
    val color: String = COLOR_DEFAULT,
    val title: String = "",
    val pinned: Boolean = false,
    val timestamp: Long = 0,
    val modifiedTimestamp: Long = 0,
    val labels: List<String> = emptyList(),
    val body: String = "",
    val spans: List<NoteSpan> = emptyList(),
    val items: List<NoteItem> = emptyList(),
    val images: List<NoteFile> = emptyList(),
    val files: List<NoteFile> = emptyList(),
    val audios: List<NoteAudio> = emptyList(),
    val reminders: List<NoteReminder> = emptyList(),
    val viewMode: NoteViewMode = NoteViewMode.EDIT,
    val hidden: Boolean = false,
    val pages: List<NotePage> = emptyList(),
) {
    companion object {
        const val COLOR_DEFAULT = "DEFAULT"
    }
}

@Serializable
enum class NoteType {
    NOTE,
    LIST,
    /** A document: a text as a [NOTE], and pages ([Note.pages]). */
    DOCUMENT,
}

@Serializable
enum class NoteFolder {
    NOTES,
    DELETED,
    ARCHIVED,
}

@Serializable
enum class NoteViewMode {
    READ_ONLY,
    EDIT,
}

/**
 * The formatting of the characters [start] (included) to [end] (excluded) of [Note.body], counted
 * in UTF-16 code units as in a Kotlin `String`.
 */
@Serializable
data class NoteSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val link: Boolean = false,
    val linkData: String? = null,
    val italic: Boolean = false,
    val monospace: Boolean = false,
    val strikethrough: Boolean = false,
)

/**
 * An item of a list. [Note.items] is flat and in the order the user gave the items, checked or not
 * (where a checked item is shown, at the bottom or in place, is a setting of each device, see
 * [storedLayout]): a task, then its subtasks ([isChild]), then the next task.
 *
 * An item has no identity: the merge recognises the items of two versions of a list by their text
 * and their place.
 *
 * @property checkedTimestamp when it was checked (milliseconds), `null` if it is not
 * @property collapsed whether the subtasks of this task are folded under it
 * @property startedTimestamp when it was started (milliseconds), `null` if it was not; `0` if it is
 *   started at an unknown time (imported text). The item is in progress if it is started and not
 *   [checked]. Checking an item keeps it ([checked] wins); unchecking it, by its box or otherwise,
 *   sets it back to `null` (to do, decision of 2026-12-11).
 */
@Serializable
data class NoteItem(
    val body: String = "",
    val checked: Boolean = false,
    val isChild: Boolean = false,
    val checkedTimestamp: Long? = null,
    val collapsed: Boolean = false,
    val startedTimestamp: Long? = null,
) {
    /** Started and not checked. */
    val inProgress: Boolean
        get() = startedTimestamp != null && !checked
}

/**
 * An image or a file attached to a note. Its content is a file named [localName], a random name
 * given once that is the same on every device; the content is exchanged apart from the note, by its
 * fingerprint ([com.klaver.notes.shared.sync.SyncAttachmentRef]).
 */
@Serializable
data class NoteFile(val localName: String, val originalName: String = "", val mimeType: String = "")

/**
 * A recording attached to a note, in the file [name] (see [NoteFile]).
 *
 * @property duration milliseconds, `null` if unknown
 * @property timestamp date of the recording, milliseconds
 */
@Serializable
data class NoteAudio(val name: String, val duration: Long? = null, val timestamp: Long = 0)

/**
 * @property id number of the reminder in its note
 * @property dateTime milliseconds
 */
@Serializable
data class NoteReminder(val id: Long, val dateTime: Long, val repetition: NoteRepetition? = null)

/**
 * @property occurrence with [RepetitionUnit.MONTHS]: every nth [dayOfWeek] of the month (-1: the
 *   last one)
 * @property dayOfWeek 1 (Sunday) to 7 (Saturday), as `java.util.Calendar`
 */
@Serializable
data class NoteRepetition(
    val value: Int,
    val unit: RepetitionUnit,
    val occurrence: Int? = null,
    val dayOfWeek: Int? = null,
)

@Serializable
enum class RepetitionUnit {
    MINUTES,
    HOURS,
    DAYS,
    WEEKS,
    MONTHS,
    YEARS,
}

/**
 * A label. Its text is its key in the apps (the notes name their labels by their text); for the
 * synchronisation it has an identity that it keeps when renamed
 * ([com.klaver.notes.shared.sync.SyncLabel]).
 *
 * @property order place among the labels: the highest first, then by text
 */
@Serializable data class NoteLabel(val value: String, val order: Int = 0)

/**
 * This note with its labels renamed or removed: [renames] gives, for a text, the new text or `null`
 * if the label is gone; a text that is not in it stays. See
 * [com.klaver.notes.shared.merge.LabelMerge].
 */
fun Note.withLabelsRenamed(renames: Map<String, String?>): Note {
    if (renames.isEmpty() || labels.none { it in renames }) return this
    val renamed = labels.mapNotNull { if (it in renames) renames[it] else it }.distinct()
    return copy(labels = renamed)
}
