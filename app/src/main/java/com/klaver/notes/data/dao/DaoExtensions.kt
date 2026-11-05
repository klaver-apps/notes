package com.klaver.notes.data.dao

import android.content.Context
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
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
