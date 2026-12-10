package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.model.isPageId
import com.klaver.notes.shared.model.pageCount
import com.klaver.notes.shared.model.withPageMoved
import com.klaver.notes.shared.model.withPagesAdded
import com.klaver.notes.shared.model.withPagesRemoved
import com.klaver.notes.shared.model.withPdfPageRemoved
import com.klaver.notes.shared.model.withProcessed
import com.klaver.notes.shared.model.withText
import com.klaver.notes.shared.model.withTextStale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A document changed on two sides ([mergeNote]): its common properties as those of a note, its
 * pages as [mergePages] merges them (entries added, removed, moved, worked again and read on both
 * sides).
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
    fun pagesAddedRemovedAndMovedOnBothSides() {
        val start = base.copy(pages = listOf(page(1), page(2), page(3), page(4)))
        // The phone scans a page after the second one and moves the last one to the top
        val local =
            start.copy(
                pages = listOf(page(4), page(1), page(2), page(5), page(3)),
                modifiedTimestamp = 3_000,
            )
        // The computer removes the first page and adds one at the end
        val remote =
            start.copy(
                pages = listOf(page(2), page(3), page(4), page(6)),
                modifiedTimestamp = 4_000,
            )

        val merged = merge(local, remote, start)

        assertEquals(
            listOf(page(4), page(2), page(5), page(3), page(6)),
            merged.pages,
            "1 removed, 4 at the top, 5 after 2, 6 at the end",
        )
        assertEquals(merged, merge(remote, local, start), "the same whichever side merges")
    }

    @Test
    fun aPageMovedOnEachSide() {
        val start = base.copy(pages = listOf(page(1), page(2), page(3), page(4)))
        val local =
            start.copy(
                pages = listOf(page(4), page(1), page(2), page(3)),
                modifiedTimestamp = 3_000,
            )
        val remote =
            start.copy(
                pages = listOf(page(2), page(3), page(4), page(1)),
                modifiedTimestamp = 4_000,
            )

        val merged = merge(local, remote, start)

        assertEquals(listOf(page(4), page(2), page(3), page(1)), merged.pages)
        assertEquals(merged, merge(remote, local, start))
    }

    @Test
    fun aPageRemovedOnOneSideAndWorkedAgainOnTheOtherStays() {
        val cropped =
            page(1).copy(processed = "cropped.jpg", settings = PageSettings(rotation = 90))
        val local = base.copy(pages = listOf(page(2)), modifiedTimestamp = 4_000)
        val remote = base.copy(pages = listOf(cropped, page(2)), modifiedTimestamp = 3_000)

        val merged = merge(local, remote)

        assertEquals(listOf(cropped, page(2)), merged.pages)
        assertEquals(merged, merge(remote, local))
    }

    @Test
    fun aPageRemovedOnOneSideWhileItsTextWasReadOnTheOtherIsRemoved() {
        // The user removes the page on the computer while the phone reads it in the background
        val local = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))
        val remote = base.copy(pages = listOf(page(2)), modifiedTimestamp = 3_000)

        val merged = merge(local, remote)

        assertEquals(listOf(page(2)), merged.pages)
        assertEquals(merged, merge(remote, local))
    }

    /**
     * C1 of 21e of `archive/document-scanning` (06.1, decision of the user): a page worked again on
     * both devices before they synchronise keeps the most recent image only, the one of the version
     * changed last, on both devices and whatever the order.
     */
    @Test
    fun aPageWorkedAgainOnBothSidesKeepsTheMostRecentImageOnly() {
        val rotated =
            page(1).copy(processed = "rotated.jpg", settings = PageSettings(rotation = 90))
        val grey =
            page(1)
                .copy(
                    processed = "grey.jpg",
                    settings = PageSettings(colorMode = PageColorMode.GRAYSCALE),
                )
        for ((later, earlier) in listOf(rotated to grey, grey to rotated)) {
            val local = base.copy(pages = listOf(earlier, page(2)), modifiedTimestamp = 3_000)
            val remote = base.copy(pages = listOf(later, page(2)), modifiedTimestamp = 4_000)

            val merged = merge(local, remote)

            assertEquals(listOf(later, page(2)), merged.pages, "the image made last")
            assertEquals(merged, merge(remote, local), "the same whichever side merges")
            // Merged again with either version (versions that cross on the channel): the same
            for (again in listOf(local, remote)) {
                assertEquals(merged.pages, merge(merged, again).pages)
                assertEquals(merged.pages, merge(again, merged).pages)
            }
        }
    }

    @Test
    fun aPageWorkedAgainOnBothSidesAtTheSameMomentKeepsOneImage() {
        val rotated =
            page(1).copy(processed = "rotated.jpg", settings = PageSettings(rotation = 90))
        val grey =
            page(1)
                .copy(
                    processed = "grey.jpg",
                    settings = PageSettings(colorMode = PageColorMode.GRAYSCALE),
                )
        val local = base.copy(pages = listOf(rotated, page(2)), modifiedTimestamp = 3_000)
        val remote = base.copy(pages = listOf(grey, page(2)), modifiedTimestamp = 3_000)

        val merged = merge(local, remote)

        // The same dates: one image, chosen from the two files only
        assertEquals(2, merged.pages.size)
        assertEquals(merged, merge(remote, local))
        for (again in listOf(local, remote)) {
            assertEquals(merged.pages, merge(merged, again).pages)
            assertEquals(merged.pages, merge(again, merged).pages)
        }
    }

    /** Without a base (devices paired again), nothing tells which image is the more recent. */
    @Test
    fun aPageWorkedAgainOnBothSidesWithoutABaseKeepsBothImages() {
        val rotated =
            page(1).copy(processed = "rotated.jpg", settings = PageSettings(rotation = 90))
        val grey =
            page(1)
                .copy(
                    processed = "grey.jpg",
                    settings = PageSettings(colorMode = PageColorMode.GRAYSCALE),
                )
        val local = base.copy(pages = listOf(rotated, page(2)), modifiedTimestamp = 3_000)
        val remote = base.copy(pages = listOf(grey, page(2)), modifiedTimestamp = 4_000)

        val merged = merge(local, remote, base = null)

        // Neither image is dropped: one stays the page, the other one follows it as a page of
        // its own, made from the same original
        assertEquals(3, merged.pages.size)
        assertEquals(page(2), merged.pages[2])
        assertEquals(page(1).id, merged.pages[0].id)
        assertEquals(
            setOf("rotated.jpg" to rotated.settings, "grey.jpg" to grey.settings),
            merged.pages.take(2).map { it.processed to it.settings }.toSet(),
        )
        assertEquals(merged.pages[0].original, merged.pages[1].original)
        assertTrue(merged.pages[1].id.isPageId())
        assertEquals(merged, merge(remote, local, base = null), "the same whichever side merges")
        // Whatever the dates say, the same pages come out
        assertEquals(
            merged.pages,
            merge(local.copy(modifiedTimestamp = 5_000), remote, base = null).pages,
            "the same whichever version was changed last",
        )
        // Merged again with either version, nothing more
        for (again in listOf(local, remote)) {
            assertEquals(merged.pages, merge(merged, again, base = null).pages)
            assertEquals(merged.pages, merge(again, merged, base = null).pages)
        }
    }

    @Test
    fun theSecondImageOfAPageRemovedByTheUserDoesNotComeBack() {
        val rotated =
            page(1).copy(processed = "rotated.jpg", settings = PageSettings(rotation = 90))
        val grey =
            page(1)
                .copy(
                    processed = "grey.jpg",
                    settings = PageSettings(colorMode = PageColorMode.GRAYSCALE),
                )
        // Both images, from devices paired again
        val both =
            merge(
                base.copy(pages = listOf(rotated, page(2)), modifiedTimestamp = 3_000),
                base.copy(pages = listOf(grey, page(2)), modifiedTimestamp = 4_000),
                base = null,
            )
        // The user keeps the first one and adds a page on the other device meanwhile
        val local = both.copy(pages = both.pages - both.pages[1], modifiedTimestamp = 5_000)
        val remote = both.copy(pages = both.pages + page(3), modifiedTimestamp = 6_000)

        val merged = merge(local, remote, both)

        assertEquals(listOf(both.pages[0], page(2), page(3)), merged.pages)
    }

    @Test
    fun twoFilesMadeFromTheSameSettingsAreOnePage() {
        // Both devices finished processing the page just scanned
        val waiting = base.copy(pages = listOf(page(1).copy(processed = null), page(2)))
        val local = waiting.copy(pages = listOf(page(1).copy(processed = "made-here.jpg"), page(2)))
        val remote =
            waiting.copy(pages = listOf(page(1).copy(processed = "made-there.jpg"), page(2)))

        val merged = merge(local, remote, waiting)

        assertEquals(2, merged.pages.size)
        assertEquals("made-there.jpg", merged.pages[0].processed)
        assertEquals(merged, merge(remote, local, waiting))
    }

    @Test
    fun aPageWorkedAgainOnTheComputerAndReadByThePhoneIsToReadAgain() {
        // D25: the text read from the image of before is kept (still searched), the page is to
        // read again; nobody has to set a mark
        val read = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))
        val phone = read.copy(pages = listOf(page(1, text = "again.json"), page(2)))
        val cropped =
            page(1, text = "text1.json")
                .copy(processed = "cropped.jpg", settings = PageSettings(rotation = 180))
        val computer = read.copy(pages = listOf(cropped, page(2)), modifiedTimestamp = 3_000)

        val merged = merge(phone, computer, read)

        val page = merged.pages[0]
        assertEquals("cropped.jpg", page.processed)
        assertEquals(PageTextRef("again.json", "processed1.jpg"), page.text)
        assertTrue(page.needsText, "read from the image of before")
        assertEquals(merged, merge(computer, phone, read))

        // The phone reads the new image: its text comes back to the computer, nothing to do again
        val reread =
            merged.copy(
                pages = listOf(page.copy(text = PageTextRef("new.json", "cropped.jpg")), page(2))
            )
        val back = merge(merged, reread, merged)
        assertEquals(PageTextRef("new.json", "cropped.jpg"), back.pages[0].text)
        assertFalse(back.pages[0].needsText)
    }

    @Test
    fun aTextReadAgainWinsOverTheMarkSetOnTheOtherSide() {
        val read = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))
        // The computer marks the text to read again, the phone reads the page again meanwhile
        val marked =
            read.copy(
                pages = listOf(page(1).copy(text = PageTextRef("text1.json", "")), page(2)),
                modifiedTimestamp = 9_000,
            )
        val reread = read.copy(pages = listOf(page(1, text = "new.json"), page(2)))

        val merged = merge(marked, reread, read)

        assertEquals(PageTextRef("new.json", "processed1.jpg"), merged.pages[0].text)
        assertFalse(merged.pages[0].needsText)
        assertEquals(merged, merge(reread, marked, read))
    }

    @Test
    fun theMarkToReadAgainSetOnOneSideIsKept() {
        val read = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))
        val marked =
            read.copy(pages = listOf(page(1).copy(text = PageTextRef("text1.json", "")), page(2)))
        val renamed = read.copy(title = "Home insurance", modifiedTimestamp = 3_000)

        val merged = merge(marked, renamed, read)

        assertTrue(merged.pages[0].needsText)
        assertEquals("Home insurance", merged.title)
        assertEquals(merged, merge(renamed, marked, read))
    }

    @Test
    fun theWholeTextOfAPdfWinsOverAPartialOne() {
        fun pdf(text: PageTextRef?) =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf"),
                pageCount = 3,
                text = text,
            )
        // Imported on the computer: the text of the PDF itself, two pages have none (D36)
        val imported = base.copy(pages = listOf(pdf(null)))
        val partial =
            imported.copy(
                pages = listOf(pdf(PageTextRef("partial.json", "contract.pdf", partial = true))),
                modifiedTimestamp = 9_000,
            )
        val whole = imported.copy(pages = listOf(pdf(PageTextRef("whole.json", "contract.pdf"))))

        val merged = merge(partial, whole, imported)

        assertEquals(PageTextRef("whole.json", "contract.pdf"), merged.pages[0].text)
        assertFalse(merged.pages[0].needsText)
        assertEquals(merged, merge(whole, partial, imported))
        assertEquals(3, merged.pageCount)
    }

    private val contract =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
            pageCount = 4,
            text = PageTextRef("contract.json", "contract.pdf"),
        )

    /** [contract] without its page [index]: the PDF written again as [file], its text with it. */
    private fun withoutPage(pages: List<NotePage>, index: Int, file: String) =
        pages.withPdfPageRemoved(
            pages.single { it.id == contract.id },
            index,
            file,
            PageTextRef(file.replace(".pdf", ".json"), file),
        )!!

    @Test
    fun aPageTakenOutOfAPdfOnOneSideIsTakenOutOnTheOther() {
        // P9 of 21c: the PDF written again without the page, a change of the entry as any other
        val start = base.copy(pages = listOf(page(1), contract))
        val removed =
            start.copy(
                pages = withoutPage(start.pages, 1, "contract-3.pdf"),
                modifiedTimestamp = 3_000,
            )
        val moved = start.copy(pages = listOf(contract, page(1)), modifiedTimestamp = 4_000)

        val merged = merge(removed, moved, start)

        assertEquals(listOf(contract.id, page(1).id), merged.pages.map { it.id })
        assertEquals("contract-3.pdf", merged.pages[0].original!!.localName)
        assertEquals(3, merged.pages[0].pageCount)
        assertEquals(PageTextRef("contract-3.json", "contract-3.pdf"), merged.pages[0].text)
        assertEquals(merged, merge(moved, removed, start))
    }

    @Test
    fun aPageTakenOutOfAPdfWinsOverATextReadOnTheOtherSideFromThePdfOfBefore() {
        // The phone read the pages without text of the PDF of before: its text is of another
        // file, the text written with the PDF without the page stays (its pages left to the OCR)
        val start =
            base.copy(pages = listOf(contract.copy(text = contract.text!!.copy(partial = true))))
        val read =
            start.copy(
                pages =
                    listOf(start.pages[0].copy(text = PageTextRef("read.json", "contract.pdf"))),
                modifiedTimestamp = 4_000,
            )
        val removed =
            start.copy(
                pages = withoutPage(start.pages, 0, "contract-3.pdf"),
                modifiedTimestamp = 3_000,
            )

        val merged = merge(read, removed, start)

        assertEquals("contract-3.pdf", merged.pages.single().fingerprint)
        assertEquals("contract-3.json", merged.pages.single().text!!.file)
        assertEquals(merged, merge(removed, read, start))
    }

    @Test
    fun pagesTakenOutOfOnePdfOnBothSidesLeaveThePdfOfTheVersionChangedLast() {
        // Each side wrote its own PDF: they can't be made one without writing a third one, so
        // the version changed last decides (the page the other side took out comes back: never a
        // loss), the same on both devices
        val start = base.copy(pages = listOf(contract))
        val first =
            start.copy(pages = withoutPage(start.pages, 0, "first.pdf"), modifiedTimestamp = 5_000)
        val second =
            start.copy(pages = withoutPage(start.pages, 2, "second.pdf"), modifiedTimestamp = 4_000)

        val merged = merge(first, second, start)

        assertEquals(first.pages, merged.pages)
        assertEquals(merged, merge(second, first, start))
    }

    @Test
    fun aPdfRemovedOnOneSideStaysRemovedWhenAPageWasTakenOutOfItOnTheOther() {
        val start = base.copy(pages = listOf(page(1), contract))
        val removed = start.copy(pages = listOf(page(1)), modifiedTimestamp = 3_000)
        val shorter =
            start.copy(
                pages = withoutPage(start.pages, 0, "contract-3.pdf"),
                modifiedTimestamp = 4_000,
            )

        assertEquals(listOf(page(1)), merge(removed, shorter, start).pages)
        assertEquals(listOf(page(1)), merge(shorter, removed, start).pages)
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
    fun aDocumentStaysInTheBinWhenOnlyATextIsReadOnTheOtherSide() {
        // The OCR of the phone, in the background: the user rewrote nothing
        val binned = base.copy(folder = com.klaver.notes.shared.model.NoteFolder.DELETED)
        val read = base.copy(pages = listOf(page(1, text = "text1.json"), page(2)))

        val merged = merge(binned, read)

        assertEquals(com.klaver.notes.shared.model.NoteFolder.DELETED, merged.folder)
        assertEquals(read.pages, merged.pages)
    }

    /**
     * Two versions made from one document by anything a user or the OCR does to its pages: the
     * merge is the same whichever device computes it, no page added is lost, no image made is
     * dropped (but the older of two images of a page worked again on both sides, C1 of 21e), and
     * merging the result again with either version adds no page.
     */
    @Test
    fun anyChangesOfThePagesOnBothSides() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            var next = 10
            fun change(note: Note, side: String, date: Long): Note {
                var pages = note.pages
                repeat(random.nextInt(1, 4)) {
                    val at = if (pages.isEmpty()) 0 else random.nextInt(pages.size)
                    pages =
                        when (if (pages.isEmpty()) 0 else random.nextInt(7)) {
                            0 ->
                                pages.withPagesAdded(
                                    listOf(page(next++)),
                                    random.nextInt(pages.size + 1),
                                )
                            1 -> pages.withPagesRemoved(listOf(pages[at].id))
                            2 -> pages.withPageMoved(pages[at].id, random.nextInt(pages.size))
                            3 ->
                                pages.withProcessed(
                                    pages[at].id,
                                    "$side${next++}.jpg",
                                    PageSettings(
                                        rotation = 90 * random.nextInt(4),
                                        sourceWidth = next,
                                    ),
                                ) ?: pages // An imported PDF is never worked again (D4)
                            4 ->
                                pages.withText(
                                    pages[at].id,
                                    pages[at].fingerprint,
                                    PageTextRef("$side${next++}.json"),
                                )!!
                            // A page taken out of the imported PDF (P9 of 21c)
                            6 ->
                                pages
                                    .firstOrNull { it.kind == NotePageKind.PDF && it.pageCount > 1 }
                                    ?.let { pdf ->
                                        val file = "$side${next++}.pdf"
                                        pages.withPdfPageRemoved(
                                            pdf,
                                            random.nextInt(pdf.pageCount),
                                            file,
                                            PageTextRef("$file.json", file),
                                        )!!
                                    } ?: pages
                            else -> pages.withTextStale(pages[at].id, true) ?: pages
                        }
                }
                return note.copy(pages = pages, modifiedTimestamp = date)
            }
            val photos = (1..random.nextInt(0, 6)).map { page(it) }
            val start =
                base.copy(
                    pages =
                        if (random.nextBoolean()) photos
                        else
                            photos.withPagesAdded(listOf(contract), random.nextInt(photos.size + 1))
                )
            val local = change(start, "local", 3_000 + random.nextLong(5))
            val remote = change(start, "remote", 3_000 + random.nextLong(5))
            val common = start.takeIf { random.nextInt(5) > 0 }

            val merged = merge(local, remote, common)

            val message =
                "seed $seed\nbase   $common\nlocal  $local\nremote $remote\nmerged $merged"
            assertEquals(merged, merge(remote, local, common), message)
            val ids = merged.pages.map { it.id }
            assertEquals(ids.distinct(), ids, message)
            val images = merged.pages.mapNotNull { it.processed }
            for (version in listOf(local, remote)) {
                for (page in version.pages) {
                    val known = start.pages.firstOrNull { it.id == page.id }
                    // A page added, or worked again, by a version is there
                    if (known == null || page.processed != known.processed) {
                        assertTrue(page.id in ids, "page ${page.id} lost\n$message")
                        val other =
                            (if (version === local) remote else local).pages.firstOrNull {
                                it.id == page.id
                            }
                        if (
                            common != null &&
                                known != null &&
                                other != null &&
                                other.processed != known.processed &&
                                other.processed != page.processed
                        ) {
                            // Worked again on both sides (C1 of 21e): one of the two images
                            assertTrue(
                                (page.processed in images) != (other.processed in images),
                                "not one image of ${page.id}\n$message",
                            )
                        } else {
                            assertTrue(
                                page.processed in images,
                                "image ${page.processed} lost\n$message",
                            )
                        }
                    }
                }
                // Merged again with a version against the base of before (versions that cross on
                // the channel): the same pages and the same images, no image kept twice (the
                // order alone may differ, as the order of the items of a list does)
                for (again in
                    listOf(merge(merged, version, common), merge(version, merged, common))) {
                    assertEquals(ids.toSet(), again.pages.map { it.id }.toSet(), message)
                    assertEquals(
                        images.sorted(),
                        again.pages.mapNotNull { it.processed }.sorted(),
                        message,
                    )
                }
            }
        }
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
