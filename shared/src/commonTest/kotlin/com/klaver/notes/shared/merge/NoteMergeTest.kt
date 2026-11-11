package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.NoteViewMode
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.sync.AttachmentKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The merge of a note changed on two devices ([mergeNote]): the phone and the PC each hold a
 * version, [base] is the one they both had after their last exchange.
 */
class NoteMergeTest {

    private val id = "0123456789abcdef0123456789abcdef"

    private val base =
        Note(
            title = "Trip",
            body = "Book the train\nPack the bags\nWater the plants",
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = listOf("Travel"),
        )

    private val list =
        Note(
            type = NoteType.LIST,
            title = "Groceries",
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            items = listOf(NoteItem("Milk"), NoteItem("Bread"), NoteItem("Eggs"), NoteItem("Jam")),
        )

    /**
     * Each device gets the version of the other and merges: both must end with the same note,
     * whatever each one does of it. Returns what the phone computed.
     */
    private fun exchange(
        base: Note?,
        phone: Note,
        pc: Note,
        options: MergeOptions = MergeOptions(),
    ): NoteMerge {
        val onPhone = mergeNote(id, base, phone, false, pc, options)
        val onPc = mergeNote(id, base, pc, false, phone, options)
        assertEquals(onPhone.note, onPc.note, "both devices compute the same note")
        assertEquals(onPhone.copies, onPc.copies)
        assertEquals(onPhone.conflicts, onPc.conflicts)
        for ((merge, mine, theirs) in listOf(Triple(onPhone, phone, pc), Triple(onPc, pc, phone))) {
            assertEquals(merge.note != mine.canonical(), merge.local == MergeAction.WRITE)
            assertEquals(merge.note != theirs.canonical(), merge.sendBack)
            assertEquals(theirs.canonical(), merge.base)
            // Merging again what is already merged changes nothing
            val again = mergeNote(id, merge.base, merge.note, false, merge.note, options)
            assertEquals(merge.note, again.note)
            assertEquals(MergeAction.NONE, again.local)
            assertFalse(again.sendBack)
            // The device that didn't merge gets the result with the old base (it never knew that
            // the other one had got its version): the result holds its changes already
            if (merge.copies.isEmpty()) {
                val late = mergeNote(id, base, theirs, false, merge.note, options)
                assertEquals(
                    merge.note,
                    late.note,
                    "the result takes in the version it was merged from",
                )
            }
        }
        return onPhone
    }

    private fun merged(base: Note?, phone: Note, pc: Note): Note = exchange(base, phone, pc).note!!

    // One side

    @Test
    fun changedOnOneDeviceOnly() {
        val changed = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = 3_000)
        val onPhone = mergeNote(id, base, base, false, changed)
        assertEquals(changed, onPhone.note)
        assertEquals(MergeAction.WRITE, onPhone.local)
        assertFalse(onPhone.sendBack, "taken as received: not sent back")
        assertEquals(changed, onPhone.base)

