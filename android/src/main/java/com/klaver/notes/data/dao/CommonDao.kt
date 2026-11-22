package com.klaver.notes.data.dao

import android.util.Log
import androidx.room.Dao
import androidx.room.Transaction
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.imports.DuplicateNotes
import com.klaver.notes.data.imports.ImportResult
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.LabelsInBaseNote
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.createNoteUrl
import com.klaver.notes.data.model.getNoteIdFromUrlOrNull
import com.klaver.notes.data.model.getNoteTypeFromUrl
import com.klaver.notes.data.model.isNoteUrl
import com.klaver.notes.utils.NoteSplitUtils

@Dao
abstract class CommonDao(private val database: NotesDatabase) {

    @Transaction
    open suspend fun deleteLabel(value: String) {
        val labelsInBaseNotes =
            database.getBaseNoteDao().getListByLabel(value).map { baseNote ->
                val labels = ArrayList(baseNote.labels)
                labels.remove(value)
                LabelsInBaseNote(baseNote.id, labels)
            }
        database.getBaseNoteDao().update(labelsInBaseNotes)
        database.getLabelDao().delete(value)
    }

    @Transaction
    open suspend fun updateLabel(oldValue: String, newValue: String) {
        val labelsInBaseNotes =
            database.getBaseNoteDao().getListByLabel(oldValue).map { baseNote ->
                val labels = ArrayList(baseNote.labels)
                labels.remove(oldValue)
                labels.add(newValue)
                LabelsInBaseNote(baseNote.id, labels)
            }
        database.getBaseNoteDao().update(labelsInBaseNotes)
        database.getLabelDao().update(oldValue, newValue)
    }

    @Transaction
    open suspend fun importBackup(
        baseNotes: List<BaseNote>,
        labels: List<Label>,
        readCorrupted: Int,
        duplicateNotes: DuplicateNotes?,
    ): ImportResult {
        val dao = database.getBaseNoteDao()
        // The notes of the app before the import: never those it adds (BUG-10-02)
        duplicateNotes?.load()
        // Insert notes, splitting oversized text notes instead of truncating
        var insertedCount = 0
        var duplicates = 0
        baseNotes.forEach { note ->
            // Skip duplicates: a note of the app with all the same contents
            val duplicateId = duplicateNotes?.claim(note)
            if (duplicateId == null) {
                if (note.type == Type.NOTE && note.body.length > MAX_BODY_CHAR_LENGTH) {
                    NoteSplitUtils.splitAndInsertForImport(note, dao)
                } else {
                    dao.insert(note.withDocumentTextWithinLimit().copy(id = 0))
                }
                insertedCount++
            } else {
                duplicates++
            }
        }
        val labelDao = database.getLabelDao()
        val maxOrder = labelDao.getMaxOrder() ?: -1
        labelDao.insert(
            labels.mapIndexed { index, label -> Label(label.value, maxOrder + 1 + index) }
        )
        return ImportResult(
            inserted = insertedCount,
            duplicates = duplicates,
            corruptedNotes = readCorrupted,
        )
    }

