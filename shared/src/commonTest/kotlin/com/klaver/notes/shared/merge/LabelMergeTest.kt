package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.withLabelsRenamed
import com.klaver.notes.shared.sync.SyncLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabelMergeTest {

    private val work = SyncLabel("aaaaaaaaaaaaaaaa", "Work", 2)
    private val home = SyncLabel("bbbbbbbbbbbbbbbb", "Home", 1)
    private val base = listOf(work, home)

    /** Both devices merge: they must compute the same labels. Returns what the phone computed. */
    private fun exchange(base: List<SyncLabel>?, phone: LabelSet, pc: LabelSet): LabelMerge {
        val onPhone = mergeLabels(base, phone, pc)
        val onPc = mergeLabels(base, pc, phone)
        assertEquals(onPhone.labels, onPc.labels)
        assertEquals(onPhone.localRenames, onPc.remoteRenames)
        assertEquals(onPhone.remoteRenames, onPc.localRenames)
        assertEquals(onPhone.baseRenames, onPc.baseRenames)
        assertEquals(onPhone.changesLocal, onPc.changesRemote)
        assertEquals(onPhone.changesRemote, onPc.changesLocal)
        // Once merged, nothing more to do
        val again = mergeLabels(onPhone.labels, LabelSet(onPhone.labels), LabelSet(onPhone.labels))
        assertEquals(onPhone.labels, again.labels)
        assertFalse(again.changesLocal || again.changesRemote)
        assertTrue(again.localRenames.isEmpty() && again.remoteRenames.isEmpty())
        return onPhone
    }

    private fun set(vararg labels: SyncLabel) = LabelSet(labels.toList())

    @Test
    fun nothingChanged() {
        val merge = exchange(base, set(work, home), set(work, home))
        assertEquals(base, merge.labels)
        assertFalse(merge.changesLocal || merge.changesRemote)
    }

    @Test
    fun renamedOnOneDevice() {
        val merge = exchange(base, set(work, home), set(work.copy(value = "Job"), home))
        assertEquals(listOf(work.copy(value = "Job"), home), merge.labels)
        assertEquals(mapOf("Work" to "Job"), merge.localRenames)
        assertEquals(emptyMap(), merge.remoteRenames)
        assertEquals(mapOf("Work" to "Job"), merge.baseRenames)
        assertTrue(merge.changesLocal)
        assertFalse(merge.changesRemote)
    }

    @Test
    fun renamedOnBothDevicesTakesOneTextEverywhere() {
        val merge =
            exchange(
                base,
                set(work.copy(value = "Office"), home),
                set(work.copy(value = "Job"), home),
            )
        assertEquals(listOf(work.copy(value = "Job"), home), merge.labels)
        assertEquals(mapOf("Office" to "Job"), merge.localRenames)
        assertEquals(emptyMap(), merge.remoteRenames)
        assertEquals(mapOf("Work" to "Job"), merge.baseRenames)

        // A note labelled on each device ends with the one label
        val noteBase = Note(title = "Report", labels = listOf("Work"))
        val onPhone = noteBase.copy(labels = listOf("Office", "Home"))
        val onPc = noteBase.copy(labels = listOf("Job"), pinned = true)
        val merged =
            mergeNote(
                "0123456789abcdef",
                noteBase.withLabelsRenamed(merge.baseRenames),
                onPhone.withLabelsRenamed(merge.localRenames),
                false,
                onPc.withLabelsRenamed(merge.remoteRenames),
            )
        assertEquals(listOf("Job", "Home"), merged.note!!.labels)
        assertTrue(merged.note!!.pinned)
    }

    @Test
    fun renamedToTheSameTextOnBothDevices() {
        val merge =
            exchange(base, set(work.copy(value = "Job"), home), set(work.copy(value = "Job"), home))
        assertEquals(listOf(work.copy(value = "Job"), home), merge.labels)
        assertFalse(merge.changesLocal || merge.changesRemote)
        assertEquals(mapOf("Work" to "Job"), merge.baseRenames)
    }

    @Test
    fun createdOnEachDevice() {
        val trips = SyncLabel("cccccccccccccccc", "Trips", 3)
        val taxes = SyncLabel("dddddddddddddddd", "Taxes", 0)
        val merge = exchange(base, set(work, home, trips), set(work, home, taxes))
        assertEquals(listOf(trips, work, home, taxes), merge.labels)
        assertTrue(merge.changesLocal && merge.changesRemote)
        assertTrue(merge.localRenames.isEmpty() && merge.remoteRenames.isEmpty())
    }

    @Test
    fun sameLabelCreatedOnEachDeviceBecomesOne() {
        val onPhone = SyncLabel("ffffffffffffffff", "Trips", 3)
        val onPc = SyncLabel("cccccccccccccccc", "Trips", 4)
        val merge = exchange(base, set(work, home, onPhone), set(work, home, onPc))
        assertEquals(listOf(onPc, work, home), merge.labels)
        // The texts don't change: only the identity of the label of the phone does
        assertTrue(merge.localRenames.isEmpty() && merge.remoteRenames.isEmpty())
        assertTrue(merge.changesLocal)
        assertFalse(merge.changesRemote)
    }

    @Test
    fun firstExchangeWithoutBase() {
        // Each device has "Work" under its own identity, and labels of its own
        val workOnPc = SyncLabel("0000000000000000", "Work", 5)
        val trips = SyncLabel("cccccccccccccccc", "Trips", 3)
        val merge = exchange(null, set(work, home), set(workOnPc, trips))
        assertEquals(listOf(workOnPc, trips, home), merge.labels)
        assertTrue(merge.localRenames.isEmpty() && merge.remoteRenames.isEmpty())
    }

    @Test
    fun deletedOnOneDevice() {
        val merge = exchange(base, set(work, home), LabelSet(listOf(home), setOf(work.id)))
        assertEquals(listOf(home), merge.labels)
        assertEquals(mapOf("Work" to null), merge.localRenames)
        assertEquals(mapOf("Work" to null), merge.baseRenames)
        assertEquals(
            Note(labels = listOf("Home")),
            Note(labels = listOf("Work", "Home")).withLabelsRenamed(merge.localRenames),
        )
    }

    @Test
    fun deletedOnOneDeviceRenamedOnTheOtherIsDeleted() {
        val merge =
            exchange(
                base,
                set(work.copy(value = "Job"), home),
                LabelSet(listOf(home), setOf(work.id)),
            )
        assertEquals(listOf(home), merge.labels)
        assertEquals(mapOf("Job" to null), merge.localRenames)
    }

    @Test
    fun deletedThenCreatedAgainIsAnotherLabel() {
        // Deleted on the PC, where a label of the same text is made again: a new identity
        val again = SyncLabel("eeeeeeeeeeeeeeee", "Work", 0)
        val merge = exchange(base, set(work, home), LabelSet(listOf(home, again), setOf(work.id)))
        // The label the phone still has is deleted (its notes lose it, as those of the PC did),
        // the new one is created
        assertEquals(listOf(home, again), merge.labels)
        assertEquals(mapOf("Work" to null), merge.localRenames)
        assertTrue(merge.remoteRenames.isEmpty())
    }

    @Test
    fun deletedWithoutBaseOnlyWithATrace() {
        // No base: a label missing on a device is not a deleted one, unless it says so
        assertEquals(listOf(work, home), exchange(null, set(work, home), set(home)).labels)
        assertEquals(
            listOf(home),
            exchange(null, set(work, home), LabelSet(listOf(home), setOf(work.id))).labels,
        )
    }

    @Test
    fun renamedToTheTextOfALabelOfTheOtherDevice() {
        // "Work" becomes "Trips" on the phone while the PC creates "Trips"
        val tripsOnPc = SyncLabel("cccccccccccccccc", "Trips", 7)
        val merge =
            exchange(base, set(work.copy(value = "Trips"), home), set(work, home, tripsOnPc))
        assertEquals(listOf(SyncLabel(work.id, "Trips", 7), home), merge.labels)
        assertEquals(emptyMap(), merge.localRenames)
        assertEquals(mapOf("Work" to "Trips"), merge.remoteRenames)
        assertEquals(
            Note(labels = listOf("Trips", "Home")),
            Note(labels = listOf("Work", "Trips", "Home")).withLabelsRenamed(merge.remoteRenames),
        )
    }

    @Test
    fun textsSwappedOnOneDevice() {
        val merge =
            exchange(
                base,
                set(work.copy(value = "Home"), home.copy(value = "Work")),
                set(work, home),
            )
        assertEquals(listOf(work.copy(value = "Home"), home.copy(value = "Work")), merge.labels)
        assertEquals(mapOf("Work" to "Home", "Home" to "Work"), merge.remoteRenames)
        assertEquals(
            listOf("Home", "Work", "Other"),
            Note(labels = listOf("Work", "Home", "Other"))
                .withLabelsRenamed(merge.remoteRenames)
                .labels,
        )
    }

    @Test
    fun orderChangedOnOneDevice() {
        val merge =
            exchange(base, set(work, home.copy(order = 9)), set(work.copy(value = "Job"), home))
        assertEquals(listOf(home.copy(order = 9), work.copy(value = "Job")), merge.labels)
    }
}