        // The device that changed it gets the old version (sent before it knew): nothing to do
        // but send its own
        val onPc = mergeNote(id, base, changed, false, base)
        assertEquals(changed, onPc.note)
        assertEquals(MergeAction.NONE, onPc.local)
        assertTrue(onPc.sendBack)
    }

    @Test
    fun sameNoteOnBothDevices() {
        val merge = mergeNote(id, base, base, false, base)
        assertEquals(base, merge.note)
        assertEquals(MergeAction.NONE, merge.local)
        assertFalse(merge.sendBack)
    }

    @Test
    fun newNoteFromTheOtherDevice() {
        val merge = mergeNote(id, null, null, false, base)
        assertEquals(base, merge.note)
        assertEquals(MergeAction.WRITE, merge.local)
        assertFalse(merge.sendBack)
        assertEquals(base, merge.base)
    }

    // Both sides

    @Test
    fun differentPropertiesChangedOnEachDevice() {
        val phone =
            base.copy(
                title = "Trip to Lyon",
                pinned = true,
                labels = listOf("Travel", "Family"),
                modifiedTimestamp = 3_000,
            )
        val pc =
            base.copy(
                color = "#FAAFA9",
                folder = NoteFolder.ARCHIVED,
                body = base.body + "\nLock the door",
                viewMode = NoteViewMode.READ_ONLY,
                modifiedTimestamp = 4_000,
            )
        assertEquals(
            base.copy(
                title = "Trip to Lyon",
                pinned = true,
                labels = listOf("Travel", "Family"),
                color = "#FAAFA9",
                folder = NoteFolder.ARCHIVED,
                body = base.body + "\nLock the door",
                viewMode = NoteViewMode.READ_ONLY,
                modifiedTimestamp = 4_000,
            ),
            merged(base, phone, pc),
        )
    }

    @Test
    fun differentLinesOfTheTextChangedOnEachDevice() {
        val phone =
            base.copy(
                body = "Book the train to Lyon\nPack the bags\nWater the plants",
                modifiedTimestamp = 3_000,
            )
        val pc =
            base.copy(
                body = "Book the train\nPack the bags\nWater the plants\nLock the door",
                modifiedTimestamp = 3_500,
            )
        val merge = exchange(base, phone, pc)
        assertEquals(
            "Book the train to Lyon\nPack the bags\nWater the plants\nLock the door",
            merge.note!!.body,
        )
        assertEquals(3_500, merge.note!!.modifiedTimestamp)
        assertTrue(merge.conflicts.isEmpty())
    }

    @Test
    fun sameLineOfTheTextRewrittenOnBothDevicesKeepsBothLines() {
        val phone =
            base.copy(
                body = "Book the plane\nPack the bags\nWater the plants",
                modifiedTimestamp = 3_000,
            )
        val pc =
            base.copy(
                body = "Book the bus\nPack the bags\nWater the plants",
                modifiedTimestamp = 4_000,
            )
        val merge = exchange(base, phone, pc)
        // The version changed last first
        assertEquals(
            "Book the bus\nBook the plane\nPack the bags\nWater the plants",
            merge.note!!.body,
        )
        assertEquals(setOf(NoteConflict.BODY), merge.conflicts)
        assertTrue(merge.copies.isEmpty())
    }

    @Test
    fun sameLineRewrittenOnBothDevicesWithConflictCopies() {
        val phone =
            base.copy(
                body = "Book the plane\nPack the bags\nWater the plants",
                modifiedTimestamp = 3_000,
                pinned = true,
            )
        val pc =
            base.copy(
                body = "Book the bus\nPack the bags\nWater the plants\nLock the door",
                modifiedTimestamp = 4_000,
                images = listOf(NoteFile("pc.jpg", "Photo.jpg", "image/jpeg")),
                reminders = listOf(NoteReminder(1, 9_000)),
            )
        val merge = exchange(base, phone, pc, MergeOptions(TextConflictPolicy.CONFLICT_COPY))
        val note = merge.note!!
        // The note keeps the version changed last, with what else the other one changed
        assertEquals(pc.body, note.body)
        assertTrue(note.pinned)
        assertEquals(setOf(NoteConflict.BODY), merge.conflicts)
        // The other version is a note of its own, the same on both devices
        val copy = merge.copies.single()
        assertEquals(phone, copy.note)
        assertNotEquals(id, copy.id)
        assertEquals(32, copy.id.length)

        // The copy of a version with attachments has its own files, and no reminder
        val other =
            exchange(
                base,
                phone.copy(modifiedTimestamp = 5_000),
                pc,
                MergeOptions(TextConflictPolicy.CONFLICT_COPY),
            )
        val copyOfPc = other.copies.single()
        assertEquals(pc.body, copyOfPc.note.body)
        assertTrue(copyOfPc.note.reminders.isEmpty())
        val file = copyOfPc.files.single()
        assertEquals(AttachmentKind.IMAGE, file.kind)
        assertEquals("pc.jpg", file.from)
        assertTrue(file.to.endsWith(".jpg") && file.to != "pc.jpg")
        assertEquals(file.to, copyOfPc.note.images.single().localName)
        assertEquals("Photo.jpg", copyOfPc.note.images.single().originalName)
    }

    @Test
    fun titleRewrittenOnBothDevices() {
        val phone = base.copy(title = "Trip to Lyon", modifiedTimestamp = 3_000)
        // Not the same words: merged
        assertEquals(
            "Summer Trip to Lyon",
            merged(base, phone, base.copy(title = "Summer Trip", modifiedTimestamp = 2_500)).title,
        )
        // The same word: both titles
        val merge = exchange(base, phone, base.copy(title = "Holidays", modifiedTimestamp = 2_500))
        assertEquals("Trip to Lyon / Holidays", merge.note!!.title)
        assertEquals(setOf(NoteConflict.TITLE), merge.conflicts)
    }

    @Test
    fun samePropertySetToDifferentValuesTakesTheLastChanged() {
        val phone = base.copy(color = "#FAAFA9", modifiedTimestamp = 3_000)
        val pc = base.copy(color = "#FFCC80", title = "Trip!", modifiedTimestamp = 2_500)
        val note = merged(base, phone, pc)
        assertEquals("#FAAFA9", note.color)
        assertEquals("Trip!", note.title)
        // Same date: still the same choice on both devices
        merged(base, phone, pc.copy(modifiedTimestamp = 3_000))
    }

    // Formatting

    @Test
    fun formattingFollowsTheTextThatMoves() {
        // "train" in bold; a line is added above on the PC, "bags" made italic on the phone
        val bold = base.copy(spans = listOf(NoteSpan(9, 14, bold = true)))
        val phone =
            bold.copy(
                spans = bold.spans + NoteSpan(24, 28, italic = true),
                modifiedTimestamp = 3_000,
            )
        val pc =
            bold.copy(
                body = "Check the passports\n" + bold.body,
                spans = listOf(NoteSpan(29, 34, bold = true)),
                modifiedTimestamp = 3_500,
            )
        val note = merged(bold, phone, pc)
        assertEquals("Check the passports\n" + base.body, note.body)
        assertEquals(
            listOf(NoteSpan(29, 34, bold = true), NoteSpan(44, 48, italic = true)),
            note.spans,
        )
        assertEquals("train", note.body.substring(29, 34))
        assertEquals("bags", note.body.substring(44, 48))
    }

    @Test
    fun formattingOfAWordRewrittenAround() {
        // The phone makes the first line a link, the PC changes a word in it and removes the bold
        val formatted = base.copy(spans = listOf(NoteSpan(0, 4, bold = true)))
        val phone =
            formatted.copy(
                spans =
                    formatted.spans +
                        NoteSpan(0, 14, link = true, linkData = "https://sncf.example"),
                modifiedTimestamp = 3_000,
            )
        val pc =
            formatted.copy(
                body = formatted.body.replace("the train", "a fast train"),
                spans = emptyList(),
                modifiedTimestamp = 3_500,
            )
        val note = merged(formatted, phone, pc)
        assertEquals("Book a fast train\nPack the bags\nWater the plants", note.body)
        // The link covers the words that were linked, not those typed on the PC; the bold is gone
        assertEquals(
            listOf(
                NoteSpan(0, 5, link = true, linkData = "https://sncf.example"),
                NoteSpan(11, 17, link = true, linkData = "https://sncf.example"),
            ),
            note.spans,
        )
    }

    @Test
    fun formattingAloneChangedOnOneDeviceIsTakenAsItIs() {
        val phone =
            base.copy(spans = listOf(NoteSpan(0, 4, bold = true), NoteSpan(0, 4, italic = true)))
        val pc = base.copy(title = "Trip!")
        assertEquals(phone.spans, merged(base, phone, pc).spans)
    }

    // Deletions

    @Test
    fun deletedOnOneDeviceUnchangedOnTheOther() {
        val merge = mergeNote(id, base, base, false, null)
        assertNull(merge.note)
        assertEquals(MergeAction.DELETE, merge.local)
        assertFalse(merge.sendBack)
        assertNull(merge.base)
    }

    @Test
    fun deletedOnOneDeviceChangedOnTheOtherStays() {
        val changed = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = 3_000)
        // On the device that changed it: it stays, and goes back to the other
        val onPhone = mergeNote(id, base, changed, false, null)
        assertEquals(changed, onPhone.note)
        assertEquals(MergeAction.NONE, onPhone.local)
        assertTrue(onPhone.sendBack)
        // On the device that deleted it: it comes back
        val onPc = mergeNote(id, base, null, true, changed)
        assertEquals(changed, onPc.note)
        assertEquals(MergeAction.WRITE, onPc.local)
        assertFalse(onPc.sendBack)
        assertEquals(changed, onPc.base)
    }

    @Test
    fun deletedHereWhileTheOtherDeviceStillSendsTheOldVersion() {
        val merge = mergeNote(id, base, null, true, base)
        assertNull(merge.note)
        assertEquals(MergeAction.NONE, merge.local)
        assertTrue(merge.sendBack, "the deletion must reach the other device")
        assertEquals(base, merge.base, "kept until the other device has the deletion")
    }

    @Test
    fun deletedOnBothDevices() {
        val merge = mergeNote(id, base, null, true, null)
        assertNull(merge.note)
        assertEquals(MergeAction.NONE, merge.local)
        assertFalse(merge.sendBack)
        assertNull(merge.base)
        // Never known here
        assertEquals(merge, mergeNote(id, null, null, false, null))
    }

    @Test
    fun deletionWithoutBaseNeverDeletesContent() {
        val kept = mergeNote(id, null, base, false, null)
        assertEquals(base, kept.note)
        assertTrue(kept.sendBack)
        val back = mergeNote(id, null, null, true, base)
        assertEquals(base, back.note)
        assertEquals(MergeAction.WRITE, back.local)
    }

    @Test
    fun binnedOnOneDeviceRewrittenOnTheOtherLeavesTheBin() {
        val binned = base.copy(folder = NoteFolder.DELETED)
        val rewritten = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = 3_000)
        assertEquals(rewritten, merged(base, binned, rewritten))
        // Only pinned on the other device: it goes to the bin
        val pinned = base.copy(pinned = true)
        assertEquals(
            base.copy(folder = NoteFolder.DELETED, pinned = true),
            merged(base, binned, pinned),
        )
        // Archived on one, binned on the other: archived
        assertEquals(
            NoteFolder.ARCHIVED,
            merged(base, binned, base.copy(folder = NoteFolder.ARCHIVED)).folder,
        )
    }

    // Lists

    @Test
    fun listReorderedAndCheckedOnBothDevices() {
        val phone =
            list.copy(
                items =
                    listOf(
                        NoteItem("Jam"),
                        NoteItem("Milk", checked = true, checkedTimestamp = 2_900),
                        NoteItem("Bread"),
                        NoteItem("Eggs"),
                    ),
                modifiedTimestamp = 3_000,
            )
        val pc =
            list.copy(
                items =
                    listOf(
                        NoteItem("Milk"),
                        NoteItem("Eggs", checked = true, checkedTimestamp = 3_400),
                        NoteItem("Bread"),
                        NoteItem("Jam"),
                        NoteItem("Tea"),
                    ),
                modifiedTimestamp = 3_500,
            )
        val merge = exchange(list, phone, pc)
        assertEquals(
            listOf(
                NoteItem("Jam"),
                NoteItem("Milk", checked = true, checkedTimestamp = 2_900),
                NoteItem("Eggs", checked = true, checkedTimestamp = 3_400),
                NoteItem("Bread"),
                NoteItem("Tea"),
            ),
            merge.note!!.items,
        )
        assertTrue(merge.conflicts.isEmpty())
    }

    @Test
    fun subtasksMovedOnOneDeviceTasksChangedOnTheOther() {
        val tasks =
            list.copy(
                items =
                    listOf(
                        NoteItem("Kitchen"),
                        NoteItem("Sink", isChild = true),
                        NoteItem("Oven", isChild = true),
                        NoteItem("Garden"),
                        NoteItem("Lawn", isChild = true),
                    )
            )
        // The phone moves "Oven" under "Garden" and folds "Kitchen"
        val phone =
            tasks.copy(
                items =
                    listOf(
                        NoteItem("Kitchen", collapsed = true),
                        NoteItem("Sink", isChild = true),
                        NoteItem("Garden"),
                        NoteItem("Lawn", isChild = true),
                        NoteItem("Oven", isChild = true),
                    ),
                modifiedTimestamp = 3_000,
            )
        // The PC puts "Garden" first, checks "Oven" and adds a subtask to "Kitchen"
        val pc =
            tasks.copy(
                items =
                    listOf(
                        NoteItem("Garden"),
                        NoteItem("Lawn", isChild = true),
                        NoteItem("Kitchen"),
                        NoteItem("Sink", isChild = true),
                        NoteItem("Oven", isChild = true, checked = true, checkedTimestamp = 3_100),
                        NoteItem("Floor", isChild = true),
                    ),
                modifiedTimestamp = 3_200,
            )
        assertEquals(
            listOf(
                NoteItem("Garden"),
                NoteItem("Lawn", isChild = true),
                NoteItem("Oven", isChild = true, checked = true, checkedTimestamp = 3_100),
                NoteItem("Kitchen", collapsed = true),
                NoteItem("Sink", isChild = true),
                NoteItem("Floor", isChild = true),
            ),
            merged(tasks, phone, pc).items,
        )
    }

    @Test
    fun sameItemRewrittenOnBothDevices() {
        fun rewritten(body: String, at: Long) =
            list.copy(
                items = list.items.toMutableList().also { it[1] = NoteItem(body) },
                modifiedTimestamp = at,
            )
        val merge =
            exchange(list, rewritten("Bread rolls", 3_000), rewritten("Bread sticks", 3_500))
        assertEquals(
            listOf("Milk", "Bread sticks", "Bread rolls", "Eggs", "Jam"),
            merge.note!!.items.map { it.body },
        )
        assertEquals(setOf(NoteConflict.ITEMS), merge.conflicts)

        val copies =
            exchange(
                list,
                rewritten("Bread rolls", 3_000),
                rewritten("Bread sticks", 3_500),
                MergeOptions(TextConflictPolicy.CONFLICT_COPY),
            )
        assertEquals(
            listOf("Milk", "Bread sticks", "Eggs", "Jam"),
            copies.note!!.items.map { it.body },
        )
        assertEquals("Bread rolls", copies.copies.single().note.items[1].body)
    }

    @Test
    fun noteMadeAListOnOneDevice() {
        val asList =
            base.copy(
                type = NoteType.LIST,
                body = "",
                items = base.body.split("\n").map { NoteItem(it) },
                modifiedTimestamp = 3_000,
            )
        // Only pinned on the other device: it is the list, pinned
        assertEquals(asList.copy(pinned = true), merged(base, asList, base.copy(pinned = true)))
        // Rewritten on the other device: the last changed stays, the other one is a copy
        val rewritten = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = 2_500)
        val merge = exchange(base, asList, rewritten)
        assertEquals(asList, merge.note)
        assertEquals(setOf(NoteConflict.TYPE), merge.conflicts)
        assertEquals(rewritten, merge.copies.single().note)
    }

    // Hidden notes, attachments, labels, reminders

    @Test
    fun hiddenOnOneDeviceRewrittenOnTheOther() {
        val hidden = base.copy(hidden = true)
        val rewritten = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = 3_000)
        assertEquals(rewritten.copy(hidden = true), merged(base, hidden, rewritten))
        // Shown again on one device
        assertEquals(base, merged(hidden, base, hidden))
        // Without base: hidden on one device is hidden
        assertTrue(merged(null, hidden, rewritten).hidden)
    }

    @Test
    fun attachmentsAddedOnBothDevices() {
        val photo = NoteFile("a1.jpg", "Photo.jpg", "image/jpeg")
        val withPhoto =
            base.copy(
                images = listOf(photo),
                files = listOf(NoteFile("f0.pdf", "Ticket.pdf", "application/pdf")),
            )
        val phone =
            withPhoto.copy(
                images = withPhoto.images + NoteFile("a2.jpg", "Phone.jpg", "image/jpeg"),
                audios = listOf(NoteAudio("r1.m4a", 1200, 2_800)),
                modifiedTimestamp = 3_000,
            )
        val pc =
            withPhoto.copy(
                images = listOf(NoteFile("a3.png", "Screen.png", "image/png")),
                files = withPhoto.files + NoteFile("f1.pdf", "Hotel.pdf", "application/pdf"),
                audios = listOf(NoteAudio("r2.m4a", 800, 2_900)),
                modifiedTimestamp = 3_500,
            )
        val note = merged(withPhoto, phone, pc)
        // Added on each side: all there; removed on the PC (a1): removed
        assertEquals(listOf("a3.png", "a2.jpg"), note.images.map { it.localName })
        assertEquals(listOf("f0.pdf", "f1.pdf"), note.files.map { it.localName })
        assertEquals(listOf("r2.m4a", "r1.m4a"), note.audios.map { it.name })
    }

    @Test
    fun labelsAddedAndRemovedOnBothDevices() {
        val labelled = base.copy(labels = listOf("Travel", "Family", "2026"))
        val phone = labelled.copy(labels = listOf("Travel", "2026", "Train"))
        val pc =
            labelled.copy(labels = listOf("Family", "2026", "Budget"), modifiedTimestamp = 2_100)
        assertEquals(listOf("2026", "Budget", "Train"), merged(labelled, phone, pc).labels)
    }

    @Test
    fun remindersAddedOnBothDevicesGetTheirOwnNumbers() {
        val daily = NoteRepetition(1, RepetitionUnit.DAYS)
        val reminded = base.copy(reminders = listOf(NoteReminder(1, 5_000)))
        val phone = reminded.copy(reminders = reminded.reminders + NoteReminder(2, 6_000, daily))
        val pc =
            reminded.copy(reminders = listOf(NoteReminder(2, 7_000)), modifiedTimestamp = 2_100)
        assertEquals(
            listOf(NoteReminder(2, 7_000), NoteReminder(3, 6_000, daily)),
            merged(reminded, phone, pc).reminders,
        )
    }

    // Clocks

    @Test
    fun clocksOfTheDevicesDisagree() {
        // The clock of the phone is a year behind: what it changes now looks older than the base
        val yearAgo = base.modifiedTimestamp - 365L * 24 * 3600 * 1000
        val phone = base.copy(body = base.body + "\nLock the door", modifiedTimestamp = yearAgo)
        // Changed on the phone only: taken, though it looks older
        val taken = mergeNote(id, base, base, false, phone)
        assertEquals(phone, taken.note)
        assertEquals(MergeAction.WRITE, taken.local)

        // Changed on both: nothing of either is lost
        val pc =
            base.copy(
                body = "Check the passports\n" + base.body,
                title = "Trip to Lyon",
                modifiedTimestamp = 3_000,
            )
        val note = merged(base, phone, pc)
        assertEquals("Check the passports\n" + base.body + "\nLock the door", note.body)
        assertEquals("Trip to Lyon", note.title)

        // The same line rewritten on both: both lines stay, only their order depends on the clocks
        val phoneLine =
            base.copy(body = base.body.replace("train", "plane"), modifiedTimestamp = yearAgo)
        val pcLine = base.copy(body = base.body.replace("train", "bus"), modifiedTimestamp = 3_000)
        val both = merged(base, phoneLine, pcLine).body
        assertTrue("Book the plane" in both && "Book the bus" in both)

        // A clock ahead doesn't make a device win over a deletion or a change either
        val future = base.modifiedTimestamp + 365L * 24 * 3600 * 1000
        val unchangedInTheFuture =
            mergeNote(
                id,
                base.copy(modifiedTimestamp = future),
                base.copy(modifiedTimestamp = future),
                false,
                null,
            )
        assertEquals(MergeAction.DELETE, unchangedInTheFuture.local)
    }

    // No base

    @Test
    fun sameNoteOnBothDevicesWithoutBase() {
        // Restored from the same backup on both, then changed on each
        val phone =
            base.copy(
                body = base.body + "\nLock the door",
                pinned = true,
                modifiedTimestamp = 3_000,
            )
        val pc =
            base.copy(
                body = "Check the passports\n" + base.body,
                labels = listOf("Travel", "Family"),
                modifiedTimestamp = 3_500,
            )
        val merge = exchange(null, phone, pc)
        assertEquals("Check the passports\n" + base.body + "\nLock the door", merge.note!!.body)
        assertEquals(listOf("Travel", "Family"), merge.note!!.labels)
        // Identical: nothing to do
        val same = mergeNote(id, null, base, false, base)
        assertEquals(MergeAction.NONE, same.local)
        assertFalse(same.sendBack)
        assertEquals(base, same.base)
    }

    @Test
    fun listWithoutBase() {
        val phone = list.copy(items = list.items + NoteItem("Tea"), modifiedTimestamp = 3_000)
        val pc = list.copy(items = listOf(NoteItem("Rice")) + list.items, modifiedTimestamp = 3_500)
        assertEquals(
            listOf("Rice", "Milk", "Bread", "Eggs", "Jam", "Tea"),
            merged(null, phone, pc).items.map { it.body },
        )
    }
}
