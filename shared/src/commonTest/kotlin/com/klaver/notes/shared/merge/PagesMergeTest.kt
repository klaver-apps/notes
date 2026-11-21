package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.attachmentKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A document changed on two sides ([mergeNote]): its common properties as those of a note, its
 * pages as entries named by their id (the state of before the synchronisation of the documents).
 */
class PagesMergeTest {

    private val id = "0123456789abcdef0123456789abcdef"

    private fun page(number: Int, text: String? = null) =
        NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg"),
            processed = "processed$number.jpg",
            text = text?.let { PageTextRef(it, "processed$number.jpg") },
        )

    private val base =
        Note(
            type = NoteType.DOCUMENT,
            title = "Insurance",
            body = "Contract\nSigned in May",
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            pages = listOf(page(1), page(2)),
        )

    private fun merge(local: Note, remote: Note, base: Note? = this.base) =
        mergeNote(id, base, local, false, remote).note!!

    @Test
    fun theTextOfADocumentIsMergedAsTheTextOfANote() {
        val local = base.copy(body = "Contract 2026\nSigned in May", modifiedTimestamp = 3_000)
        val remote = base.copy(body = "Contract\nSigned in May\nRenewed", modifiedTimestamp = 4_000)

        val merged = merge(local, remote)

        assertEquals("Contract 2026\nSigned in May\nRenewed", merged.body)
        assertEquals(NoteType.DOCUMENT, merged.type)
        assertEquals(base.pages, merged.pages)
    }

    @Test
    fun aTextWrittenInTheBackgroundAndATitleChangedInTheEditorAreBothKept() {
        val editor = base.copy(title = "Home insurance", modifiedTimestamp = 3_000)
        val stored = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))

        val merged = merge(editor, stored)

        assertEquals("Home insurance", merged.title)
        assertEquals(stored.pages, merged.pages)
    }

    @Test
    fun aPageAddedOnEachSideAndOneRemovedAreAllSeen() {
        val local = base.copy(pages = listOf(page(1), page(2), page(3)), modifiedTimestamp = 3_000)
        val remote = base.copy(pages = listOf(page(2), page(4)), modifiedTimestamp = 4_000)

        val merged = merge(local, remote)

        assertEquals(listOf(page(2), page(4), page(3)), merged.pages)
        assertEquals(merged, merge(remote, local), "the same whichever side merges")
    }

    @Test
    fun aPageChangedOnOneSideAndTheOrderChangedOnTheOther() {
        val read = page(1, text = "text1.json")
        val local = base.copy(pages = listOf(read, page(2)))
        val remote = base.copy(pages = listOf(page(2), page(1)), modifiedTimestamp = 4_000)

        val merged = merge(local, remote)

        assertEquals(listOf(page(2), read), merged.pages)
        assertEquals(merged, merge(remote, local))
    }

    @Test
    fun aPageChangedOnBothSidesIsTheOneOfTheVersionChangedLast() {
        val local =
            base.copy(
                pages = listOf(page(1).copy(processed = "local.jpg"), page(2)),
                modifiedTimestamp = 3_000,
            )
        val remote =
            base.copy(
                pages = listOf(page(1).copy(processed = "remote.jpg"), page(2)),
                modifiedTimestamp = 4_000,
            )

        val merged = merge(local, remote)

        assertEquals("remote.jpg", merged.pages[0].processed)
        assertEquals(NoteFile("original1.jpg"), merged.pages[0].original)
        assertEquals(merged, merge(remote, local))
    }

    @Test
    fun withoutABaseThePagesOfBothSidesAreKept() {
        val local = base.copy(pages = listOf(page(1), page(3)), modifiedTimestamp = 3_000)
        val remote = base.copy(pages = listOf(page(1), page(2)), modifiedTimestamp = 4_000)

        val merged = merge(local, remote, base = null)

        assertEquals(listOf(page(1), page(2), page(3)), merged.pages)
    }

    @Test
    fun aDocumentLeavesTheBinWhenAPageIsAddedOnTheOtherSide() {
        val binned = base.copy(folder = com.klaver.notes.shared.model.NoteFolder.DELETED)
        val grown = base.copy(pages = base.pages + page(3), modifiedTimestamp = 3_000)

        assertEquals(com.klaver.notes.shared.model.NoteFolder.NOTES, merge(binned, grown).folder)
    }

    @Test
    fun theCopyOfADocumentHasPagesAndFilesOfItsOwn() {
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf"),
                pageCount = 3,
                text = PageTextRef("contract.json", "contract.pdf"),
            )
        val document = base.copy(pages = listOf(page(1, text = "text1.json"), pdf))
        val local = document.copy(title = "Mine", modifiedTimestamp = 3_000)
        val remote = document.copy(title = "Theirs", modifiedTimestamp = 4_000)

        val merge =
            mergeNote(
                id,
                document,
                local,
                false,
                remote,
                MergeOptions(TextConflictPolicy.CONFLICT_COPY),
            )

        val copy = merge.copies.single()
        val files = copy.files.associate { it.from to it.to }
        assertEquals(
            setOf("original1.jpg", "processed1.jpg", "text1.json", "contract.pdf", "contract.json"),
            files.keys,
        )
        assertTrue(copy.note.attachmentKeys().none { (_, name) -> name in files.keys })
        assertEquals(files.values.toSet(), copy.note.attachmentKeys().map { it.second }.toSet())
        // Each text is still the text of its page
        assertTrue(copy.note.pages.none { it.needsText })
        assertTrue(copy.note.pages.none { page -> document.pages.any { it.id == page.id } })
        assertEquals(3, copy.note.pages[1].pageCount)
    }
}
