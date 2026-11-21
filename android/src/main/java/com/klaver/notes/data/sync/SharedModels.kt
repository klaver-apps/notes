package com.klaver.notes.data.sync

import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.presentation.viewmodel.preference.isAutoSortChecked
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteLabel
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.model.normalized
import com.klaver.notes.shared.model.storedLayout
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncLabel
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import java.util.Date

/**
 * This note as the module shared knows it ([Note]): what the devices exchange and merge. The
 * [BaseNote] and the database of the app are not changed by the synchronisation, this is only
 * another form of the same note.
 *
 * What belongs to this device only is left out: [BaseNote.id], [BaseNote.isPinnedToStatus],
 * [Reminder.isNotificationVisible]. The items of a list are put in the order the user gave them
 * ([ListItem.order]), wherever the checked ones are kept (see [toBaseNote]).
 */
fun BaseNote.toNote(): Note =
    Note(
        type = NoteType.valueOf(type.name),
        folder = NoteFolder.valueOf(folder.name),
        color = color,
        title = title,
        pinned = pinned,
        timestamp = timestamp,
        modifiedTimestamp = modifiedTimestamp,
        labels = labels.toList(),
        body = body,
        spans = spans.map { it.toNoteSpan() },
        items = items.inListOrder(),
        images = images.map { NoteFile(it.localName, it.originalName, it.mimeType) },
        files = files.map { NoteFile(it.localName, it.originalName, it.mimeType) },
        audios = audios.map { NoteAudio(it.name, it.duration, it.timestamp) },
        reminders =
            reminders.map { reminder ->
                NoteReminder(
                    id = reminder.id,
                    dateTime = reminder.dateTime.time,
                    repetition =
                        reminder.repetition?.let {
                            NoteRepetition(
                                it.value,
                                RepetitionUnit.valueOf(it.unit.name),
                                it.occurrence,
                                it.dayOfWeek,
                            )
                        },
                )
            },
        viewMode = com.klaver.notes.shared.model.NoteViewMode.valueOf(viewMode.name),
        hidden = hidden,
        pages = pages,
    )

/**
 * The items as kept in the database, in the order of the list: the tasks by their [ListItem.order],
 * each followed by its subtasks. In the database, the checked tasks can be after all the others
 * (setting "checked items at the bottom"); their order tells where they are in the list. Orders
 * that are missing or shared by several items, as an older version could leave them, are not used:
 * the order is then the one of the database, as in the editor.
 */
private fun List<ListItem>.inListOrder(): List<NoteItem> {
    val groups = ArrayList<MutableList<ListItem>>()
    for (item in this) {
        if (item.isChild && groups.isNotEmpty()) groups.last().add(item)
        else groups.add(arrayListOf(item))
    }
    val orders = map { it.order }
    val ordered =
        if (orders.any { it == null } || orders.toSet().size != size) {
            groups
        } else {
            groups.sortedBy { it.first().order }
        }
    return ordered
        .flatten()
        .map {
            NoteItem(
                it.body,
                it.checked,
                it.isChild,
                it.checkedTimestamp,
                it.collapsed,
                it.startedTimestamp,
            )
        }
        .normalized()
}

/**
 * The [BaseNote] to save for this note, received from another device or merged.
 *
 * @param existing the note of this device that it replaces, `null` for a new note: it gives its
 *   [BaseNote.id] (0 without it: a new id on insertion) and what belongs to this device only
 * @param sorting the setting of the lists of this device
 *   (`NotesPreferences.listItemSorting.value`): with the checked items at the bottom, the checked
 *   tasks are saved after the others, as the editor saves them
 */
fun Note.toBaseNote(
    existing: BaseNote? = null,
    sorting: ListItemSort = ListItemSort.NO_AUTO_SORT,
): BaseNote =
    BaseNote(
        id = existing?.id ?: 0L,
        type = Type.valueOf(type.name),
        folder = Folder.valueOf(folder.name),
        color = color,
        title = title,
        pinned = pinned,
        timestamp = timestamp,
        modifiedTimestamp = modifiedTimestamp,
        labels = labels.toList(),
        body = body,
        spans = spans.map { it.toSpanRepresentation() },
        items =
            items
                .storedLayout(
                    checkedLast = sorting.isAutoSortChecked,
                    byCheckedTime = sorting == ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP,
                )
                .map { (order, item) ->
                    ListItem(
                        body = item.body,
                        checked = item.checked,
                        isChild = item.isChild,
                        order = order,
                        children = mutableListOf(),
                        checkedTimestamp = item.checkedTimestamp,
                        collapsed = item.collapsed,
                        startedTimestamp = item.startedTimestamp,
                    )
                },
        images = images.map { FileAttachment(it.localName, it.originalName, it.mimeType) },
        files = files.map { FileAttachment(it.localName, it.originalName, it.mimeType) },
        audios = audios.map { Audio(it.name, it.duration, it.timestamp) },
        reminders =
            reminders.map { reminder ->
                val date = Date(reminder.dateTime)
                Reminder(
                    id = reminder.id,
                    dateTime = date,
                    repetition =
                        reminder.repetition?.let {
                            Repetition(
                                it.value,
                                RepetitionTimeUnit.valueOf(it.unit.name),
                                it.occurrence,
                                it.dayOfWeek,
                            )
                        },
                    isNotificationVisible =
                        existing
                            ?.reminders
                            ?.find { it.id == reminder.id && it.dateTime == date }
                            ?.isNotificationVisible ?: false,
                )
            },
        viewMode = NoteViewMode.valueOf(viewMode.name),
        isPinnedToStatus = existing?.isPinnedToStatus ?: false,
        hidden = hidden,
        pages = pages,
    )

/** This formatting as the module shared knows it. */
fun SpanRepresentation.toNoteSpan() =
    NoteSpan(
        start = start,
        end = end,
        bold = bold,
        link = link,
        linkData = linkData,
        italic = italic,
        monospace = monospace,
        strikethrough = strikethrough,
    )

fun NoteSpan.toSpanRepresentation() =
    SpanRepresentation(
        start = start,
        end = end,
        bold = bold,
        link = link,
        linkData = linkData,
        italic = italic,
        monospace = monospace,
        strikethrough = strikethrough,
    )

fun Label.toNoteLabel() = NoteLabel(value, order)

fun NoteLabel.toLabel() = Label(value, order)

/** This label as the devices exchange it, with its identity ([LabelSync.syncId]). */
fun Label.toSyncLabel(syncId: String) = SyncLabel(syncId, value, order)

/** The folder of the files of the attachments of this kind (`SUBFOLDER_*`, [AttachmentHash]). */
val AttachmentKind.subfolder: String
    get() =
        when (this) {
            AttachmentKind.IMAGE -> SUBFOLDER_IMAGES
            AttachmentKind.FILE -> SUBFOLDER_FILES
            AttachmentKind.AUDIO -> SUBFOLDER_AUDIOS
        }
