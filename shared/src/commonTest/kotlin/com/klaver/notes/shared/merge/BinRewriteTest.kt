package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageTextRef
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * B3 of 21f: a note of the bin that the user writes in, in an editor, leaves the bin
 * ([outOfTheBinIfRewritten]), as one rewritten on another device does ([mergeNote]).
 */
class BinRewriteTest {

    private val page = NotePage(id = "page".padEnd(32, '0'), original = NoteFile("photo.jpg"))
    private val binned =
        Note(
            type = NoteType.DOCUMENT,
            title = "Assurance",
            body = "Contrat",
            folder = NoteFolder.DELETED,
            labels = listOf("Maison"),
            pages = listOf(page),
        )

    @Test
    fun aNoteOfTheBinWhoseTitleTextItemsOrPagesChangeLeavesIt() {
        val list =
            Note(
                type = NoteType.LIST,
                folder = NoteFolder.DELETED,
                items = listOf(NoteItem("Lait")),
            )
        for (rewritten in
            listOf(
                binned.copy(title = "Assurance habitation"),
                binned.copy(body = "Contrat signé"),
                binned.copy(pages = binned.pages + page.copy(id = "other".padEnd(32, '0'))),
                binned.copy(files = listOf(NoteFile("facture.pdf"))),
            )) {
            assertEquals(NoteFolder.NOTES, rewritten.outOfTheBinIfRewritten(binned).folder)
        }
        val checked = list.copy(items = listOf(NoteItem("Lait", checked = true)))
        assertEquals(NoteFolder.NOTES, checked.outOfTheBinIfRewritten(list).folder)
    }

    @Test
    fun itStaysInTheBinForItsLabelsItsColorItsPinOrATextReadByTheOcr() {
        for (changed in
            listOf(
                binned,
                binned.copy(labels = emptyList()),
                binned.copy(color = "#FFAA00"),
                binned.copy(pinned = true),
                binned.copy(pages = listOf(page.copy(text = PageTextRef("page.json")))),
            )) {
            assertEquals(NoteFolder.DELETED, changed.outOfTheBinIfRewritten(binned).folder)
        }
    }

    @Test
    fun aNotePutInTheBinByTheSameSaveStaysThere() {
        val shown = binned.copy(folder = NoteFolder.NOTES)
        val typedThenBinned = binned.copy(body = "Contrat signé")
        assertEquals(NoteFolder.DELETED, typedThenBinned.outOfTheBinIfRewritten(shown).folder)
        // Archived notes are not concerned
        val archived = shown.copy(folder = NoteFolder.ARCHIVED)
        assertEquals(
            NoteFolder.ARCHIVED,
            archived.copy(title = "Autre").outOfTheBinIfRewritten(archived).folder,
        )
    }
}
