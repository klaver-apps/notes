package com.klaver.notes.data.dao

import android.content.Context
import android.content.Intent
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.utils.PinnedNotificationManager
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.pinAndScheduleReminders

suspend fun Context.moveBaseNotes(baseNoteDao: BaseNoteDao, ids: LongArray, folder: Folder) {
    // Only reminders of notes in NOTES folder are active
    if (folder == Folder.DELETED) {
        baseNoteDao.move(ids, folder, System.currentTimeMillis())
    } else {
        baseNoteDao.move(ids, folder)
    }
    val notes = baseNoteDao.getByIds(ids)
    // Only reminders of notes in NOTES folder are active
    when (folder) {
        Folder.NOTES -> pinAndScheduleReminders(notes)
        else -> cancelPinAndReminders(notes)
    }
}

/**
 * Undoes the move of the note [id] from its editor to [movedTo] ("Annuler" of the list it goes back
 * to): it goes back to [folderFrom], with [modifiedTimestamp], its date of modification without the
 * move (see NoteModel.modifiedTimestampWithoutMove), as [moveBaseNotesBack] does for a selection.
 * Without this date, the note is only moved back.
 */
suspend fun Context.moveBaseNoteBack(
    baseNoteDao: BaseNoteDao,
    id: Long,
    folderFrom: Folder,
    movedTo: Folder,
    modifiedTimestamp: Long?,
) {
    val note = baseNoteDao.get(id)
    if (note == null || modifiedTimestamp == null) {
        moveBaseNotes(baseNoteDao, longArrayOf(id), folderFrom)
        return
    }
    moveBaseNotesBack(
        baseNoteDao,
        listOf(note.copy(folder = folderFrom, modifiedTimestamp = modifiedTimestamp)),
        movedTo,
    )
}

/**
 * Undoes [moveBaseNotes] of [notesBefore] to [movedTo] ("Annuler"): each note goes back to the
 * folder it was in, with the date of modification it had. A move to the deleted notes sets this
 * date (it is the date the note was deleted, see [BaseNoteDao.getDeletedNoteIdsOlderThan]), and so
 * does a move back to them: the note would come back as modified now, at the top of a sort by date
 * of modification, and a note restored by mistake would start again its delay before being removed
 * for good. A move between the notes and the archive does not change it, nor does its undo.
 */
suspend fun Context.moveBaseNotesBack(
    baseNoteDao: BaseNoteDao,
    notesBefore: Collection<BaseNote>,
    movedTo: Folder,
) {
    val restoresDate = movedTo == Folder.DELETED || notesBefore.any { it.folder == Folder.DELETED }
    notesBefore
        .groupBy { it.folder }
        .forEach { (folder, notes) ->
            if (restoresDate) {
                notes.forEach { note -> baseNoteDao.move(note.id, folder, note.modifiedTimestamp) }
            } else {
                baseNoteDao.move(notes.map { it.id }.toLongArray(), folder)
            }
            val moved = baseNoteDao.getByIds(notes.map { it.id }.toLongArray())
            // Only reminders of notes in NOTES folder are active
            when (folder) {
                Folder.NOTES -> pinAndScheduleReminders(moved)
                else -> cancelPinAndReminders(moved)
            }
        }
}

/**
 * Hides the notes [ids] ([hidden]), or shows them again. Outside of the app, a hidden note no
 * longer shows its content: its widgets are locked, its pin in the notifications is removed (it
 * comes back once the note is shown again), its reminders say only that a hidden note has a
 * reminder.
 */
suspend fun Context.hideBaseNotes(baseNoteDao: BaseNoteDao, ids: LongArray, hidden: Boolean) {
    baseNoteDao.updateHidden(ids, hidden)
    if (hidden) ids.forEach { id -> PinnedNotificationManager.cancel(this, id) }
    refreshNotesShownOutside(ids)
}

/** Undoes [hideBaseNotes] of [notesBefore] ("Annuler"): each note hidden or not as it was. */
suspend fun Context.hideBaseNotesBack(baseNoteDao: BaseNoteDao, notesBefore: Collection<BaseNote>) {
    notesBefore
        .groupBy { it.hidden }
        .forEach { (hidden, notes) ->
            val ids = notes.map { it.id }.toLongArray()
            baseNoteDao.updateHidden(ids, hidden)
            if (hidden) ids.forEach { id -> PinnedNotificationManager.cancel(this, id) }
        }
    refreshNotesShownOutside(notesBefore.map { it.id }.toLongArray())
}

/**
 * The widgets and the notifications (pin, reminders) of the notes [ids], shown outside of the app,
 * follow whether the notes are hidden (see ReminderReceiver.updateNotifications).
 */
private fun Context.refreshNotesShownOutside(ids: LongArray) {
    WidgetProvider.sendBroadcast(this, ids)
    ids.forEach { id ->
        sendBroadcast(
            Intent(this, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_UPDATE_NOTIFICATIONS
                putExtra(ReminderReceiver.EXTRA_NOTE_ID, id)
            }
        )
    }
}
