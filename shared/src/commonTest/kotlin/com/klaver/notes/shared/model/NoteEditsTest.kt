package com.klaver.notes.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The dates an editor gives a note it saves, as the editor of the Android app (`NoteModel`). */
class NoteEditsTest {
    private val opened =
        Note(
            title = "Courses",
            body = "Pain",
            timestamp = CREATED,
            modifiedTimestamp = MODIFIED,
            labels = listOf("Maison"),
        )

    @Test
    fun aNoteSavedAsItWasIsNotSaved() {
        assertNull(opened.datedForSave(opened, NOW))
        // Only the date differs: still the same note
        assertNull(opened.copy(modifiedTimestamp = NOW).datedForSave(opened, NOW))
        assertTrue(opened.copy(modifiedTimestamp = 1).isSameAs(opened))
        assertFalse(opened.copy(title = "Marché").isSameAs(opened))
    }

    @Test
    fun aChangeDatesTheNoteNow() {
        listOf(
                opened.copy(body = "Pain, lait"),
                opened.copy(title = "Marché"),
                opened.copy(spans = listOf(NoteSpan(0, 4, bold = true))),
                opened.copy(labels = emptyList()),
                // As the editor of Android: pinned or coloured from the editor, a note is saved
                // with the date of the save
                opened.copy(pinned = true),
                opened.copy(color = NoteColor.SAGE.light),
                opened.copy(files = listOf(NoteFile("a.pdf"))),
            )
            .forEach { changed ->
                assertEquals(NOW, changed.datedForSave(opened, NOW)!!.modifiedTimestamp, "$changed")
            }
    }

    @Test
    fun aNoteOnlyMovedKeepsItsDateButInTheBin() {
        assertEquals(
            MODIFIED,
            opened.copy(folder = NoteFolder.ARCHIVED).datedForSave(opened, NOW)!!.modifiedTimestamp,
        )
        assertEquals(
            MODIFIED,
            opened.copy(hidden = true).datedForSave(opened, NOW)!!.modifiedTimestamp,
        )
        // Put in the bin: dated of its deletion
        assertEquals(
            NOW,
            opened.copy(folder = NoteFolder.DELETED).datedForSave(opened, NOW)!!.modifiedTimestamp,
        )
        // Restored from the bin: the date of its deletion stays
        val binned = opened.copy(folder = NoteFolder.DELETED)
        assertEquals(
            MODIFIED,
            binned.copy(folder = NoteFolder.NOTES).datedForSave(binned, NOW)!!.modifiedTimestamp,
        )
        // Moved and changed: a change
        assertEquals(
            NOW,
            opened
                .copy(folder = NoteFolder.ARCHIVED, body = "Pain, beurre")
                .datedForSave(opened, NOW)!!
                .modifiedTimestamp,
        )
    }

    @Test
    fun aListOnlyFoldedKeepsItsDate() {
        val list =
            Note(
                type = NoteType.LIST,
                modifiedTimestamp = MODIFIED,
                items = listOf(NoteItem("Fruits"), NoteItem("Pommes", isChild = true)),
            )
        val folded =
            list.copy(items = list.items.mapIndexed { i, it -> it.copy(collapsed = i == 0) })
        assertEquals(MODIFIED, folded.datedForSave(list, NOW)!!.modifiedTimestamp)
        // Folded and checked: a change
        val checked =
            folded.copy(items = folded.items.map { it.copy(checked = true, checkedTimestamp = 1) })
        assertEquals(NOW, checked.datedForSave(list, NOW)!!.modifiedTimestamp)
        // Folded and moved: a change too, as on Android
        assertEquals(
            NOW,
            folded.copy(folder = NoteFolder.ARCHIVED).datedForSave(list, NOW)!!.modifiedTimestamp,
        )
    }

    @Test
    fun theDateWithoutTheMoveIsTheOneBeforeWhenTheNoteWasOnlyMoved() {
        assertEquals(
            MODIFIED,
            opened.copy(folder = NoteFolder.DELETED).dateWithoutMove(opened, NOW),
        )
        assertEquals(
            NOW,
            opened
                .copy(folder = NoteFolder.DELETED, body = "Pain, lait")
                .dateWithoutMove(opened, NOW),
        )
    }

    private companion object {
        const val CREATED = 1_000_000L
        const val MODIFIED = 2_000_000L
        const val NOW = 9_000_000L
    }
}
