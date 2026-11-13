package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.newSyncId
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test

/**
 * A defect shown by the second review (sous-étape 22, `app-linux-synchro/22-rapport-revue.md`,
 * anomaly 3): the test fails on the code reviewed and is ignored until the defect is corrected. To
 * see it fail, remove its `@Ignore`.
 */
class RestoreReview22Test {
    private val dirs = BackupTestDirs()

    @After fun close() = dirs.close()

    /**
     * A restore decides which notes keep their identity (those this computer doesn't know), then
     * restores every file of the backup, then writes the notes: three steps, and only the last one
     * is a transaction. A note that arrives meanwhile under one of these identities (the phone
     * synchronises while the files are restored, which takes as long as the backup is big) is
     * written over by its older version of the backup, as a change of this computer: the phone then
     * takes the older version too.
     */
    @Ignore("Revue 22, anomalie 3 : échoue tant que le défaut n'est pas corrigé")
    @Test
    fun aNoteReceivedWhileABackupIsRestoredIsNotWrittenOver() {
        val storage = dirs.storage("a")
        val id = newSyncId()
        val old = Note(title = "Trip", body = "Book the train", modifiedTimestamp = 10)
        val current = old.copy(body = "Book the train\nBook the hotel", modifiedTimestamp = 90)
        val backup =
            BackupContent(
                notes =
                    listOf(
                        BackupNote(
                            originalId = 1,
                            syncId = id,
                            note = old.copy(images = listOf(NoteFile("photo.jpg"))),
                        )
                    ),
                labels = emptyList(),
                corrupted = 0,
            )
        // While the files of the backup are restored, the synchronisation writes the note the
        // phone holds, under the same identity
        val files = AttachmentSource { _, _ ->
            storage.database.writeBlocking(origin = PHONE) { putNote(id, current) }
            null
        }

        NotesRestore(storage).restore(backup, checkDuplicates = true, {}, files)

        assertEquals(
            "the note received was written over by the backup",
            current,
            storage.notesById()[id],
        )
    }

    private companion object {
        const val PHONE = "phone000000000000000000000000001"
    }
}