    /**
     * Import backup with remapping of note links inside spans. Uses a single bulk insert to obtain
     * new IDs, builds an oldId->newId mapping based on [originalIds] order, then rewrites any
     * note:// links in spans to reference the newly created IDs.
     *
     * A note or a label of a backup that has an identity for the synchronisation between devices
     * ([syncIds], in the order of [baseNotes], and [labelSyncIds], by label) keeps it, unless this
     * device knows this identity already (a note it has, or one it deleted): restored on a device
     * made anew, the notes are still the same notes for the other devices.
     */
    @Transaction
    open suspend fun importBackup(
        baseNotes: List<BaseNote>,
        originalIds: List<Long>,
        labels: List<Label>,
        readCorrupted: Int,
        duplicateNotes: DuplicateNotes?,
        syncIds: List<String?> = emptyList(),
        labelSyncIds: Map<String, String> = emptyMap(),
    ): ImportResult {
        val baseNoteDao = database.getBaseNoteDao()
        val syncDao = database.getSyncDao()
        // The notes of the app before the restore: never those it adds (BUG-10-02)
        duplicateNotes?.load()

        // 1) Insert notes with splitting; build mapping from original id -> first-part new id
        val idMap = HashMap<Long, Long>(originalIds.size)
        // Keep all inserted note ids with their spans for remapping pass
        val insertedParts = ArrayList<Pair<Long, List<SpanRepresentation>>>()
        var corrupted = readCorrupted
        var insertedCount = 0
        var duplicates = 0
        for (i in baseNotes.indices) {
            val original = baseNotes[i]
            val duplicateId = duplicateNotes?.claim(original)
            if (duplicateId != null) {
                // Map the old id to the existing duplicate and do not insert
                val oldId = originalIds.getOrNull(i)
                if (oldId != null) idMap[oldId] = duplicateId
                // No parts to update spans for existing notes
                duplicates++
                continue
            }
            val (firstId, parts) =
                try {
                    if (original.type == Type.NOTE && original.body.length > MAX_BODY_CHAR_LENGTH) {
                        NoteSplitUtils.splitAndInsertForImport(original, baseNoteDao)
                    } else {
                        val newId =
                            baseNoteDao.insert(original.withDocumentTextWithinLimit().copy(id = 0))
                        syncIds.getOrNull(i)?.let { syncDao.adoptNoteSyncId(newId, it) }
                        Pair(newId, listOf(Pair(newId, original.spans)))
                    }
                } catch (e: Exception) {
                    Log.e(
                        "Import",
                        "Failed to import note ${original.title} (id: ${original.id}), skipping it as corrupted",
                        e,
                    )
                    corrupted++
                    continue
                }
            val oldId = originalIds.getOrNull(i)
            if (oldId != null) idMap[oldId] = firstId
            insertedParts.addAll(parts)
            insertedCount++
        }

        // 2) Remap note links in spans for all inserted notes
        for ((noteId, spans) in insertedParts) {
            var changed = false
            val updated = spans.map { span ->
                if (span.link && span.linkData?.isNoteUrl() == true) {
                    val url = span.linkData!!
                    // A link that names its note by its identity on every device (it came from
                    // another device) needs no new id
                    val oldTargetId = url.getNoteIdFromUrlOrNull()
                    val type = url.getNoteTypeFromUrl()
                    val newTargetId = oldTargetId?.let { idMap[it] }
                    if (newTargetId != null) {
                        changed = true
                        span.copy(linkData = newTargetId.createNoteUrl(type))
                    } else span
                } else span
            }
            if (changed) {
                try {
                    baseNoteDao.updateSpans(noteId, updated)
                } catch (e: Exception) {
                    Log.e("Import", "Failed to update spans for noteId: ${noteId})", e)
                }
            }
        }

        val labelDaoForRemap = database.getLabelDao()
        val maxOrderForRemap = labelDaoForRemap.getMaxOrder() ?: -1
        val labelsBefore = labelDaoForRemap.getArrayOfAll().toSet()
        labelDaoForRemap.insert(
            labels.mapIndexed { index, label -> Label(label.value, maxOrderForRemap + 1 + index) }
        )
        labels
            .filter { it.value !in labelsBefore }
            .forEach { label ->
                labelSyncIds[label.value]?.let { syncDao.adoptLabelSyncId(label.value, it) }
            }
        return ImportResult(
            inserted = insertedCount,
            duplicates = duplicates,
            corruptedNotes = corrupted,
        )
    }

    /**
     * A document whose text is longer than the app keeps ([MAX_BODY_CHAR_LENGTH]) is never split as
     * a note is (its pages would go to one part only): its text is cut there, as the editors cut a
     * text typed or pasted and as the text of any note read from a backup is cut (`readBaseNotes`).
     * A row with a longer text could no longer be read. Neither app writes such a text.
     */
    private fun BaseNote.withDocumentTextWithinLimit(): BaseNote {
        if (type != Type.DOCUMENT || body.length <= MAX_BODY_CHAR_LENGTH) return this
        // Never half of a surrogate pair
        val end =
            if (Character.isHighSurrogate(body[MAX_BODY_CHAR_LENGTH - 1])) MAX_BODY_CHAR_LENGTH - 1
            else MAX_BODY_CHAR_LENGTH
        Log.w("Import", "The text of a document is too long: cut to $end characters")
        return copy(body = body.substring(0, end), spans = spans.filter { it.end <= end })
    }
}
